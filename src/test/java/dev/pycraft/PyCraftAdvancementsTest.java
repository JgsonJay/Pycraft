package dev.pycraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

class PyCraftAdvancementsTest {
    private static final Path RESOURCES = Path.of("src/main/resources");
    private static final Path ADVANCEMENTS = RESOURCES.resolve("data/pycraft/advancement");

    @Test
    void anEmptyOrCommentOnlyScriptIsNotCode() {
        assertFalse(PyCraftAdvancements.hasCode(""));
        assertFalse(PyCraftAdvancements.hasCode("\n   \n\t\n"));
        assertFalse(PyCraftAdvancements.hasCode("# my first script\n\n   # nothing yet\n"));
        // a new Code Block's starter line, run unchanged, is not code of the player's own
        assertFalse(PyCraftAdvancements.hasCode(PyCraft.CODE_BLOCK_STARTER));
        assertFalse(PyCraftAdvancements.hasCode("  import minecraft as mc  \n\n# to do\n"));
    }

    @Test
    void anyLineForPythonToRunIsCode() {
        assertTrue(PyCraftAdvancements.hasCode("x = 1"));
        assertTrue(PyCraftAdvancements.hasCode("# say hello\nprint('hello')  # to the console\n"));
        assertTrue(PyCraftAdvancements.hasCode("\n\n    import numpy as np\n"));
        assertTrue(PyCraftAdvancements.hasCode(PyCraft.CODE_BLOCK_STARTER + "mc.give(\"apple\")\n"));
    }

    @Test
    void everyAdvancementHasItsWordsAndAnIconThatExists() throws IOException {
        JsonObject lang = JsonParser.parseString(
                Files.readString(RESOURCES.resolve("assets/pycraft/lang/en_us.json"))).getAsJsonObject();
        List<Path> files;
        try (Stream<Path> found = Files.list(ADVANCEMENTS)) {
            files = found.toList();
        }
        assertTrue(files.stream().anyMatch(file -> file.endsWith("first_script.json")));
        for (Path file : files) {
            JsonObject display = JsonParser.parseString(Files.readString(file)).getAsJsonObject()
                    .getAsJsonObject("display");
            for (String part : List.of("title", "description")) {
                String key = display.getAsJsonObject(part).get("translate").getAsString();
                assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), key + " is missing");
            }
            String icon = display.getAsJsonObject("icon").get("id").getAsString();
            // an icon from the game itself (minecraft:...) is checked by the in-game tests, which load the files
            if (icon.startsWith("pycraft:")) {
                assertTrue(Files.exists(RESOURCES.resolve("assets/pycraft/models/item/" + icon.substring(8) + ".json")),
                        icon + " is not one of the mod's items");
            } else {
                assertTrue(icon.startsWith("minecraft:"), icon);
            }
        }
    }

    @Test
    void theEarnedAdvancementsAreOrdinaryGreenOnesOnThePyCraftTab() throws IOException {
        for (var id : List.of(PyCraftAdvancements.FIRST_SCRIPT, PyCraftAdvancements.GOLD_TRAIL,
                PyCraftAdvancements.SHAPESHIFTER, PyCraftAdvancements.CONSTRUCTION, PyCraftAdvancements.IMAGE_TRANSFORM)) {
            JsonObject advancement = JsonParser.parseString(
                    Files.readString(ADVANCEMENTS.resolve(id.getPath() + ".json"))).getAsJsonObject();
            assertEquals("pycraft", id.getNamespace());
            assertEquals("pycraft:root", advancement.get("parent").getAsString());
            // "task" is the ordinary kind, named in green in chat; "challenge" would be purple
            assertEquals("task", advancement.getAsJsonObject("display").get("frame").getAsString());
        }
    }

    @Test
    void theSecretAdvancementsAreHiddenPurpleChallengesAfterTheirOrdinaryOnes() throws IOException {
        Map<Identifier, Identifier> secrets = Map.of(
                PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.GOLD_TRAIL,
                PyCraftAdvancements.MATRIX_MANIAC, PyCraftAdvancements.SHAPESHIFTER,
                PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.IMAGE_TRANSFORM,
                PyCraftAdvancements.MAP_MANIPULATOR, PyCraftAdvancements.IMAGE_TRANSFORM);
        for (var secret : secrets.entrySet()) {
            JsonObject advancement = JsonParser.parseString(Files.readString(
                    ADVANCEMENTS.resolve(secret.getKey().getPath() + ".json"))).getAsJsonObject();
            JsonObject display = advancement.getAsJsonObject("display");
            // "challenge" is named in purple in chat and plays the game's challenge sound with its toast
            assertEquals("challenge", display.get("frame").getAsString());
            assertTrue(display.get("hidden").getAsBoolean(), "a secret is not shown before it is earned");
            assertEquals(secret.getValue().toString(), advancement.get("parent").getAsString());
        }
    }

    @Test
    void matrixManiacNeedsEachOfTheFourOperatorsOnce() throws IOException {
        JsonObject advancement = JsonParser.parseString(Files.readString(
                ADVANCEMENTS.resolve("matrix_maniac.json"))).getAsJsonObject();
        assertEquals(Set.copyOf(PyCraftAdvancements.PATTERN_OPERATORS), advancement.getAsJsonObject("criteria").keySet());
        assertEquals(4, PyCraftAdvancements.PATTERN_OPERATORS.size());
        // without a "requirements" list the game asks for every criterion, which is what "all four" means
        assertFalse(advancement.has("requirements"));
    }

    @Test
    void onlyTheFourBlocksThatChangeAPatternAreOperators() {
        for (String operator : List.of("pattern_flip", "pattern_rotate", "pattern_shear", "pattern_scale")) {
            assertEquals(operator, PyCraftAdvancements.patternOperator(Identifier.of("pycraft", operator)));
        }
        for (String other : List.of("pattern", "pattern_inverse", "gold_trail", "code_block", "matrix_quiz")) {
            assertEquals(null, PyCraftAdvancements.patternOperator(Identifier.of("pycraft", other)), other);
        }
        assertEquals(null, PyCraftAdvancements.patternOperator(Identifier.of("minecraft", "pattern_flip")));
    }

    /** The mod knows an operator changed a pattern because its script then builds the result with from_array. */
    @Test
    void everyOperatorScriptBuildsItsResultWithFromArray() throws IOException {
        for (String operator : PyCraftAdvancements.PATTERN_OPERATORS) {
            String script = Files.readString(RESOURCES.resolve("pycraft/prewritten/" + operator + ".py"));
            assertTrue(script.contains("mc.from_array("), operator);
        }
    }

    @Test
    void aGoldTrailEarnsMidasTouchForGoldAndTheSecretForAnyOtherBlock() {
        assertEquals(PyCraftAdvancements.GOLD_TRAIL, PyCraftAdvancements.forGoldTrailBlock("minecraft:gold_block"));
        assertEquals(PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.forGoldTrailBlock("minecraft:diamond_block"));
        assertEquals(PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.forGoldTrailBlock("minecraft:glass"));
        assertEquals(PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.forGoldTrailBlock("minecraft:raw_gold_block"));
        assertEquals(PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.forGoldTrailBlock("pycraft:code_block"));
    }

    @Test
    void aMatrixWithRankBelowTwoEarnsLowRanksAndAFullRankOneMapManipulator() {
        assertEquals(PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.forCustomMatrixRank(0));
        assertEquals(PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.forCustomMatrixRank(1));
        assertEquals(PyCraftAdvancements.MAP_MANIPULATOR, PyCraftAdvancements.forCustomMatrixRank(2));
    }

    /** Gray and sheared earn the ordinary one; the original is no change, and custom earns a secret instead. */
    @Test
    void onlyGrayAndShearedAreTheBuiltInChanges() {
        assertEquals(Set.of("gray", "sheared"), PyCraftAdvancements.BUILT_IN_IMAGE_CHANGES);
    }

    @Test
    void removingBlocksWithAirEarnsNothing() {
        for (String air : List.of("minecraft:air", "minecraft:cave_air", "minecraft:void_air")) {
            assertEquals(null, PyCraftAdvancements.forGoldTrailBlock(air), air);
        }
    }

    @Test
    void theGoldTrailAdvancementHasTheStudentsName() throws IOException {
        JsonObject lang = JsonParser.parseString(
                Files.readString(RESOURCES.resolve("assets/pycraft/lang/en_us.json"))).getAsJsonObject();
        assertEquals("Midas' Touch", lang.get("advancements.pycraft.gold_trail.title").getAsString());
        assertEquals("Hello, World!", lang.get("advancements.pycraft.first_script.title").getAsString());
        assertEquals("Walk My Own Path", lang.get("advancements.pycraft.own_path.title").getAsString());
        assertEquals("Shapeshifter", lang.get("advancements.pycraft.shapeshifter.title").getAsString());
        assertEquals("Matrix Maniac", lang.get("advancements.pycraft.matrix_maniac.title").getAsString());
        assertEquals("Change the Gold Trail's code and walk your own path.",
                lang.get("advancements.pycraft.own_path.description").getAsString());
        assertEquals("Construction", lang.get("advancements.pycraft.construction.title").getAsString());
        assertEquals("Picture Perfect", lang.get("advancements.pycraft.image_transform.title").getAsString());
        assertEquals("Low Ranks", lang.get("advancements.pycraft.low_ranks.title").getAsString());
        assertEquals("Map Manipulator", lang.get("advancements.pycraft.map_manipulator.title").getAsString());
        assertEquals("Shear, rotate and scale the house correctly in the Matrix Quiz.",
                lang.get("advancements.pycraft.construction.description").getAsString());
    }
}
