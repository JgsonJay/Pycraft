package dev.pycraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class PrewrittenScriptsTest {
    @Test
    void goldTrailScriptIsTheRequestedCodeInValidPython() {
        String script = code(PrewrittenScripts.load("gold_trail"));
        assertEquals("import minecraft as mc\nimport time\n\nwhile True:\n"
                + "    # Where you are, read once, so the check and the gold below use the same block even if you teleport in between.\n"
                + "    x, y, z = mc.player_position()\n"
                + "    # Only solid ground becomes gold. With air under your feet (past a ledge, or after you break the block\n"
                + "    # you stand on) nothing is placed, so you fall instead of walking on a bridge of gold.\n"
                + "    if not mc.is_air() and mc.get(x, y - 1, z) != \"minecraft:air\":\n"
                + "        mc.set(x, y - 1, z, \"gold_block\")\n"
                + "    time.sleep(0.05)\n", script);
        assertTrue(!script.contains("!mc"), "! is not Python; the script must use not");
    }

    @Test
    void aMissingScriptStopsStartupWithAClearMessage() {
        IllegalStateException problem = assertThrows(IllegalStateException.class,
                () -> PrewrittenScripts.load("no_such_script"));
        assertTrue(problem.getMessage().contains("no_such_script.py"), problem.getMessage());
    }

    @Test
    void countdownScriptIsTheRequestedCodeWithFourSpaceIndentation() {
        assertEquals("import minecraft as mc\nimport time\n\nfor i in range(10, -1, -1):\n"
                + "    mc.announce(i)\n    time.sleep(1)\n", code(PrewrittenScripts.load("countdown")));
    }

    @Test
    void everyDemoScriptStartsWithANoteSayingWhatItDoesAndWhatToChange() {
        // every demo block and its name as the game shows it, in the order of the PyCraft tab
        java.util.Map<String, String> names = new java.util.LinkedHashMap<>();
        for (String block : dev.pycraft.client.DemoPage.BLOCKS_WITH_PAGES) {
            names.put(block, java.util.Arrays.stream(block.split("_"))
                    .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1))
                    .collect(java.util.stream.Collectors.joining(" ")));
        }
        for (var demo : names.entrySet()) {
            String script = PrewrittenScripts.load(demo.getKey());
            assertTrue(script.startsWith("# " + demo.getValue() + ": "), demo.getKey());
            String note = script.substring(0, script.indexOf("\n\n"));
            assertTrue(note.contains("# Try changing"), demo.getKey() + " has no suggestions:\n" + note);
            assertTrue(note.lines().allMatch(line -> line.startsWith("#")), demo.getKey() + "'s note is all comments");
        }
    }

    /** The script after its opening note (the comment lines up to the first blank line). */
    private static String code(String script) {
        return script.substring(script.indexOf("\n\n") + 2);
    }
}
