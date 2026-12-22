"""Draws the Image Map block's texture: a small landscape picture in a white frame, the same on every side.

Usage: python3 tools/make_image_map_texture.py <folder to write image_map.png into>

A 16x16 drawing, each art pixel a 5x5 square on an 80x80 texture like the Pattern textures: a white frame round a
light blue sky with a yellow sun, a green hill and blue water, the kind of photo a player might put on a map.
"""
import sys
from pathlib import Path

from make_pattern_textures import COLOURS, draw

COLOURS.update({
    "S": (58, 175, 217, 255),     # light blue wool, the sky
    "Y": (248, 198, 39, 255),     # yellow wool, the sun
    "G": (94, 168, 24, 255),      # lime wool, the hill
})

LANDSCAPE = [
    "................",
    ".WWWWWWWWWWWWWW.",
    ".WSSSSSSSSSSSSW.",
    ".WSSSSSSSSYYSSW.",
    ".WSSSSSSSYYYYSW.",
    ".WSSSSSSSYYYYSW.",
    ".WSSSSSSSSYYSSW.",
    ".WSSSGGSSSSSSSW.",
    ".WSSGGGGSSSSSSW.",
    ".WSGGGGGGSSSSSW.",
    ".WGGGGGGGGSSSSW.",
    ".WGGGGGGGGGBBBW.",
    ".WGGGGGGGGBBBBW.",
    ".WGGGGGGGBBBBBW.",
    ".WWWWWWWWWWWWWW.",
    "................",
]


def main(folder):
    draw(LANDSCAPE, Path(folder) / "image_map.png")


if __name__ == "__main__":
    main(sys.argv[1])
