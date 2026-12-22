package dev.pycraft.python;

import java.util.HashMap;
import java.util.Map;

/**
 * Turns a picture into what a Minecraft map stores: one colour number (a byte) per pixel, from the map's own small
 * set of colours. Each pixel becomes the map colour closest to it.
 */
public final class MapPictures {
    /** A map is this many pixels wide and tall. */
    public static final int SIZE = 128;

    /** A pixel that shows nothing (the item frame shows through). As a map colour, 0 is see-through. */
    public static final int TRANSPARENT = -1;

    /** In a palette, a map colour number Minecraft does not use. */
    public static final int UNUSED = -1;

    private MapPictures() {
    }

    /**
     * The map colour numbers for a picture.
     *
     * @param pixels each pixel as 0xRRGGBB, or {@link #TRANSPARENT}, row by row from the top left
     * @param palette for each map colour number 0 to 255, its colour as 0xRRGGBB, or {@link #UNUSED}
     */
    public static byte[] toMapColours(int[] pixels, int[] palette) {
        byte[] colours = new byte[pixels.length];
        Map<Integer, Byte> alreadyMatched = new HashMap<>();
        for (int i = 0; i < pixels.length; i++) {
            colours[i] = pixels[i] == TRANSPARENT ? 0
                    : alreadyMatched.computeIfAbsent(pixels[i], pixel -> (byte) nearest(pixel, palette));
        }
        return colours;
    }

    /** The map colour number whose colour is closest to rgb, measured as a distance between the red, green, blue parts. */
    static int nearest(int rgb, int[] palette) {
        int best = 0;
        long bestDistance = Long.MAX_VALUE;
        for (int number = 0; number < palette.length; number++) {
            if (palette[number] == UNUSED) {
                continue;
            }
            long red = ((rgb >> 16) & 0xFF) - ((palette[number] >> 16) & 0xFF);
            long green = ((rgb >> 8) & 0xFF) - ((palette[number] >> 8) & 0xFF);
            long blue = (rgb & 0xFF) - (palette[number] & 0xFF);
            long distance = red * red + green * green + blue * blue;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = number;
            }
        }
        return best;
    }
}
