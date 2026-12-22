package dev.pycraft.client;

/**
 * Decides when the Creative inventory opens on the PyCraft tab: only the first time it opens after the game starts,
 * because the tab sits on page 2, where a newcomer would not look. After that, Minecraft keeps whichever tab the
 * player chose until the game is quit.
 */
public final class FirstCreativeTab {
    private boolean switched;

    /** Whether this opening of the Creative inventory should switch to the PyCraft tab; true only once. */
    public boolean shouldSwitch() {
        if (switched) {
            return false;
        }
        switched = true;
        return true;
    }
}
