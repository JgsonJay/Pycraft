# Pattern Scale: finds the pattern closest to this block (in the ground within 10 blocks, at the same height),
# and makes it twice as wide and twice as tall around the same centre: every block becomes a 2 x 2 group of the
# same colour, so the pattern covers 4 times the area. That is the scaling matrix K = 2 I, with det(K) = 4.
#
# Try changing (then press Run again):
#   K to np.array([[2, 0], [0, 1]]) to stretch the pattern east-west only (twice the area).

import json

import minecraft as mc
import numpy as np

# the scaling matrix: it doubles a vector [east, north] in both directions
K = np.array([[2, 0],
              [0, 2]])
# what each block becomes: a group of ones, K[1, 1] rows (north-south) by K[0, 0] columns (east-west), so
# 2 x 2 here; np.kron(A, GROUP) puts one colour of A in each group
GROUP = np.ones((K[1, 1], K[0, 0]), dtype=int)

LARGEST = 10     # a pattern wider or taller than this would grow past the area this block reads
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


def scale(pattern):
    """np.kron(A, GROUP): each block becomes a group of blocks of its colour, around the same centre."""
    A, top, left = as_matrix(pattern)
    scaled = np.kron(A + 1, GROUP) - 1      # + 1 and - 1 so no block (-1) stays no block and colour 0 stays 0
    height, width = A.shape
    new_top = top - (scaled.shape[0] - height) // 2
    new_left = left - (scaled.shape[1] - width) // 2
    return {(int(new_top + r), int(new_left + c)): int(scaled[r, c]) for r, c in np.argwhere(scaled >= 0)}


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
            "block near its square, at the same height.", title="Pattern Scale")
elif max(as_matrix(pattern)[0].shape) > LARGEST:
    print(f"The closest pattern is more than {LARGEST} blocks across, too big to scale again.")
    print("Run the Pattern block to build a new square, or try Pattern Scale on a smaller pattern.")
    mc.chat(f"the closest pattern is more than {LARGEST} blocks across, too big to scale again. Run the Pattern "
            "block to build a new square.", title="Pattern Scale")
else:
    A, _, _ = as_matrix(pattern)
    print("A =")
    print(A)

    scaled = scale(pattern)
    print("scaled =")
    print(as_matrix(scaled)[0])
    rebuild(pattern, scaled)
    remember("scale", K, pattern, scaled)

    # the maths behind it, in chat
    mc.chat(f"each block became a {GROUP.shape[0]} x {GROUP.shape[1]} group, np.kron(A, ones): the pattern is stretched as if each position "
            f"v = [east, north] became K @ v, with K = {K.tolist()}. det(K) = {round(np.linalg.det(K))}, so the area is {round(np.linalg.det(K))} "
            f"times larger: {len(pattern)} blocks became {len(scaled)}.",
            title="Pattern Scale", highlight=["A", "v", "K"])
