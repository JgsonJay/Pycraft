package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class FirstCreativeTabTest {
    @Test
    void onlyTheFirstOpeningAfterTheGameStartsSwitchesToThePyCraftTab() {
        FirstCreativeTab firstTab = new FirstCreativeTab();
        assertTrue(firstTab.shouldSwitch(), "the first opening shows the PyCraft tab");
        // reopening the inventory, or resizing the window (which sets the screen up again), keeps the player's tab
        assertFalse(firstTab.shouldSwitch());
        assertFalse(firstTab.shouldSwitch());
    }
}
