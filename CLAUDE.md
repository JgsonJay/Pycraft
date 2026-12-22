# PyCraft

A Minecraft mod for writing real Python inside the game. This is a personal project. "The author" below is its owner, the person you are working with.

## Project

- **What it is:** the player types a Python script into a Code Block and presses Run, and the script changes the game through the `minecraft` library (for example `mc.give("apple")` or `mc.set(~, ~3, ~, "diamond_block")`). Demo blocks such as Gold Trail start with a prewritten script. The rest show linear algebra on blocks, maps and pictures.
- **Status:** version 1.0.0 (2026-12-06), with every main intended feature. What to build next is the author's choice from **Next** in `PLAN.md`.
- **Platform:** Minecraft Java Edition 1.21.1 with Fabric, played in singleplayer on the author's Mac. It must work offline.
- **Stack:** Java 21, Gradle with Fabric Loom, Yarn mappings, Fabric API, JUnit 5. Exact versions are in `gradle.properties` and `build.gradle`.
- **Python:** scripts run in the computer's own CPython (3.9 or newer), one new process per Run, so NumPy, SciPy and Matplotlib work as in any editor. The script talks to the game over a private local connection.

## Where Things Are

- `src/main/java/dev/pycraft/`: the mod. `python/` runs scripts and implements the library's game side, `client/` has the screens, `block/` the Code Block, `network/` the packets.
- `src/main/resources/pycraft/`: `minecraft_module.py` (the library), `bootstrap.py` (starts each script) and `prewritten/` (the demo scripts).
- `src/test/`: unit tests. `src/gametest/`: in-game tests and the screen test.
- `tools/`: Python scripts that generate the textures and demo pictures.
- `docs/`: reference and design notes. Read the relevant one before changing that area, and update it with the change:
  - `development.md`: build, run, test and version history
  - `minecraft-library.md`: every library function
  - `prewritten-blocks.md`: the demo blocks, and the steps to add one
  - `python-environment.md`: how Python is found and run
  - `threads-and-chunks.md`: threads, render distance and chunks
  - `textures.md`: block textures
- `CHANGELOG.md`: what each version contains.

## Build, Run and Test

The tests need NumPy and Matplotlib in the Python they use: `python3 -m pip install numpy scipy matplotlib`. Set `PYCRAFT_PYTHON` to choose a specific Python.

```bash
./gradlew build          # builds the jar into build/libs/ and runs the unit and in-game tests
./gradlew runClient      # starts the game with the mod
./gradlew test           # unit tests only
./gradlew runGameTest    # in-game tests on a real Minecraft server with no window
./gradlew runScreenTest  # opens the game and checks every screen; needs a display
```

- The in-game tests need the Minecraft EULA accepted through `minecraft.eula=true` in `local.properties`, which Git ignores. Never commit that acceptance in the build file, because it would accept it for everyone who clones the repository.
- After a code change, run the nearest tests, for example `./gradlew test --tests '*PythonRunnerTest*'`. Run the full `./gradlew build` before every commit and whenever several files changed.
- Report Gradle's own exit code and the test counts, not a filtered line.

## Conventions

- **Library functions target `@s`:** every function in the `minecraft` library, now and in future, affects only the player who pressed Run, never `@a` or other players. Use the `TARGET` constant in `MinecraftBridge`.
- **Library import style:** always `import minecraft as mc`, called as `mc.function()`, like `import numpy as np`. Use this in every example, doc and in-game hint.
- **Library names are snake_case** (`to_array`, `plot_map`).
- **Specific functions, not a general `command()`:** add library functions one at a time, as the author asks.
- **A demo block for each major new function,** with a demo page: a picture and short description first, then the code and a plain-English explanation in tabs.
- **The author names each advancement.**
- **Version changes:** update the version where it names the current one, and leave historical statements alone.

## Working With the Author

- **Conversational style:** you do the coding; the author guides direction and reviews results. They can change this at any time by asking.
- **Agree on "done" first:** the author will say what "done" looks like before asking for a change. If they have not, ask before building.
- **Explain new work:** right after something is built for the first time, or before the author says to commit a change, give a short explanation of how it works, so they can understand and evaluate it.
- **Check understanding:** after a series of changes, such as a version update, ask whether the author understands and is aware of all the changes made.

## Keeping PLAN.md

`PLAN.md` is the project's running plan and history, and you keep it. Read it at the start of a session, and update it before committing when something below changes:

- **The App:** what it does, who it is for, and why.
- **Done:** features that work, newest last, dated.
- **Next:** what the author wants to build next, in order.
- **Validation plan:** how the mod is checked, and which checks have not been run.
- **Decisions:** each significant choice, with the author's reason and the alternatives considered.
- **Problems:** bugs that took real effort, their cause and the fix.
- **Feedback:** what people who tried the mod said and did.

Do not invent progress or reasons the author did not give; if a reason is unclear, ask.
