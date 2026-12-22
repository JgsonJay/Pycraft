# Development

How to build, run and test PyCraft from a clone of this repository.

## Requirements

- JDK 21
- Python 3.9 or newer with NumPy and Matplotlib, which the tests use:
  `python3 -m pip install numpy scipy matplotlib`

## Build

```bash
./gradlew build
```

This builds the mod and runs every test. The mod is a single small jar at `build/libs/pycraft-1.0.0.jar` (about
200 KB). Put it and Fabric API in your `.minecraft/mods` folder.

## Run in a development client

```bash
./gradlew runClient
```

## Tests

```bash
./gradlew test          # tests of the Python side, run in the computer's own Python, about a minute
./gradlew runGameTest   # in-game tests: a real Minecraft server with stand-in players, about 20 seconds
./gradlew build         # builds the jar and runs both
```

The in-game tests start a real Minecraft server with no window, so they need the Minecraft EULA
(https://aka.ms/MinecraftEULA) to be accepted. Each person accepts it for themselves: create a file named
`local.properties` in the project folder (Git ignores it) containing

```
minecraft.eula=true
```

Without that file `./gradlew build` still runs the in-game tests: the test server does not check the EULA. It
prints "Game tests skipped" anyway, which is not true (found by building a fresh clone, 2026-11-10).

### Screen test

```bash
./gradlew runScreenTest
```

This opens a real Minecraft window for a few seconds, so it needs a screen and is not part of `./gradlew build`.
It sets up the mod's screens at five window sizes, from 320 x 240 to 960 x 540: the Code Block editor, every demo page
on each of its tabs, Image Map's matrix boxes, the Save prompt, the About page and the title screen. On each it checks
that no button or text box goes off the screen or overlaps another, and draws the screen to catch crashes. It also types
in the Save prompt (Enter turns off for a blank name, names are cut to 50 characters, Cancel returns to the editor) and
clicks the About page's GitHub link, which must ask before opening the browser. The report is in
`build/screentest/screen-test-report.txt`, and the window closes by itself. Two known overlaps are left out on purpose:
the title screen's About button over the copyright line in a small window, and the Matrix Quiz's number boxes at
320 x 240 (both the student's choice to leave).

The code is [ScreenTest.java](../src/gametest/java/dev/pycraft/gametest/ScreenTest.java); it only runs when started
with `-Dpycraft.screenTest=true`, which `runScreenTest` sets.

## GitHub Actions

Every push to GitHub runs `./gradlew build` on a clean Linux computer, with Python 3.12, NumPy, SciPy and Matplotlib,
using [.github/workflows/build.yml](../.github/workflows/build.yml). It runs every unit and in-game test (the workflow
accepts the Minecraft EULA for its own runs). The result is on the repository's **Actions** tab, and each run keeps the
jar it built, under **Artifacts**. If a test fails, the run keeps the test reports too.

## Versions

The full list of changes in each version is in [CHANGELOG.md](../CHANGELOG.md).

| Version | What it added |
|---|---|
| 0.1.0 | Proof that Python (with NumPy) runs inside a Fabric mod, with no internet. |
| 0.2.0 | The Code Block and its script editor, with a console, Run and Stop. |
| 0.3.0 | Basic commands that interact with Minecraft: the `minecraft` library (`give`, `announce`, `player_position`, `get`, `set`, `rel`, `isAir`, and `~` for your own position), the Gold Trail block (a Code Block that starts with a prewritten script), and tests that run inside a real Minecraft server. |
| 0.4.0 | Linear algebra basics and real Python: scripts run in the computer's own Python (NumPy, SciPy and Matplotlib work as in any editor), `mc.toArray` and `mc.fromArray`, the Countdown, Pattern and Pattern Flip blocks, the PyCraft creative tab, textures for every block, and fixes. |
| 0.5.0 | Demo pages and in-game help: every demo block opens on a picture with a description, its Python code and an explanation in tabs; tooltips and script notes; an About page on the title screen; 33 concrete and terracotta colours in `toArray` and `fromArray`; `mc.facing` and `mc.blockPosition`. |
| 0.6.0 | Matrix operators and maths in chat: the Pattern Rotate and Pattern Shear blocks, Flip, Rotate and Shear working on the closest pattern in any order (to show that matrix multiplication is not commutative), each operator explaining its maths in coloured chat, `mc.chat`, and a welcome message. |
| 0.7.0 | Scaling and undoing, completing the Pattern demos: the Pattern Scale block (det = 4, 4 times the area, with `np.kron`) and the Pattern Inverse block, which undoes the operators' changes newest first, like a stack, with inverse matrices. |
| 0.8.0 | Graphs and pictures on maps: `mc.plotMap` and the Plot Map block (a Matplotlib graph on a map), the Matrix Quiz block (type matrices in number boxes to shear, rotate and scale a house, with a score), and the Image Map block (a picture of your own on up to 4 x 4 maps: as it is, in gray, sheared, or moved by a 2 x 2 matrix you type). The Pattern operators say in chat when they find no pattern. |
| 0.9.0 | Advancements and a guide: the PyCraft tab on the Advancements screen (Hello, World!, Midas' Touch, Shapeshifter, Construction, Picture Perfect and four secret ones), and a guide in the scoreboard sidebar that walks a new player from finding the Code Block to their first script and Gold Trail. |
| 0.10.0 | The full guide and icons: the scoreboard guide's seven objectives (from the Code Block to every advancement), each with a small icon, and icons beside every block and advancement on the About page. |
| 1.0.0 | The complete mod: a Save... button that keeps a named copy of a block with its code (blocks no longer drop), snake_case library names (`to_array`), new Code Blocks starting with `import minecraft as mc`, the Creative inventory opening on the PyCraft tab, outlined demo-page descriptions, a GitHub link on the About page, fixes, and tests for the editor buttons, Stop, chunk unloading and every screen. |

The library's names were camelCase (`toArray`) until they became snake_case (`to_array`) in 1.0.0.
