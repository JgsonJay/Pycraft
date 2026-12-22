package dev.pycraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class CodeBlockEntityTest {
    @Test
    void scriptWithinTheLimitIsKeptAsIs() {
        assertEquals("print(1)", CodeBlockEntity.limitLength("print(1)"));
    }

    @Test
    void overlongScriptFromDataCommandsIsCutToTheLimit() {
        String huge = "x".repeat(CodeBlockEntity.MAX_SCRIPT_LENGTH + 500);
        assertEquals(CodeBlockEntity.MAX_SCRIPT_LENGTH, CodeBlockEntity.limitLength(huge).length());
    }
}
