package dev.pycraft.client;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The words of the "About the mod" page on the title screen, kept in {@code assets/pycraft/about.md} and written
 * like a README: lines starting with # are headings and lines starting with - are bullets. A bullet may start with an
 * item's id in braces, such as {@code - {pycraft:gold_trail} Gold Trail: ...}: the page then shows that item's icon
 * at the start of the line, in place of the bullet point. A web address starting with https:// is shown as a link.
 */
public final class AboutPage {
    /** The language key of the title screen button that opens the page. */
    public static final String BUTTON_KEY = "pycraft.about.button";

    private static final String RESOURCE = "/assets/pycraft/about.md";
    /** A bullet that starts with an item's id in braces. */
    private static final Pattern ICON_BULLET = Pattern.compile("^- \\{([a-z0-9_.-]+:[a-z0-9_./-]+)\\} ");
    /** A web address in a line, up to the next space. */
    private static final Pattern LINK = Pattern.compile("https://\\S+");

    private AboutPage() {
    }

    /** The page's lines, as written in the file. */
    public static List<String> load() {
        try (InputStream stream = AboutPage.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("The About page " + RESOURCE + " is missing from the mod.");
            }
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static boolean isHeading(String line) {
        return line.startsWith("#");
    }

    /** The id of the item whose icon starts the line, such as "pycraft:gold_trail", if it has one. */
    public static Optional<String> icon(String line) {
        Matcher bullet = ICON_BULLET.matcher(line);
        return bullet.find() ? Optional.of(bullet.group(1)) : Optional.empty();
    }

    /** The web address in the line, such as the repository's, if it has one. */
    public static Optional<String> link(String line) {
        Matcher link = LINK.matcher(line);
        return link.find() ? Optional.of(link.group()) : Optional.empty();
    }

    /**
     * The line as shown on screen: without the heading marks, with a bullet point for a "- " line, and without the
     * bullet point or the item's id when an icon starts it.
     */
    public static String withoutMarks(String line) {
        if (isHeading(line)) {
            return line.replaceFirst("^#+\\s*", "");
        }
        Matcher iconBullet = ICON_BULLET.matcher(line);
        if (iconBullet.find()) {
            return line.substring(iconBullet.end());
        }
        if (line.startsWith("- ")) {
            return "• " + line.substring(2);
        }
        return line;
    }
}
