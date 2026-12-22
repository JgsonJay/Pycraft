"""Draws the Code Block texture: the 2x2 identity matrix, [1 0] over [0 1], in Minecraft's own font.

Usage: python3 tools/make_code_block_texture.py <minecraft jar> <output png> [size scale]

The digit shapes are read from the game's font file (assets/minecraft/textures/font/ascii.png in the
Minecraft jar), so they are the real 0 and 1 of Minecraft's font. Each font pixel is drawn scale x scale
texels on a size x size texture. A digit is 5x7 font pixels, and it is centred exactly only if the space
left in its quadrant is even on both axes, so not every size and scale work together; the script stops
with a message when they do not. The size must be a multiple of 16 so that Minecraft can mipmap it.

Size and scale decide how big the digits look (the digit's height as a share of the block):
    32 2 -> 44%    80 4 -> 35% (the default)    48 2 -> 29%    64 2 -> 22%
"""
import io
import sys
import zipfile

from PIL import Image

BACKGROUND = (0, 0, 0, 255)       # black
DIGIT_COLOUR = (85, 255, 85, 255)  # Minecraft's "green" (#55FF55)
DEFAULT_SIZE = 80
DEFAULT_SCALE = 4
CELL = 8  # ascii.png is a grid of 8x8 cells in character-code order, 16 per row


def glyph(font, character):
    """The digit's pixels as a cropped image with transparent background."""
    row, column = divmod(ord(character), 16)
    cell = font.crop((column * CELL, row * CELL, (column + 1) * CELL, (row + 1) * CELL))
    return cell.crop(cell.getbbox())


def paint(texture, digit, quadrant_x, quadrant_y, scale):
    quadrant = texture.width // 2
    width, height = digit.width * scale, digit.height * scale
    if (quadrant - width) % 2 or (quadrant - height) % 2 or width >= quadrant or height >= quadrant:
        sys.exit(f"A {width}x{height} digit cannot be centred exactly in a {quadrant}x{quadrant} quadrant; "
                 "try another size or scale (see the top of this file).")
    left = quadrant_x * quadrant + (quadrant - width) // 2
    top = quadrant_y * quadrant + (quadrant - height) // 2
    for y in range(digit.height):
        for x in range(digit.width):
            if digit.getpixel((x, y))[3] > 0:
                for dy in range(scale):
                    for dx in range(scale):
                        texture.putpixel((left + x * scale + dx, top + y * scale + dy), DIGIT_COLOUR)


def main(jar_path, output_path, size=DEFAULT_SIZE, scale=DEFAULT_SCALE):
    if size % 16:
        sys.exit("The size must be a multiple of 16 so that Minecraft can mipmap the texture.")
    with zipfile.ZipFile(jar_path) as jar:
        font = Image.open(io.BytesIO(jar.read("assets/minecraft/textures/font/ascii.png"))).convert("RGBA")
    texture = Image.new("RGBA", (size, size), BACKGROUND)
    identity = [["1", "0"], ["0", "1"]]
    for row, digits in enumerate(identity):
        for column, character in enumerate(digits):
            paint(texture, glyph(font, character), column, row, scale)
    texture.save(output_path)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2], *(int(argument) for argument in sys.argv[3:5]))
