# Plot Map: draws a graph with Matplotlib and gives it to you on a map. Place the map in an item frame on a wall
# (right-click the frame with the map) to see the graph inside Minecraft, like a painting.
#
# Try changing (then press Run again):
#   np.sin(x) to np.sin(2 * x) to make the wave go up and down twice as often.
#   "tab:blue" to "tab:red" to draw the wave in red.

import matplotlib.pyplot as plt
import minecraft as mc
import numpy as np

x = np.linspace(0, 2 * np.pi, 100)       # 100 points from 0 to 2 pi
plt.plot(x, np.sin(x), color="tab:blue", linewidth=3)
plt.plot(x, np.cos(x), color="tab:orange", linewidth=3)
plt.title("sin (blue)\nand cos (orange)")   # two lines, so the title fits on the narrow map
plt.grid(True)

mc.plot_map()          # the graph, 128 x 128 pixels, on a map in your inventory
mc.chat("your graph is on a map in your inventory. Place it in an item frame to hang it on a wall.",
        title="Plot Map")
print("The map is in your inventory.")
