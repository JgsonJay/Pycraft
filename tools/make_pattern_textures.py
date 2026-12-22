"""Draws the textures of the Pattern demo blocks (Pattern, Flip, Rotate, Shear, Scale, Inverse), the same on every side of each block.

Usage: python3 tools/make_pattern_textures.py <folder to write pattern.png, pattern_flip.png, pattern_rotate.png,
pattern_shear.png, pattern_scale.png and pattern_inverse.png into>

Each texture is a 16x16 drawing, below, drawn with each art pixel as a 5x5 square on an 80x80 texture, the same
pixel size as the Code Block's and Countdown's textures. Letters stand for colours: W white, R red, B blue, and '.'
is the black background. The colours are those of Minecraft's wool, the blocks the demos build.

- Pattern: the demo's 5 x 5 matrix in miniature, each entry a 2x2 square: white on the diagonal, red below it,
  blue above it.
- Pattern Flip: two arrows chasing each other round a circle, a "flip" sign. The red arrow turns into the blue one
  under a half turn, as the flip swaps the red and blue halves of the pattern.
- Pattern Rotate: one white arrow going counter-clockwise three quarters of the way round a circle, from the top
  over the left and the bottom to its head on the right, pointing up.
- Pattern Shear: the Pattern matrix slanted, each row one art pixel further east than the row below it, as the
  shear slides each row of the square east by how far north it is.
- Pattern Scale: the Pattern matrix twice, small (one art pixel per entry) in the bottom left corner and twice as
  large (2x2 per entry) in the top right, as the scale makes each block a 2 x 2 group.
- Pattern Inverse: a white "undo" arrow: it starts at the bottom, goes up the right side and back along the top to
  its head on the left, pointing left (back).
"""
import sys
from pathlib import Path

from PIL import Image

COLOURS = {
    ".": (0, 0, 0, 255),
    "W": (233, 236, 236, 255),   # white wool
    "R": (160, 39, 34, 255),     # red wool
    "B": (53, 57, 157, 255),     # blue wool
}
SCALE = 5


def pattern_drawing():
    """The demo's matrix: 5 x 5 entries of 2 x 2 art pixels, centred with 3 pixels of black around."""
    rows = [["."] * 16 for _ in range(16)]
    for row in range(5):
        for column in range(5):
            colour = "W" if row == column else "R" if row > column else "B"
            for dy in range(2):
                for dx in range(2):
                    rows[3 + 2 * row + dy][3 + 2 * column + dx] = colour
    return ["".join(row) for row in rows]


def shear_drawing():
    """The demo's matrix in 2x2 entries, each of its 5 rows one pixel further east than the row below."""
    rows = [["."] * 16 for _ in range(16)]
    for row in range(5):
        left = 1 + (4 - row)
        for column in range(5):
            colour = "W" if row == column else "R" if row > column else "B"
            for dy in range(2):
                for dx in range(2):
                    rows[3 + 2 * row + dy][left + 2 * column + dx] = colour
    return ["".join(row) for row in rows]


def scale_drawing():
    """The demo's matrix small in the bottom left (1 pixel per entry) and doubled in the top right (2x2 per entry)."""
    rows = [["."] * 16 for _ in range(16)]
    for row in range(5):
        for column in range(5):
            colour = "W" if row == column else "R" if row > column else "B"
            rows[11 + row][1 + column] = colour
            for dy in range(2):
                for dx in range(2):
                    rows[1 + 2 * row + dy][5 + 2 * column + dx] = colour
    return ["".join(row) for row in rows]


ROTATE = [
    "................",
    "................",
    ".....WWWWW......",
    "....WWWWWW......",
    "...WW...........",
    "...WW......WW...",
    "...WW.....WWWW..",
    "...WW....WWWWWW.",
    "...WW......WW...",
    "...WW......WW...",
    "...WW......WW...",
    "...WW......WW...",
    "....WWWWWWWW....",
    ".....WWWWWW.....",
    "................",
    "................",
]

INVERSE = [
    "................",
    "................",
    "......W.........",
    ".....WW.........",
    "....WWWWWWWWW...",
    "...WWWWWWWWWWW..",
    "....WWW.....WWW.",
    ".....WW......WW.",
    "......W......WW.",
    ".............WW.",
    ".............WW.",
    "............WWW.",
    "...WWWWWWWWWWWW.",
    "...WWWWWWWWWWW..",
    "................",
    "................",
]

FLIP = [
    "................",
    "................",
    ".....RRRRRR.....",
    "....RRRRRRRR....",
    "...RR......RR...",
    "...RR......RR...",
    ".........RRRRRR.",
    "...BB.....RRRR..",
    "..BBBB.....RR...",
    ".BBBBBB.........",
    "...BB......BB...",
    "...BB......BB...",
    "....BBBBBBBB....",
    ".....BBBBBB.....",
    "................",
    "................",
]


def draw(drawing, output_path):
    size = len(drawing) * SCALE
    texture = Image.new("RGBA", (size, size), COLOURS["."])
    for row, line in enumerate(drawing):
        assert len(line) == len(drawing), f"row {row} has {len(line)} pixels, not {len(drawing)}"
        for column, mark in enumerate(line):
            for dy in range(SCALE):
                for dx in range(SCALE):
                    texture.putpixel((column * SCALE + dx, row * SCALE + dy), COLOURS[mark])
    texture.save(output_path)


def main(folder):
    folder = Path(folder)
    draw(pattern_drawing(), folder / "pattern.png")
    draw(FLIP, folder / "pattern_flip.png")
    draw(ROTATE, folder / "pattern_rotate.png")
    draw(shear_drawing(), folder / "pattern_shear.png")
    draw(scale_drawing(), folder / "pattern_scale.png")
    draw(INVERSE, folder / "pattern_inverse.png")


if __name__ == "__main__":
    main(sys.argv[1])
