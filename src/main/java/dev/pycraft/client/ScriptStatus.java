package dev.pycraft.client;

import dev.pycraft.network.ServerNetworking;
import java.util.List;

/** Reads a finished script's console to say in a line how it ended, for screens that do not show the console. */
public final class ScriptStatus {
    private ScriptStatus() {
    }

    /** The last line of a Python error (such as "NameError: name 'x' is not defined"), or null if there is none. */
    public static String firstErrorLine(String console) {
        if (!console.contains("Traceback (most recent call last):")) {
            return null;
        }
        String[] lines = console.strip().split("\n");
        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].strip();
            if (!line.isEmpty() && !line.startsWith("File ") && !line.startsWith("Script stopped")) {
                return line;
            }
        }
        return null;
    }

    /** Whether the script printed anything besides the mod's own closing line, so it is worth pointing to. */
    public static boolean printedSomething(String console) {
        return console.lines().anyMatch(line -> !line.isBlank() && !line.startsWith("Script stopped"));
    }

    /** Whether Run was refused because another script was still running, so this one never started. */
    public static boolean didNotStart(String console) {
        return console.strip().equals(ServerNetworking.ALREADY_RUNNING);
    }

    /**
     * The one line the script printed, or null if it printed nothing or more than one line, so that a short message
     * (such as "Choose a picture first") can be shown where the player is looking instead of on another tab.
     */
    public static String onlyLine(String console) {
        List<String> lines = console.lines().map(String::strip)
                .filter(line -> !line.isEmpty() && !line.startsWith("Script stopped")).toList();
        return lines.size() == 1 ? lines.get(0) : null;
    }

    /** Whether the script was stopped (by Stop, or because its block was removed) rather than ending by itself. */
    public static boolean wasStopped(String console) {
        return console.stripTrailing().endsWith("Script stopped.")
                || console.stripTrailing().endsWith("was removed.");
    }
}
