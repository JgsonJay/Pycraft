package dev.pycraft.python;

/**
 * A flat rectangle of blocks as numbers, row by row: rows run north to south and columns west to east, so the
 * first value is the north-west corner. Either the values or the error is set.
 */
public record LayerLookup(int rows, int columns, int[] values, String error) {
    public static LayerLookup failed(String error) {
        return new LayerLookup(0, 0, new int[0], error);
    }
}
