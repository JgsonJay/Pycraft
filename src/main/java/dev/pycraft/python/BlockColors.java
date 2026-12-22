package dev.pycraft.python;

import java.util.ArrayList;
import java.util.List;

/**
 * Numbers for the solid colour blocks that to_array reads and from_array places: 0 to 15 are concrete and 16 to 31
 * dyed terracotta, each in Minecraft's own colour order (white first, black last), and 32 is plain terracotta.
 */
public final class BlockColors {
    /** The 16 dye colours in Minecraft's order (the order of its DyeColor list). */
    public static final List<String> DYES = List.of("white", "orange", "magenta", "light_blue", "yellow", "lime",
            "pink", "gray", "light_gray", "cyan", "purple", "blue", "brown", "green", "red", "black");

    /** The block id of every colour number, in order: the index is the number. */
    public static final List<String> BLOCK_IDS = blockIds();

    /** The largest colour number (plain terracotta). */
    public static final int MAX = BLOCK_IDS.size() - 1;

    /** The number for anything that is not a colour block, such as air, stone or wool. */
    public static final int NOT_A_COLOUR = -1;

    private BlockColors() {
    }

    private static List<String> blockIds() {
        List<String> ids = new ArrayList<>();
        for (String dye : DYES) {
            ids.add("minecraft:" + dye + "_concrete");
        }
        for (String dye : DYES) {
            ids.add("minecraft:" + dye + "_terracotta");
        }
        ids.add("minecraft:terracotta");
        return List.copyOf(ids);
    }

    /** The block id of a colour number, such as minecraft:red_concrete for 14. */
    public static String blockIdOf(int number) {
        return BLOCK_IDS.get(number);
    }

    /** The colour number of a block id such as {@code minecraft:red_concrete} (14), or {@link #NOT_A_COLOUR}. */
    public static int numberOf(String blockId) {
        return blockId == null ? NOT_A_COLOUR : BLOCK_IDS.indexOf(blockId);
    }
}
