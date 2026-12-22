package dev.pycraft.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * The picture chosen for the Image Map block. The picture is copied into the folder scripts run in
 * ({@code .minecraft/pycraft/images}), so the script can open it by a short name that stays the same even if the
 * original file moves, and the script's line {@code IMAGE = ...} is set to that name.
 */
public final class ImageChoice {
    /** The folder, inside the scripts folder, that chosen pictures are copied into. */
    public static final String FOLDER = "images";

    /** Pictures larger than this are refused; a photo from a phone is a few megabytes. */
    public static final long MAX_BYTES = 20L * 1024 * 1024;

    private static final int MAX_NAME_LENGTH = 40;
    private static final Pattern IMAGE_LINE = Pattern.compile("(?m)^IMAGE = .*$");
    /** The version that uses the player's own matrix. */
    public static final String CUSTOM = "custom";

    private static final Pattern SHOW_LINE = Pattern.compile("(?m)^SHOW = .*$");

    /** The versions of the picture the script can put on maps, one Run button each. */
    public static final List<String> SHOWS = List.of("original", "gray", "sheared", CUSTOM);

    /** The matrix the player types for the {@link #CUSTOM} version, written in the script like the quiz's matrices. */
    public static final List<String> CUSTOM_MATRIX = List.of("M");

    private ImageChoice() {
    }

    /** Whether the file name ends in .png, .jpg or .jpeg, in any case. */
    public static boolean isPictureName(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg");
    }

    /**
     * A safe name for the copy: letters, digits, dots, dashes and underscores only (anything else becomes _), not
     * too long, keeping the extension. It can go between quotes in Python as it is.
     */
    public static String safeName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String extension = fileName.substring(dot).toLowerCase(Locale.ROOT);
        String stem = fileName.substring(0, dot).replaceAll("[^A-Za-z0-9._-]", "_");
        if (stem.isEmpty() || stem.chars().allMatch(c -> c == '.')) {
            stem = "picture";
        }
        return stem.substring(0, Math.min(stem.length(), MAX_NAME_LENGTH)) + extension;
    }

    /**
     * Copies a picture into {@code scriptsFolder/images} and returns the name a script opens it by, such as
     * {@code images/cat.png}. Throws an IOException with a message for the player if it is not a PNG or JPG that can
     * be read, is too large, or cannot be copied.
     */
    public static String copyIntoScripts(Path picture, Path scriptsFolder) throws IOException {
        String fileName = picture.getFileName().toString();
        if (!isPictureName(fileName)) {
            throw new IOException("Choose a PNG or JPG picture, not " + fileName + ".");
        }
        if (!Files.isRegularFile(picture)) {
            throw new IOException(fileName + " could not be found.");
        }
        if (Files.size(picture) > MAX_BYTES) {
            throw new IOException(fileName + " is larger than " + MAX_BYTES / 1024 / 1024 + " MB.");
        }
        if (ImageIO.read(picture.toFile()) == null) {
            throw new IOException(fileName + " is not a picture Minecraft can read.");
        }
        Path folder = scriptsFolder.resolve(FOLDER);
        Files.createDirectories(folder);
        String name = safeName(fileName);
        Files.copy(picture, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
        return FOLDER + "/" + name;
    }

    /** The script with its line {@code IMAGE = ...} set to the picture's name; unchanged if it has no such line. */
    public static String withImage(String script, String name) {
        return IMAGE_LINE.matcher(script).replaceFirst(Matcher.quoteReplacement(
                "IMAGE = \"" + name + "\"      # the picture you chose, set by \"Choose image...\" on the Overview tab"));
    }

    /**
     * The script with its line {@code SHOW = ...} set to one of {@link #SHOWS}; unchanged if it has no such line.
     * Throws IllegalArgumentException for any other version.
     */
    public static String withShow(String script, String show) {
        if (!SHOWS.contains(show)) {
            throw new IllegalArgumentException("SHOW must be one of " + SHOWS + ", not " + show);
        }
        return SHOW_LINE.matcher(script).replaceFirst(Matcher.quoteReplacement(
                "SHOW = \"" + show + "\"      # which version to put on maps: \"original\", \"gray\", \"sheared\" or \"custom\""));
    }

    /** The version the script's line {@code SHOW = "..."} asks for, such as "gray", if it has one. */
    public static Optional<String> show(String script) {
        Matcher line = Pattern.compile("(?m)^SHOW = \"([^\"]+)\"").matcher(script);
        return line.find() ? Optional.of(line.group(1)) : Optional.empty();
    }

    /** The picture the script's line {@code IMAGE = "..."} names, if one was chosen. */
    public static Optional<String> chosen(String script) {
        Matcher line = Pattern.compile("(?m)^IMAGE = \"([^\"]+)\"").matcher(script);
        return line.find() ? Optional.of(line.group(1)) : Optional.empty();
    }
}
