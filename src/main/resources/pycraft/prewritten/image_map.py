# Image Map: shows a picture of your own on maps, and changes it with NumPy. Press "Choose image..." on the Overview
# tab to pick a PNG or JPG from your computer, then one of the Run buttons there: "Run: original", "Run: gray",
# "Run: sheared" or, after "Type a matrix...", "Run: custom" for a matrix M of your own. The picture gets one map for every 512 x 512 of its pixels (at most 4 maps each way), and each
# map's name says its row and column, so you can hang them in item frames in the right places.
#
# Try changing (then press Run again):
#   SHOW to "original", "gray", "sheared" or "custom" (the Run buttons on the Overview tab set it for you).
#   M to [[0, -1], [1, 0]] to turn the picture, [[2, 0], [0, 2]] to enlarge it, or [[1, 1], [1, 1]] to squash it
#   onto a line (the number boxes behind "Type a matrix..." on the Overview tab set it for you).
#   S to np.array([[1, 0], [0, -1]]) to flip the picture upside down, or to [[0, -1], [1, 0]] to turn it.
#   C to np.eye(3)[[2, 1, 0]] to swap the red and the blue of every pixel.

import minecraft as mc
import numpy as np

IMAGE = None      # the picture you chose, set by "Choose image..." on the Overview tab
SHOW = "original"      # which version to put on maps: "original", "gray", "sheared" or "custom"

# your own matrix, used when SHOW is "custom"; the number boxes on the Overview tab set these two lines
M = np.array([[1, 0],
              [0, 1]])

if IMAGE is None:
    print('Choose a picture first: press "Choose image..." on the Overview tab.')
else:
    # height x width x 3: the red, green and blue (0 to 255) of each pixel, 128 pixels for each map it will need
    image = mc.load_image(IMAGE)
    print("image has shape", image.shape)

    if SHOW == "gray":
        # each pixel's colour times a matrix C, which mixes red, green and blue into the same brightness
        weights = np.array([0.299, 0.587, 0.114])           # how bright red, green and blue look to us
        C = np.vstack([weights, weights, weights])
        picture = image @ C.T          # each pixel [r, g, b] becomes C @ [r, g, b]
        explanation = " in gray (each pixel's colour times C)"
    elif SHOW == "sheared":
        # as a 5 x N array, one column per pixel (x, y, red, green, blue), the positions are a 2 x N array
        points = mc.to_points(image)
        S = np.array([[1, 0.5],
                      [0, 1]])
        points[:2] = S @ points[:2]      # each pixel's position [x, y] becomes S @ [x, y]: rows slide right as y grows
        picture = mc.from_points(points)
        explanation = " sheared (each pixel's position times S)"
    elif SHOW == "custom":
        # each pixel's position [x, y] becomes M @ [x, y]. So that an enlarged picture has no gaps, transform_image
        # works backwards: for each pixel of the result, inv(M) says which pixel of your picture belongs there
        picture = mc.transform_image(image, M)
        rank = np.linalg.matrix_rank(M)
        det = round(float(np.linalg.det(M)), 4) + 0.0
        if rank == 2:
            explanation = f" changed by M (det(M) = {det:g}, so areas are {abs(det):g} times as large)"
        elif rank == 1:
            explanation = " squashed onto a line by M (det(M) = 0 and M has rank 1, so no inverse brings it back)"
        else:
            explanation = " squashed into a dot by M (the zero matrix has rank 0)"
    else:
        picture = image
        explanation = ""

    rows, columns = mc.image_map(picture, name=f"Picture ({SHOW})")
    if rows * columns == 1:
        mc.chat(f"your picture{explanation} is on a map in your inventory.", title="Image Map",
                highlight=["C", "S", "M"])
    else:
        mc.chat(f"your picture{explanation} is on {rows * columns} maps in your inventory, {columns} across and "
                f"{rows} down. Each map's name gives its row and column.", title="Image Map",
                highlight=["C", "S", "M"])
