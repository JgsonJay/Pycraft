package dev.pycraft.python;

/** Reads a flat rectangle of blocks between two corners and turns each block into a colour number. */
public final class Layers {
    /** The largest side of a rectangle that can be read at once, so that one read stays quick. */
    public static final int MAX_SIDE = 128;

    /** Reads one block; returns its id or why it cannot be read. */
    @FunctionalInterface
    public interface BlockReader {
        BlockLookup read(int x, int y, int z);
    }

    /** Writes one block, after every position was checked. */
    @FunctionalInterface
    public interface BlockWriter {
        void write(int x, int y, int z, String blockId);
    }

    private Layers() {
    }

    /**
     * Writes a grid of colour numbers as concrete and terracotta, with the first value at the corner (the north-west corner of
     * the area): rows go south and columns go east. -1 leaves a block as it is. Every position is checked first, and
     * nothing is written if any of them cannot be, so a pattern is never left half done. Returns null, or the error.
     */
    public static String write(Coordinate x, Coordinate y, Coordinate z, double[] player, int rows, int columns,
            int[] values, BlockReader checker, BlockWriter writer) {
        if (rows < 1 || columns < 1 || rows > MAX_SIDE || columns > MAX_SIDE || values.length != rows * columns) {
            return "from_array writes from 1 x 1 up to " + MAX_SIDE + " x " + MAX_SIDE + " blocks, not " + rows + " rows of "
                    + columns + ".";
        }
        int west = x.resolve(player[0]);
        int height = y.resolve(player[1]);
        int north = z.resolve(player[2]);
        for (int value : values) {
            if (value != BlockColors.NOT_A_COLOUR && (value < 0 || value > BlockColors.MAX)) {
                return "Each number must be a colour from 0 to " + BlockColors.MAX + ", or -1 to leave a block as it is, not " + value + ".";
            }
        }
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                if (values[row * columns + column] != BlockColors.NOT_A_COLOUR) {
                    BlockLookup check = checker.read(west + column, height, north + row);
                    if (check.error() != null) {
                        return check.error() + " Nothing was placed.";
                    }
                }
            }
        }
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int value = values[row * columns + column];
                if (value != BlockColors.NOT_A_COLOUR) {
                    writer.write(west + column, height, north + row, BlockColors.blockIdOf(value));
                }
            }
        }
        return null;
    }

    /**
     * Reads the rectangle between the two corners, which may be given in any order and relative to the player.
     * Both corners must have the same height, because a flat layer is one block thick.
     */
    public static LayerLookup read(Coordinate x1, Coordinate y1, Coordinate z1, Coordinate x2, Coordinate y2,
            Coordinate z2, double[] player, BlockReader reader) {
        int firstX = x1.resolve(player[0]);
        int firstY = y1.resolve(player[1]);
        int firstZ = z1.resolve(player[2]);
        int secondX = x2.resolve(player[0]);
        int secondY = y2.resolve(player[1]);
        int secondZ = z2.resolve(player[2]);
        if (firstY != secondY) {
            return LayerLookup.failed("to_array reads one flat layer, so both corners need the same y, but they are y = "
                    + firstY + " and y = " + secondY + ".");
        }
        int west = Math.min(firstX, secondX);
        int north = Math.min(firstZ, secondZ);
        int columns = Math.abs(firstX - secondX) + 1;
        int rows = Math.abs(firstZ - secondZ) + 1;
        if (columns > MAX_SIDE || rows > MAX_SIDE) {
            return LayerLookup.failed("to_array reads at most " + MAX_SIDE + " x " + MAX_SIDE + " blocks, but this area is "
                    + columns + " blocks east to west and " + rows + " blocks north to south.");
        }
        int[] values = new int[rows * columns];
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                BlockLookup block = reader.read(west + column, firstY, north + row);
                if (block.error() != null) {
                    return LayerLookup.failed(block.error());
                }
                values[row * columns + column] = BlockColors.numberOf(block.blockId());
            }
        }
        return new LayerLookup(rows, columns, values, null);
    }
}
