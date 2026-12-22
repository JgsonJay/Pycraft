package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.pycraft.network.ServerNetworking;
import org.junit.jupiter.api.Test;

class ScriptStatusTest {
    @Test
    void anErrorIsShownByItsLastLine() {
        String console = "Traceback (most recent call last):\n  File \"script.py\", line 3, in <module>\n"
                + "NameError: name 'gold' is not defined\n";
        assertEquals("NameError: name 'gold' is not defined", ScriptStatus.firstErrorLine(console));
    }

    @Test
    void aMinecraftRefusalIsShownToo() {
        String console = "hello\nTraceback (most recent call last):\n  File \"script.py\", line 5, in <module>\n"
                + "  File \"<minecraft library>\", line 216, in set_block\n"
                + "MinecraftError: Unknown block type 'minecraft:gold'\n";
        assertEquals("MinecraftError: Unknown block type 'minecraft:gold'", ScriptStatus.firstErrorLine(console));
    }

    @Test
    void ordinaryOutputIsNotAnError() {
        assertNull(ScriptStatus.firstErrorLine("Error count: 0\nall good\n"));
        assertNull(ScriptStatus.firstErrorLine(""));
    }

    @Test
    void stoppingIsToldApartFromFinishing() {
        assertTrue(ScriptStatus.wasStopped("x\nScript stopped.\n"));
        assertTrue(ScriptStatus.wasStopped("Script stopped because its Code Block was removed.\n"));
        assertFalse(ScriptStatus.wasStopped("done\n"));
    }

    @Test
    void aScriptThatPrintedSomethingIsToldApartFromOneThatPrintedNothing() {
        assertTrue(ScriptStatus.printedSomething("No pattern square found within 10 blocks.\n"));
        assertFalse(ScriptStatus.printedSomething(""));
        assertFalse(ScriptStatus.printedSomething("\n  \n"));
        assertFalse(ScriptStatus.printedSomething("Script stopped.\n"));
    }

    @Test
    void aRunRefusedBecauseAnotherScriptIsRunningDidNotStart() {
        // the 2026-11-30 check: the page said "Finished" when Gold Trail was still running and Pattern never started
        assertTrue(ScriptStatus.didNotStart(ServerNetworking.ALREADY_RUNNING));
        assertTrue(ScriptStatus.didNotStart(ServerNetworking.ALREADY_RUNNING + "\n"));
        assertFalse(ScriptStatus.didNotStart("Hello, World!\n"));
        assertFalse(ScriptStatus.didNotStart(""));
    }

    @Test
    void aSingleLineOfOutputCanBeShownOnTheOverviewTab() {
        assertEquals("Choose a picture first: press \"Choose image...\" on the Overview tab.",
                ScriptStatus.onlyLine("Choose a picture first: press \"Choose image...\" on the Overview tab.\n"));
        assertEquals("done", ScriptStatus.onlyLine("\n  done  \nScript stopped.\n"));
        assertNull(ScriptStatus.onlyLine("[[0 11]\n [14 0]]\n"));
        assertNull(ScriptStatus.onlyLine(""));
    }
}
