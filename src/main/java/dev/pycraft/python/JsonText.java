package dev.pycraft.python;

/** Builds the JSON text components that commands such as /title expect. */
public final class JsonText {
    private JsonText() {
    }

    /** Returns {@code {"text":"..."}} showing the text literally, even if it contains quotes or @a. */
    public static String component(String text) {
        return component(text, null);
    }

    /** Returns {@code {"text":"...","color":"..."}}, or a plain component when the colour is null. */
    public static String component(String text, String colour) {
        StringBuilder json = new StringBuilder("{\"text\":\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> json.append("\\\"");
                case '\\' -> json.append("\\\\");
                case '\n' -> json.append("\\n");
                case '\r' -> json.append("\\r");
                case '\t' -> json.append("\\t");
                default -> {
                    if (c < 0x20 || c == 0x7f) {
                        json.append(String.format("\\u%04x", (int) c));
                    } else {
                        json.append(c);
                    }
                }
            }
        }
        json.append('"');
        if (colour != null) {
            json.append(",\"color\":\"").append(colour).append('"');
        }
        return json.append('}').toString();
    }
}
