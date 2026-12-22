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
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class LanguageTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/pycraft");

    @Test
    void everyBlockHasATooltipSayingWhatItDoesAndWhatToDo() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        List<String> blocks;
        try (Stream<Path> files = Files.list(ASSETS.resolve("blockstates"))) {
            blocks = files.map(file -> file.getFileName().toString().replace(".json", "")).toList();
        }
        assertFalse(blocks.isEmpty());
        for (String block : blocks) {
            for (String part : List.of("what", "how")) {
                String key = "tooltip.pycraft." + block + "." + part;
                assertTrue(lang.has(key) && !lang.get(key).getAsString().isBlank(), key + " is missing");
            }
        }
        assertTrue(lang.has("tooltip.pycraft.prewritten"));
    }

    @Test
    void theWelcomeMessageSaysWhereToFindTheBlocks() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        String welcome = lang.get(PyCraft.WELCOME_KEY).getAsString();
        assertTrue(welcome.contains("PyCraft tab"), welcome);
        assertTrue(welcome.contains("Creative inventory"), welcome);
    }

    @Test
    void theGuideScoreboardsFirstObjectiveSaysWhereToFindTheCodeBlock() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        assertTrue(lang.has(GuideScoreboard.TITLE_KEY) && lang.has(GuideScoreboard.HEADING_KEY));
        String objective = guideObjective(lang, GuideScoreboard.FIRST_OBJECTIVE_KEYS);
        assertTrue(objective.contains("Creative inventory"), objective);
        assertTrue(objective.contains("Code Block"), objective);
    }

    @Test
    void theGuideScoreboardsSecondObjectiveSaysToPlaceTheBlockAndRunPrint() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        String objective = guideObjective(lang, GuideScoreboard.SECOND_OBJECTIVE_KEYS);
        for (String step : List.of("Place", "right-click", "Run", "print(")) {
            assertTrue(objective.contains(step), objective);
        }
        assertEquals(List.of(GuideScoreboard.FIRST_OBJECTIVE_KEYS, GuideScoreboard.SECOND_OBJECTIVE_KEYS,
                GuideScoreboard.THIRD_OBJECTIVE_KEYS, GuideScoreboard.FOURTH_OBJECTIVE_KEYS,
                GuideScoreboard.FIFTH_OBJECTIVE_KEYS, GuideScoreboard.SIXTH_OBJECTIVE_KEYS,
                GuideScoreboard.SEVENTH_OBJECTIVE_KEYS, GuideScoreboard.ALL_DONE_KEYS),
                GuideScoreboard.OBJECTIVES, "finding the Code Block comes first, and the closing lines last");
    }

    @Test
    void theGuideScoreboardsThirdObjectiveNamesGoldTrailAndCountdownThenItSaysAllIsDone() throws IOException {
        JsonObject lang = JsonParser.parseString(Files.readString(ASSETS.resolve("lang/en_us.json"))).getAsJsonObject();
        String objective = guideObjective(lang, GuideScoreboard.THIRD_OBJECTIVE_KEYS);
        assertTrue(objective.contains("Gold Trail") && objective.contains("Countdown"), objective);
        String patterns = guideObjective(lang, GuideScoreboard.FOURTH_OBJECTIVE_KEYS);
        assertTrue(patterns.contains("six") && patterns.contains("Pattern"), patterns);
        String quiz = guideObjective(lang, GuideScoreboard.FIFTH_OBJECTIVE_KEYS);
        assertTrue(quiz.contains("Matrix Quiz") && quiz.contains("correct numbers"), quiz);
        String picture = guideObjective(lang, GuideScoreboard.SIXTH_OBJECTIVE_KEYS);
        assertTrue(picture.contains("Image Map") && picture.contains("gray") && picture.contains("shear"), picture);
        String everything = guideObjective(lang, GuideScoreboard.SEVENTH_OBJECTIVE_KEYS);
        assertTrue(everything.contains("every PyCraft advancement") && everything.contains("secret"), everything);
        String done = guideObjective(lang, GuideScoreboard.ALL_DONE_KEYS);
        assertTrue(done.contains("done"), done);
    }

    /** An objective's lines joined by spaces, each checked to fit the narrow sidebar. */
    private static String guideObjective(JsonObject lang, List<String> keys) {
        StringBuilder objective = new StringBuilder();
        for (String key : keys) {
            assertTrue(lang.has(key), key + " is missing");
            String line = lang.get(key).getAsString();
            assertTrue(line.length() <= 30, "a sidebar line stays narrow: " + line);
            objective.append(line).append(' ');
        }
        return objective.toString();
    }
}
