package dev.pycraft;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class GuideIconsTest {
    private static final Path FONT = Path.of("src/main/resources/assets/pycraft/font/guide_icons.json");

    @Test
    void everyObjectiveHasAnIconWhosePictureExists() throws IOException {
        JsonArray providers = JsonParser.parseString(Files.readString(FONT)).getAsJsonObject()
                .getAsJsonArray("providers");
        // the closing lines are the last entry of OBJECTIVES and have no icon
        assertEquals(GuideScoreboard.OBJECTIVES.size() - 1, providers.size(), "one icon for each objective");
        for (int step = 0; step < providers.size(); step++) {
            JsonObject icon = providers.get(step).getAsJsonObject();
            assertEquals("bitmap", icon.get("type").getAsString());
            // a sidebar line is 9 pixels apart from the next, and text uses 8 of them: 10 tall, 8 above the
            // baseline, fills the spare pixel above and below without touching the neighbouring lines' text
            assertEquals(10, icon.get("height").getAsInt(), "the student asked for icons slightly larger than 8");
            assertEquals(8, icon.get("ascent").getAsInt());
            assertEquals(String.valueOf((char) (GuideScoreboard.ICON_FIRST + step)),
                    icon.getAsJsonArray("chars").get(0).getAsString(), "objective " + (step + 1) + "'s character");
            // a picture of the mod's own is in its resources; one of the game's is in the game's jar
            String[] file = icon.get("file").getAsString().split(":");
            String resource = "/assets/" + file[0] + "/textures/" + file[1];
            assertNotNull(GuideIconsTest.class.getResource(resource), resource + " does not exist");
        }
    }

    @Test
    void theIconFontIsTheOneTheGuideUses() {
        assertEquals("pycraft:guide_icons", GuideScoreboard.ICON_FONT.toString());
        assertEquals(FONT.getFileName().toString(), GuideScoreboard.ICON_FONT.getPath() + ".json");
    }
}
