# The `minecraft` library

Scripts in a Code Block change the game through the `minecraft` library. Import it as `mc`, the way NumPy is imported
as `np`:

```python
import minecraft as mc

mc.give("apple")
```

Every function acts on **you**, the player who pressed Run, and never on other players. Functions that change the
world (`give`, `set`, `from_array`, `plot_map`, `image_map`) need cheats on, as the commands they use do.

## Contents

- [Importing](#importing)
- [Coordinates and `~`](#coordinates-and-)
- [Errors](#errors)
- [Function reference](#function-reference), by group (below)
- [How commands run](#how-commands-run)

**Items and messages**

| Function | Summary |
|---|---|
| [`mc.give(item_name, count=1)`](#mcgiveitem_name-count1) | Give yourself an item. |
| [`mc.announce(text)`](#mcannouncetext) | Show text as a large banner across your screen. |
| [`mc.chat(text, title=None, highlight=None)`](#mcchattext-titlenone-highlightnone) | Show a chat message that only you see. |

**Blocks and positions**

| Function | Summary |
|---|---|
| [`mc.get(x, y, z)`](#mcgetx-y-z) | The name of the block at a position. |
| [`mc.set(x, y, z, block_name)`](#mcsetx-y-z-block_name) | Place a block at a position. |
| [`mc.player_position()`](#mcplayer_position) | The block you are standing in. |
| [`mc.block_position()`](#mcblock_position) | The position of the Code Block running the script. |
| [`mc.rel(offset=0)`](#mcreloffset0) | A coordinate counted from you, the same as `~offset`. |
| [`mc.is_air()`](#mcis_air) | Whether you are in the air (jumping or falling). |
| [`mc.facing()`](#mcfacing) | The compass direction you are facing. |

**Blocks as matrices**

| Function | Summary |
|---|---|
| [`mc.to_array(x1, y1, z1, x2, y2, z2)`](#mcto_arrayx1-y1-z1-x2-y2-z2) | Read a flat rectangle of blocks as a NumPy array of colour numbers. |
| [`mc.from_array(array, x, y, z)`](#mcfrom_arrayarray-x-y-z) | Build a 2D array of colour numbers as blocks. |

**Graphs and pictures on maps**

| Function | Summary |
|---|---|
| [`mc.plot_map(figure=None)`](#mcplot_mapfigurenone) | Put a Matplotlib graph on a map and give it to yourself. |
| [`mc.load_image(path)`](#mcload_imagepath) | Open a PNG or JPG as a height x width x 3 array. |
| [`mc.image_map(image, name="Picture")`](#mcimage_mapimage-namepicture) | Show a picture array on maps and give them to yourself. |
| [`mc.to_points(image)`](#mcto_pointsimage) | A picture as a 5 x N array of points: x, y, red, green, blue. |
| [`mc.from_points(points)`](#mcfrom_pointspoints) | A 5 x N array of points back as a picture. |
| [`mc.transform_image(image, matrix)`](#mctransform_imageimage-matrix) | Move every pixel of a picture by a 2 x 2 matrix. |

**Matrix Quiz**

| Function | Summary |
|---|---|
| [`mc.quiz_shape()`](#mcquiz_shape) | The house outline the quiz transforms, as a 2 x N array. |
| [`mc.check_quiz(sheared, rotated, scaled)`](#mccheck_quizsheared-rotated-scaled) | Check your three answers and get a score. |

**Constants and exceptions**

| Name | Summary |
|---|---|
| `mc.MAX_GIVE_COUNT` | The largest count `mc.give` accepts: 64. |
| [`mc.MinecraftError`](#errors) | Raised when Minecraft refuses something, such as an unknown block. |

## Importing

Use `import minecraft as mc` and call functions as `mc.something(...)`. Everything is in this one module, so this
single import is enough, and functions added in future appear as `mc.<name>` with no change to your import.

`import minecraft`, `from minecraft import give` and `from minecraft import *` also work, but the examples, the demo
blocks and the editor use `mc.`. The quotes-free `~` (below) needs `import minecraft as mc` or `import minecraft`.
`from minecraft import *` leaves out `set`, so that Python's own `set` keeps working.

Up to version 0.10.0 the functions had camelCase names (`isAir`, `toArray`, `plotMap` and so on); 1.0.0 renamed
them. A script that still
uses an old name stops with an error that gives the new one, such as `mc.toArray is now mc.to_array`.

## Coordinates and `~`

`get`, `set`, `to_array` and `from_array` take coordinates the way Minecraft's commands do:

- **A number** is a block. `x` is east (+) and west (-), `y` is height, and `z` is south (+) and north (-). Decimals
  round **down**, so `1.9` is block 1 and `-0.1` is block -1. NumPy numbers work too.
- **`~` is your position**, written without quotes: `~` is where you are, `~5` is 5 blocks further along that axis
  and `~-2` is 2 blocks back. What follows the `~`, up to the next comma or closing bracket, is the offset, so it can
  be a variable or a calculation: `~i`, `~-i`, `~i + 1` and `~(i * 4)` all work. Decimals such as `~0.5` are added to
  your exact position before rounding down.
- Numbers and `~` can be mixed: `mc.get(0, ~, ~3)`.

```python
import minecraft as mc

print(mc.get(~, ~-1, ~))                 # the block under your feet
for i in range(10):
    mc.set(~, ~i, ~, "diamond_block")    # a column of ten, starting at your feet
```

Each call counts from where you are *at that moment*, so if you move while a loop runs, the column follows you. To
build in a fixed place, read your position once: `x, y, z = mc.player_position()`, then
`mc.set(x, y + i, z, "diamond_block")`.

**Limits of the quotes-free `~`.** Python itself reads `~` as its bitwise-NOT operator (`~5` is -6). So before your
script runs, the mod rewrites a `~` into `mc.rel(...)`, but only when it starts an argument of a call on the library,
such as `mc.get(~, ~-1, ~)`. Anywhere else `~` is still Python's operator: `print(~5)` prints -6, and
`mc.get(abs(~5), 0, 0)` uses -6. The rewrite keeps every line where it was, so error messages give the right line
numbers. Where the rewrite does not apply, use [`mc.rel`](#mcreloffset0), or text such as `"~"`, `"~-1"` or
`f"~{n}"`.

**Limits of the world.** A coordinate more than 30,000,000 blocks away, or one that is not a number (`nan`, `"~x"`,
`"5"`), raises `ValueError`; a value of the wrong type (`None`, a list) raises `TypeError`. A height below the bottom
or above the top of the world, or a position in an area that is not loaded, raises `MinecraftError`: the library
never loads chunks to answer.

## Errors

`mc.MinecraftError` is raised when Minecraft refuses something: an unknown item or block, a position that is not
loaded, cheats being off, or the game not answering within 10 seconds. A script can catch it:

```python
import minecraft as mc

try:
    mc.give("appel")
except mc.MinecraftError as problem:
    print("Could not give:", problem)
```

Mistakes in the arguments themselves raise Python's own `TypeError` (a value of the wrong type) or `ValueError` (a
value of the right type that cannot be used), before anything is sent to the game.

## Function reference

### Items and messages

### `mc.give(item_name, count=1)`

Give yourself an item.

**Parameters**

- **item_name** : *str*. The item, such as `"apple"`. Capitals and spaces are fine: `"Golden Apple"` is
  `minecraft:golden_apple`. A name with a namespace, such as `"minecraft:apple"`, is used as it is. Only letters,
  digits and `_ . - / :` are allowed, so a name cannot add extra parts to the command.
- **count** : *int, optional*. How many, from 1 to 64. Default 1.

**Returns**

- *None*

**Raises**

- **TypeError**: `item_name` is not text, or `count` is not a whole number (`2.5`, `"5"`, `True`).
- **ValueError**: `count` is outside 1 to 64. It is not rounded for you, so a typo cannot quietly give a different
  amount.
- **MinecraftError**: an unknown item, a name with characters that are not allowed, or cheats are off.

**Notes**

Items that stack to fewer than 64, such as swords, are still given in full, over several slots. The game's usual
"Gave ..." chat message is shown.

**Example**

```python
import minecraft as mc

mc.give("apple", 5)
```

*New in version 0.3.0.*

### `mc.announce(text)`

Show text as a large banner across your screen, the way many custom maps announce a round.

**Parameters**

- **text** : *str or number*. At most 200 characters. A number is shown the way `print` shows it, so
  `mc.announce(2.5)` shows `2.5`.

**Returns**

- *None*

**Raises**

- **TypeError**: `text` is not text or a number (`None`, `True`, a list).
- **MinecraftError**: `text` is empty or too long.

**Notes**

The text is shown exactly as written: quotes and things like `@a` appear on screen and cannot change the command. It
uses Minecraft's usual banner timing (fade in, stay, fade out), and a new banner replaces one still showing. No chat
message is added, so announcing in a loop does not fill the chat.

**Example**

```python
import minecraft as mc
import time

for n in range(3, 0, -1):
    mc.announce(n)
    time.sleep(1)
mc.announce("Go!")
```

*New in version 0.3.0.*

### `mc.chat(text, title=None, highlight=None)`

Show a chat message that only you see.

**Parameters**

- **text** : *str or number*. The message. With the title, at most 500 characters.
- **title** : *str, optional*. Shown first, in gold, followed by a colon.
- **highlight** : *list of str, optional*. Names, such as `["A", "A.T", "R"]`, to show in red; every number is then
  shown in blue. Only whole words count, so `"A"` does not colour the A in `"Abc"`. Without it the message has the
  usual chat colour.

**Returns**

- *None*

**Raises**

- **TypeError**: `text` is not text or a number, `title` is not text, or `highlight` is not a list of names.
- **MinecraftError**: the message is empty or too long.

**Notes**

The Pattern blocks use it to explain the maths of what they just did, and Plot Map and Image Map to say what to do
with their maps. The text is shown exactly as written.

**Example**

```python
import minecraft as mc

mc.chat("det(R) = 1", title="My rotation", highlight=["R"])
```

*New in version 0.6.0.*

### Blocks and positions

### `mc.get(x, y, z)`

The name of the block at a position.

**Parameters**

- **x, y, z** : *number or `~`*. The position; see [Coordinates and `~`](#coordinates-and-).

**Returns**

- *str*. The block's name, such as `"minecraft:stone"`, `"minecraft:air"` or `"minecraft:water"`. Only the name:
  details such as which way a stair faces are not included.

**Raises**

- **TypeError**, **ValueError**: a coordinate that cannot be used.
- **MinecraftError**: the position is not loaded, or is above or below the world.

**Notes**

`mc.get(~, ~, ~)` is the block you are *in*, which is usually air. The block you stand *on* is one lower:
`mc.get(~, ~-1, ~)`.

**Example**

```python
import minecraft as mc

if mc.get(~, ~-1, ~) == "minecraft:grass_block":
    print("You are standing on grass")
```

*New in version 0.3.0.*

### `mc.set(x, y, z, block_name)`

Place a block at a position. Whatever was there is replaced.

**Parameters**

- **x, y, z** : *number or `~`*. The position; see [Coordinates and `~`](#coordinates-and-).
- **block_name** : *str*. The block, following the rules of `mc.give`: `"Oak Planks"` is `minecraft:oak_planks`.
  The block gets its default state (a stair faces its default way).

**Returns**

- *None*

**Raises**

- **TypeError**, **ValueError**: a coordinate that cannot be used, or `block_name` is not text.
- **MinecraftError**: an unknown block (`"grass"` is not a block; `"short_grass"` is), a position that is not
  loaded or is outside the world, or cheats are off.

**Notes**

Setting a block to what it already is is not an error, so a loop filling an area does not stop on blocks that were
already right. No chat message is shown, because loops place many blocks. `set` is the only library name that
matches a Python built-in, so always call it as `mc.set`.

**Example**

```python
import minecraft as mc

mc.set(~, ~3, ~, "diamond_block")    # 3 blocks above you
mc.set(0, 64, 0, "Oak Planks")
```

*New in version 0.3.0.*

### `mc.player_position()`

The block you are standing in.

**Returns**

- *tuple of int*. `(x, y, z)`. The decimals of your exact position are rounded **down**, as on the F3 screen's
  "Block:" line: at x = -0.5 you are in block -1.

**Raises**

- **MinecraftError**: you have left the game, or it does not answer within 10 seconds.

**Notes**

It is the position when the function is called; call it again after moving. The dimension (Overworld, Nether, End)
is not part of the answer. A position is a vector, so `np.array(mc.player_position())` works with NumPy.

**Example**

```python
import minecraft as mc

x, y, z = mc.player_position()
mc.set(x, y - 1, z, "gold_block")    # the block under you, as Gold Trail does
```

*New in version 0.3.0.*

### `mc.block_position()`

The position of the Code Block running the script, so a script can build next to its own block instead of next to
you.

**Returns**

- *tuple of int*. `(x, y, z)`.

**Raises**

- **MinecraftError**: the script was not started from a Code Block.

**Example**

```python
import minecraft as mc

x, y, z = mc.block_position()
mc.set(x, y + 1, z, "glowstone")     # a light on top of this block
```

*New in version 0.5.0.*

### `mc.rel(offset=0)`

A coordinate counted from you along one axis: `mc.rel()` is `~`, `mc.rel(5)` is `~5` and `mc.rel(-i)` is `~-i`.
It is what the quotes-free `~` is rewritten into, and it works where `~` does not, such as inside a function of your
own.

**Parameters**

- **offset** : *number, optional*. How far from you. Default 0.

**Returns**

- A coordinate for `get`, `set`, `to_array` and `from_array`.

**Raises**

- **TypeError**: `offset` is not a number (text, `None`, `True`).
- **ValueError**: `offset` is not finite (`nan`, `inf`).

**Example**

```python
import minecraft as mc

def column(height, block):
    for i in range(height):
        mc.set(mc.rel(), mc.rel(i + 1), mc.rel(), block)

column(5, "gold_block")
```

*New in version 0.3.0.*

### `mc.is_air()`

Whether you are in the air.

**Returns**

- *bool*. `True` while you are jumping, falling or flying in Creative; `False` while you stand on something.

**Raises**

- **MinecraftError**: you have left the game, or it does not answer within 10 seconds.

**Notes**

It is about you, not a block: `mc.get(~, ~, ~) == "minecraft:air"` only says that the block you are in is empty.
It is the answer when the function is called. Swimming is meant to count as not in the air, but water and lava are
not tested, nor are gliding with an elytra, climbing ladders and riding mounts.

**Example**

```python
import minecraft as mc
import time

for _ in range(100):
    if mc.is_air():
        mc.announce("In the air!")
    time.sleep(0.1)
```

*New in version 0.3.0 (as `isAir`).*

### `mc.facing()`

The compass direction you are facing.

**Returns**

- *str*. `"north"`, `"east"`, `"south"` or `"west"`, as the F3 screen shows it. Looking up or down does not count.

**Raises**

- **MinecraftError**: you have left the game.

**Example**

```python
import minecraft as mc

print("You are facing", mc.facing())
```

*New in version 0.5.0.*

### Blocks as matrices

### `mc.to_array(x1, y1, z1, x2, y2, z2)`

Read a flat rectangle of blocks as a NumPy array of colour numbers, one number per block.

**Parameters**

- **x1, y1, z1, x2, y2, z2** : *number or `~`*. Two opposite corners, in any order, as in Minecraft's `/fill`. Both
  must have the same `y`, because the layer is one block thick.

**Returns**

- *numpy.ndarray of int*. One row per block from north to south, one column per block from west to east, so
  `A[0, 0]` is the **north-west** corner and the printed array looks like the area seen from above with north at the
  top, as on a map. Each number is a colour block:

  | Number | Concrete | Number | Terracotta |
  |---|---|---|---|
  | 0 | white | 16 | white |
  | 1 | orange | 17 | orange |
  | 2 | magenta | 18 | magenta |
  | 3 | light blue | 19 | light blue |
  | 4 | yellow | 20 | yellow |
  | 5 | lime | 21 | lime |
  | 6 | pink | 22 | pink |
  | 7 | gray | 23 | gray |
  | 8 | light gray | 24 | light gray |
  | 9 | cyan | 25 | cyan |
  | 10 | purple | 26 | purple |
  | 11 | blue | 27 | blue |
  | 12 | brown | 28 | brown |
  | 13 | green | 29 | green |
  | 14 | red | 30 | red |
  | 15 | black | 31 | black |
  | | | 32 | plain terracotta |

  Any other block (air, stone, glass, wool) is `-1`.

**Raises**

- **TypeError**, **ValueError**: a coordinate that cannot be used.
- **MinecraftError**: the corners have different heights, the area is larger than 128 x 128 blocks, or part of it is
  not loaded.

**Notes**

The whole area is read in one step, so a large area costs one wait for the game, not one per block. Concrete and
terracotta are used because each is a single flat colour. The array is ordinary NumPy, so `A.T`, `A @ B` and
`np.flipud(A)` all work.

**Example**

```python
import minecraft as mc
import numpy as np

A = mc.to_array(~-3, ~-1, ~-3, ~3, ~-1, ~3)   # the 7 x 7 layer under you, centred on you
print(A.shape)                               # (7, 7)
print(np.fliplr(A))                          # the same area, mirrored west to east
```

*New in version 0.4.0 (as `toArray`).*

### `mc.from_array(array, x, y, z)`

Build a 2D array of colour numbers as blocks: the opposite of `to_array`.

**Parameters**

- **array** : *2D array of int*. A NumPy array, or a list of equal-length lists, of colour numbers 0 to 32 (as in
  `to_array`). `-1` leaves that block as it is. Whole-number floats such as `14.0` are fine. At most 128 x 128.
- **x, y, z** : *number or `~`*. Where `array[0, 0]` goes, the **north-west** corner. Rows go south and columns go
  east, as in `to_array`.

**Returns**

- *None*

**Raises**

- **TypeError**: `array` is not numbers (text, true/false).
- **ValueError**: `array` is not 2D, its rows have different lengths, or it holds a number outside -1 to 32, a
  decimal such as `2.5`, or `nan`; or it is larger than 128 x 128.
- **MinecraftError**: part of the area is not loaded or is outside the world (then nothing is placed), or cheats are
  off.

**Notes**

Every position is checked first, so it builds all of the array or none of it. `mc.from_array(mc.to_array(...), ...)`
makes an exact copy, and the `-1` places of a `to_array` reading are skipped, not cleared.

**Example**

```python
import minecraft as mc
import numpy as np

A = mc.to_array(0, 64, 0, 7, 64, 7)          # read an 8 x 8 pattern
P = np.fliplr(np.eye(8, dtype=int))          # a permutation matrix that reverses the columns
mc.from_array(A @ P, 10, 64, 0)              # build it mirrored west to east, beside the original
```

*New in version 0.4.0 (as `fromArray`).*

### Graphs and pictures on maps

### `mc.plot_map(figure=None)`

Put a Matplotlib graph on a map and give it to yourself. Hang the map in an item frame to show it on a wall.

**Parameters**

- **figure** : *matplotlib.figure.Figure, optional*. The graph to use, such as one from `plt.figure()` or
  `plt.subplots()`. Default: the current figure, the one `plt.plot` drew on.

**Returns**

- *None*

**Raises**

- **ValueError**: no graph has been drawn yet.
- **TypeError**: `figure` is not a Matplotlib figure.
- **MinecraftError**: Matplotlib is not installed (the message says how to install it), or cheats are off.

**Notes**

The graph is drawn square, 128 x 128 pixels, the size of one map, with text about 9 pixels tall. A title or label
too wide for the map makes the whole graph a little smaller instead of being cut off, so short titles read best, and
thick lines (`linewidth=3`) show best. A map has only Minecraft's own map colours (about 240), so each pixel gets the
closest one. The map is locked, so it never redraws the land around it. The figure keeps its own size afterwards, so
`plt.show()` or `plt.savefig` still work.

**Example**

```python
import matplotlib.pyplot as plt
import minecraft as mc
import numpy as np

x = np.linspace(0, 2 * np.pi, 100)
plt.plot(x, np.sin(x), linewidth=3)
mc.plot_map()
```

*New in version 0.8.0 (as `plotMap`).*

### `mc.load_image(path)`

Open a PNG or JPG picture as an array of its pixels' colours.

**Parameters**

- **path** : *str*. The file, relative to the `.minecraft/pycraft` folder where scripts run, or a full path.

**Returns**

- *numpy.ndarray of uint8*, of shape height x width x 3: the red, green and blue (0 to 255) of each pixel. The
  picture is resized, keeping its shape, to fill the maps it will go on: one map for every 512 x 512 of its own
  pixels, rounded up, at most 4 maps each way, and 128 pixels of the array for each map. So a 1024 x 1536 picture
  becomes 256 x 384 (2 x 3 maps), a 4032 x 3024 phone photo becomes 512 x 384 (4 x 3 maps), and a picture smaller than
  a map stays as it is.

**Raises**

- **TypeError**: `path` is not text, or is empty.
- **MinecraftError**: there is no such file, it is not a picture, or Pillow (which Matplotlib installs) is missing.

**Example**

```python
import minecraft as mc

image = mc.load_image("images/cat.png")
print(image.shape)                   # such as (256, 384, 3)
```

*New in version 0.8.0 (as `loadImage`).*

### `mc.image_map(image, name="Picture")`

Show a picture array on maps and give them to yourself.

**Parameters**

- **image** : *array*, of shape height x width x 3 (red, green, blue) or x 4 (with see-through), such as
  `load_image` or `transform_image` gives. Whole numbers 0 to 255, or decimals 0 to 1 as Matplotlib uses.
- **name** : *str, optional*. The maps' name. With more than one map each is named with its place, such as
  `Picture: row 1, column 2`, to hang them in item frames in order. Up to 50 characters in all. Default
  `"Picture"`.

**Returns**

- *tuple of int*. `(rows, columns)`, the number of maps down and across.

**Raises**

- **TypeError**: `image` is not a height x width x 3 or 4 array.
- **MinecraftError**: cheats are off.

**Notes**

Each map shows 128 x 128 pixels of the array, so a picture gets as many maps as it needs, at most 4 each way (a
larger array is made smaller to fit). The picture is centred, and the rest of the maps is see-through.

**Example**

```python
import minecraft as mc

rows, columns = mc.image_map(mc.load_image("images/cat.png"), name="Cat")
print(f"{rows} x {columns} maps")
```

*New in version 0.8.0 (as `imageMap`).*

### `mc.to_points(image)`

A picture as a 5 x N array of points, one column per pixel, so that matrices can move its pixels.

**Parameters**

- **image** : *array*, of shape height x width x 3 or 4.

**Returns**

- *numpy.ndarray of float*, of shape 5 x N: rows `x`, `y`, red, green and blue. `x` goes right and `y` goes up, both
  measured from the middle of the picture, so `M @ points[:2]` turns, shears or scales the picture around its middle.

**Raises**

- **TypeError**: `image` is not a height x width x 3 or 4 array.

**Example**

See [`mc.from_points`](#mcfrom_pointspoints).

*New in version 0.8.0 (as `toPoints`).*

### `mc.from_points(points)`

A 5 x N array of points back as a picture: the opposite of `to_points`.

**Parameters**

- **points** : *array*, of shape 5 x N: `x`, `y`, red, green and blue, as `to_points` gives.

**Returns**

- *numpy.ndarray of uint8*, of shape height x width x 4, just large enough to hold every point, see-through where no
  point landed. Each point colours the pixel nearest to it (halves round up).

**Raises**

- **TypeError**: `points` is not a 5 x N array.
- **ValueError**: the points spread over more than 512 pixels (4 maps) either way.

**Notes**

Scaling up leaves gaps between the pixels, as Pattern Scale's `K @ v` would; `transform_image` fills them.

**Example**

```python
import minecraft as mc
import numpy as np

points = mc.to_points(mc.load_image("images/cat.png"))
points[:2] = np.array([[1, 0.5], [0, 1]]) @ points[:2]    # shear every pixel
mc.image_map(mc.from_points(points))
```

*New in version 0.8.0 (as `fromPoints`).*

### `mc.transform_image(image, matrix)`

Move every pixel of a picture by a 2 x 2 matrix, leaving no gaps.

**Parameters**

- **image** : *array*, of shape height x width x 3 or 4.
- **matrix** : *2 x 2 array of numbers*. Each pixel's position `[x, y]` (from the middle, `y` up) moves to
  `matrix @ [x, y]`.

**Returns**

- *numpy.ndarray of uint8*, of shape height x width x 4, see-through where nothing landed. A result wider or taller
  than 512 pixels (4 maps) is made smaller, keeping its shape.

**Raises**

- **TypeError**: `image` is not a picture array, or `matrix` is not a 2 x 2 array of finite numbers.

**Notes**

For each pixel of the result, `inv(matrix)` says which pixel of the picture belongs there, so there are no gaps. A
matrix with no inverse squashes the picture onto a line (rank 1) or a dot (rank 0), each pixel there the average
colour of the pixels that landed on it.

**Example**

```python
import minecraft as mc
import numpy as np

theta = np.pi / 6
R = np.array([[np.cos(theta), -np.sin(theta)], [np.sin(theta), np.cos(theta)]])
mc.image_map(mc.transform_image(mc.load_image("images/cat.png"), R))     # turned 30 degrees
```

*New in version 0.8.0 (as `transformImage`).*

### Matrix Quiz

### `mc.quiz_shape()`

The outline the Matrix Quiz transforms: a house with a chimney.

**Returns**

- *numpy.ndarray of float*, of shape 2 x N: row 0 the x of each point, row 1 the y. So `M @ house` transforms every
  point at once.

**Example**

See [`mc.check_quiz`](#mccheck_quizsheared-rotated-scaled).

*New in version 0.8.0 (as `quizShape`).*

### `mc.check_quiz(sheared, rotated, scaled)`

Check your three Matrix Quiz answers.

**Parameters**

- **sheared** : *2 x N array*. The house sheared by `(x, y) -> (x + y, y)`.
- **rotated** : *2 x N array*. The house turned 90 degrees counter-clockwise.
- **scaled** : *2 x N array*. The house scaled by 2.

**Returns**

- *int*. The number right, from 0 to 3.

**Notes**

Chat shows the score, with a hint for each answer that is not right yet, and the console prints the same. An answer
that is not a 2 x N array of numbers counts as wrong, with a hint saying so. The right answers are kept in the mod,
not in the script.

**Example**

```python
import minecraft as mc
import numpy as np

house = mc.quiz_shape()
S = np.eye(2)          # change these three to your answers
R = np.eye(2)
K = np.eye(2)
right = mc.check_quiz(S @ house, R @ house, K @ house)
print(right)           # 0 until you change them
```

*New in version 0.8.0 (as `checkQuiz`).*

## How commands run

- A script runs in the computer's own Python, apart from the game, and reaches it only through this library, over a
  private connection with a one-time code for each run. See [the Python that runs scripts](python-environment.md).
- Each function waits for the game's answer, up to 10 seconds. A script that takes a long time does not freeze the
  game. See [threads and chunks](threads-and-chunks.md).
- Functions run as you, with your permissions, so the ones that change the world need cheats on. Without cheats the
  script gets a `MinecraftError` saying Minecraft does not allow the command.
- Every function acts on you (`@s`), never on other players. This holds for every function added in future too.
