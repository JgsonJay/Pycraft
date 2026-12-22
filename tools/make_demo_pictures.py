"""Draws the pictures shown on the Overview tab of the demo blocks.

Usage: python3 tools/make_demo_pictures.py <folder to write the pictures into>
(the folder is src/main/resources/assets/pycraft/textures/gui/demo)

Each picture is pixel art drawn at a small size and then enlarged 4 times, so it stays crisp in the game's menus.
"""
import sys
from pathlib import Path

from PIL import Image

# the block textures' own drawings, so that each picture matches its block
from make_countdown_texture import HOURGLASS
from make_pattern_textures import FLIP, INVERSE, ROTATE
from make_image_map_texture import LANDSCAPE
from make_plot_map_texture import plot_drawing

SCALE = 4

SKY = (120, 167, 255)
GRASS = (93, 161, 48)
GRASS_DARK = (74, 133, 38)
DIRT = (134, 96, 67)
DIRT_DARK = (107, 74, 49)
GOLD = (249, 216, 73)
GOLD_LIGHT = (255, 246, 168)
GOLD_DARK = (217, 165, 32)
HAIR = (59, 42, 26)
SKIN = (198, 156, 109)
EYE = (40, 30, 70)
SHIRT = (0, 168, 168)
PANTS = (60, 60, 165)
SHOES = (75, 75, 75)


def gold_trail():
    """A player walking right across grass, the grass behind and under them turned to gold."""
    width, height = 64, 36
    art = Image.new("RGB", (width, height), SKY)
    put = art.putpixel
    ground_top = 22
    for block in range(8):
        left = block * 8
        is_gold = 1 <= block <= 5          # the trail behind the player, and the block they stand on
        for y in range(ground_top, ground_top + 8):
            for x in range(left, left + 8):
                if is_gold:
                    edge_light = x == left or y == ground_top
                    edge_dark = x == left + 7 or y == ground_top + 7
                    colour = GOLD_LIGHT if edge_light else GOLD_DARK if edge_dark else GOLD
                else:
                    colour = GRASS if y < ground_top + 2 else (DIRT_DARK if (x * 7 + y * 3) % 5 == 0 else DIRT)
                    if y == ground_top + 1 and x % 3 == 0:
                        colour = GRASS_DARK
                put((x, y), colour)
        if is_gold:   # a small shine on each gold block
            put((left + 2, ground_top + 2), GOLD_LIGHT)
            put((left + 3, ground_top + 2), GOLD_LIGHT)
            put((left + 2, ground_top + 3), GOLD_LIGHT)
    for y in range(ground_top + 8, height):
        for x in range(width):
            put((x, y), DIRT_DARK if (x * 5 + y * 7) % 6 == 0 else DIRT)

    # the player, side view, walking right, standing on block 5 (x 40 to 47)
    def fill(x0, y0, x1, y1, colour):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                put((x, y), colour)

    fill(42, 6, 45, 6, HAIR)            # head
    fill(42, 7, 45, 9, SKIN)
    fill(42, 7, 42, 8, HAIR)
    put((45, 8), EYE)
    fill(42, 10, 45, 15, SHIRT)         # body
    fill(44, 11, 45, 14, SKIN)          # arm swinging forward
    fill(42, 16, 45, 16, PANTS)         # hips
    fill(41, 17, 42, 20, PANTS)         # back leg
    fill(45, 17, 46, 20, PANTS)         # front leg
    fill(40, 21, 42, 21, SHOES)
    fill(45, 21, 47, 21, SHOES)
    return art


BLACK = (0, 0, 0)
GLASS = (181, 221, 230)
GLASS_SHINE = (239, 250, 255)
GLASS_EDGE = (130, 182, 196)
CONCRETE_WHITE = (207, 213, 214)
CONCRETE_RED = (142, 33, 33)
CONCRETE_BLUE = (45, 47, 143)
ARROW_RED = (160, 39, 34)
ARROW_BLUE = (53, 57, 157)
ARROW_WHITE = (233, 236, 236)
OUTLINE = (110, 110, 110)


def countdown():
    """The hourglass of the Countdown block's texture, twice as large, in the colours of Minecraft glass."""
    art = Image.new("RGB", (64, 36), BLACK)
    left, top = 16, 2
    for row, line in enumerate(HOURGLASS):
        for column, mark in enumerate(line):
            if mark != "#":
                continue
            # light streaks running diagonally, as on glass, and a darker edge where the glass ends
            below_is_empty = row + 1 >= len(HOURGLASS) or HOURGLASS[row + 1][column] != "#"
            colour = GLASS_SHINE if (column - row) % 5 == 0 else GLASS_EDGE if below_is_empty else GLASS
            for dy in range(2):
                for dx in range(2):
                    art.putpixel((left + 2 * column + dx, top + 2 * row + dy), colour)
    return art


def draw_pattern(art, left, top, sheared=False, block=6, times=1):
    """The Pattern block's 5 x 5 square in concrete: white diagonal, red below it, blue above it, block x block
    pixels per block. Sheared, the middle row stays and each row above it slides one block further east, each row
    below it west. With times=2, as Pattern Scale builds it: each block a 2 x 2 group, 10 x 10 blocks."""
    for row in range(5 * times):
        shift = block * (2 - row) if sheared else 0
        for column in range(5 * times):
            entry_row, entry_column = row // times, column // times
            colour = (CONCRETE_WHITE if entry_row == entry_column else CONCRETE_RED if entry_row > entry_column
                      else CONCRETE_BLUE)
            darker = tuple(int(part * 0.8) for part in colour)
            for dy in range(block):
                for dx in range(block):
                    edge = dx == block - 1 or dy == block - 1
                    art.putpixel((left + shift + block * column + dx, top + block * row + dy),
                                 darker if edge else colour)


def pattern():
    art = Image.new("RGB", (64, 36), BLACK)
    draw_pattern(art, 17, 3)
    return art


def pattern_flip():
    """The same square, with the flip arrows of the Pattern Flip block's texture beside it."""
    art = Image.new("RGB", (64, 36), BLACK)
    draw_pattern(art, 3, 3)
    colours = {"R": ARROW_RED, "B": ARROW_BLUE}
    # the arrows fill columns 0 to 15 and rows 2 to 13 of their drawing; drawn twice as large beside the square
    for row, line in enumerate(FLIP[2:14]):
        for column, mark in enumerate(line):
            if mark in colours:
                for dy in range(2):
                    for dx in range(2):
                        art.putpixel((34 + 2 * column + dx - 1, 6 + 2 * row + dy), colours[mark])
    return art


def pattern_rotate():
    """The same square, with the counter-clockwise arrow of the Pattern Rotate block's texture beside it."""
    art = Image.new("RGB", (64, 36), BLACK)
    draw_pattern(art, 3, 3)
    # the arrow fills columns 3 to 14 and rows 2 to 13 of its drawing; drawn twice as large beside the square
    for row, line in enumerate(ROTATE[2:14]):
        for column, mark in enumerate(line):
            if mark == "W":
                for dy in range(2):
                    for dx in range(2):
                        art.putpixel((34 + 2 * column + dx - 1, 6 + 2 * row + dy), ARROW_WHITE)
    return art


def pattern_shear():
    """The square sheared as the block shears it, each row one block further east than the row below it, over a
    gray outline of where the square was."""
    art = Image.new("RGB", (64, 36), BLACK)
    left, top = 17, 3
    for i in range(30):
        for x, y in ((left + i, top), (left + i, top + 29), (left, top + i), (left + 29, top + i)):
            art.putpixel((x, y), OUTLINE)
    draw_pattern(art, left, top, sheared=True)
    return art


def pattern_scale():
    """The square small on the left, a white arrow, and the scaled square on the right: twice as wide and twice as
    tall, each block a 2 x 2 group, so 4 times the area. Both are drawn 3 x 3 pixels per block."""
    art = Image.new("RGB", (64, 36), BLACK)
    draw_pattern(art, 3, 11, block=3)
    for x in range(21, 28):                        # the arrow's shaft
        art.putpixel((x, 18), ARROW_WHITE)
        art.putpixel((x, 17), ARROW_WHITE)
    for step in range(4):                          # its head, pointing right
        for y in range(17 - step, 19 + step):
            art.putpixel((30 - step, y), ARROW_WHITE)
    draw_pattern(art, 32, 3, block=3, times=2)
    return art


def pattern_inverse():
    """The sheared square on the right, the undo arrow of the Pattern Inverse block's texture, and the square it
    goes back to on the left, all 3 x 3 pixels per block."""
    art = Image.new("RGB", (64, 36), BLACK)
    draw_pattern(art, 3, 11, block=3)
    # the arrow fills columns 3 to 14 and rows 2 to 13 of its drawing; drawn as it is, between the two
    for row, line in enumerate(INVERSE[2:14]):
        for column, mark in enumerate(line):
            if mark == "W":
                art.putpixel((19 + column, 12 + row), ARROW_WHITE)
    draw_pattern(art, 40, 11, sheared=True, block=3)
    return art


WALL = (125, 125, 125)
WALL_DARK = (100, 100, 100)
FRAME = (162, 130, 78)
FRAME_DARK = (115, 89, 52)
PAPER = (222, 207, 168)
INK = (60, 50, 40)
LINE_BLUE = (53, 57, 157)
LINE_ORANGE = (240, 118, 19)


def plot_map():
    """A map hanging in an item frame on a stone wall, showing the block's graph: axes and the two waves."""
    art = Image.new("RGB", (64, 36), WALL)
    for y in range(36):
        for x in range(64):
            if y % 8 == 0 or (x + (8 if (y // 8) % 2 else 0)) % 16 == 0:
                art.putpixel((x, y), WALL_DARK)     # the joints of stone bricks
    left, top, size = 17, 3, 30
    for y in range(top, top + size):
        for x in range(left, left + size):
            edge = x - left < 2 or y - top < 2 or left + size - x <= 2 or top + size - y <= 2
            art.putpixel((x, y), (FRAME_DARK if (x + y) % 3 == 0 else FRAME) if edge else PAPER)
    colours = {"W": INK, "B": LINE_BLUE, "O": LINE_ORANGE}
    for row, line in enumerate(plot_drawing()[1:15]):     # the graph, drawn at the same size inside the paper
        for column, mark in enumerate(line[1:15]):
            if mark in colours:
                for dy in range(2):
                    for dx in range(2):
                        art.putpixel((left + 1 + 2 * column + dx, top + 1 + 2 * row + dy), colours[mark])
    return art


def image_map():
    """Three maps in item frames on a stone wall: the block's landscape, the same in gray, and sheared, its rows
    sliding right the higher they are, see-through where no pixel landed."""
    from make_pattern_textures import COLOURS

    art = plot_map()
    for x in range(17, 47):            # the wall where Plot Map's frame was
        for y in range(3, 33):
            art.putpixel((x, y), WALL_DARK if y % 8 == 0 or (x + (8 if (y // 8) % 2 else 0)) % 16 == 0 else WALL)
    picture = [line[2:14] for line in LANDSCAPE[2:14]]       # the 12 x 12 picture inside the texture's frame
    for frame, left in enumerate((3, 23, 43)):
        for y in range(9, 27):
            for x in range(left, left + 18):
                edge = x - left < 2 or y < 11 or x >= left + 16 or y >= 25
                art.putpixel((x, y), (FRAME_DARK if (x + y) % 3 == 0 else FRAME) if edge else PAPER)
        for row, line in enumerate(picture):
            shift = (11 - row) // 2 - 3 if frame == 2 else 0      # sheared: the higher the row, the further right
            for column, mark in enumerate(line):
                red, green, blue, _ = COLOURS[mark]
                if frame == 1:
                    red = green = blue = round(0.299 * red + 0.587 * green + 0.114 * blue)
                x = left + 3 + column + shift
                if left + 2 <= x < left + 16:
                    art.putpixel((x, 12 + row), (red, green, blue))
    return art


PICTURES = {"gold_trail": gold_trail, "countdown": countdown, "pattern": pattern, "pattern_flip": pattern_flip,
            "pattern_rotate": pattern_rotate, "pattern_shear": pattern_shear,
            "pattern_scale": pattern_scale, "pattern_inverse": pattern_inverse,
            "plot_map": plot_map, "image_map": image_map}


def main(folder):
    for name, draw in PICTURES.items():
        art = draw()
        art.resize((art.width * SCALE, art.height * SCALE), Image.NEAREST).save(Path(folder) / f"{name}.png")


if __name__ == "__main__":
    main(sys.argv[1])
