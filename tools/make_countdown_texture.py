"""Draws the Countdown block texture: a green pixel-art hourglass on black, centred, the same on every side.

Usage: python3 tools/make_countdown_texture.py <output png>

The picture is the 16x16 drawing below ('#' is lit), drawn with each art pixel as a 5x5 square on an 80x80
texture, so its pixels are the same size as the pixels of the Code Block's texture. The drawing is
symmetrical left to right and has the same space on both sides and above and below. The size must be a
multiple of 16 so that Minecraft can mipmap the texture.
"""
import sys

from PIL import Image

BACKGROUND = (0, 0, 0, 255)        # black
LIT = (85, 255, 85, 255)           # Minecraft's "green" (#55FF55), as on the Code Block
SCALE = 5

HOURGLASS = [
    "................",
    "..############..",
    "..############..",
    "...#........#...",
    "....#.####.#....",
    ".....#.##.#.....",
    "......#..#......",
    ".......##.......",
    ".......##.......",
    "......#..#......",
    ".....#.##.#.....",
    "....#.####.#....",
    "...#.######.#...",
    "..############..",
    "..############..",
    "................",
]


def main(output_path):
    size = len(HOURGLASS) * SCALE
    texture = Image.new("RGBA", (size, size), BACKGROUND)
    for row, line in enumerate(HOURGLASS):
        assert len(line) == len(HOURGLASS), "the drawing must be square"
        assert line == line[::-1], f"row {row} is not symmetrical left to right"
        for column, mark in enumerate(line):
            if mark == "#":
                for dy in range(SCALE):
                    for dx in range(SCALE):
                        texture.putpixel((column * SCALE + dx, row * SCALE + dy), LIT)
    texture.save(output_path)


if __name__ == "__main__":
    main(sys.argv[1])
