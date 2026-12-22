package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class AboutPageTest {
    @Test
    void theTitleScreenButtonSaysAboutTheMod() throws IOException {
        try (InputStream stream = AboutPageTest.class.getResourceAsStream("/assets/pycraft/lang/en_us.json")) {
            JsonObject english = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8))
                    .getAsJsonObject();
            assertEquals("About the mod", english.get(AboutPage.BUTTON_KEY).getAsString());
        }
    }

    @Test
    void theAboutPageIntroducesEveryBlockAndHowToStart() {
        List<String> lines = AboutPage.load();
        assertTrue(AboutPage.isHeading(lines.get(0)), "the page starts with a heading: " + lines.get(0));
        String text = String.join("\n", lines);
        for (String block : List.of("Code Block", "Gold Trail", "Countdown", "Pattern", "Pattern Flip")) {
            assertTrue(text.contains(block), "the page mentions " + block);
        }
        assertTrue(text.contains("PyCraft tab"), "the page says where to find the blocks");
        assertTrue(text.contains("import minecraft as mc"), "the page shows how scripts start");
        assertTrue(text.contains("Run"), "the page says how to run a script");
    }

    @Test
    void theRepositoryLinkComesRightAfterTheIntroduction() {
        List<String> lines = AboutPage.load();
        assertTrue(lines.get(1).startsWith("Write real Python in Minecraft"), lines.get(1));
        assertEquals("GitHub Repository: " + REPOSITORY, lines.get(2));
        assertEquals(java.util.Optional.of(REPOSITORY), AboutPage.link(lines.get(2)));
        assertEquals(java.util.Optional.empty(), AboutPage.link(lines.get(1)), "only the repository line has a link");
    }

    private static final String REPOSITORY = "https://github.com/JgsonJay/Pycraft";

    @Test
    void theNoteOnStoppingAScriptComesRightBeforeWritingYourOwn() {
        List<String> lines = AboutPage.load().stream().filter(line -> !line.isBlank()).toList();
        int heading = lines.indexOf("## Writing your own script");
        assertTrue(heading > 0, "the page has a Writing your own script section");
        assertTrue(lines.get(heading - 1).startsWith("Only one script runs at a time: press Stop"),
                "the line before it is the note on stopping: " + lines.get(heading - 1));
    }

    /**
     * The page is written by hand, so this fails when a block or advancement is added without updating it. A
     * secret (hidden) advancement is the exception: the page must not give it away.
     */
    @Test
    void theAboutPageNamesEveryBlockAndEveryAdvancementThatIsNotSecret() throws IOException {
        String text = String.join("\n", AboutPage.load());
        try (InputStream stream = AboutPageTest.class.getResourceAsStream("/assets/pycraft/lang/en_us.json")) {
            JsonObject english = JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8))
                    .getAsJsonObject();
            int named = 0;
            for (String key : english.keySet()) {
                boolean block = key.startsWith("block.pycraft.");
                boolean advancement = key.startsWith("advancements.pycraft.") && key.endsWith(".title");
                String name = english.get(key).getAsString();
                if (advancement && isSecret(key.split("\\.")[2])) {
                    assertFalse(text.contains(name), "the About page gives away the secret advancement " + name);
                } else if (block || advancement) {
                    assertTrue(text.contains(name), "the About page does not mention " + name);
                    named++;
                }
            }
            assertTrue(named >= 15, "blocks and advancements found: " + named);
        }
        assertTrue(text.contains("Advancements screen"), "the page says where advancements are shown");
        assertTrue(text.contains("secret advancements"), "the page says that secrets exist");
    }

    private static boolean isSecret(String advancement) throws IOException {
        JsonObject display = JsonParser.parseString(Files.readString(
                Path.of("src/main/resources/data/pycraft/advancement", advancement + ".json")))
                .getAsJsonObject().getAsJsonObject("display");
        return display.has("hidden") && display.get("hidden").getAsBoolean();
    }

    /** The lines of one section of the page, without its heading. */
    private static List<String> section(String heading) {
        List<String> lines = AboutPage.load();
        int start = lines.indexOf("## " + heading) + 1;
        assertTrue(start > 0, "the page has a section " + heading);
        int end = start;
        while (end < lines.size() && !AboutPage.isHeading(lines.get(end))) {
            end++;
        }
        return lines.subList(start, end);
    }

    /** The name a bullet gives before its colon, as shown on screen. */
    private static String nameOf(String bullet) {
        String shown = AboutPage.withoutMarks(bullet);
        return shown.substring(0, shown.indexOf(':'));
    }

    private static JsonObject english() throws IOException {
        try (InputStream stream = AboutPageTest.class.getResourceAsStream("/assets/pycraft/lang/en_us.json")) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    @Test
    void everyBlockLineStartsWithThatBlocksIcon() throws IOException {
        JsonObject english = english();
        List<String> bullets = section("The blocks").stream().filter(line -> line.startsWith("- ")).toList();
        assertEquals(english.keySet().stream().filter(key -> key.startsWith("block.pycraft.")).count(), bullets.size(),
                "one line for each block");
        for (String bullet : bullets) {
            String icon = AboutPage.icon(bullet).orElseThrow(() -> new AssertionError("no icon: " + bullet));
            assertEquals(nameOf(bullet), english.get("block." + icon.replace(':', '.')).getAsString(),
                    "the icon is the block the line is about");
        }
    }

    @Test
    void everyAdvancementLineStartsWithTheIconTheAdvancementsScreenShows() throws IOException {
        JsonObject english = english();
        List<String> bullets = section("Advancements").stream().filter(line -> line.startsWith("- ")).toList();
        assertFalse(bullets.isEmpty());
        for (String bullet : bullets) {
            String icon = AboutPage.icon(bullet).orElseThrow(() -> new AssertionError("no icon: " + bullet));
            String advancement = english.keySet().stream()
                    .filter(key -> key.startsWith("advancements.pycraft.") && key.endsWith(".title"))
                    .filter(key -> english.get(key).getAsString().equals(nameOf(bullet)))
                    .map(key -> key.split("\\.")[2]).findFirst()
                    .orElseThrow(() -> new AssertionError("not an advancement: " + bullet));
            JsonObject display = JsonParser.parseString(Files.readString(
                    Path.of("src/main/resources/data/pycraft/advancement", advancement + ".json")))
                    .getAsJsonObject().getAsJsonObject("display");
            assertEquals(display.getAsJsonObject("icon").get("id").getAsString(), icon, bullet);
        }
    }

    @Test
    void anIconReplacesTheBulletPointAndItsIdIsNotShown() {
        String line = "- {pycraft:gold_trail} Gold Trail: turns the ground you walk on into gold.";
        assertEquals(java.util.Optional.of("pycraft:gold_trail"), AboutPage.icon(line));
        assertEquals("Gold Trail: turns the ground you walk on into gold.", AboutPage.withoutMarks(line));
        assertEquals(java.util.Optional.empty(), AboutPage.icon("- mc.give(\"apple\") gives you an item."));
        assertEquals(java.util.Optional.empty(), AboutPage.icon("## The blocks"));
    }

    @Test
    void theLastSectionIsCalledRequirements() {
        List<String> headings = AboutPage.load().stream().filter(AboutPage::isHeading).toList();
        assertEquals("## Requirements", headings.get(headings.size() - 1));
    }

    @Test
    void headingsAndBulletsAreMarkedLikeAReadme() {
        assertTrue(AboutPage.isHeading("# PyCraft"));
        assertTrue(AboutPage.isHeading("## Getting started"));
        assertTrue(!AboutPage.isHeading("Plain text"));
        assertEquals("PyCraft", AboutPage.withoutMarks("# PyCraft"));
        assertEquals("Getting started", AboutPage.withoutMarks("## Getting started"));
        assertEquals("• Gold Trail", AboutPage.withoutMarks("- Gold Trail"));
        assertEquals("Plain text", AboutPage.withoutMarks("Plain text"));
    }
}
