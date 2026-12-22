# Pattern Rotate: finds the pattern closest to this block (in the ground within 10 blocks, at the same height),
# and turns it 90 degrees counter-clockwise, as seen from above, by multiplying the position of each of its
# blocks by a rotation matrix R. Run it four times to get back where you started.
#
# Try changing (then press Run again):
#   R to np.array([[0, 1], [-1, 0]]) to turn the pattern clockwise instead.

import json

import minecraft as mc
import numpy as np

# the rotation matrix: it turns a vector [east, north] 90 degrees counter-clockwise, so east becomes north
R = np.array([[0, -1],
              [1, 0]])

SEARCH = 10      # how far from this block to look for the pattern, in blocks

# read the ground around this block, one layer down, as a matrix of colours (-1 where there is no concrete)
x, y, z = mc.block_position()
ground = mc.to_array(x - SEARCH, y - 1, z - SEARCH, x + SEARCH, y - 1, z + SEARCH)


def closest_pattern():
    """The group of touching concrete blocks closest to this block, as {(row, column) in ground: colour}."""
    unvisited = {(int(r), int(c)) for r, c in np.argwhere(ground >= 0)}
    closest, closest_distance = None, None
    while unvisited:
        group = [unvisited.pop()]
        for r, c in group:      # the group grows while the loop runs, until no more blocks touch it
            for neighbour in ((r + 1, c), (r - 1, c), (r, c + 1), (r, c - 1)):
                if neighbour in unvisited:
                    unvisited.remove(neighbour)
                    group.append(neighbour)
        rows, columns = zip(*group)
        distance = ((min(rows) + max(rows)) / 2 - SEARCH) ** 2 + ((min(columns) + max(columns)) / 2 - SEARCH) ** 2
        if closest is None or distance < closest_distance:
            closest, closest_distance = group, distance
    return None if closest is None else {cell: int(ground[cell]) for cell in closest}


def centre_of(cells):
    rows, columns = zip(*cells)
    return (min(rows) + max(rows)) // 2, (min(columns) + max(columns)) // 2


def as_matrix(cells):
    """The blocks as a matrix of colours, -1 where there is none, and the (row, column) of its top left corner."""
    rows, columns = zip(*cells)
    top, left = min(rows), min(columns)
    matrix = np.full((max(rows) - top + 1, max(columns) - left + 1), -1)
    for (r, c), colour in cells.items():
        matrix[r - top, c - left] = colour
    return matrix, top, left


def rebuild(old, new):
    """Put grass back where the old pattern was and the new one is not, then build the new pattern."""
    for r, c in old:
        if (r, c) not in new:
            mc.set(x - SEARCH + c, y - 1, z - SEARCH + r, "grass_block")
    matrix, top, left = as_matrix(new)
    mc.from_array(matrix, x - SEARCH + left, y - 1, z - SEARCH + top)


def move_each_block(pattern, M):
    """Where each block goes: its position from the centre is a vector v = [east, north], and it moves to M @ v."""
    centre_row, centre_column = centre_of(pattern)
    moved = {}
    for (r, c), colour in pattern.items():
        v = np.array([c - centre_column, centre_row - r])
        east, north = M @ v
        moved[(centre_row - int(north), centre_column + int(east))] = colour
    return moved


HISTORY = "pattern_history.json"      # in the folder scripts run in; Pattern Inverse reads it to undo changes


def remember(change, M, old, new):
    """Note this change in the history file, so that Pattern Inverse can undo it: the change, its matrix M, the
    centre it turned or stretched around, and every block of the new pattern, in the world's x and z."""
    centre_row, centre_column = centre_of(old)
    try:
        with open(HISTORY) as file:
            history = json.load(file)
    except (OSError, ValueError):     # no history yet, or a damaged file: start a new one
        history = []
    history.append({"change": change, "matrix": M.tolist(),
                    "centre": [x - SEARCH + centre_column, z - SEARCH + centre_row],
                    "after": [[x - SEARCH + c, z - SEARCH + r, colour] for (r, c), colour in new.items()]})
    with open(HISTORY, "w") as file:
        json.dump(history[-100:], file)


pattern = closest_pattern()
if pattern is None:
    print(f"No pattern found within {SEARCH} blocks of this block, in the ground under it.")
    print("Run the Pattern block first, and place this block near the pattern, at the same height.")
    # the same in chat, where the player is looking
    mc.chat(f"no pattern found within {SEARCH} blocks of this block. Run the Pattern block first, then run this "
            "block near its square, at the same height.", title="Pattern Rotate")
else:
    A, _, _ = as_matrix(pattern)
    print("A =")
    print(A)

    rotated = move_each_block(pattern, R)      # for a square, np.rot90(A) gives the same matrix in one step
    print("rotated =")
    print(as_matrix(rotated)[0])
    rebuild(pattern, rotated)
    remember("rotate", R, pattern, rotated)

    # the maths behind it, in chat
    mc.chat(f"each block's position v = [east, north] became R @ v, with R = {R.tolist()}. "
            f"det(R) = {round(np.linalg.det(R))}, so the shape keeps its size, and four turns give "
            f"R @ R @ R @ R = I, the identity: the pattern is back where it started.",
            title="Pattern Rotate", highlight=["v", "R", "I"])
