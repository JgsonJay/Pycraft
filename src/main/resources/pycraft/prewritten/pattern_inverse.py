# Pattern Inverse: finds the pattern closest to this block (in the ground within 10 blocks, at the same height),
# and undoes the last change Pattern Flip, Rotate, Shear or Scale made to it, by multiplying by the inverse of that
# change's matrix. Run it again to undo the change before that, all the way back to the Pattern square.
#
# Try changing (then press Run again):
#   SHOW_HISTORY to True to print every change the pattern blocks remember, newest last.

import json

import minecraft as mc
import numpy as np

HISTORY = "pattern_history.json"      # where Flip, Rotate, Shear and Scale note each change they make
SHOW_HISTORY = False
NAMES = {"flip": "Pattern Flip", "rotate": "Pattern Rotate", "shear": "Pattern Shear", "scale": "Pattern Scale"}
LETTERS = {"flip": "F", "rotate": "R", "shear": "S", "scale": "K"}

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


def load_history():
    try:
        with open(HISTORY) as file:
            return json.load(file)
    except (OSError, ValueError):     # nothing remembered yet, or a damaged file
        return []


def in_ground(world_x, world_z):
    """A position in the world as a (row, column) of the ground matrix this block read."""
    return world_z - (z - SEARCH), world_x - (x - SEARCH)


def last_change(history, pattern):
    """The newest change that touched this pattern's blocks, as its place in the history, and whether the pattern
    is still exactly what that change left (if not, it was rebuilt or changed by hand since)."""
    for index in range(len(history) - 1, -1, -1):
        after = {in_ground(bx, bz): colour for bx, bz, colour in history[index]["after"]}
        if after.keys() & pattern.keys():
            return index, after == pattern
    return None, False


def undo_move(pattern, M, centre):
    """Each block's position from the centre is a vector v = [east, north]; it moves back to inv(M) @ v."""
    M_inverse = np.linalg.inv(M)
    centre_row, centre_column = centre
    moved = {}
    for (r, c), colour in pattern.items():
        v = np.array([c - centre_column, centre_row - r])
        east, north = np.rint(M_inverse @ v).astype(int)
        moved[(centre_row - int(north), centre_column + int(east))] = colour
    return moved


def undo_scale(pattern, K):
    """Each group of K[1, 1] x K[0, 0] blocks becomes one block again, around the same centre."""
    A, top, left = as_matrix(pattern)
    original = A[::K[1, 1], ::K[0, 0]]          # one block from each group: its top left one
    old_top = top + (A.shape[0] - original.shape[0]) // 2
    old_left = left + (A.shape[1] - original.shape[1]) // 2
    return {(int(old_top + r), int(old_left + c)): int(original[r, c]) for r, c in np.argwhere(original >= 0)}


history = load_history()
if SHOW_HISTORY:
    print("remembered changes, newest last:", [NAMES[entry["change"]] for entry in history])

pattern = closest_pattern()
index, unchanged = (None, False) if pattern is None else last_change(history, pattern)
if pattern is None:
    print(f"No pattern found within {SEARCH} blocks of this block, in the ground under it.")
    print("Run the Pattern block first, and place this block near the pattern, at the same height.")
    # the same in chat, where the player is looking
    mc.chat(f"no pattern found within {SEARCH} blocks of this block. Run the Pattern block first, then run this "
            "block near its square, at the same height.", title="Pattern Inverse")
elif index is None or not unchanged:
    print("Nothing to undo: no change by Pattern Flip, Rotate, Shear or Scale is remembered for the closest")
    print("pattern, or it was rebuilt or changed by hand since.")
    mc.chat("nothing to undo: run Pattern Flip, Rotate, Shear or Scale on the closest pattern first. Changes made "
            "by hand, or before the pattern was rebuilt, cannot be undone.", title="Pattern Inverse")
else:
    change = history[index]
    M = np.array(change["matrix"])
    name, letter = NAMES[change["change"]], LETTERS[change["change"]]
    determinant = np.linalg.det(M)
    if round(determinant, 9) == 0:
        print(f"{name} used a matrix with det = 0, which has no inverse, so its change cannot be undone.")
        mc.chat(f"{name} used a matrix with det = 0, which has no inverse, so its change cannot be undone.",
                title="Pattern Inverse")
    else:
        A, _, _ = as_matrix(pattern)
        print("A =")
        print(A)
        if change["change"] == "scale":
            restored = undo_scale(pattern, M)
        else:
            restored = undo_move(pattern, M, in_ground(*change["centre"]))
        print("undone =")
        print(as_matrix(restored)[0])
        rebuild(pattern, restored)
        del history[index]
        with open(HISTORY, "w") as file:
            json.dump(history, file)

        # the maths behind it, in chat
        M_inverse = np.linalg.inv(M)
        if np.allclose(M_inverse, np.rint(M_inverse)):
            M_inverse = np.rint(M_inverse).astype(int)        # whole numbers print without decimals
        mc.chat(f"undid {name}: each position v went back to inv({letter}) @ v, with inv({letter}) = "
                f"{M_inverse.tolist()}, because inv({letter}) @ {letter} = I. "
                f"det(inv({letter})) = 1 / det({letter}) = {1 / determinant:g}, so {len(pattern)} blocks became "
                f"{len(restored)}.", title="Pattern Inverse", highlight=["v", letter, f"inv({letter})", "I"])
