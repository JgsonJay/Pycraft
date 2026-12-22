"""Builds the `minecraft` module that scripts import. The bridge passed in sends each request to the mod."""
import builtins
import math
import numbers
import sys
import types


def translate_script(source):
    """Lets a script write Minecraft's ~ without quotes, inside calls such as mc.get(~, ~-1, ~).

    A ~ written directly as an argument of a call on the minecraft library means "relative to the
    player": a lone ~ becomes mc.rel(), and ~ followed directly by an expression becomes
    mc.rel(that expression), so ~-1, ~i and ~i + 1 all work (even with spaces). Everywhere else ~ stays Python's
    bitwise-NOT. Nothing is added or removed except the ~ and a closing bracket, on the same line, so line
    numbers in error messages are still right. If anything looks odd the script is returned untouched,
    so Python reports the script's real error.
    """
    try:
        return _translate(source)
    except Exception:
        return source


def _translate(source):
    import io
    import re
    import tokenize

    if "~" not in source:
        return source
    aliases = {}
    for alias in re.findall(r"^\s*import\s+minecraft\s+as\s+(\w+)", source, re.MULTILINE):
        aliases[alias] = alias
    if re.search(r"^\s*import\s+minecraft\s*(#.*)?$", source, re.MULTILINE):
        aliases["minecraft"] = "minecraft"
    if not aliases:
        return source

    ignored = (tokenize.NL, tokenize.COMMENT)
    tokens = [t for t in tokenize.generate_tokens(io.StringIO(source).readline) if t.type not in ignored]
    is_op = lambda token, *strings: token.type == tokenize.OP and token.string in strings
    starts_offset = lambda token: token.type in (tokenize.NUMBER, tokenize.NAME) or is_op(token, "-", "+", "(")

    library_names = []  # one entry per open bracket: the library name if it is the ( of a call on it, else None
    changes = []  # (start, end, new text); a start and end are (row, column) positions
    for i, token in enumerate(tokens):
        if is_op(token, "(", "[", "{"):
            is_library_call = (token.string == "(" and i >= 3 and tokens[i - 3].type == tokenize.NAME
                               and tokens[i - 3].string in aliases and is_op(tokens[i - 2], ".")
                               and tokens[i - 1].type == tokenize.NAME)
            library_names.append(aliases[tokens[i - 3].string] if is_library_call else None)
        elif is_op(token, ")", "]", "}"):
            if library_names:
                library_names.pop()
        elif (is_op(token, "~") and library_names and library_names[-1]
              and is_op(tokens[i - 1], "(", ",", "=")):
            name = library_names[-1]
            following = tokens[i + 1]
            if is_op(following, ",", ")"):
                changes.append((token.start, token.end, name + ".rel()"))
                continue
            if not starts_offset(following):
                continue
            depth = 0
            end_token = None
            for later in tokens[i + 1:]:
                if later.type in (tokenize.NEWLINE, tokenize.ENDMARKER):
                    break
                if is_op(later, "(", "[", "{"):
                    depth += 1
                elif is_op(later, ")", "]", "}"):
                    if depth == 0:
                        end_token = later
                        break
                    depth -= 1
                elif is_op(later, ",") and depth == 0:
                    end_token = later
                    break
            if end_token is None or not is_op(end_token, ",", ")"):
                continue
            changes.append((token.start, token.end, name + ".rel("))
            changes.append((end_token.start, end_token.start, ")"))

    lines = source.split("\n")
    # work from the end of the source so earlier positions stay valid
    for (row, start), (_, end), text in sorted(changes, key=lambda change: (change[0], change[1]), reverse=True):
        line = lines[row - 1]
        lines[row - 1] = line[:start] + text + line[end:]
    return "\n".join(lines)


class MinecraftError(Exception):
    """Raised when Minecraft refuses a command, for example an unknown item."""


class _Relative:
    """A distance from the player along one axis, as written with ~ (for example ~, ~5 or ~-2)."""

    __slots__ = ("offset",)

    def __init__(self, offset):
        self.offset = offset

    def __repr__(self):
        return "~" if self.offset == 0 else f"~{self.offset:+g}"


def _map_picture(figure, size, inches):
    """The figure drawn as a size x size picture of red, green, blue, alpha (0 to 255), all of it in view.

    The figure is drawn at inches x inches, with its bounds fitted to everything it draws (bbox_inches="tight"),
    so a title or label wider than the figure is not cut off. If that is larger than the map, it is drawn again at
    a lower resolution so it fits; the rest of the map is filled with the figure's background colour. The figure
    gets its own size back afterwards, for plt.show() or savefig later.
    """
    import io

    import matplotlib.colors
    import matplotlib.image
    import numpy as np

    def draw(dpi):
        picture = io.BytesIO()
        figure.savefig(picture, format="png", dpi=dpi, bbox_inches="tight", pad_inches=0.02)
        picture.seek(0)
        return (matplotlib.image.imread(picture, format="png") * 255).round().astype(int)

    own_size = figure.get_size_inches().copy()
    try:
        figure.set_size_inches(inches, inches)
        dpi = size / inches
        drawn = draw(dpi)
        while max(drawn.shape[:2]) > size:      # usually once; again if rounding left it a pixel or two too big
            dpi *= 0.99 * size / max(drawn.shape[:2])
            drawn = draw(dpi)
    finally:
        figure.set_size_inches(own_size)
    background = (np.array(matplotlib.colors.to_rgba(figure.get_facecolor())) * 255).round().astype(int)
    rgba = np.tile(background, (size, size, 1))
    top, left = (size - drawn.shape[0]) // 2, (size - drawn.shape[1]) // 2
    rgba[top:top + drawn.shape[0], left:left + drawn.shape[1]] = drawn
    return rgba


def _install(bridge):
    module = types.ModuleType("minecraft")
    module.__doc__ = "Control Minecraft from Python."
    module.MinecraftError = MinecraftError

    max_give_count = bridge.maxGiveCount()
    MAX_COORDINATE = 30_000_000
    module.MAX_GIVE_COUNT = max_give_count

    def give(item_name, count=1):
        """Give yourself an item, for example give("apple") or give("apple", 5). Count is 1 to 64."""
        if not isinstance(item_name, str):
            raise TypeError('give() needs the item name as text, like give("apple")')
        if isinstance(count, bool) or not isinstance(count, int):
            raise TypeError('give() needs the count as a whole number, like give("apple", 5)')
        if not 1 <= count <= max_give_count:
            raise ValueError(f"count must be from 1 to {max_give_count}, not {count}")
        error = bridge.give(item_name, count)
        if error is not None:
            raise MinecraftError(error)

    def announce(text):
        """Show text (or a number) as a large banner across your screen, for example announce("Round 1")."""
        if isinstance(text, bool) or not isinstance(text, (str, numbers.Real)):
            raise TypeError('announce() needs text or a number, like announce("Round 1") or announce(3)')
        error = bridge.announce(str(text))
        if error is not None:
            raise MinecraftError(error)

    def chat(text, title=None, highlight=None):
        """Show text (or a number) as a chat message that only you see, for example chat("Hello").

        title is shown first, in gold. highlight is a list of names, such as ["A", "R"]: when it is given, those
        names are shown in red and every number in blue, for example chat("det(R) = 1", highlight=["R"]).
        """
        import re

        if isinstance(text, bool) or not isinstance(text, (str, numbers.Real)):
            raise TypeError('chat() needs text or a number, like chat("Hello") or chat(3)')
        if title is not None and not isinstance(title, str):
            raise TypeError('the title must be text, like chat("det(R) = 1", title="Pattern Rotate")')
        if highlight is not None and (isinstance(highlight, str)
                                      or not all(isinstance(name, str) and name for name in highlight)):
            raise TypeError('highlight must be a list of names, like chat("det(R) = 1", highlight=["R"])')
        parts = [(title + ": ", "gold")] if title else []
        text = str(text)
        if highlight:
            # the longest names first, so that A.T is found before A; a name or number is a whole word
            names = "|".join(re.escape(name) for name in sorted(highlight, key=len, reverse=True))
            pattern = re.compile(rf"(?<![\w.])(?:(?P<name>{names})|(?P<number>-?\d+(?:\.\d+)?))(?!\w)")
            start = 0
            for match in pattern.finditer(text):
                parts.append((text[start:match.start()], None))
                parts.append((match.group(), "red" if match.group("name") else "blue"))
                start = match.end()
            text = text[start:]
        parts.append((text, None))
        parts = [(part, colour) for part, colour in parts if part]
        error = bridge.chat([part for part, _ in parts], [colour for _, colour in parts])
        if error is not None:
            raise MinecraftError(error)

    def exact_player_position():
        result = bridge.playerPosition()
        if isinstance(result, str):
            raise MinecraftError(result)
        return (float(result[0]), float(result[1]), float(result[2]))

    def player_position():
        """The block you are standing in, as a tuple of whole numbers (x, y, z)."""
        # floor, not int(): Minecraft's block at x = -0.5 is -1, and int() would give 0
        return tuple(math.floor(value) for value in exact_player_position())

    def rel(offset=0):
        """A position counted from you along one axis: rel() is ~, rel(5) is ~5, rel(-i) is ~-i."""
        if isinstance(offset, bool) or not isinstance(offset, numbers.Real):
            raise TypeError(f"rel() needs a number, not {offset!r}")
        if not math.isfinite(offset):
            raise ValueError(f"rel() needs a finite number, not {offset!r}")
        return _Relative(float(offset))

    def coordinate(value, axis):
        """One coordinate of get() or set(), as (relative, number).

        A number is a block (decimals round down). ~ (written ~, "~", or rel()) counts from the player, and is
        passed on as a distance so that the game can add the player's position in the same step as the action.
        """
        if isinstance(value, _Relative):
            relative, number = True, value.offset
        elif isinstance(value, str):
            text = value.strip()
            try:
                if not text.startswith("~"):
                    raise ValueError
                relative, number = True, (float(text[1:]) if text[1:] else 0.0)
            except ValueError:
                raise ValueError(
                    f'{axis} = {value!r} is not a coordinate. Use a number, or text like "~", "~5" or "~-2" '
                    "to count from your position") from None
        elif isinstance(value, numbers.Real) and not isinstance(value, bool):
            relative, number = False, float(value)
        else:
            raise TypeError(f'{axis} must be a number or text like "~", not {value!r}')
        if not math.isfinite(number) or abs(number) > MAX_COORDINATE:
            raise ValueError(f"{axis} = {value!r} is not a usable coordinate (limit is {MAX_COORDINATE})")
        # a block number is floored here, so only whole numbers cross into Java
        return (relative, number if relative else float(math.floor(number)))

    def get(x, y, z):
        """The name of the block at a position, such as "minecraft:stone". Use ~ for your own position."""
        (rx, x), (ry, y), (rz, z) = coordinate(x, "x"), coordinate(y, "y"), coordinate(z, "z")
        block, error = bridge.blockAt(rx, x, ry, y, rz, z)
        if error is not None:
            raise MinecraftError(error)
        return block

    def to_array(x1, y1, z1, x2, y2, z2):
        """A flat rectangle of blocks as a NumPy array of colour numbers: concrete 0 to 15 (white ... black),
        dyed terracotta 16 to 31 (white ... black), plain terracotta 32, and -1 for any other block.

        The corners are given like /fill, in any order, and both must have the same y. A[0, 0] is the
        north-west corner (smallest x and z): rows go from north to south and columns from west to east, so
        the array looks like the area seen from above with north at the top, as on a Minecraft map.
        """
        import numpy as np

        corners = [coordinate(x1, "x1"), coordinate(y1, "y1"), coordinate(z1, "z1"),
                   coordinate(x2, "x2"), coordinate(y2, "y2"), coordinate(z2, "z2")]
        result = bridge.layer(*[part for corner in corners for part in corner])
        if isinstance(result, str):
            raise MinecraftError(result)
        rows, columns = int(result[0]), int(result[1])
        values = [int(result[i]) for i in range(2, 2 + rows * columns)]
        return np.array(values, dtype=int).reshape(rows, columns)

    def from_array(array, x, y, z):
        """Write a 2D array of colour numbers into the world as concrete and terracotta: the opposite of to_array.

        A[0, 0] goes at (x, y, z), the north-west corner; rows go south and columns go east, so
        from_array(to_array(...), ...) makes a copy. 0 to 32 are the colours of to_array and -1 leaves a block as it is.
        """
        import numpy as np

        if isinstance(array, (str, bytes)):
            raise TypeError("from_array needs a 2D array of numbers, like the one to_array returns")
        try:
            grid = np.asarray(array)
        except ValueError:
            raise ValueError("from_array needs a rectangular 2D array: every row must have the same length") from None
        if grid.ndim != 2 or grid.size == 0:
            raise ValueError(f"from_array needs a 2D array with at least one block, not one of shape {grid.shape}")
        if grid.dtype == bool or not np.issubdtype(grid.dtype, np.number) or np.issubdtype(grid.dtype, np.complexfloating):
            raise TypeError("from_array needs numbers: colours from 0 to 32, or -1 to leave a block as it is")
        if not np.all(np.isfinite(grid)) or not np.all(grid == np.round(grid)):
            raise ValueError("from_array needs whole numbers: colours from 0 to 32, or -1 to leave a block as it is")
        values = grid.astype(int)
        outside = np.argwhere((values < -1) | (values > 32))
        if len(outside):
            row, column = (int(i) for i in outside[0])
            raise ValueError(f"A[{row}, {column}] is {values[row, column]}; each number must be a colour "
                             "from 0 to 32, or -1 to leave a block as it is")
        rows, columns = values.shape
        if rows > 128 or columns > 128:
            raise ValueError(f"from_array writes at most 128 x 128 blocks, not {rows} x {columns}")
        (rx, x), (ry, y), (rz, z) = coordinate(x, "x"), coordinate(y, "y"), coordinate(z, "z")
        error = bridge.fillLayer(rx, x, ry, y, rz, z, rows, columns, values.ravel().tolist())
        if error is not None:
            raise MinecraftError(error)

    def is_air():
        """True while you are in the air (jumping or falling), False when you are standing on something."""
        result = bridge.isInAir()
        if isinstance(result, str):
            raise MinecraftError(result)
        return bool(result)

    def facing():
        """The direction you are facing: "north", "east", "south" or "west" (looking up or down does not count)."""
        result = bridge.facing()
        if result not in ("north", "east", "south", "west"):
            raise MinecraftError(result)
        return result

    def block_position():
        """The position of the Code Block running this script, as a tuple of whole numbers (x, y, z)."""
        result = bridge.blockPosition()
        if isinstance(result, str):
            raise MinecraftError(result)
        return tuple(int(value) for value in result)

    MAP_SIZE = 128        # a map is 128 x 128 pixels
    MAX_MAP_NAME = 50     # the longest name a map item is given
    MAP_INCHES = 2        # drawn as a 2 x 2 inch figure, so Matplotlib's text is about 9 pixels tall on the map

    def plot_map(figure=None):
        """Put a Matplotlib graph on a map and give it to yourself, for example after plt.plot(x, y): plot_map().

        Without figure, it uses the current figure (the one plt.plot drew on). The graph is drawn square, 128 x 128
        pixels, in the colours a map can show, made a little smaller if its title or labels would not fit. Place
        the map in an item frame to hang it on a wall.
        """
        try:
            import matplotlib.pyplot as plt
        except ImportError:
            raise MinecraftError("plot_map needs Matplotlib, which is not installed in this Python. "
                                 "Install it with: python3 -m pip install matplotlib") from None
        if figure is None:
            if not plt.get_fignums():
                raise ValueError("there is no graph to put on a map yet: draw one first, for example "
                                 "plt.plot([1, 2, 3], [1, 4, 9]), then call plot_map()")
            figure = plt.gcf()
        if not hasattr(figure, "savefig") or not hasattr(figure, "set_size_inches"):
            raise TypeError("plot_map needs a Matplotlib figure, like the one plt.figure() or plt.subplots() returns")
        rgba = _map_picture(figure, MAP_SIZE, MAP_INCHES)
        pixels = (rgba[:, :, 0] << 16) | (rgba[:, :, 1] << 8) | rgba[:, :, 2]
        pixels[rgba[:, :, 3] < 128] = -1      # mostly see-through pixels stay see-through
        error = bridge.plotMap(pixels.ravel().tolist(), None)
        if error is not None:
            raise MinecraftError(error)

    def _pillow():
        try:
            from PIL import Image
        except ImportError:
            raise MinecraftError("pictures need Pillow, which is not installed in this Python. "
                                 "Install it with: python3 -m pip install pillow") from None
        return Image

    SOURCE_PIXELS_PER_MAP = 512      # a picture gets one map for every 512 x 512 of its own pixels (rounded up)
    MAX_MAPS_PER_SIDE = 4            # at most 4 x 4 maps; larger pictures are shrunk to fit

    def _maps_for(width, height, pixels_per_map):
        """How many maps across and down a picture of width x height needs, at most MAX_MAPS_PER_SIDE each way."""
        import math

        return (min(MAX_MAPS_PER_SIDE, max(1, math.ceil(width / pixels_per_map))),
                min(MAX_MAPS_PER_SIDE, max(1, math.ceil(height / pixels_per_map))))

    def load_image(path):
        """Open a PNG or JPG picture as a height x width x 3 array: the red, green and blue (0 to 255) of each pixel.

        It is resized, keeping its shape, to fill the maps it will go on: one map for every 512 x 512 of its pixels,
        rounded up, at most 4 maps each way (so 128 pixels of the array for each map, at most 512 x 512 in all).
        A 1024 x 1536 picture becomes 256 x 384, for 2 x 3 maps; a picture smaller than a map is not enlarged.
        """
        import os

        import numpy as np

        if not isinstance(path, str) or not path:
            raise TypeError('load_image needs the file name as text, like load_image("images/cat.png")')
        Image = _pillow()
        try:
            with Image.open(path) as picture:
                picture = picture.convert("RGB")
                width, height = picture.size
                largest = MAX_MAPS_PER_SIDE * SOURCE_PIXELS_PER_MAP
                if max(width, height) > largest:        # too many maps: shrink it until 4 maps fit it
                    width, height = width * largest / max(width, height), height * largest / max(width, height)
                columns, rows = _maps_for(width, height, SOURCE_PIXELS_PER_MAP)
                fit = min(columns * MAP_SIZE / picture.width, rows * MAP_SIZE / picture.height, 1)
                size = (max(1, round(picture.width * fit)), max(1, round(picture.height * fit)))
                if size != picture.size:
                    picture = picture.resize(size, Image.LANCZOS)
                return np.array(picture, dtype=np.uint8)
        except FileNotFoundError:
            raise MinecraftError(f"there is no picture called {path} in {os.getcwd()}") from None
        except OSError as problem:
            raise MinecraftError(f"{path} could not be read as a picture: {problem}") from None

    def _as_picture(image):
        """An image array as whole numbers 0 to 255, height x width x 3 or 4 (with see-through), or a TypeError."""
        import numpy as np

        picture = np.asarray(image)
        if picture.ndim != 3 or picture.shape[2] not in (3, 4) or picture.size == 0:
            raise TypeError(f"a picture is a height x width x 3 array (red, green, blue), not one of shape {picture.shape}")
        if np.issubdtype(picture.dtype, np.floating) and picture.max(initial=0) <= 1:
            picture = picture * 255         # Matplotlib's colours from 0 to 1
        return np.clip(np.round(picture), 0, 255).astype(np.uint8)

    def image_map(image, name="Picture"):
        """Show a picture array (height x width x 3, like load_image gives) on maps and give them to yourself.

        Each map shows 128 x 128 pixels of the array, so a picture gets as many maps across and down as it needs
        (at most 4 each way; a larger one is shrunk to fit). Each map is named with its place, such as
        "Picture: row 1, column 2", to hang them in item frames in the right order. Around the picture the maps are
        see-through. Returns (rows, columns), the number of maps down and across.
        """
        import numpy as np

        picture = _as_picture(image)
        if picture.shape[2] == 3:
            picture = np.concatenate([picture, np.full(picture.shape[:2] + (1,), 255, np.uint8)], axis=2)
        largest = MAX_MAPS_PER_SIDE * MAP_SIZE
        if max(picture.shape[:2]) > largest:
            Image = _pillow()
            shrunk = Image.fromarray(picture, "RGBA")
            shrunk.thumbnail((largest, largest))
            picture = np.array(shrunk)
        height, width = picture.shape[:2]
        columns, rows = _maps_for(width, height, MAP_SIZE)
        canvas = np.zeros((rows * MAP_SIZE, columns * MAP_SIZE, 4), dtype=int)
        top, left = (rows * MAP_SIZE - height) // 2, (columns * MAP_SIZE - width) // 2
        canvas[top:top + height, left:left + width] = picture
        for row in range(rows):
            for column in range(columns):
                tile = canvas[row * MAP_SIZE:(row + 1) * MAP_SIZE, column * MAP_SIZE:(column + 1) * MAP_SIZE]
                pixels = (tile[:, :, 0] << 16) | (tile[:, :, 1] << 8) | tile[:, :, 2]
                pixels[tile[:, :, 3] < 128] = -1
                label = f"{name}: row {row + 1}, column {column + 1}" if rows * columns > 1 else str(name)
                error = bridge.plotMap(pixels.ravel().tolist(), label[:MAX_MAP_NAME])
                if error is not None:
                    raise MinecraftError(error)
        return rows, columns

    def to_points(image):
        """A picture as a 5 x N array, one column per pixel: x, y, red, green, blue.

        x goes right and y goes up, both measured from the middle of the picture, so a 2 x 2 matrix M turns, shears
        or scales the picture around its middle: points[:2] = M @ points[:2]. from_points turns it back into a picture.
        """
        import numpy as np

        picture = _as_picture(image)[:, :, :3]
        height, width = picture.shape[:2]
        rows, columns = np.indices((height, width))
        x = columns - (width - 1) / 2
        y = (height - 1) / 2 - rows
        return np.vstack([x.ravel(), y.ravel(), picture.reshape(-1, 3).T.astype(float)])

    def from_points(points):
        """A 5 x N array of points (x, y, red, green, blue) back as a picture: height x width x 4, see-through where
        no point landed. Each point colours the pixel nearest to it."""
        import numpy as np

        points = np.asarray(points, dtype=float)
        if points.ndim != 2 or points.shape[0] != 5 or points.shape[1] == 0:
            raise TypeError(f"from_points needs a 5 x N array (x, y, red, green, blue), not one of shape {points.shape}")
        # halves always round up: np.round would send -31.5 and -30.5 both to -30 (it rounds halves to even)
        x, y = np.floor(points[0] + 0.5).astype(int), np.floor(points[1] + 0.5).astype(int)
        width, height = x.max() - x.min() + 1, y.max() - y.min() + 1
        if max(width, height) > 4 * MAP_SIZE:
            raise ValueError(f"the points spread over {width} x {height} pixels; at most {4 * MAP_SIZE} each way")
        picture = np.zeros((height, width, 4), dtype=np.uint8)
        picture[y.max() - y, x - x.min(), :3] = np.clip(np.round(points[2:].T), 0, 255)
        picture[y.max() - y, x - x.min(), 3] = 255
        return picture

    def transform_image(image, matrix):
        """A picture array with every pixel's position [x, y] (from the middle, y up) moved to matrix @ [x, y].

        matrix is 2 x 2. Returns a height x width x 4 picture, see-through where nothing landed. It leaves no gaps:
        for each pixel of the result, inv(matrix) says which pixel of the picture belongs there. A matrix with no
        inverse (rank 1 or 0) squashes the picture onto a line or a dot, each pixel there the average colour of the
        pixels that landed on it. A result wider or taller than 4 maps (512 pixels) is made smaller to fit.
        """
        import numpy as np

        picture = _as_picture(image)
        if picture.shape[2] == 3:
            picture = np.concatenate([picture, np.full(picture.shape[:2] + (1,), 255, np.uint8)], axis=2)
        M = np.asarray(matrix, dtype=float)
        if M.shape != (2, 2) or not np.isfinite(M).all():
            raise TypeError("transform_image needs a 2 x 2 matrix of numbers, like np.array([[1, 0.5], [0, 1]])")
        # for the Image Map's advancements: a squashing matrix (rank 0 or 1) or one with an inverse (rank 2)
        bridge.imageTransformed(int(np.linalg.matrix_rank(M)))
        height, width = picture.shape[:2]
        largest = MAX_MAPS_PER_SIDE * MAP_SIZE
        corners = np.array([[-width, width, -width, width], [-height, -height, height, height]]) / 2
        spread = 2 * np.abs(M @ corners).max()
        if spread > largest:
            M = M * (largest / spread)       # the same change of shape, small enough for 4 maps each way
        if np.linalg.matrix_rank(M) < 2:
            # no inverse: move each pixel forward and average the colours of those landing on the same pixel
            points = to_points(picture[:, :, :3])
            moved = np.floor(M @ points[:2] + 0.5).astype(int)
            x, y = moved[0] - moved[0].min(), moved[1].max() - moved[1]
            totals = np.zeros((y.max() + 1, x.max() + 1, 3))
            counts = np.zeros(totals.shape[:2])
            np.add.at(totals, (y, x), points[2:].T)
            np.add.at(counts, (y, x), 1)
            result = np.zeros(totals.shape[:2] + (4,), dtype=np.uint8)
            landed = counts > 0
            result[landed, :3] = np.round(totals[landed] / counts[landed][:, None])
            result[landed, 3] = 255
            return result
        reach = np.abs(M @ corners)
        new_width = min(largest, max(1, int(round(2 * reach[0].max()))))
        new_height = min(largest, max(1, int(round(2 * reach[1].max()))))
        columns, rows = np.meshgrid(np.arange(new_width), np.arange(new_height))
        positions = np.vstack([(columns - (new_width - 1) / 2).ravel(), ((new_height - 1) / 2 - rows).ravel()])
        source = np.linalg.inv(M) @ positions          # where in the picture each pixel of the result comes from
        source_column = np.floor(source[0] + (width - 1) / 2 + 0.5).astype(int)
        source_row = np.floor((height - 1) / 2 - source[1] + 0.5).astype(int)
        inside = (source_column >= 0) & (source_column < width) & (source_row >= 0) & (source_row < height)
        result = np.zeros((new_height * new_width, 4), dtype=np.uint8)
        result[inside] = picture[source_row[inside], source_column[inside]]
        return result.reshape(new_height, new_width, 4)

    def quiz_shape():
        """The outline the Matrix Quiz transforms, a house: a 2 x N array, row 0 the x of each point, row 1 the y."""
        import numpy as np

        return np.array(bridge.quizShape(), dtype=float)

    def check_quiz(sheared, rotated, scaled):
        """Check your Matrix Quiz answers: chat says how many are right, with a hint for each one that is not yet.

        Returns the number right, from 0 to 3.
        """
        import numpy as np

        answers = []
        for answer in (sheared, rotated, scaled):
            try:
                points = np.asarray(answer, dtype=float)
            except (TypeError, ValueError):
                points = None
            answers.append(None if points is None or points.ndim != 2 or points.shape[0] != 2
                           else points.ravel().tolist())
        hints = bridge.checkQuiz(answers)
        right = sum(hint is None for hint in hints)
        chat(f"{right}/{len(hints)} correct." + (" S shears, R turns and K scales the house: well done!"
                                                if right == len(hints) else ""),
             title="Matrix Quiz", highlight=["S", "R", "K"])
        for hint in hints:
            if hint is not None:
                chat(hint, highlight=["S", "R", "K", "M", "house"])
                print(hint)
        print(f"{right}/{len(hints)} correct.")
        return right

    def set_block(x, y, z, block_name):
        """Place a block, for example set(~, ~3, ~, "diamond_block"). Whatever was there is replaced."""
        if not isinstance(block_name, str):
            raise TypeError('the block name must be text, like set(~, ~3, ~, "stone")')
        (rx, x), (ry, y), (rz, z) = coordinate(x, "x"), coordinate(y, "y"), coordinate(z, "z")
        error = bridge.setBlock(rx, x, ry, y, rz, z, block_name)
        if error is not None:
            raise MinecraftError(error)

    module.give = give
    module.announce = announce
    module.chat = chat
    module.set = set_block
    module.is_air = is_air
    module.facing = facing
    module.block_position = block_position
    module.to_array = to_array
    module.from_array = from_array
    module.plot_map = plot_map
    module.quiz_shape = quiz_shape
    module.load_image = load_image
    module.image_map = image_map
    module.to_points = to_points
    module.from_points = from_points
    module.transform_image = transform_image
    module.check_quiz = check_quiz
    module.player_position = player_position
    module.get = get
    module.rel = rel
    module._translate_script = translate_script
    # Until 2026-12-05 these had camelCase names; a script written then is told the new name.
    renamed = {
        "isAir": "is_air", "blockPosition": "block_position", "toArray": "to_array", "fromArray": "from_array",
        "plotMap": "plot_map", "quizShape": "quiz_shape", "loadImage": "load_image", "imageMap": "image_map",
        "toPoints": "to_points", "fromPoints": "from_points", "transformImage": "transform_image",
        "checkQuiz": "check_quiz",
    }

    def __getattr__(name):
        if name in renamed:
            raise AttributeError(f"mc.{name} is now mc.{renamed[name]}")
        raise AttributeError(f"module 'minecraft' has no attribute '{name}'")

    module.__getattr__ = __getattr__
    # `from minecraft import *` must not replace Python's own names (such as set) with ours.
    module.__all__ = [name for name in vars(module) if not name.startswith("_") and not hasattr(builtins, name)]
    sys.modules["minecraft"] = module


_install
