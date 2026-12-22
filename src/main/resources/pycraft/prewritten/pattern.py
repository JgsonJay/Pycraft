# Pattern: builds a 5 x 5 concrete square in the ground on your right as you face this block, with a
# white diagonal, red below it and blue above it. Each colour is a number, so the square is a matrix A.
# Then run Pattern Flip near the square to flip it.
#
# Try changing (then press Run again):
#   the numbers 0, 14, 11 for other colours: 0 to 15 are the concrete colours (white, orange, magenta,
#   light blue, yellow, lime, pink, gray, light gray, cyan, purple, blue, brown, green, red, black).

import minecraft as mc
import numpy as np

WHITE, RED, BLUE = 0, 14, 11      # concrete colour numbers, as to_array and from_array use them

A = np.zeros((5, 5), dtype=int)
for row in range(5):
    for column in range(5):
        if row > column:
            A[row, column] = RED      # below the diagonal: the lower left part
        elif row < column:
            A[row, column] = BLUE     # above the diagonal: the upper right part
        else:
            A[row, column] = WHITE    # the diagonal

# The square goes on your right as you face this block, in the ground under it, next to the block.
# from_array needs its north-west corner, A[0, 0].
x, y, z = mc.block_position()
facing = mc.facing()
if facing == "north":      # your right is east
    corner = (x + 1, y - 1, z - 2)
elif facing == "east":     # your right is south
    corner = (x - 2, y - 1, z + 1)
elif facing == "south":    # your right is west
    corner = (x - 5, y - 1, z - 2)
else:                      # facing west: your right is north
    corner = (x - 2, y - 1, z - 5)

mc.from_array(A, *corner)
print(A)
