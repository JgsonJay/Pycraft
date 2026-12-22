package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class JsonTextTest {
    @Test
    void plainTextIsWrappedAsATextComponent() {
        assertEquals("{\"text\":\"Round 1\"}", JsonText.component("Round 1"));
    }

    @Test
    void aColouredComponentNamesItsColour() {
        assertEquals("{\"text\":\"R\",\"color\":\"red\"}", JsonText.component("R", "red"));
    }

    @Test
    void quotesAndBackslashesAreEscaped() {
        assertEquals("{\"text\":\"a\\\"b\\\\c\"}", JsonText.component("a\"b\\c"));
    }

    @Test
    void controlCharactersCannotBreakTheCommandLine() {
        assertEquals("{\"text\":\"a\\nb\\u0007\"}", JsonText.component("a\nb\u0007"));
    }

    @Test
    void unicodeAndSelectorsAreKeptAsLiteralText() {
        assertEquals("{\"text\":\"héllo @a ★\"}", JsonText.component("héllo @a ★"));
    }
}
