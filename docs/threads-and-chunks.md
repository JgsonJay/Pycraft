# How scripts, threads, render distance and chunks interact

Short version: **a running script is not attached to its Code Block, to any chunk, or to the
player's screen.** Pressing Run copies the script text to a new Python process, started by a shared
worker thread. From then on the script depends on nothing in the world. Render distance and chunk loading
cannot pause, move or stop it. Only Stop, finishing, removing the Code Block it was started from, or closing
the world ends it.

Things below marked **(verified)** were checked in Minecraft 1.21.1's own code. Things marked
**(not yet tested in game)** are reasoning from that code.

## Three ideas that are easy to mix up

| Term | Where it lives | What it controls |
|---|---|---|
| Render distance | Client only | Which chunks your screen draws. The server does not care. |
| Loaded chunk | Server | Chunks held in memory. A block entity only exists in a loaded chunk. |
| Simulation distance | Server | Which loaded chunks tick (blocks, mobs, redstone). |

Singleplayer runs a server inside the game, so both sides exist in one process.

## The threads

| Thread | Job | Touches the world? |
|---|---|---|
| Render thread (client) | Draws the editor screen, handles clicks and typing | No |
| Server thread | Ticks the world, runs packet handlers (Run, Save, Stop), opens the editor | **Yes, the only one** |
| `pycraft-python` | Starts each script's Python process and answers its `minecraft` library requests, one script at a time | **No** |
| `pycraft-output-reader` | Reads what the script's process prints | No |
| `pycraft-output` | Sends output updates at most every 100 ms | No |

The script itself runs in its own Python process, outside the game. The Python thread hands every request
that touches the world to the server thread with `server.execute(...)`, and output packets are also sent from
the server thread.

## What happens in each situation (current mod)

**The Code Block is outside the player's rendered chunks, but still loaded.** Nothing changes. The
block's only job was to supply the script text at the moment Run was pressed.

**The block's chunk unloads while its script runs** (the player flew or walked away, or the
chunk was dropped). The script keeps running. It holds a copy of the text, not the block. When it
finishes, the output packet is still sent. If the editor is not open, the client ignores it. (Tested in
game since 2026-12-06: a script started from a block in a forced chunk keeps running after the chunk is released;
reading its own block's position then raises "The position ... is not loaded", the script is not stopped as if
its block were removed, and the chunk is not loaded again.)

**The block is removed while its script runs** (broken, blown up, replaced with `/setblock` or by a script).
The script stops by itself, and its console reads "Script stopped because its Code Block was removed." (since
2026-10-24). Only the block it was started from counts: removing any other Code Block leaves it running.
Unloading the chunk does not remove the block, so it does not stop the script.

**The player closes the editor, or the screen is closed by death or a dimension change, while a
script runs.** The script keeps running and its output is discarded. Reopening the editor shows an
empty console, and does not show the earlier output. **Known limitation.** Run answers "Another
script is already running. Press Stop first.", and Stop is always enabled for this reason.

**Stop is pressed (or the block removed) while Python is still starting.** The script is skipped and its
console says it was stopped. Start-up itself is never interrupted, so the next script works normally. (Before
2026-10-24 the stop interrupted the start-up instead: the script then ran unstopped and the `minecraft` library
was missing until the game restarted.)

**The player leaves the world or quits the game.** The server's stopping event stops the script by
ending its Python process, so it does not keep running in the background. (Tested for stopping; the quit-the-world
path itself is not yet tested in game.)

**Run or Save is sent for a block that is far away or gone.** The server checks the player is within
8 blocks **before** it looks up the block. This matters: `World.getBlockEntity` goes through
`getChunk(x, z)`, which loads the chunk if it is not loaded **(verified)**. Checking the distance
first means a forged packet cannot make the server load an arbitrary chunk. If the check fails,
Run shows "This Code Block is gone or too far away, so the script was not run."

**Server lag (low TPS).** Packet handlers run on the server thread, so Run, Save and Stop wait their
turn and output reaches the screen late. The script itself runs on its own thread and is not
slowed by a laggy tick. **Client lag (low FPS)** only slows the screen.

## Rules the `minecraft` library follows

These follow from how Minecraft's code behaves **(verified)**. A general `command(...)` function was planned at
first; the library has specific functions instead (2026-10-15), and they all keep to these rules:

1. **Never touch the world from the Python thread.** `World.getBlockEntity` returns `null`
   silently when called off the server thread, so a mistake would look like "nothing there", not an
   error.
2. **Never wait forever for the server thread.** `ServerChunkManager.getChunk` called off the server
   thread blocks until the server thread answers. If the server is lagging or stopping, an unbounded
   wait would freeze the script, and could freeze shutdown. Every library call submits its work with
   `server.execute` and waits at most 10 seconds, then raises `MinecraftError`; closing the world ends
   the script's process, so nothing is left waiting.
3. **Commands refuse unloaded or out-of-world positions.** The position argument checks
   `isChunkLoaded` first ("That position is not loaded"), then `isInBuildLimit` ("That position is out
   of this world!"). So `/setblock` far from the player fails with an error. The library returns
   that error to the script as a `MinecraftError` rather than hiding it, so the console shows it.
4. **The world border is not checked by that code path.** How each function behaves near the border
   has not been tested in game yet, so it should not be assumed.
5. **Commands run with the player's permission level**, not as an operator.

## How fast calls are (measured)

Measured in a real Minecraft server ticking at the normal 20 a second (the in-game test
`measureHowLongEachLibraryCallTakes` prints these every time the tests run):

| Call | Time |
|---|---|
| One plain Python loop pass (`for i in range(...): pass`) | 0.00001 ms (0.0007 ms with the bundled engine used until 2026-10-24) |
| A Java thread asking the server thread one question, no Python involved | about 3.6 ms |
| `mc.is_air()`, `mc.player_position()`, `mc.get(x, y, z)`, `mc.set(x, y, z, ...)` | about 4 to 5 ms |
| `mc.get(~, ~-1, ~)` and `mc.set(~, ~-1, ~, ...)` | about 4.5 to 5 ms (before 2026-10-21: 7.5 to 12 ms) |
| One pass of the Gold Trail loop | about 9.5 ms (before: 12 to 16 ms) |

- **Every call that touches the game costs one round trip of about 4 ms**, because the script runs on
  its own thread and must wait for the server thread. Python and the connection to it add almost nothing.
  The wait is the game thread's wake-up time, which a mod cannot make shorter, so speed comes from making
  *fewer* round trips.
- **A `~` costs no extra trip.** The player's position is added on the server thread in the same step as the
  action (for `mc.set`, Minecraft's own `~` in the command does it; for `mc.get`, the server works out the
  block and reads it in one step). Before 2026-10-21 the script first asked for the position, then acted.
- **In the real game it is faster.** The headless test server wakes up more slowly than the game. In the
  student's own game, a loop of 200 `mc.set(~, ...)` calls took 0.12 seconds, about 0.6 ms a call. The table
  above is therefore a worst case, and it is the number that guards against slowing things down.
- **What this means for scripts:** at least about 200 calls a second in the test server, and about 1,600 in the real game, so a loop of 1,000
  `mc.set` calls takes well under a second there. Gold Trail makes far more passes a second than the 6 or so a
  sprinting player needs.
- **Not done:** `mc.set` still waits for the game's answer before the script continues, so errors show on the
  right line. Letting it carry on without waiting would make big loops much faster, but an error would then
  appear later, on a different line.

## Other limits worth knowing

- One script runs at a time, game-wide.
- Each script is its own Python process, so one that uses a huge amount of memory only ends itself; the game
  keeps running.
