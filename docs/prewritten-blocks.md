# Prewritten blocks

A prewritten block is a Code Block that already contains a script. It works exactly like the plain Code
Block (right-click to open the editor, Run, Stop, Save..., Done, Cancel; Save... gives a named copy with its
script; drops nothing when broken; mines like stone). The only difference is where its script starts from.

| Block | Item name | What its script does |
|---|---|---|
| Code Block | `pycraft:code_block` | Starts with only `import minecraft as mc`. Running just that line does not earn Hello, World!. |
| Gold Trail | `pycraft:gold_trail` | Leaves a trail of gold blocks under you while you are not in the air. |
| Countdown | `pycraft:countdown` | Counts down from 10 to 0 with a large banner across your screen, one number a second. |
| Pattern | `pycraft:pattern` | Builds a 5 x 5 concrete square in the ground on your right as you face the block: white diagonal, red below it, blue above it. |
| Pattern Flip | `pycraft:pattern_flip` | Finds the pattern closest to itself in the ground within 10 blocks, reads it with `to_array`, prints `A` and `A.T`, and builds `A.T` (the pattern flipped across its diagonal) with `from_array`, centred where `A` was. |
| Pattern Rotate | `pycraft:pattern_rotate` | Finds the closest pattern the same way and turns it 90 degrees counter-clockwise, seen from above, by multiplying each block's position by the rotation matrix `R = [[0, -1], [1, 0]]`. |
| Pattern Shear | `pycraft:pattern_shear` | Finds the closest pattern the same way and shears it in place by multiplying each block's position by `S = [[1, 1], [0, 1]]`: each row slides east by how far north it is. |
| Pattern Scale | `pycraft:pattern_scale` | Finds the closest pattern the same way and makes it twice as wide and twice as tall around the same centre with `np.kron(A, GROUP)`: each block becomes a 2 x 2 group, 4 times the area (`det(K) = 4` for `K = [[2, 0], [0, 2]]`). |
| Pattern Inverse | `pycraft:pattern_inverse` | Undoes the last change Flip, Rotate, Shear or Scale made to the closest pattern, with the inverse matrix (`np.linalg.inv`); run it again to undo the change before. |
| Plot Map | `pycraft:plot_map` | Draws sin and cos with Matplotlib and gives you the graph on a map (`mc.plot_map()`), to hang in an item frame. |
| Matrix Quiz | `pycraft:matrix_quiz` | A quiz: the player types `S`, `R` and `K` (identity to start) in number boxes on the Overview tab to shear, rotate and scale a house; Run gives a map of the original and each result, and `mc.check_quiz` scores them in chat with hints. |
| Image Map | `pycraft:image_map` | "Choose image..." picks a PNG or JPG from the computer; Run: original, gray and sheared give maps of it as it is, in gray (`image @ C.T`) and sheared (`S @ points[:2]`), and "Type a matrix..." with Run: custom moves it by a 2 x 2 matrix the player types (`mc.transform_image`). |

## Help for new players

- **Tooltips:** hovering any PyCraft block in the creative tab or inventory shows what it does and what to do
  with it (for Pattern Flip: run Pattern first). The text is in `assets/pycraft/lang/en_us.json` under
  `tooltip.pycraft.<name>.what` and `.how`; a test checks that every block has both.
- **A note at the top of each demo script:** what it does in plain English, then "Try changing" with one or two
  edits that need no Python knowledge. A test checks that every demo script starts with one.
- Pattern Flip, Rotate, Shear and Scale work on the **closest pattern**: the group of touching concrete or terracotta blocks
  nearest their own block, in any colours and any shape. So the colour change Pattern suggests still works, and
  each works on what another has already flipped, turned or sheared. Any other concrete near the block counts as
  a pattern too.

## Where the starting script comes from

- The item carries the script, so it is already there when the item comes from the creative inventory
  (the **PyCraft** tab) or from `/give @s pycraft:gold_trail`.
- A block placed by a command (`/setblock`, or `mc.set(~, ~, ~, "gold_trail")`) starts with the script too.
- Once placed, it is an ordinary Code Block: you can edit the script, and the edited script travels with
  the item when you break the block. A player who clears a prewritten block's script keeps it cleared
  (the empty script is stored, so the starting script does not come back).
- A script runs until it ends, you press **Stop** in its block's editor, or its block is removed (broken,
  blown up or replaced), so Gold Trail keeps going until you press Stop or break the Gold Trail block. Only one
  script runs at a time in the whole game.
- **Why it checks the block under you.** Without that check, the first version built a bridge of gold in
  the air when you sprinted off a ledge. The game still counts you as on the ground for a moment after your
  centre passes the edge (your body overlaps the ledge), and the script, which runs far faster than you can
  start falling, put gold under you, which then held you up, so the next pass put more gold ahead. A pause
  alone only makes that less likely, because the script has to be quick enough to cover every block when you
  sprint, and that same speed extends the bridge. Placing nothing over air removes the cause: at the edge
  there is no ground under your centre, so no gold, and you drop. Breaking the block you stand on works
  the same way: nothing refills it.
- **The short pause** (`time.sleep(0.05)`, 50 ms) keeps the loop from asking the game hundreds of times a
  second. A pass takes a few milliseconds, so the trail still has no gaps: a sprinting player crosses a block
  in about 180 ms. You can change the number in the editor to try other values.
- **A known limit:** the block directly under your centre is what is checked, so a trail laid while standing
  on the very edge of a block turns that block gold, not the air next to it.

## Countdown

```python
import minecraft as mc
import time

for i in range(10, -1, -1):
    mc.announce(i)
    time.sleep(1)
```

Run it, press **Done**, and a banner counts 10, 9, 8 ... 0 across your screen, one number a second. Unlike
Gold Trail it ends by itself after about 11 seconds (the script stops after the 0), so there is nothing to
stop. Because the editor is closed with **Done** while it runs, the numbers are not shown in the console;
the console only shows errors and anything printed. `mc.announce(i)` passes a number, which `announce`
shows as text (see [the library](minecraft-library.md)).

## Pattern and Pattern Flip: the transpose demo

A demo of `mc.to_array`, `mc.from_array` and NumPy's transpose, in two steps so that each pattern can be seen on
its own. Both work from where their own block is (`mc.block_position()`), not from where you stand, so you can
move between the two runs.

1. **Pattern** builds a 5 x 5 concrete square in the ground layer under the block, right next to it, on **your
   right as you face the block** when you press Run (`mc.facing()`): facing north it goes east of the block,
   facing east it goes south, and so on. As a matrix `A` (row 0 is the north edge, column 0 the west edge, as in
   `to_array`), the diagonal is white, the part below the diagonal (lower left) red and the part above it (upper
   right) blue. The matrix is laid out by compass direction, so it looks the same from every side.

2. **Pattern Flip** reads the ground layer under itself, up to 10 blocks away in every direction, and takes the
   closest pattern. It prints `A` and `A.T` in the console (-1 where there is no block) and builds `A.T` with its
   centre where `A`'s was. The transpose swaps rows and columns, which flips the square across its diagonal: the
   white diagonal stays, and red and blue change sides. Place Pattern Flip at the same height as Pattern, near the
   square; if it finds no pattern, it says so and changes nothing.

Running Pattern Flip again flips it back, since `(A.T).T` is `A`. Pattern replaces the ground it builds on with
concrete.

## Pattern Rotate: a rotation matrix

**Pattern Rotate** finds the closest pattern the same way as Pattern Flip and turns it a quarter turn
counter-clockwise as seen from above (north up), around its centre. Unlike Pattern Flip, which rearranges the
matrix of colours, it treats the position of each block from the pattern's centre as a vector `v = [east, north]`
and multiplies it by the rotation matrix `R = [[0, -1], [1, 0]]`; `R @ v` is where that block's colour goes. For a
square the result is the same as NumPy's `np.rot90(A)`. Four runs give the original back, since `R` to the fourth
power is the identity. After one quarter turn the white line runs from south-west to north-east and the matrix is
symmetric, so Pattern Flip leaves it looking the same (a symmetric matrix is its own transpose).

## Pattern Shear: a shear matrix, and why the order matters

**Pattern Shear** finds the closest pattern the same way and multiplies each block's position by the shear matrix
`S = [[1, 1], [0, 1]]`: `[east, north]` becomes `[east + north, north]`. Around the pattern's centre, each row
slides east by how far north of the centre it is (west if it is south of it), so Pattern's 5 x 5 square becomes a
slanted shape 9 blocks wide and 5 tall, in the same place, with its white diagonal standing upright. Unlike a
rotation, a shear changes the shape.

When a pattern changes shape, Flip, Rotate and Shear put grass blocks where the old pattern was and the new one is
not, since the mod is mostly used on superflat worlds, whose surface is grass.

To see that the order of operations matters, build two Pattern squares more than 10 blocks apart and run Rotate
then Shear at one and Shear then Rotate at the other. `S @ R` gives a slanted shape 5 rows tall, and `R @ S` the
other slanted shape turned on its side, 9 rows tall: `S @ R` is not `R @ S`.

## Pattern Scale: a scaling matrix and its determinant

**Pattern Scale** finds the closest pattern the same way and works out `np.kron(A, GROUP)`, with `GROUP` a 2 x 2
matrix of ones: the Kronecker product replaces each entry of `A` with a 2 x 2 block of that entry, so each block
of the pattern becomes a 2 x 2 group of its colour. The pattern is built twice as wide and twice as tall around the
same centre: Pattern's 5 x 5 square becomes 10 x 10, from 25 blocks to 100. This is the stretch of the scaling
matrix `K = [[2, 0], [0, 2]]` applied to each position, filled in; multiplying the positions alone would leave gaps
between the blocks. Its determinant, `det(K) = 4`, is how many times the area grows, where Rotate and Shear have
determinant 1 and keep the area.

The operators read only the ground within 10 blocks of their own block, so Pattern Scale refuses a pattern that is
already more than 10 blocks across (it prints a message and changes nothing): the 10 x 10 result can be scaled once
more, to 20 x 20, but not again.

## Pattern Inverse: undoing changes with inverse matrices

Pattern Flip, Rotate, Shear and Scale each note every change they make in `pattern_history.json`, in the folder
scripts run in (`.minecraft/pycraft`): which change, its matrix `M`, the centre it worked around, and every block of
the new pattern in world coordinates. The newest 100 changes are kept.

**Pattern Inverse** finds the closest pattern and the newest change in the history that touched its blocks. If the
pattern is still exactly what that change left, it moves each block's position `v` back to `inv(M) @ v` around the
same centre (for Scale, each group becomes one block again), puts grass where blocks no longer are, and removes the
change from the history. Running it again undoes the change before, back to the Pattern square. Undoing is exact
because `inv(M) @ M = I`; the chat message gives `inv(M)` and `det(inv(M)) = 1 / det(M)`.

If the pattern was rebuilt by Pattern or changed by hand since that change, Pattern Inverse says there is nothing to
undo rather than guess. A change made with a matrix whose determinant is 0 (a student's edit) cannot be undone,
and Pattern Inverse says so. Flip is recorded as the move `F = [[0, -1], [-1, 0]]` of each position, which is what
the transpose does to the blocks; `inv(F) = F`, as flipping twice gives the pattern back.

## Plot Map: a Matplotlib graph inside Minecraft

**Plot Map** is the demo of `mc.plot_map()`: it draws `sin` and `cos` over `np.linspace(0, 2 * np.pi, 100)` with
thick lines, a title and a grid, and puts the graph on a map in the player's inventory, with a chat message saying
to hang it in an item frame. It needs Matplotlib in the Python the mod uses. Before this, putting a picture on a
map (with a server plugin) meant uploading the image by hand; here the script makes it.

## Matrix Quiz: write the matrices yourself

Modelled on a MATH 257 exercise the student did (transforming a cat outline with scale, reflection and rotation
matrices), but with the mod's own operators and its own shape. `house = mc.quiz_shape()` is a 2 x N outline; the
script asks for `S` (shear: `(x, y)` to `(x + y, y)`), `R` (a quarter turn counter-clockwise) and `K` (scale by 2),
each starting as the identity. The plotting is already written: `show(points, title)` draws each result on the same
axes (-11 to 11, with the x and y axes in gray) and gives it on a map, so one Run gives four maps to hang side by
side. `mc.check_quiz(sheared, rotated, scaled)` then scores them in chat, with a hint for each one not right yet.

So that players who do not know Python can take it, its Overview tab has no picture: under the description it
has three groups of number boxes, a 2 x 2 grid in square brackets for each matrix, labelled with what it must do.
Each box takes a whole number, a decimal or a fraction (`1`, `-1`, `0.5`, `1/2`); anything else turns red, and Run
or Done then does nothing but say so on the status line. On Run, Done, or a change of tab, the numbers are written
into the script's lines `S = np.array([[a, b],` / `[c, d]])` (and the same for `R` and `K`), so the Python code tab
always shows what was typed; coming back to the Overview tab reads them from there (`QuizInputs.java`). If those
lines were rewritten on the Python code tab, the boxes are hidden and a line says to edit the matrices there.

## Image Map: your own picture as arrays

Its Overview tab has a **Choose image...** button under the tabs. It opens the computer's own file chooser (LWJGL's
tinyfd, which Minecraft ships), for PNG and JPG files. The picture must be readable by Java's `ImageIO` and at most
20 MB; it is copied into `.minecraft/pycraft/images` under a safe name (letters, digits, `._-`), and the script's
line `IMAGE = ...` is set to it (`ImageChoice.java`), so the script opens it by a short name even if the original
moves. The status line says which picture is chosen, or why one was refused. Because the copy goes to this
computer's scripts folder, it works in singleplayer, where the game and the scripts run on the same computer.

Under it are four Run buttons, **Run: original**, **Run: gray**, **Run: sheared** and **Run: custom** (active once a
picture is chosen). Above the picture, apart from them, is **Type a matrix...**. That button swaps the Overview tab's picture for four
number boxes, the player's own 2 x 2 matrix `M` (and back, as **Back to picture**); the boxes are the Matrix Quiz's
(`QuizInputs`), written into the script's two `M = np.array(...)` lines, and a box that is not a number turns red
and stops Run. Any numbers are allowed: a matrix without full rank shows the picture squashed onto a line or a dot.
Each sets the script's line `SHOW = ...` (`ImageChoice.withShow`) and runs it, so each press gives the maps of one
version only. A picture gets one map per 512 x 512 of its pixels, rounded up, at most 4 each way, and each map is
named with its row and column, such as "Picture (gray): row 1, column 2". The bottom Run button runs whatever `SHOW`
says.

The script loads it with `mc.load_image(IMAGE)` and, as `SHOW` says, gives the maps of: the picture; the picture in gray, each pixel's
`[r, g, b]` times a 3 x 3 matrix `C` whose rows weigh red, green and blue as our eyes do (`image @ C.T`); and the
picture sheared, its pixels as a 5 x N array from `mc.to_points` with positions `S @ points[:2]`. The "Try changing"
note suggests a flip or turn for `S` and a red-blue swap for `C`. Without a chosen picture it prints what to do.

## Demo pages: a picture first, the code one tab away

So that someone who does not know Python can use a demo block, a block with a demo page opens on an **Overview**
tab instead of the code: the block's name, a short description, a picture of what it does, and a line saying what
the script is doing (ready, running, stopped, finished, or the first line of an error). Two more tabs on the right
hold the rest:

- **Python code**: the script editor with its console, exactly as before. Edits made here are what Run runs and
  Done saves, whichever tab is open.
- **How this works**: plain words on how the script and the game work together.

Run, Stop, Done and Cancel are along the bottom on every tab and do the same thing on each. The base Code Block
has no demo page and opens straight on the editor.

Every demo block has a demo page (2026-10-30): **Gold Trail** (a player leaving a gold trail), **Countdown** (its
hourglass in glass colours), **Pattern** (the square itself), **Pattern Flip** (the square with the flip arrows), **Pattern Rotate** (the
square with a counter-clockwise arrow) **Pattern Shear** (the sheared square over an outline of the square),
the last two added 2026-11-01, **Pattern Scale** (the square, an arrow, and the square twice as large), added 2026-11-05, **Pattern Inverse** (the sheared square, an undo arrow, and the square it goes back to), added 2026-11-06, and **Plot Map** (a map of the graph in an item frame on a stone wall), added 2026-11-07. The Matrix Quiz (2026-11-07) has its number boxes instead, and
**Image Map** (2026-11-07) shows its picture with the Choose image... and Run buttons, or four number boxes after Type a matrix....
When an operator cannot run (no pattern within 10 blocks, nothing to undo, a pattern too big to scale), it prints
why and also sends it with `mc.chat`, since the console is on the Python code tab and a player on the Overview tab
or back in the game would not see it.

When a script finishes after printing something (Pattern's matrix, or Pattern Flip's "No pattern found"), the
status line says so and points to the Python code tab, where the console is. To give a new demo block a page:

1. Add its name to `DemoPage.BLOCKS_WITH_PAGES` in `src/main/java/dev/pycraft/client/DemoPage.java`.
2. Add `pycraft.demo.<name>.description` (a sentence or two) and `pycraft.demo.<name>.how` (the explanation; `\n`
   starts a new line) to `assets/pycraft/lang/en_us.json`.
3. Draw its picture in `tools/make_demo_pictures.py` (64 x 36 pixel art) and run
   `python3 tools/make_demo_pictures.py src/main/resources/assets/pycraft/textures/gui/demo`.

`DemoPageTest` checks that every block with a page has both texts and a picture of the right size.

## Adding another prewritten block

1. Write the script as `src/main/resources/pycraft/prewritten/<name>.py`.
2. In `PyCraft.java`, add `public static final CodeBlock <NAME> = registerCodeBlock("<name>",
   PrewrittenScripts.load("<name>"));` next to the others, before `CODE_BLOCK_ENTITY`. It appears in the
   **PyCraft** creative tab automatically, after the blocks registered before it.
3. Copy `gold_trail` in `assets/pycraft/blockstates`, `models/block` and `models/item`, renaming the
   `gold_trail` inside each copy. No loot table is needed: the blocks drop nothing.
4. Add `pycraft:<name>` to `data/minecraft/tags/block/mineable/pickaxe.json`, and the name to
   `assets/pycraft/lang/en_us.json`.
5. Add a test that runs the script against a stand-in game, like the Gold Trail tests in
   `PythonRunnerTest`.

A new block shows Minecraft's missing-texture pattern until its model points at a texture; see [block textures](textures.md). Gold Trail uses the game's gold block texture.
