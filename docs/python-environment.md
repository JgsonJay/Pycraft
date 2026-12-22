# The Python that runs scripts

Since 2026-10-24, each Code Block script runs in **the computer's own Python** (CPython), the same Python you
would use in an editor such as IDLE, VS Code or PyCharm. Anything installed there works in a script exactly as
it does in an editor: NumPy, SciPy, Matplotlib, and any other package.

## What you need

- **Python 3.9 or newer**, from python.org (on the author's Mac: Python 3.13).
- The packages your scripts use, installed in that Python with pip, for example:

  ```bash
  python3 -m pip install numpy scipy matplotlib
  ```

  The `minecraft` library itself needs nothing extra for most functions. The array functions (`mc.to_array`,
  `mc.from_array`, `mc.quiz_shape` and the picture functions) need NumPy, `mc.plot_map` needs Matplotlib, and
  `mc.load_image` needs Pillow, which installing Matplotlib brings along. A function whose package is missing
  raises a `MinecraftError` that says how to install it.

## Which Python is used

The Minecraft launcher does not see the terminal's settings, so a plain `python3` is often not the Python you
installed. The first time a world loads, the mod looks in the usual install places (python.org's, then
Homebrew's, then the system's), takes the first Python 3.9 or newer that starts, and writes its path to
`.minecraft/config/pycraft.properties`:

```
python=/Library/Frameworks/Python.framework/Versions/Current/bin/python3
```

Change that line to use another Python, or delete it to search again. If no Python can be found, or the one in
the file does not start, the Code Block's console says so and what to do.

## How a script runs

- **Each Run starts a new Python process** that runs the script and then ends. Every script starts fresh: no
  variables are left over from the last one.
- **Scripts run in the `.minecraft/pycraft` folder**, so a file a script saves (for example
  `plt.savefig("plot.png")`) appears there.
- **`plt.show()` opens a normal Matplotlib window** (it may appear behind the game), and the script waits until
  it is closed, as in an editor.
- **`print()` and errors** appear in the Code Block's console, live. There is no keyboard input: `input()` ends
  with `EOFError`.
- **Stop ends the process** (and any window it opened), so it always works, even in the middle of a `print`, a
  long calculation or a `time.sleep`. Removing the Code Block a script was started from stops it the same way.
- **Only one script runs at a time**, for the whole game. Pressing Run while one runs says so.
- **The `minecraft` library talks to the game** over a private connection: the mod listens on a port of this
  computer only, and the script's process must first send a one-time code that only the mod gave it, so no other
  program can pose as a script.
- **Speed:** each call that touches the game costs a short wait for the game thread (about 4 ms in the test
  server, under 1 ms in the real game); plain Python runs at full speed. See
  [how fast calls are](threads-and-chunks.md).

## Known limits

- **Python must be installed** on the computer that runs the game. A classmate trying the mod on the author's
  laptop needs nothing extra.
- **A script can do anything your Python can do** on this computer (read and write files, use the network). This
  is fine for your own computer and would need more thought before the mod is shared widely.
- A script that uses a huge amount of memory only ends its own Python process; the game keeps running.

## History: the bundled Python engine (until 2026-10-24)

The mod used to bundle GraalPy 24.2.2, a Python that runs inside Java, so that no Python had to be installed.
It was replaced because SciPy and Matplotlib could not run in it on macOS (no builds of them exist for it there,
and building Matplotlib failed inside its build tools), and because it needed workarounds: `time.sleep(1)` took 2
seconds when given a whole number, stopping a script in the middle of a `print` broke every later `print`, and
Stop during its start-up broke the engine until restart. None of these apply to a normal Python process. The jar
also shrank from about 130 MB to under 100 KB.
