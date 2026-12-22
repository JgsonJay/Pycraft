package dev.pycraft;

import java.util.List;
import java.util.Set;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.PlayerAdvancementTracker;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The mod's advancements, shown on the PyCraft tab of the Advancements screen. Their files are in
 * {@code data/pycraft/advancement}; the game cannot tell by itself when a script succeeded, so the mod grants
 * them here.
 */
public final class PyCraftAdvancements {
    /** Running a script of the player's own in a plain Code Block, with no errors, for the first time. */
    public static final Identifier FIRST_SCRIPT = Identifier.of(PyCraft.MOD_ID, "first_script");

    /** Running the Gold Trail block until it places a gold block. */
    public static final Identifier GOLD_TRAIL = Identifier.of(PyCraft.MOD_ID, "gold_trail");
    /** Secret: changing the Gold Trail block's code so that it places a block that is not gold. */
    public static final Identifier OWN_PATH = Identifier.of(PyCraft.MOD_ID, "own_path");

    /** Changing a pattern with any one of the Pattern operator blocks. */
    public static final Identifier SHAPESHIFTER = Identifier.of(PyCraft.MOD_ID, "shapeshifter");
    /** Secret: changing a pattern with every one of the Pattern operator blocks, each at least once. */
    public static final Identifier MATRIX_MANIAC = Identifier.of(PyCraft.MOD_ID, "matrix_maniac");
    /** Getting every answer of the Matrix Quiz right, in one run of the Matrix Quiz block. */
    public static final Identifier CONSTRUCTION = Identifier.of(PyCraft.MOD_ID, "construction");

    /** Putting a picture of one's own on maps in gray or sheared, with the Image Map block. */
    public static final Identifier IMAGE_TRANSFORM = Identifier.of(PyCraft.MOD_ID, "image_transform");
    /** Secret: putting a picture on maps squashed by a matrix of one's own with rank below 2. */
    public static final Identifier LOW_RANKS = Identifier.of(PyCraft.MOD_ID, "low_ranks");
    /** Secret: putting a picture on maps moved by a full-rank matrix of one's own. */
    public static final Identifier MAP_MANIPULATOR = Identifier.of(PyCraft.MOD_ID, "map_manipulator");
    /** The Image Map's built-in changes, named as the script's line SHOW = "..." names them. */
    public static final Set<String> BUILT_IN_IMAGE_CHANGES = Set.of("gray", "sheared");

    /**
     * The blocks that change a pattern with a matrix. Each is also the name of its criterion in Matrix Maniac,
     * so the game itself remembers, for every player and world, which of them have been used.
     */
    public static final List<String> PATTERN_OPERATORS =
            List.of("pattern_flip", "pattern_rotate", "pattern_shear", "pattern_scale");

    private static final String GOLD_BLOCK = "minecraft:gold_block";
    /** Setting air removes a block, which is not laying a trail of one's own. */
    private static final Set<String> AIR = Set.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air");

    private static final Logger LOGGER = LoggerFactory.getLogger("pycraft");

    private PyCraftAdvancements() {
    }

    /**
     * Whether the script has code the player wrote: a line that is not blank, not only a comment, and not the
     * starter's {@code import minecraft as mc}. Pressing Run on a new Code Block has no errors, but it is not
     * running code of one's own.
     */
    public static boolean hasCode(String script) {
        // the starter's import line is in every new Code Block, so it is not code the player wrote
        String starter = PyCraft.CODE_BLOCK_STARTER.strip();
        return script.lines().map(String::strip)
                .anyMatch(line -> !line.isEmpty() && !line.startsWith("#") && !line.equals(starter));
    }

    /**
     * The advancement that a script from a Gold Trail block earns by placing this block, or null for none.
     *
     * @param blockId the block's full id, such as "minecraft:gold_block"
     */
    public static Identifier forGoldTrailBlock(String blockId) {
        if (blockId.equals(GOLD_BLOCK)) {
            return GOLD_TRAIL;
        }
        return AIR.contains(blockId) ? null : OWN_PATH;
    }

    /**
     * The Matrix Maniac criterion for this block, or null if it is not one of the four Pattern operators
     * (Pattern builds a pattern and Pattern Inverse undoes a change; neither counts).
     */
    public static String patternOperator(Identifier block) {
        boolean operator = block.getNamespace().equals(PyCraft.MOD_ID) && PATTERN_OPERATORS.contains(block.getPath());
        return operator ? block.getPath() : null;
    }

    /** The secret Image Map advancement that a picture moved by a matrix of this rank earns. */
    public static Identifier forCustomMatrixRank(int rank) {
        return rank < 2 ? LOW_RANKS : MAP_MANIPULATOR;
    }

    /** Gives the player one criterion of an advancement; it is earned when it has no criteria left to get. */
    public static void grantCriterion(ServerPlayerEntity player, Identifier advancement, String criterion) {
        AdvancementEntry entry = player.server.getAdvancementLoader().get(advancement);
        if (entry == null) {
            LOGGER.warn("The advancement {} is missing, so it was not given", advancement);
            return;
        }
        player.getAdvancementTracker().grantCriterion(entry, criterion);
    }

    /** Whether the player has earned the advancement. */
    public static boolean has(ServerPlayerEntity player, Identifier advancement) {
        AdvancementEntry entry = player.server.getAdvancementLoader().get(advancement);
        return entry != null && player.getAdvancementTracker().getProgress(entry).isDone();
    }

    /**
     * Whether the player has earned every one of the mod's advancements, the secret ones included. It reads the
     * advancements the game has loaded, so one added to the mod later counts without a change here.
     */
    public static boolean hasEvery(ServerPlayerEntity player) {
        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        return player.server.getAdvancementLoader().getAdvancements().stream()
                .filter(entry -> entry.id().getNamespace().equals(PyCraft.MOD_ID))
                .allMatch(entry -> tracker.getProgress(entry).isDone());
    }

    /** Gives the player the advancement. Does nothing if they already have it, so calling it again is safe. */
    public static void grant(ServerPlayerEntity player, Identifier advancement) {
        AdvancementEntry entry = player.server.getAdvancementLoader().get(advancement);
        if (entry == null) {
            LOGGER.warn("The advancement {} is missing, so it was not given", advancement);
            return;
        }
        PlayerAdvancementTracker tracker = player.getAdvancementTracker();
        for (String criterion : tracker.getProgress(entry).getUnobtainedCriteria()) {
            tracker.grantCriterion(entry, criterion);
        }
    }
}
