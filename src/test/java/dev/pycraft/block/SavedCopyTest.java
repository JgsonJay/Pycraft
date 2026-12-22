package dev.pycraft.block;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class SavedCopyTest {
    @Test
    void aNameIsKeptWithoutSpacesAtEitherEnd() {
        assertEquals(Optional.of("My Gold Trail"), SavedCopy.validName("  My Gold Trail "));
        // a block's own name is allowed, as in an anvil
        assertEquals(Optional.of("Gold Trail"), SavedCopy.validName("Gold Trail"));
    }

    @Test
    void aBlankNameIsRefused() {
        assertEquals(Optional.empty(), SavedCopy.validName(""));
        assertEquals(Optional.empty(), SavedCopy.validName("    "));
    }

    @Test
    void aNameCanBeAsLongAsInAnAnvilButNoLonger() {
        assertEquals(Optional.of("a".repeat(50)), SavedCopy.validName("a".repeat(50)));
        assertEquals(Optional.empty(), SavedCopy.validName("a".repeat(51)));
    }

    @Test
    void colourCodesAreTakenOut() {
        assertEquals(Optional.of("cGold"), SavedCopy.validName("§cGold"));
    }
}
