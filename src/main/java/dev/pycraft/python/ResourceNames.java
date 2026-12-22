package dev.pycraft.python;

import java.util.Locale;
import java.util.regex.Pattern;

/** Turns the names players type, such as "Golden Apple", into ids such as minecraft:golden_apple. */
public final class ResourceNames {
    private static final Pattern VALID_ID = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    private ResourceNames() {
    }

    /**
     * Returns the id for a typed item or block name, or null if the name could not be an id.
     * Only plain id characters are allowed, so a name can never add extra parts to a command.
     */
    public static String toId(String typedName) {
        String name = typedName.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", "_");
        String id = name.contains(":") ? name : "minecraft:" + name;
        return VALID_ID.matcher(id).matches() ? id : null;
    }
}
