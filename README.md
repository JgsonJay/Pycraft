# PyCraft

PyCraft is a Minecraft mod that lets you write real Python inside the game: type a script into a Code Block, press
Run, and it changes the world around you. It is for people learning Python who want to see their code do something,
and for anyone curious about what matrices look like when they move blocks and pictures.

![Four PyCraft blocks on grass: Pattern, Image Map, Matrix Quiz and Pattern Rotate, with the in-game guide on the right](docs/images/pycraft-blocks.png)

```python
import minecraft as mc

mc.give("apple")
for i in range(5):
    mc.set(~, ~i + 1, ~, "gold_block")   # a gold column above you; ~ is your position
```

If you would rather not start from scratch, 11 demo blocks come with a finished script and an explanation. They
include a trail of gold behind you, patterns you flip, rotate and shear with matrices, a graph on a map, and your own
picture on maps.

## Try it

There is no ready-made download yet, so you build the mod file yourself first (see below). You need Minecraft Java
Edition 1.21.1.

1. Install [Fabric Loader](https://fabricmc.net/use/installer/) 0.19.3 or newer for Minecraft 1.21.1.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) 0.116.17+1.21.1 and the PyCraft jar in your
   `.minecraft/mods` folder.
3. Install [Python 3.9 or newer](https://www.python.org/downloads/) and the packages the demo blocks use:

   ```bash
   python3 -m pip install numpy scipy matplotlib
   ```

4. Open a Creative world with cheats on and press E. The inventory opens on the PyCraft tab.
5. Place a block, right-click it and press Run. A guide at the side of the screen suggests what to do next.

PyCraft has been played only in singleplayer on a Mac. Scripts can do anything Python can do on your computer, so run
only code you trust.

## Run it from the code

You need JDK 21, and Python with the packages above. In the project folder:

```bash
./gradlew runClient   # starts Minecraft with the mod
./gradlew build       # runs the tests and builds build/libs/pycraft-1.0.0.jar
```

[Development](docs/development.md) covers the tests in more detail.

## Built with

- Java 21 and [Fabric](https://fabricmc.net/), with Gradle
- Python, with NumPy, SciPy and Matplotlib available to scripts
- JUnit and Minecraft's own game tests

I built PyCraft by directing [Claude Code](https://claude.com/claude-code): I decided what to make, tried it in the
game and asked for changes, and Claude wrote the code.

## More

- [Every function in the `minecraft` library](docs/minecraft-library.md)
- [What each demo block does](docs/prewritten-blocks.md)
- [What changed in each version](CHANGELOG.md)
