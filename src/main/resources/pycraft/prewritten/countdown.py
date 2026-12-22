# Countdown: shows 10, 9, 8 ... 0 across your screen, one number a second.
#
# Try changing (then press Run again):
#   the 10 in range(10, -1, -1) to 5 for a shorter countdown.
#   time.sleep(1) to time.sleep(0.5) to count twice as fast.

import minecraft as mc
import time

for i in range(10, -1, -1):
    mc.announce(i)
    time.sleep(1)
