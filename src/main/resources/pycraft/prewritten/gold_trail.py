# Gold Trail: while this runs, the ground you walk on turns into gold. Press Stop to end it.
#
# Try changing (then press Run again):
#   "gold_block" near the bottom to "diamond_block" or "glass" for a different trail.
#   0.05 (seconds between steps) to 0.5 for a trail with gaps.

import minecraft as mc
import time

while True:
    # Where you are, read once, so the check and the gold below use the same block even if you teleport in between.
    x, y, z = mc.player_position()
    # Only solid ground becomes gold. With air under your feet (past a ledge, or after you break the block
    # you stand on) nothing is placed, so you fall instead of walking on a bridge of gold.
    if not mc.is_air() and mc.get(x, y - 1, z) != "minecraft:air":
        mc.set(x, y - 1, z, "gold_block")
    time.sleep(0.05)
