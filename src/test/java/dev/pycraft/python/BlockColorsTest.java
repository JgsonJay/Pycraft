package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class BlockColorsTest {
    @Test
    void concreteIsNumberedInMinecraftsOrderFromWhiteToBlack() {
        assertEquals(0, BlockColors.numberOf("minecraft:white_concrete"));
        assertEquals(1, BlockColors.numberOf("minecraft:orange_concrete"));
        assertEquals(3, BlockColors.numberOf("minecraft:light_blue_concrete"));
        assertEquals(11, BlockColors.numberOf("minecraft:blue_concrete"));
        assertEquals(14, BlockColors.numberOf("minecraft:red_concrete"));
        assertEquals(15, BlockColors.numberOf("minecraft:black_concrete"));
    }

    @Test
    void dyedTerracottaFollowsConcreteAndPlainTerracottaIsLast() {
        assertEquals(16, BlockColors.numberOf("minecraft:white_terracotta"));
        assertEquals(30, BlockColors.numberOf("minecraft:red_terracotta"));
        assertEquals(31, BlockColors.numberOf("minecraft:black_terracotta"));
        assertEquals(32, BlockColors.numberOf("minecraft:terracotta"));
        assertEquals(32, BlockColors.MAX);
    }

    @Test
    void numbersAndBlockIdsGoBothWays() {
        for (int number = 0; number <= BlockColors.MAX; number++) {
            assertEquals(number, BlockColors.numberOf(BlockColors.blockIdOf(number)));
        }
    }

    @Test
    void anythingThatIsNotConcreteOrTerracottaIsMinusOne() {
        assertEquals(-1, BlockColors.numberOf("minecraft:air"));
        assertEquals(-1, BlockColors.numberOf("minecraft:stone"));
        assertEquals(-1, BlockColors.numberOf("minecraft:red_wool"));
        assertEquals(-1, BlockColors.numberOf("minecraft:red_concrete_powder"));
        assertEquals(-1, BlockColors.numberOf("minecraft:red_glazed_terracotta"));
        assertEquals(-1, BlockColors.numberOf("othermod:red_concrete"));
        assertEquals(-1, BlockColors.numberOf(null));
    }
}
