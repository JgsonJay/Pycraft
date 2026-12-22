package dev.pycraft.python;

import java.math.BigDecimal;

/**
 * One coordinate of a position: either a fixed block number, or a distance from the player as written with
 * {@code ~}. Keeping them apart lets the game work out "where the player is" in the same step as the action,
 * instead of the script asking for the position first.
 */
public record Coordinate(boolean relative, double value) {
    public static Coordinate absolute(int blockNumber) {
        return new Coordinate(false, blockNumber);
    }

    public static Coordinate relative(double offset) {
        return new Coordinate(true, offset);
    }

    /** The block number, given the player's exact position along this axis (ignored for a fixed coordinate). */
    public int resolve(double playerPosition) {
        return relative ? (int) Math.floor(playerPosition + value) : (int) value;
    }

    /** How a command writes this coordinate: a number, or {@code ~} with the offset, for example {@code ~-1}. */
    public String inCommand() {
        if (!relative) {
            return Integer.toString((int) value);
        }
        return value == 0 ? "~" : "~" + BigDecimal.valueOf(value).toPlainString();
    }
}
