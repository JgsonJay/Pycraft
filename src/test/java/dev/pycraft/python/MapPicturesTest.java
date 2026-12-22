package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MapPicturesTest {
    /** A small stand-in for Minecraft's map colours: white at 10, black at 20, blue at 30; the rest unused. */
    private static int[] palette() {
        int[] palette = new int[256];
        Arrays.fill(palette, MapPictures.UNUSED);
        palette[10] = 0xFFFFFF;
        palette[20] = 0x000000;
        palette[30] = 0x3040C0;
        return palette;
    }

    @Test
    void eachPixelBecomesTheClosestMapColourAndSeeThroughStaysSeeThrough() {
        int[] pixels = {0xFFFFFF, 0xF0F0F0, 0x101010, 0x2838B0, MapPictures.TRANSPARENT};
        assertArrayEquals(new byte[] {10, 10, 20, 30, 0}, MapPictures.toMapColours(pixels, palette()));
    }

    @Test
    void unusedMapColoursAreNeverChosen() {
        assertEquals(20, MapPictures.nearest(0x000001, palette()), "number 0 is unused, though black is near 0");
    }

    @Test
    void theBridgeGivesAMapOnlyForAWholeMapPicture() {
        List<byte[]> given = new ArrayList<>();
        ScriptHost host = new ScriptHost() {
            @Override
            public String run(String command) {
                return null;
            }

            @Override
            public int[] mapPalette() {
                return palette();
            }

            @Override
            public String giveMap(byte[] colours, String name) {
                given.add(colours);
                return null;
            }
        };
        MinecraftBridge bridge = new MinecraftBridge(host);
        String error = bridge.plotMap(new int[5], null);
        assertTrue(error != null && error.contains("128 x 128"), error);
        assertEquals(0, given.size());

        int[] white = new int[MapPictures.SIZE * MapPictures.SIZE];
        Arrays.fill(white, 0xFFFFFF);
        assertEquals(null, bridge.plotMap(white, null));
        assertEquals(1, given.size());
        assertTrue(new String(given.get(0), java.nio.charset.StandardCharsets.ISO_8859_1).chars().allMatch(c -> c == 10));
    }

    @Test
    void aHostThatCannotMakeMapsSaysSo() {
        assertEquals(ScriptHost.CANNOT_MAKE_MAPS,
                new MinecraftBridge(command -> null).plotMap(new int[MapPictures.SIZE * MapPictures.SIZE], null));
    }
}
