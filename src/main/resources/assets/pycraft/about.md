# PyCraft
Write real Python in Minecraft, and watch your code change the world.
GitHub Repository: https://github.com/JgsonJay/Pycraft

## Getting started
- Open a world in Creative mode with cheats on.
- Open your inventory and find the PyCraft tab: every block of the mod is there.
- Place a block, right-click it, and press Run. Press Stop to end a script early.
- Press Save... and type a name to put a copy of the block, with its code, in your inventory. A broken block drops nothing, so save the code you want to keep.

## The blocks
- {pycraft:code_block} Code Block: a script for you to write.
- {pycraft:gold_trail} Gold Trail: turns the ground you walk on into gold.
- {pycraft:countdown} Countdown: counts down from 10 to 0 across your screen.
- {pycraft:pattern} Pattern: builds a red, white and blue square on your right, as a matrix.
- {pycraft:pattern_flip} Pattern Flip: finds the nearest pattern and flips it with the transpose, A.T.
- {pycraft:pattern_rotate} Pattern Rotate: turns the nearest pattern 90 degrees counter-clockwise with a rotation matrix.
- {pycraft:pattern_shear} Pattern Shear: slants the nearest pattern with a shear matrix, so it changes shape.
- {pycraft:pattern_scale} Pattern Scale: makes the nearest pattern twice as wide and twice as tall, 4 times the area (det = 4).
- {pycraft:pattern_inverse} Pattern Inverse: undoes the last change made to the nearest pattern with the inverse matrix; run it again to undo the one before.
- {pycraft:plot_map} Plot Map: draws a graph with Matplotlib and gives it to you on a map; hang it in an item frame to see it.
- {pycraft:matrix_quiz} Matrix Quiz: type the matrices that shear, rotate and scale a house in its boxes; you get a map of each result and a score.
- {pycraft:image_map} Image Map: choose a PNG or JPG of your own; it appears on maps as it is, in gray, sheared, or moved by a matrix you type.

Try Rotate then Shear on one square and Shear then Rotate on another, far apart: the order matters.
Each demo block opens on a picture, with its Python code and an explanation in the other tabs.

Only one script runs at a time: press Stop to end a running script, such as Gold Trail, before you run another.

## Writing your own script
A script of your own starts with import minecraft as mc, then calls functions such as:
- mc.give("apple") gives you an item.
- mc.set(~, ~3, ~, "diamond_block") places a block 3 above you (~ means your position).
- mc.get(~, ~-1, ~) tells you the block under your feet.
- mc.to_array and mc.from_array turn blocks into a NumPy matrix and back.
- mc.plot_map() puts a Matplotlib graph on a map; mc.load_image and mc.image_map do the same for a picture.
NumPy, SciPy and Matplotlib work like in any Python editor.

## Advancements
PyCraft has its own tab on the Advancements screen (press L in a world). Earned so far:
- {pycraft:code_block} Hello, World!: run a script of your own in a Code Block with no errors.
- {pycraft:gold_trail} Midas' Touch: run the Gold Trail block and turn the ground under you into gold.
- {pycraft:pattern_rotate} Shapeshifter: change a pattern with Pattern Flip, Rotate, Shear or Scale.
- {pycraft:matrix_quiz} Construction: shear, rotate and scale the house correctly in the Matrix Quiz.
- {pycraft:image_map} Picture Perfect: turn your own picture gray or shear it on maps with the Image Map.

There are secret advancements too: they stay hidden until you earn them.

## Requirements
Python 3.9 or newer from python.org, installed on this computer. The mod finds it by itself.
