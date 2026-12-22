package dev.pycraft.python;

/** What a running script can ask of the game, answered for the player who pressed Run. */
@FunctionalInterface
public interface ScriptHost {
    /** Runs one command, written without the leading slash. Returns null on success, else why it failed. */
    String run(String command);

    /**
     * Like {@link #run}, but the command prints nothing to chat. Used for commands a script may repeat many
     * times, such as placing blocks, which would otherwise fill the chat.
     */
    default String runSilently(String command) {
        return run(command);
    }

    /** The player's feet position as {x, y, z}, or null if it cannot be read, for example if they left. */
    default double[] playerPosition() {
        return null;
    }

    /** The id of the block at a position, such as minecraft:stone, without loading any chunk. */
    default BlockLookup blockAt(int x, int y, int z) {
        return BlockLookup.failed("This script cannot read blocks.");
    }

    /**
     * Whether the player is in the air (not on the ground and not in water or lava), or null if it
     * cannot be read, for example if they left.
     */
    default Boolean isPlayerInAir() {
        return null;
    }

    /**
     * The direction the player faces, one of "north", "east", "south" or "west", or null if it cannot be read, for
     * example if they left.
     */
    default String playerFacing() {
        return null;
    }

    /** The position of the Code Block the script was started from as {x, y, z}, or null if there is none. */
    default int[] codeBlockPosition() {
        return null;
    }

    /**
     * The block at a position that may be given relative to the player. This default reads the player's position
     * first; a host that can do both in one step should override it.
     */
    default BlockLookup blockAt(Coordinate x, Coordinate y, Coordinate z) {
        double[] player = needsPlayer(x, y, z) ? playerPosition() : new double[3];
        if (player == null) {
            return BlockLookup.failed(PLAYER_NOT_READABLE);
        }
        return blockAt(x.resolve(player[0]), y.resolve(player[1]), z.resolve(player[2]));
    }

    /**
     * Places a block at a position that may be given relative to the player, without printing to chat. Returns
     * null on success, else why it failed. Like {@link #blockAt(Coordinate, Coordinate, Coordinate)}, a host that
     * can do it in one step should override this.
     */
    default String setBlock(Coordinate x, Coordinate y, Coordinate z, String blockId) {
        double[] player = needsPlayer(x, y, z) ? playerPosition() : new double[3];
        if (player == null) {
            return PLAYER_NOT_READABLE;
        }
        return runSilently("setblock " + x.resolve(player[0]) + " " + y.resolve(player[1]) + " "
                + z.resolve(player[2]) + " " + blockId);
    }

    /**
     * A flat rectangle of blocks between two corners, as colour numbers. This default reads the player's
     * position (if a corner is relative) and then each block; a host that can do it in one step should override it.
     */
    default LayerLookup layer(Coordinate x1, Coordinate y1, Coordinate z1, Coordinate x2, Coordinate y2, Coordinate z2) {
        boolean relative = x1.relative() || y1.relative() || z1.relative() || x2.relative() || y2.relative()
                || z2.relative();
        double[] player = relative ? playerPosition() : new double[3];
        if (player == null) {
            return LayerLookup.failed(PLAYER_NOT_READABLE);
        }
        return Layers.read(x1, y1, z1, x2, y2, z2, player, this::blockAt);
    }

    /**
     * Writes a grid of colour numbers as concrete and terracotta, from the north-west corner at (x, y, z); -1 leaves
     * a block as it is. Returns null, or why nothing was written. This default checks each block with
     * {@link #blockAt(int, int, int)} and places it with a command; a host that can do it in one step should
     * override it.
     */
    default String fillLayer(Coordinate x, Coordinate y, Coordinate z, int rows, int columns, int[] values) {
        boolean relative = x.relative() || y.relative() || z.relative();
        double[] player = relative ? playerPosition() : new double[3];
        if (player == null) {
            return PLAYER_NOT_READABLE;
        }
        String[] failure = new String[1];
        String error = Layers.write(x, y, z, player, rows, columns, values, this::blockAt, (bx, by, bz, id) -> {
            if (failure[0] == null) {
                failure[0] = runSilently("setblock " + bx + " " + by + " " + bz + " " + id);
            }
        });
        return error != null ? error : failure[0];
    }

    /**
     * The colours a map can show: for each map colour number 0 to 255, its colour as 0xRRGGBB, or
     * {@link MapPictures#UNUSED}. Null if this host cannot make maps.
     */
    default int[] mapPalette() {
        return null;
    }

    /**
     * Gives the player a new map showing a 128 x 128 picture, as map colour numbers row by row from the top left,
     * called {@code name} (or the game's own name if null). Returns null on success, else why no map was given.
     */
    default String giveMap(byte[] colours, String name) {
        return CANNOT_MAKE_MAPS;
    }

    /** Told each time the script moves a picture with transform_image(), with the rank of the matrix it used. */
    default void imageTransformed(int rank) {
    }

    /** Told each time the script checks its Matrix Quiz answers, with how many of them were right. */
    default void quizChecked(int right, int questions) {
    }

    String CANNOT_MAKE_MAPS = "This script cannot make maps.";

    String PLAYER_NOT_READABLE = "The player's position could not be read. Are they still in the game?";

    private static boolean needsPlayer(Coordinate x, Coordinate y, Coordinate z) {
        return x.relative() || y.relative() || z.relative();
    }
}
