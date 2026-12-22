package dev.pycraft.python;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * What a script's {@code minecraft} library can ask of the game. Each request from the script's Python process
 * arrives here (see {@link ScriptConnection}) and is answered through the {@link ScriptHost} of that script. The
 * answers are plain values (text, numbers, lists, true/false or nothing) so that they can be sent back as JSON.
 */
public final class MinecraftBridge {
    /** Every library function targets the player who pressed Run, never other players. */
    static final String TARGET = "@s";

    /** The largest stack of any item in Minecraft. */
    static final int MAX_GIVE_COUNT = 64;
    static final int MAX_ANNOUNCEMENT_LENGTH = 200;
    static final int MAX_CHAT_LENGTH = 500;
    /** The colours chat() may use: numbers blue, variables red, a title gold. */
    static final Set<String> CHAT_COLOURS = Set.of("blue", "red", "gold");

    private final ScriptHost commands;

    public MinecraftBridge(ScriptHost commands) {
        this.commands = commands;
    }

    public int maxGiveCount() {
        return MAX_GIVE_COUNT;
    }

    /** Gives the player who pressed Run some of the item. Returns null on success, else an error message. */
    public String give(String itemName, int count) {
        String id = ResourceNames.toId(itemName);
        if (id == null) {
            return "'" + itemName + "' is not a valid item name. Try something like give(\"apple\").";
        }
        if (count < 1 || count > MAX_GIVE_COUNT) {
            return "count must be from 1 to " + MAX_GIVE_COUNT + ", not " + count + ".";
        }
        return commands.run("give " + TARGET + " " + id + " " + count);
    }

    /** The longest name a map from {@link #plotMap} can have. */
    public static final int MAX_MAP_NAME = 50;

    /**
     * Gives the player who pressed Run a map showing a 128 x 128 picture, each pixel as 0xRRGGBB or -1 for
     * see-through, row by row from the top left. The map item is called {@code name}, such as "Picture: row 1,
     * column 2", or keeps the game's own name if it is null or blank. Returns null on success, else an error message.
     */
    public String plotMap(int[] pixels, String name) {
        if (pixels.length != MapPictures.SIZE * MapPictures.SIZE) {
            return "A map picture must be " + MapPictures.SIZE + " x " + MapPictures.SIZE + " pixels, not "
                    + pixels.length + " pixels.";
        }
        int[] palette = commands.mapPalette();
        if (palette == null) {
            return ScriptHost.CANNOT_MAKE_MAPS;
        }
        if (name != null && name.length() > MAX_MAP_NAME) {
            return "A map's name can be at most " + MAX_MAP_NAME + " characters, not " + name.length() + ".";
        }
        String itemName = name == null || name.isBlank() ? null : name;
        return commands.giveMap(MapPictures.toMapColours(pixels, palette), itemName);
    }

    /** Notes that the script moved a picture with transform_image(), by a matrix of this rank (0, 1 or 2). */
    public Object imageTransformed(int rank) {
        commands.imageTransformed(rank);
        return null;
    }

    /** The outline the Matrix Quiz transforms, as [[x of each point], [y of each point]]. */
    public List<List<Double>> quizShape() {
        List<List<Double>> rows = new ArrayList<>();
        for (double[] row : MatrixQuiz.HOUSE) {
            rows.add(Arrays.stream(row).boxed().toList());
        }
        return rows;
    }

    /**
     * Checks the Matrix Quiz answers (each a 2 x N array flattened row by row, or null if it was not an array of
     * numbers). For each, null if it is right, else what to look at.
     */
    public List<String> checkQuiz(List<double[]> answers) {
        List<String> hints = MatrixQuiz.check(answers);
        int right = (int) hints.stream().filter(Objects::isNull).count();
        commands.quizChecked(right, hints.size());
        return hints;
    }

    /** The player's position as [x, y, z], or an error message if it cannot be read. */
    public Object playerPosition() {
        double[] position = commands.playerPosition();
        if (position == null) {
            return ScriptHost.PLAYER_NOT_READABLE;
        }
        return List.of(position[0], position[1], position[2]);
    }

    /**
     * Places a block at a position, replacing what is there. Each coordinate is either a block number or, when its
     * flag is true, a distance from the player. Returns null on success, else an error message.
     */
    public String setBlock(boolean relativeX, double x, boolean relativeY, double y, boolean relativeZ, double z,
            String blockName) {
        String id = ResourceNames.toId(blockName);
        if (id == null) {
            return "'" + blockName + "' is not a valid block name. Try something like mc.set(~, ~3, ~, \"stone\").";
        }
        return commands.setBlock(new Coordinate(relativeX, x), new Coordinate(relativeY, y),
                new Coordinate(relativeZ, z), id);
    }

    /** Whether the player is in the air, or an error message if it cannot be read. */
    public Object isInAir() {
        Boolean inAir = commands.isPlayerInAir();
        if (inAir == null) {
            return "Whether the player is in the air could not be read. Are they still in the game?";
        }
        return inAir;
    }

    /** The direction the player faces, such as "north", or an error message if it cannot be read. */
    public String facing() {
        String facing = commands.playerFacing();
        return facing != null ? facing : "The direction the player faces could not be read. Are they still in the game?";
    }

    /** The Code Block running the script as [x, y, z], or an error message if it was not started from one. */
    public Object blockPosition() {
        int[] position = commands.codeBlockPosition();
        if (position == null) {
            return "This script was not started from a Code Block, so it has no block position.";
        }
        return List.of(position[0], position[1], position[2]);
    }

    /** The block at a position as [block id, error], where exactly one of the two is null. */
    public List<String> blockAt(boolean relativeX, double x, boolean relativeY, double y, boolean relativeZ, double z) {
        BlockLookup lookup = commands.blockAt(new Coordinate(relativeX, x), new Coordinate(relativeY, y),
                new Coordinate(relativeZ, z));
        return Arrays.asList(lookup.blockId(), lookup.error());
    }

    /** A flat rectangle of blocks as [rows, columns, value, value, ...] from the north-west corner, or an error. */
    public Object layer(boolean relativeX1, double x1, boolean relativeY1, double y1, boolean relativeZ1, double z1,
            boolean relativeX2, double x2, boolean relativeY2, double y2, boolean relativeZ2, double z2) {
        LayerLookup layer = commands.layer(new Coordinate(relativeX1, x1), new Coordinate(relativeY1, y1),
                new Coordinate(relativeZ1, z1), new Coordinate(relativeX2, x2), new Coordinate(relativeY2, y2),
                new Coordinate(relativeZ2, z2));
        if (layer.error() != null) {
            return layer.error();
        }
        List<Integer> result = new ArrayList<>(2 + layer.values().length);
        result.add(layer.rows());
        result.add(layer.columns());
        for (int value : layer.values()) {
            result.add(value);
        }
        return result;
    }

    /**
     * Writes rows x columns colour numbers (row by row) as concrete and terracotta, with the first at the corner, which is a block
     * number or, when its flag is true, a distance from the player. Returns null on success, else an error message.
     */
    public String fillLayer(boolean relativeX, double x, boolean relativeY, double y, boolean relativeZ, double z,
            int rows, int columns, int[] values) {
        return commands.fillLayer(new Coordinate(relativeX, x), new Coordinate(relativeY, y),
                new Coordinate(relativeZ, z), rows, columns, values);
    }

    /** Shows the text as a large banner across the player's screen. Returns null on success, else an error. */
    public String announce(String text) {
        if (text.isBlank()) {
            return "announce() needs some text to show, like announce(\"Round 1\").";
        }
        if (text.length() > MAX_ANNOUNCEMENT_LENGTH) {
            return "The announcement is " + text.length() + " characters long; the limit is "
                    + MAX_ANNOUNCEMENT_LENGTH + ".";
        }
        return commands.runSilently("title " + TARGET + " title " + JsonText.component(text));
    }

    /**
     * Shows a chat message to the player only, made of parts each in its own colour ({@code null} for the usual
     * colour), in order. Returns null on success, else an error.
     */
    public String chat(List<String> texts, List<String> colours) {
        String whole = String.join("", texts);
        if (whole.isBlank()) {
            return "chat() needs some text to show, like chat(\"Hello\").";
        }
        if (whole.length() > MAX_CHAT_LENGTH) {
            return "The chat message is " + whole.length() + " characters long; the limit is " + MAX_CHAT_LENGTH + ".";
        }
        // the empty first part keeps the later parts from taking on the first part's colour
        StringBuilder message = new StringBuilder("[\"\"");
        for (int i = 0; i < texts.size(); i++) {
            String colour = colours.get(i);
            if (colour != null && !CHAT_COLOURS.contains(colour)) {
                return "chat() cannot use the colour " + colour + ".";
            }
            message.append(',').append(JsonText.component(texts.get(i), colour));
        }
        return commands.runSilently("tellraw " + TARGET + " " + message.append(']'));
    }
}
