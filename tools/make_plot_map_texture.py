"""Draws the Plot Map block's texture: a small graph, the same on every side of the block.

Usage: python3 tools/make_plot_map_texture.py <folder to write plot_map.png into>

A 16x16 drawing on black, each art pixel a 5x5 square on an 80x80 texture like the Pattern textures: white axes,
a blue sine wave and an orange cosine wave, the graph the block's script draws.
"""
import math
import sys
from pathlib import Path

from make_pattern_textures import COLOURS, draw

COLOURS["O"] = (240, 118, 19, 255)       # orange wool


def plot_drawing():
    """Axes along the left and the bottom; the two waves over one full turn, from column 3 to column 14."""
    rows = [["."] * 16 for _ in range(16)]
    for row in range(2, 14):
        rows[row][2] = "W"
    for column in range(2, 15):
        rows[13][column] = "W"
    for wave, mark in ((math.cos, "O"), (math.sin, "B")):
        previous = None
        for column in range(3, 15):
            row = round(7.5 - 4.5 * wave(2 * math.pi * (column - 3) / 11))
            # fill the rows between this point and the one before, so a steep part is still one unbroken line
            start = row if previous is None else previous + (1 if row > previous else -1 if row < previous else 0)
            for between in range(min(start, row), max(start, row) + 1):
                rows[between][column] = mark
            previous = row
    return ["".join(row) for row in rows]


def main(folder):
    draw(plot_drawing(), Path(folder) / "plot_map.png")


if __name__ == "__main__":
    main(sys.argv[1])
