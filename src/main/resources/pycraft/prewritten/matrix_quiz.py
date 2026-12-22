# Matrix Quiz: house is the outline of a house, as a 2 x N array: row 0 holds the x of each point, row 1 the y.
# Type the matrices S, R and K in the boxes on the Overview tab (or change them below) so that
#   S shears the house: each point (x, y) moves to (x + y, y),
#   R rotates it 90 degrees counter-clockwise around the origin (0, 0),
#   K scales it by 2 in both directions.
# Press Run: you get a map of the original house and of each result, and chat says how many are right.
#
# Try changing (then press Run again):
#   the numbers in S, R and K. Each starts as the identity matrix, which leaves the house as it is.
#   What you type in the boxes is written into the lines S = ..., R = ... and K = ... below when you press Run.

import matplotlib.pyplot as plt
import minecraft as mc
import numpy as np

house = mc.quiz_shape()


def show(points, title):
    """Draw the points joined in order, on the same axes every time, and give the graph to you on a map."""
    plt.figure()
    plt.axhline(0, color="gray", linewidth=1)      # the x-axis
    plt.axvline(0, color="gray", linewidth=1)      # the y-axis
    plt.plot(points[0], points[1], "o-", color="tab:blue", linewidth=2, markersize=3)
    plt.xlim(-11, 11)
    plt.ylim(-11, 11)
    plt.gca().set_aspect("equal")
    plt.title(title)
    mc.plot_map()
    plt.close()


show(house, "Original")

# change S so that each point (x, y) moves to (x + y, y)
S = np.array([[1, 0],
              [0, 1]])
sheared = S @ house
show(sheared, "Sheared")

# change R so that it turns the house 90 degrees counter-clockwise around the origin
R = np.array([[1, 0],
              [0, 1]])
rotated = R @ house
show(rotated, "Rotated")

# change K so that it scales the house by 2 in both directions
K = np.array([[1, 0],
              [0, 1]])
scaled = K @ house
show(scaled, "Scaled")

mc.check_quiz(sheared, rotated, scaled)
