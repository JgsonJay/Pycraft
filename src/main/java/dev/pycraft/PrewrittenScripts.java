package dev.pycraft;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Loads the Python that a prewritten block starts with, from {@code pycraft/prewritten/<name>.py}. */
public final class PrewrittenScripts {
    private PrewrittenScripts() {
    }

    /** Returns the script's text. A missing file stops the game from starting, so the mistake is found at once. */
    public static String load(String name) {
        String path = "/pycraft/prewritten/" + name + ".py";
        try (var source = PrewrittenScripts.class.getResourceAsStream(path)) {
            if (source == null) {
                throw new IllegalStateException("The prewritten script " + path + " is missing");
            }
            return new String(source.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
