package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class ResourceNamesTest {
    @Test
    void plainNameGetsTheMinecraftNamespace() {
        assertEquals("minecraft:apple", ResourceNames.toId("apple"));
    }

    @Test
    void capitalsAndSpacesAreFriendly() {
        assertEquals("minecraft:golden_apple", ResourceNames.toId("  Golden Apple "));
    }

    @Test
    void anExplicitNamespaceIsKept() {
        assertEquals("pycraft:code_block", ResourceNames.toId("pycraft:code_block"));
    }

    @Test
    void namesThatCouldAddCommandPartsAreRejected() {
        assertNull(ResourceNames.toId(""));
        assertNull(ResourceNames.toId("apple;kill"));
        assertNull(ResourceNames.toId("apple[count=2]"));
        assertNull(ResourceNames.toId("apple{x:1}"));
        assertNull(ResourceNames.toId("a:b:c"));
    }
}
