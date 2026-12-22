package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class DemoPageTest {
    private static JsonObject english() throws IOException {
        try (InputStream stream = DemoPageTest.class.getResourceAsStream("/assets/pycraft/lang/en_us.json")) {
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyDemoBlockHasADemoPageAndTheCodeBlockDoesNot() {
        assertEquals(List.of("gold_trail", "countdown", "pattern", "pattern_flip", "pattern_rotate", "pattern_shear",
                "pattern_scale", "pattern_inverse", "plot_map",
                "matrix_quiz", "image_map"), DemoPage.BLOCKS_WITH_PAGES);
        for (String name : DemoPage.BLOCKS_WITH_PAGES) {
            assertTrue(DemoPage.forBlock(name).isPresent(), name);
        }
        assertFalse(DemoPage.forBlock("code_block").isPresent(), "the base Code Block keeps the plain editor");
    }

    @Test
    void everyDemoPageHasADescriptionAnExplanationAndAPicture() throws IOException {
        JsonObject english = english();
        for (String name : DemoPage.BLOCKS_WITH_PAGES) {
            assertTrue(english.has("block.pycraft." + name), name + " has a block name for the title");
            String description = english.get(DemoPage.descriptionKey(name)).getAsString();
            String howItWorks = english.get(DemoPage.howItWorksKey(name)).getAsString();
            assertTrue(description.length() > 20 && description.length() < 200, name + " description: " + description);
            assertTrue(howItWorks.length() > description.length(), name + " explains how it works");
            if (new DemoPage(name).hasQuizBoxes()) {
                continue;     // number boxes instead of a picture
            }
            try (InputStream stream = DemoPageTest.class.getResourceAsStream("/assets/pycraft/" + DemoPage.picturePath(name))) {
                assertNotNull(stream, name + " has a picture");
                BufferedImage picture = ImageIO.read(stream);
                assertEquals(DemoPage.PICTURE_WIDTH, picture.getWidth(), name + " picture width");
                assertEquals(DemoPage.PICTURE_HEIGHT, picture.getHeight(), name + " picture height");
            }
        }
    }

    @Test
    void onlyTheMatrixQuizHasNumberBoxesAndItsLabelsHaveWords() throws IOException {
        JsonObject english = english();
        for (String name : DemoPage.BLOCKS_WITH_PAGES) {
            assertEquals(name.equals("matrix_quiz"), new DemoPage(name).hasQuizBoxes(), name);
        }
        for (String matrix : QuizInputs.MATRICES) {
            assertTrue(english.get("pycraft.quiz." + matrix).getAsString().startsWith(matrix + ": "), matrix);
        }
        for (String key : List.of("pycraft.quiz.box", "pycraft.quiz.not_a_number", "pycraft.quiz.script_changed")) {
            assertTrue(english.has(key), key);
        }
    }

    @Test
    void onlyImageMapHasAChooseImageButtonAndItsTextsExist() throws IOException {
        JsonObject english = english();
        for (String name : DemoPage.BLOCKS_WITH_PAGES) {
            assertEquals(name.equals("image_map"), new DemoPage(name).hasImageChooser(), name);
        }
        for (String key : List.of("choose", "chooser_title", "chooser_filter", "choosing", "chosen", "ready", "none",
                "type_matrix", "show_picture", "M", "matrix_hint", "script_changed")) {
            assertTrue(english.has("pycraft.image." + key), key);
        }
        for (String show : ImageChoice.SHOWS) {
            assertEquals("Run: " + show, english.get("pycraft.image.run." + show).getAsString());
        }
    }

    @Test
    void theTabsAndStatusLinesHaveWords() throws IOException {
        JsonObject english = english();
        for (String key : new String[] {"pycraft.editor.tab.overview", "pycraft.editor.tab.code", "pycraft.editor.tab.how",
                "pycraft.editor.status.ready", "pycraft.editor.status.running", "pycraft.editor.status.stopped",
                "pycraft.editor.status.finished", "pycraft.editor.status.error"}) {
            assertTrue(english.has(key), key);
        }
        assertEquals("Python code", english.get("pycraft.editor.tab.code").getAsString());
        assertEquals("How this works", english.get("pycraft.editor.tab.how").getAsString());
    }

    @Test
    void everyExplanationMentionsWhatItsScriptUses() throws IOException {
        JsonObject english = english();
        Map<String, List<String>> usedParts = Map.ofEntries(
                Map.entry("gold_trail", List.of("mc.player_position", "mc.is_air", "mc.get", "mc.set", "time.sleep(0.05)")),
                Map.entry("countdown", List.of("range(10, -1, -1)", "mc.announce", "time.sleep(1)")),
                Map.entry("pattern", List.of("mc.block_position", "mc.facing", "mc.from_array")),
                Map.entry("pattern_flip", List.of("mc.block_position", "mc.to_array", "A.T", "mc.from_array")),
                Map.entry("pattern_rotate", List.of("mc.block_position", "mc.to_array", "M @ v", "mc.from_array", "np.rot90")),
                Map.entry("pattern_shear", List.of("mc.block_position", "mc.to_array", "M @ v", "mc.from_array")),
                Map.entry("pattern_scale", List.of("mc.block_position", "mc.to_array", "np.kron", "mc.from_array")),
                Map.entry("pattern_inverse", List.of("mc.block_position", "mc.to_array", "np.linalg.inv", "inv(M) @ v",
                        "mc.from_array", "pattern_history.json")),
                Map.entry("plot_map", List.of("np.linspace(0, 2 * np.pi, 100)", "plt.plot", "mc.plot_map()")),
                Map.entry("matrix_quiz", List.of("S @ house", "mc.plot_map()", "mc.check_quiz(sheared, rotated, scaled)")),
                Map.entry("image_map", List.of("mc.load_image(IMAGE)", "mc.image_map", "image @ C.T", "mc.to_points", "S @ points[:2]",
                        "mc.from_points", "mc.transform_image(image, M)")));
        for (String name : DemoPage.BLOCKS_WITH_PAGES) {
            String howItWorks = english.get(DemoPage.howItWorksKey(name)).getAsString();
            String script = dev.pycraft.PrewrittenScripts.load(name);
            for (String part : usedParts.get(name)) {
                assertTrue(script.contains(part), name + "'s script uses " + part);
                assertTrue(howItWorks.contains(part), name + "'s explanation mentions " + part);
            }
        }
    }
}
