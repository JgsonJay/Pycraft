# Changelog

What changed in each version of PyCraft. The day-by-day history, with the reasons behind each choice, is in
[PLAN.md](PLAN.md).

## 1.0.0 (2026-12-06): the complete mod

Every main feature planned for PyCraft is in: real Python in Code Blocks, the `minecraft` library, eleven demo blocks
with demo pages, maps, advancements and the guide. This version adds saving code, Python-style names, fixes and tests.

### Scripts
- **The `minecraft` library uses snake_case**, as Python usually does: `is_air`, `block_position`, `to_array`,
  `from_array`, `plot_map`, `quiz_shape`, `load_image`, `image_map`, `to_points`, `from_points`, `transform_image` and
  `check_quiz` (before: `isAir`, `toArray` and so on). An old name stops a script with an error that gives the new one.
- New Code Blocks start with `import minecraft as mc`; running only that line does not earn Hello, World!.
- Gold Trail no longer places gold in the air after a teleport.

### Saving code
- **Save...** on the editor and every demo page asks for a name and puts a copy of the block, with its code and that
  name, in your inventory. Copies do not stack. Broken blocks drop nothing, in Survival or Creative.

### Screens
- The Creative inventory opens on the PyCraft tab the first time after the game starts.
- Demo-page descriptions are outlined in black, so they can be read over bright blocks.
- A Run refused because another script is running says so on the demo page, and a one-line result is shown there.
- The About page says to stop a running script before running another.
- The About page links to the GitHub repository; the link opens in the browser after Minecraft asks.

### Tests
- In-game tests for the editor's Done, Save... and Run refusing a block that is gone or more than 8 blocks away, for
  Stop, and for a script whose block's chunk unloads while it runs.
- A screen test, `./gradlew runScreenTest`, that checks every PyCraft screen at five window sizes.

## 0.10.0 (2026-11-30): the full guide and icons

### The guide on the scoreboard
- **Four more objectives**, after Gold Trail and Countdown, each finishing like its advancement: experiment with the
  six Pattern blocks (Shapeshifter), place the Matrix Quiz block and enter the correct numbers (Construction), turn
  your own picture gray or shear it with the Image Map (Picture Perfect), and earn every PyCraft advancement,
  including the secret ones. The closing lines follow the last.
- **Icons:** the first line of each objective starts with a small picture, such as the Code Block or Gold Trail's
  gold block.

### About the mod
- Every block and advancement line starts with its icon, as in the PyCraft tab and on the Advancements screen, and
  blank lines in the page leave a gap.

## 0.9.0 (2026-11-26): advancements and a guide

### Advancements
PyCraft has its own tab on the Advancements screen (press L). The secret ones are purple challenges with the game's
challenge sound, hidden until earned; the About page says that secrets exist without naming them.
- **Hello, World!**: run a script of your own in a plain Code Block with no errors (output is not needed; an empty
  script, a stopped script and demo blocks do not count).
- **Midas' Touch**: run the Gold Trail block until it places a gold block under you. A secret one is earned by
  changing its code so the trail lays another block.
- **Shapeshifter**: change a pattern with Pattern Flip, Rotate, Shear or Scale (running one with no pattern nearby
  does not count, and neither do Pattern and Pattern Inverse). A secret one is earned by using all four.
- **Construction**: get every answer right (3/3) in the Matrix Quiz block; 0, 1 or 2 out of 3 earns nothing.
- **Picture Perfect**: put your own picture on maps with the Image Map's Run: gray or Run: sheared. Run: custom
  earns one of two secret advancements instead, depending on the rank of the matrix you type.

### A guide on the scoreboard
- On joining a world, the sidebar on the right shows PYCRAFT and your current objective: open the Creative inventory
  and find the Code Block; place it, right-click it and run `print("Hello, World!")`; experiment with Gold Trail and
  Countdown. Each moves on by itself: the first once the Code Block is in your inventory, the others as their
  advancements (Hello, World!, then Midas' Touch) are earned. Closing lines say when every objective is done, and
  the world remembers how far the guide has got.

### Other
- **About the mod** (title screen) lists the advancements and the map functions, and its last section is called
  Requirements.
- The documentation in `docs/` describes the mod as it is now (the old bundled Python engine is gone from it).

## 0.8.0 (2026-11-14): graphs and pictures on maps

- **Matplotlib graphs on maps:** new library function `mc.plotMap(figure=None)` draws the current Matplotlib
  graph at 128 x 128 pixels in the map's own colours, on a new locked map in your inventory, ready to hang in an
  item frame.
- **Plot Map**, a new demo block: it draws sin and cos and gives you the graph on a map. Own texture and demo page.
- **Matrix Quiz**, a new block: type the matrices `S`, `R` and `K` in number boxes on its first page (no Python
  needed) so they shear, rotate and scale a house; Run gives a map of the original and each result, and chat gives
  the score with hints. New library functions `mc.quizShape()` and `mc.checkQuiz(sheared, rotated, scaled)`; the
  answers stay in the mod.
- **Image Map**, a new block: **Choose image...** picks a PNG or JPG from your computer, and **Run: original**,
  **Run: gray** and **Run: sheared** each show one version on maps: as it is, in gray (colours times a matrix) or
  sheared (positions times a matrix). A picture gets one map per 512 x 512 of its pixels, rounded up, at most 4 each
  way, each map named with its row and column. **Type a matrix...** shows four number boxes for a 2 x 2 matrix of
  your own, and **Run: custom** moves the picture's pixels by it, with its determinant (or its rank, when it squashes
  the picture onto a line or a dot) in chat. New library functions
  `mc.loadImage`, `mc.imageMap`, `mc.toPoints` (a picture as a 5 x N array: x, y, red, green, blue),
  `mc.fromPoints` and `mc.transformImage` (a picture moved by a 2 x 2 matrix, with no gaps).
- **The Pattern operators say in chat when they cannot run**: no pattern within 10 blocks (run Pattern first),
  nothing to undo, or a pattern too big to scale. Before, this was only printed on the Python code tab.
- **Wording corrected** after a first-time-user trial: Matrix Quiz's tooltip (type in the number boxes), Pattern
  Shear's tooltip and description (rows slide east or west), Shear's chat message (says what R is), and the About
  page (a script of your own starts with `import minecraft as mc`).

## 0.7.0 (2026-11-07): scaling and undoing, the Pattern demos complete

- **Pattern Scale**, a new demo block: it makes the closest pattern twice as wide and twice as tall around the same
  centre with `np.kron`, each block becoming a 2 x 2 group, so the area is 4 times larger: the determinant of the
  scaling matrix `K = [[2, 0], [0, 2]]`. It explains this in chat and has its own texture and demo page.
- **Pattern Inverse**, a new demo block: it undoes the last change Flip, Rotate, Shear or Scale made to the closest
  pattern with the inverse matrix, and run again undoes the change before. The operators note their changes in
  `pattern_history.json` for it. It explains `inv(M) @ M = I` in chat and has its own texture and demo page.

## 0.6.0 (2026-11-05): matrix operators and maths in chat

### Demo blocks
- **Pattern Rotate**, a new demo block: it finds the Pattern square and turns it 90 degrees counter-clockwise, as
  seen from above, by multiplying each block's position by the rotation matrix `R = [[0, -1], [1, 0]]`. It has its
  own texture (a counter-clockwise arrow) and demo page.
- **Pattern Shear**, a new demo block: it shears the pattern in place with `S = [[1, 1], [0, 1]]`, so each row slides
  east by how far north it is and the square becomes a slanted shape 9 blocks wide. Own texture and demo page.
- **Pattern Flip, Rotate and Shear work on the closest pattern**, in any shape, so they can be combined in any
  order: Shear then Rotate gives a different shape from Rotate then Shear. Where a pattern changes shape, the
  blocks it leaves become grass, the surface of a superflat world.

### Maths in chat
- **Pattern Flip, Rotate and Shear explain their maths in chat** after they run: the matrix used, its determinant
  and one property (the transpose undone by itself, four turns giving the identity, shear then rotate not equal to
  rotate then shear), with the block's name in gold, matrix names in red and numbers in blue.
- **New library function `mc.chat(text, title=None, highlight=None)`**: a chat message that only you see,
  optionally with a gold title, and with the names you list in red and the numbers in blue.
- **A welcome message in chat** each time you join a world, saying where to find the PyCraft blocks.

## 0.5.0 (2026-11-01): demo pages and in-game help

### Easier to use without Python
- **Every demo block opens on a picture** (Gold Trail, Countdown, Pattern, Pattern Flip). Its screen has three
  tabs: **Overview** (a picture of what the block does, a short description and a line saying what the script is
  doing), **Python code** (the editor as before) and **How this works** (plain words on how the script and the game
  work together). Run, Stop, Done and Cancel are on every tab. Someone who does not know Python can use it without
  seeing code.
- **In-game help:** every PyCraft block has a tooltip saying what it does and what to do, and each demo script
  starts with a plain-English note and edits to try.
- **About the mod:** a button on Minecraft's title screen opens a short README-like page about PyCraft.

### Library changes
- **`mc.toArray` and `mc.fromArray` use concrete and terracotta instead of wool**, for 33 colours instead of 16:
  concrete 0 to 15 (the numbers wool had, white ... black), dyed terracotta 16 to 31, plain terracotta 32. Wool now
  reads as -1.
- **`mc.facing()`** gives the compass direction you face, and **`mc.blockPosition()`** the position of the Code
  Block running the script.

### Demo blocks
- **Pattern** builds its square in concrete, next to its block, on your right as you face it.
- **Pattern Flip** finds the square by itself within 10 blocks, in any colours, so you can move between runs.

## 0.4.0 (2026-10-24): linear algebra basics, real Python

### Scripts run in the computer's own Python
- Each Run now starts the computer's own Python (CPython 3.9 or newer, from python.org) instead of the Python
  engine bundled in the mod (GraalPy). Every installed library works as in any editor: **NumPy, SciPy and
  Matplotlib** included (tested with Python 3.13.0, NumPy 2.5.2, SciPy 1.18.1, Matplotlib 3.11.2).
- The Python is found automatically and kept in `.minecraft/config/pycraft.properties`, where it can be changed.
  Scripts run in `.minecraft/pycraft`, so files they save (such as a plot) appear there. `plt.show()` opens a
  normal Matplotlib window.
- The `minecraft` library is unchanged for scripts. It now reaches the game over a private connection on this
  computer, protected by a one-time code for each run.
- The mod's jar shrank from about 130 MB to under 100 KB, and plain Python loops run about 70 times faster.
- Removed with the bundled engine: the workaround that made `time.sleep(1)` take one second (the engine made it
  take two) and the special console stream; neither is needed in a normal Python.

### New library functions
- **`mc.toArray(x1, y1, z1, x2, y2, z2)`** reads a flat rectangle of blocks (both corners at the same height, up
  to 128 x 128) as a NumPy array of wool colour numbers (white 0 ... black 15, anything else -1), with `A[0, 0]`
  at the north-west corner.
- **`mc.fromArray(A, x, y, z)`** writes such an array back as wool from the north-west corner; -1 leaves a block
  as it is. Every position is checked first, so nothing is placed if any part cannot be.
- **`mc.announce`** now also accepts numbers and shows them as text, like `print`.

### New blocks
- **Countdown**: counts 10 down to 0 with a large banner, one number a second. Texture: a green hourglass.
- **Pattern** and **Pattern Flip**: the transpose demo. Pattern builds a 5 x 5 wool square (white diagonal, red
  below, blue above) beside the player; Pattern Flip reads it with `toArray`, prints `A` and `A.T`, and builds
  `A.T` with `fromArray`. Textures: the matrix in miniature, and two arrows chasing round a circle.
- A **PyCraft creative tab** holds all of the mod's blocks (no longer in Functional Blocks); later blocks join it
  automatically.

### Textures
- **Code Block**: the 2x2 identity matrix, `[1 0]` over `[0 1]`, in Minecraft's own font, green on black.
- **Gold Trail**: the game's gold block texture.
- Countdown, Pattern and Pattern Flip as above. All of the mod's textures are made by scripts in `tools/`.

### Fixes
- A script now **stops when the Code Block it was started from is removed** (broken, blown up or replaced).
- **Gold Trail no longer builds a bridge of gold** when running off a ledge: it only turns solid ground to gold.
- Stopping a script in the middle of a `print` no longer breaks `print` for later scripts, and a script that filled
  the console still shows "Script stopped." (fixed in the bundled engine, and not possible in the new one).
- Stop while Python was still starting no longer breaks the engine until the game is restarted.
- Calls that use `~` (such as `mc.set(~, ~-1, ~, ...)`) make one round trip to the game instead of two, about twice
  as fast.

### Tests
- In-game tests that run the mod inside a real Minecraft server (`./gradlew runGameTest`): 30 of them, from the
  library functions to the demo blocks on real wool. Each person who runs them accepts the Minecraft EULA in
  `local.properties`.
- 91 tests of the Python side, run in the computer's own Python.

## 0.3.0 (2026-10-21): basic commands

The `minecraft` library (`import minecraft as mc`): `give` (with a count up to 64), `announce`,
`player_position`, `get`, `set`, `rel`, `isAir`, and `~` for the player's own position, written without quotes and
usable in loops (`~i`). The Gold Trail block, the first block with a prewritten script. `mc.set` and
`mc.announce` run without chat messages.

## 0.2.0 (2026-10-15): the Code Block

The Code Block and its script editor, with a separate console, Run, Stop, Done and Cancel. The block keeps its
script when broken and placed again, and mines like stone.

## 0.1.0 (2026-10-09): Python in Minecraft

A Fabric mod for Minecraft 1.21.1 that runs Python (with NumPy) inside the game, with no internet needed.
