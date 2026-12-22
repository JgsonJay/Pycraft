package dev.pycraft.network;

/** Size limits that keep packets under Minecraft's network limits. */
public final class Limits {
    public static final int SCRIPT_LENGTH = 10_000;
    public static final int OUTPUT_LENGTH = 30_000;

    private Limits() {
    }
}
