"""Draws the Matrix Quiz block's texture: a white question mark beside a blue house outline, on black.

Usage: python3 tools/make_matrix_quiz_texture.py <folder to write matrix_quiz.png into>

A 16x16 drawing, each art pixel a 5x5 square on an 80x80 texture like the Pattern textures. The house is the
quiz's outline (walls, roof and a chimney on the right), the question mark says it is a quiz.
"""
import sys
from pathlib import Path

from make_pattern_textures import draw

QUESTION_MARK = {(1, 2), (1, 3), (2, 1), (2, 4), (3, 4), (4, 3), (5, 2), (7, 2)}      # (row, column)


def house_cells():
    """The house's outline: walls from row 9 to 14 at columns 6 and 14, a floor, a roof up to row 5 and a chimney."""
    cells = set()
    for row in range(9, 15):
        cells |= {(row, 6), (row, 14)}
    cells |= {(14, column) for column in range(6, 15)}
    cells |= {(9 - step, 6 + step) for step in range(5)}       # the roof's left side, up to its top at column 10
    cells |= {(5 + step, 10 + step) for step in range(5)}      # its right side, down to the wall
    cells |= {(row, 13) for row in range(4, 8)} | {(4, 12)}      # the chimney, standing on the right side
    return cells


def quiz_drawing():
    house = house_cells()
    return ["".join("W" if (row, column) in QUESTION_MARK else "B" if (row, column) in house else "."
                    for column in range(16)) for row in range(16)]


def main(folder):
    draw(quiz_drawing(), Path(folder) / "matrix_quiz.png")


if __name__ == "__main__":
    main(sys.argv[1])
