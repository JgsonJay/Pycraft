package dev.pycraft.textures;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class TexturesTest {
    private static final int BLACK = 0xFF000000;
    private static final int MINECRAFT_GREEN = 0xFF55FF55;

    private static BufferedImage codeBlockTexture() throws IOException {
        try (InputStream stream = TexturesTest.class.getResourceAsStream("/assets/pycraft/textures/block/code_block.png")) {
            assertNotNull(stream, "the Code Block texture is missing");
            return ImageIO.read(stream);
        }
    }

    /** The pixels of one quadrant (a quarter of the texture) that are green, as "x,y" strings relative to it. */
    private static List<String> greenPixels(BufferedImage texture, int quadrantX, int quadrantY) {
        int quadrant = texture.getWidth() / 2;
        List<String> pixels = new ArrayList<>();
        for (int y = 0; y < quadrant; y++) {
            for (int x = 0; x < quadrant; x++) {
                if (texture.getRGB(quadrantX * quadrant + x, quadrantY * quadrant + y) == MINECRAFT_GREEN) {
                    pixels.add(x + "," + y);
                }
            }
        }
        return pixels;
    }

    private static int[] boundsOf(List<String> pixels) {
        int minX = Integer.MAX_VALUE, maxX = -1, minY = Integer.MAX_VALUE, maxY = -1;
        for (String pixel : pixels) {
            String[] parts = pixel.split(",");
            int x = Integer.parseInt(parts[0]), y = Integer.parseInt(parts[1]);
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minY = Math.min(minY, y);
            maxY = Math.max(maxY, y);
        }
        return new int[] {minX, maxX, minY, maxY};
    }

    @Test
    void codeBlockTextureIsBlackAndGreenOnly() throws IOException {
        BufferedImage texture = codeBlockTexture();
        assertEquals(texture.getWidth(), texture.getHeight(), "the texture must be square");
        assertEquals(0, texture.getWidth() % 16, "Minecraft can only mipmap a texture whose size is a multiple of 16");
        for (int y = 0; y < texture.getHeight(); y++) {
            for (int x = 0; x < texture.getWidth(); x++) {
                int colour = texture.getRGB(x, y);
                assertTrue(colour == BLACK || colour == MINECRAFT_GREEN,
                        "pixel " + x + "," + y + " is " + Integer.toHexString(colour) + ", not black or green");
            }
        }
    }

    @Test
    void codeBlockTextureIsTheIdentityMatrixWithAOneOnTheDiagonalAndAZeroOffIt() throws IOException {
        BufferedImage texture = codeBlockTexture();
        List<String> topLeft = greenPixels(texture, 0, 0);
        List<String> topRight = greenPixels(texture, 1, 0);
        List<String> bottomLeft = greenPixels(texture, 0, 1);
        List<String> bottomRight = greenPixels(texture, 1, 1);
        assertEquals(topLeft, bottomRight, "the two ones (top left and bottom right) must be the same digit");
        assertEquals(topRight, bottomLeft, "the two zeros (top right and bottom left) must be the same digit");
        assertTrue(!topLeft.equals(topRight), "a one and a zero must look different");
        assertTrue(topLeft.size() < topRight.size(), "a one has fewer lit pixels than a zero in Minecraft's font");
    }

    @Test
    void everyDigitIsCentredInItsQuadrantNotInACorner() throws IOException {
        BufferedImage texture = codeBlockTexture();
        int quadrant = texture.getWidth() / 2;
        for (int quadrantY = 0; quadrantY < 2; quadrantY++) {
            for (int quadrantX = 0; quadrantX < 2; quadrantX++) {
                int[] bounds = boundsOf(greenPixels(texture, quadrantX, quadrantY));
                int left = bounds[0], right = quadrant - 1 - bounds[1], top = bounds[2], bottom = quadrant - 1 - bounds[3];
                String where = "quadrant " + quadrantX + "," + quadrantY;
                assertEquals(left, right, "left and right margins in " + where);
                assertEquals(top, bottom, "top and bottom margins in " + where);
                assertTrue(left > 0 && top > 0, "the digit must not touch the quadrant's edge in " + where);
            }
        }
    }

    private static BufferedImage countdownTexture() throws IOException {
        try (InputStream stream = TexturesTest.class.getResourceAsStream("/assets/pycraft/textures/block/countdown.png")) {
            assertNotNull(stream, "the Countdown texture is missing");
            return ImageIO.read(stream);
        }
    }

    @Test
    void countdownTextureIsABlackAndGreenSquareThatMinecraftCanMipmap() throws IOException {
        BufferedImage texture = countdownTexture();
        assertEquals(texture.getWidth(), texture.getHeight(), "the texture must be square");
        assertEquals(0, texture.getWidth() % 16, "Minecraft can only mipmap a texture whose size is a multiple of 16");
        int green = 0;
        for (int y = 0; y < texture.getHeight(); y++) {
            for (int x = 0; x < texture.getWidth(); x++) {
                int colour = texture.getRGB(x, y);
                assertTrue(colour == BLACK || colour == MINECRAFT_GREEN, "pixel " + x + "," + y + " is not black or green");
                green += colour == MINECRAFT_GREEN ? 1 : 0;
            }
        }
        assertTrue(green > 0.2 * texture.getWidth() * texture.getHeight(), "the hourglass should fill a good part of the block");
        assertTrue(green < 0.6 * texture.getWidth() * texture.getHeight(), "the background should stay mostly black");
    }

    @Test
    void countdownHourglassIsCentredAndSymmetricalLeftToRight() throws IOException {
        BufferedImage texture = countdownTexture();
        int size = texture.getWidth();
        int minX = size, maxX = -1, minY = size, maxY = -1;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                assertEquals(texture.getRGB(x, y), texture.getRGB(size - 1 - x, y), "pixel " + x + "," + y + " is not mirrored");
                if (texture.getRGB(x, y) == MINECRAFT_GREEN) {
                    minX = Math.min(minX, x);
                    maxX = Math.max(maxX, x);
                    minY = Math.min(minY, y);
                    maxY = Math.max(maxY, y);
                }
            }
        }
        assertEquals(minX, size - 1 - maxX, "left and right margins");
        assertEquals(minY, size - 1 - maxY, "top and bottom margins");
        assertTrue(minX > 0 && minY > 0, "the hourglass must not touch the edge of the block");
    }

    private static final int WOOL_WHITE = 0xFFE9ECEC;
    private static final int WOOL_RED = 0xFFA02722;
    private static final int WOOL_BLUE = 0xFF35399D;

    private static BufferedImage texture(String name) throws IOException {
        try (InputStream stream = TexturesTest.class.getResourceAsStream("/assets/pycraft/textures/block/" + name + ".png")) {
            assertNotNull(stream, "the " + name + " texture is missing");
            return ImageIO.read(stream);
        }
    }

    @Test
    void patternTextureIsTheDemoMatrixWhiteDiagonalRedBelowBlueAbove() throws IOException {
        BufferedImage texture = texture("pattern");
        assertEquals(80, texture.getWidth());
        assertEquals(80, texture.getHeight());
        int art = texture.getWidth() / 16;
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 5; column++) {
                // each matrix entry is 2 x 2 art pixels, starting 3 art pixels in from the edge
                int x = (3 + 2 * column) * art + art;
                int y = (3 + 2 * row) * art + art;
                int expected = row == column ? WOOL_WHITE : row > column ? WOOL_RED : WOOL_BLUE;
                assertEquals(Integer.toHexString(expected), Integer.toHexString(texture.getRGB(x, y)),
                        "entry row " + row + " column " + column);
            }
        }
        for (int i = 0; i < texture.getWidth(); i++) {
            assertEquals(BLACK, texture.getRGB(i, 0), "the edge is black");
            assertEquals(BLACK, texture.getRGB(0, i), "the edge is black");
        }
    }

    @Test
    void patternFlipTextureIsTwoArrowsThatSwapColourUnderAHalfTurn() throws IOException {
        BufferedImage texture = texture("pattern_flip");
        int size = texture.getWidth();
        assertEquals(80, size);
        int red = 0;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int colour = texture.getRGB(x, y);
                int turned = texture.getRGB(size - 1 - x, size - 1 - y);
                assertTrue(colour == BLACK || colour == WOOL_RED || colour == WOOL_BLUE, "pixel " + x + "," + y);
                int expected = colour == WOOL_RED ? WOOL_BLUE : colour == WOOL_BLUE ? WOOL_RED : BLACK;
                assertEquals(expected, turned, "a half turn maps pixel " + x + "," + y + " to the other arrow");
                red += colour == WOOL_RED ? 1 : 0;
                if (x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                    assertEquals(BLACK, colour, "the arrows must not touch the edge, at " + x + "," + y);
                }
            }
        }
        assertTrue(red > 0, "there is an arrow");
    }

    @Test
    void patternRotateTextureIsOneWhiteArrowWithItsHeadPointingUpOnTheRight() throws IOException {
        BufferedImage texture = texture("pattern_rotate");
        int size = texture.getWidth();
        assertEquals(80, size);
        int widestRow = -1;
        int widestOnRight = 0;
        for (int y = 0; y < size; y++) {
            int onRight = 0;
            for (int x = 0; x < size; x++) {
                int colour = texture.getRGB(x, y);
                assertTrue(colour == BLACK || colour == WOOL_WHITE, "pixel " + x + "," + y);
                if (x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                    assertEquals(BLACK, colour, "the arrow must not touch the edge, at " + x + "," + y);
                }
                onRight += x >= size / 2 && colour == WOOL_WHITE ? 1 : 0;
            }
            if (onRight > widestOnRight) {
                widestOnRight = onRight;
                widestRow = y;
            }
        }
        // the head is the widest part of the right half; with the arrow going counter-clockwise it points up,
        // so the shaft continues below the head on the right and the top right corner is left open
        assertTrue(widestRow > 0 && widestRow < size / 2, "the head is in the top half, at row " + widestRow);
        assertEquals(WOOL_WHITE, texture.getRGB(58, 50), "the shaft runs down below the head");
        assertEquals(BLACK, texture.getRGB(58, 20), "the circle is open above the head");
    }

    @Test
    void patternShearTextureIsThePatternWithEachRowSlidEastOfTheRowBelow() throws IOException {
        BufferedImage texture = texture("pattern_shear");
        assertEquals(80, texture.getWidth());
        int[] previousLeft = {Integer.MAX_VALUE};
        for (int row = 0; row < 5; row++) {
            // the middle of the row, in art pixels: 2 art pixels per entry, starting 3 art pixels down
            int y = (3 + 2 * row) * 5 + 2;
            int left = 0;
            while (texture.getRGB(left, y) == BLACK) {
                left++;
            }
            for (int column = 0; column < 5; column++) {
                int expected = row == column ? WOOL_WHITE : row > column ? WOOL_RED : WOOL_BLUE;
                assertEquals(expected, texture.getRGB(left + column * 10 + 5, y), "row " + row + " entry " + column);
            }
            assertEquals(BLACK, texture.getRGB(left + 50, y), "row " + row + " has 5 entries");
            if (row > 0) {
                assertEquals(previousLeft[0] - 5, left, "row " + row + " starts one art pixel west of the row above");
            }
            previousLeft[0] = left;
        }
    }

    @Test
    void patternScaleTextureIsThePatternSmallAndTwiceAsLarge() throws IOException {
        BufferedImage texture = texture("pattern_scale");
        assertEquals(80, texture.getWidth());
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 5; column++) {
                int expected = row == column ? WOOL_WHITE : row > column ? WOOL_RED : WOOL_BLUE;
                // small: one art pixel (5 x 5 texture pixels) per entry, from art pixel (1, 11)
                assertEquals(expected, texture.getRGB((1 + column) * 5 + 2, (11 + row) * 5 + 2), "small " + row + "," + column);
                // large: 2 x 2 art pixels per entry, from art pixel (5, 1); every pixel of the entry has its colour
                for (int corner = 0; corner < 4; corner++) {
                    int x = (5 + 2 * column + corner % 2) * 5 + 2;
                    int y = (1 + 2 * row + corner / 2) * 5 + 2;
                    assertEquals(expected, texture.getRGB(x, y), "large " + row + "," + column);
                }
            }
        }
    }

    @Test
    void patternInverseTextureIsAWhiteUndoArrowPointingLeftAtTheTop() throws IOException {
        BufferedImage texture = texture("pattern_inverse");
        int size = texture.getWidth();
        assertEquals(80, size);
        int leftmostX = size;
        int leftmostY = -1;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int colour = texture.getRGB(x, y);
                assertTrue(colour == BLACK || colour == WOOL_WHITE, "pixel " + x + "," + y);
                if (x == 0 || y == 0 || x == size - 1 || y == size - 1) {
                    assertEquals(BLACK, colour, "the arrow must not touch the edge, at " + x + "," + y);
                }
                if (colour == WOOL_WHITE && x < leftmostX) {
                    leftmostX = x;
                    leftmostY = y;
                }
            }
        }
        // the head is the arrow's leftmost point, in the top half: the arrow comes back along the top, going left
        assertTrue(leftmostY > 0 && leftmostY < size / 2, "the head is in the top half, at row " + leftmostY);
        assertEquals(WOOL_WHITE, texture.getRGB(68, 45), "the arrow runs down the right side");
        assertEquals(WOOL_WHITE, texture.getRGB(30, 62), "and along the bottom");
    }

    @Test
    void plotMapTextureIsAGraphWithWhiteAxesAndABlueAndAnOrangeWave() throws IOException {
        BufferedImage texture = texture("plot_map");
        assertEquals(80, texture.getWidth());
        java.util.Map<Integer, Integer> counts = new java.util.HashMap<>();
        for (int y = 0; y < 80; y++) {
            for (int x = 0; x < 80; x++) {
                counts.merge(texture.getRGB(x, y), 1, Integer::sum);
            }
        }
        assertEquals(java.util.Set.of(BLACK, WOOL_WHITE, WOOL_BLUE, 0xFFF07613), counts.keySet(), "black, white, blue, orange");
        assertEquals(WOOL_WHITE, texture.getRGB(2 * 5 + 2, 8 * 5 + 2), "the upright axis on the left");
        assertEquals(WOOL_WHITE, texture.getRGB(8 * 5 + 2, 13 * 5 + 2), "the flat axis along the bottom");
    }

    @Test
    void matrixQuizTextureIsAWhiteQuestionMarkBesideABlueHouse() throws IOException {
        BufferedImage texture = texture("matrix_quiz");
        assertEquals(80, texture.getWidth());
        assertEquals(WOOL_WHITE, texture.getRGB(2 * 5 + 2, 1 * 5 + 2), "the top of the question mark");
        assertEquals(WOOL_WHITE, texture.getRGB(2 * 5 + 2, 7 * 5 + 2), "its dot");
        assertEquals(WOOL_BLUE, texture.getRGB(10 * 5 + 2, 14 * 5 + 2), "the house's floor");
        assertEquals(WOOL_BLUE, texture.getRGB(10 * 5 + 2, 5 * 5 + 2), "the top of its roof");
        assertEquals(BLACK, texture.getRGB(10 * 5 + 2, 11 * 5 + 2), "it is an outline, empty inside");
    }

    @Test
    void imageMapTextureIsALandscapeInAWhiteFrame() throws IOException {
        BufferedImage texture = texture("image_map");
        assertEquals(80, texture.getWidth());
        assertEquals(WOOL_WHITE, texture.getRGB(1 * 5 + 2, 1 * 5 + 2), "the frame's corner");
        assertEquals(0xFF3AAFD9, texture.getRGB(4 * 5 + 2, 3 * 5 + 2), "light blue sky");
        assertEquals(0xFFF8C627, texture.getRGB(11 * 5 + 2, 4 * 5 + 2), "the yellow sun");
        assertEquals(0xFF5EA818, texture.getRGB(4 * 5 + 2, 11 * 5 + 2), "the green hill");
    }

    @Test
    void everyBlockModelPointsAtATextureThatExists() throws IOException {
        for (String block : List.of("code_block", "gold_trail", "countdown", "pattern", "pattern_flip",
                "pattern_rotate", "pattern_shear", "pattern_scale", "pattern_inverse", "plot_map", "matrix_quiz", "image_map")) {
            JsonObject model = readJson("/assets/pycraft/models/block/" + block + ".json");
            for (var texture : model.getAsJsonObject("textures").entrySet()) {
                String[] reference = texture.getValue().getAsString().split(":");
                String path = "/assets/" + reference[0] + "/textures/" + reference[1] + ".png";
                assertNotNull(TexturesTest.class.getResource(path), block + " uses " + texture.getValue() + " but " + path + " is missing");
            }
        }
    }

    @Test
    void patternBlocksHaveTheirOwnTextureOnEverySide() throws IOException {
        for (String block : List.of("pattern", "pattern_flip", "pattern_rotate", "pattern_shear", "pattern_scale", "pattern_inverse")) {
            JsonObject model = readJson("/assets/pycraft/models/block/" + block + ".json");
            assertEquals("minecraft:block/cube_all", model.get("parent").getAsString());
            assertEquals("pycraft:block/" + block, model.getAsJsonObject("textures").get("all").getAsString());
        }
    }

    @Test
    void countdownHasItsOwnTextureOnEverySide() throws IOException {
        JsonObject countdown = readJson("/assets/pycraft/models/block/countdown.json");
        assertEquals("minecraft:block/cube_all", countdown.get("parent").getAsString());
        assertEquals("pycraft:block/countdown", countdown.getAsJsonObject("textures").get("all").getAsString());
    }

    @Test
    void codeBlockHasTheSameTextureOnEverySideAndGoldTrailLooksLikeAGoldBlock() throws IOException {
        JsonObject codeBlock = readJson("/assets/pycraft/models/block/code_block.json");
        assertEquals("minecraft:block/cube_all", codeBlock.get("parent").getAsString());
        assertEquals("pycraft:block/code_block", codeBlock.getAsJsonObject("textures").get("all").getAsString());
        JsonObject goldTrail = readJson("/assets/pycraft/models/block/gold_trail.json");
        assertEquals("minecraft:block/cube_all", goldTrail.get("parent").getAsString());
        assertEquals("minecraft:block/gold_block", goldTrail.getAsJsonObject("textures").get("all").getAsString());
    }

    private static JsonObject readJson(String path) throws IOException {
        try (InputStream stream = TexturesTest.class.getResourceAsStream(path)) {
            assertNotNull(stream, path + " is missing");
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
