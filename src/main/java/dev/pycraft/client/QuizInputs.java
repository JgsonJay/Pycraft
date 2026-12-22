package dev.pycraft.client;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The number boxes of the Matrix Quiz (and of Image Map's own matrix) and the lines of the script they stand for. Each matrix is written in the script as
 * {@code S = np.array([[a, b],} on one line and {@code [c, d]])} on the next; the boxes read the four numbers from
 * there and, when Run is pressed, write what the player typed back into those lines, so the boxes and the Python code
 * tab always agree.
 */
public final class QuizInputs {
    /** The matrices the quiz asks for, in the order of their boxes. */
    public static final List<String> MATRICES = List.of("S", "R", "K");

    /** How many characters a box takes, enough for numbers like -0.25 or 1/2. */
    public static final int MAX_LENGTH = 8;

    /** A whole number, a decimal or a fraction of the two, optionally negative: 1, -1, 0.5, .5, 1/2, -3/4. */
    private static final Pattern NUMBER = Pattern.compile("-?(\\d+(\\.\\d*)?|\\.\\d+)(/(\\d+(\\.\\d*)?|\\.\\d+))?");

    private static final String ENTRY = "[ \\t]*([^,\\]\\n]*?)[ \\t]*";

    private QuizInputs() {
    }

    private static Pattern linesOf(String matrix) {
        return Pattern.compile("(?m)^" + matrix + " = np\\.array\\(\\[\\[" + ENTRY + "," + ENTRY + "\\],[ \\t]*\\n[ \\t]*\\["
                + ENTRY + "," + ENTRY + "\\]\\]\\)");
    }

    /**
     * The four numbers of each matrix as the script has them, row by row, or empty if the script no longer has all
     * three matrices written in the usual two lines (someone rewrote them on the Python code tab).
     */
    public static Optional<Map<String, List<String>>> read(String script) {
        return read(script, MATRICES);
    }

    /** The same for any matrices written in a script in the usual two lines, such as Image Map's M. */
    public static Optional<Map<String, List<String>>> read(String script, List<String> matrices) {
        Map<String, List<String>> entries = new LinkedHashMap<>();
        for (String matrix : matrices) {
            Matcher lines = linesOf(matrix).matcher(script);
            if (!lines.find()) {
                return Optional.empty();
            }
            entries.put(matrix, List.of(lines.group(1), lines.group(2), lines.group(3), lines.group(4)));
        }
        return Optional.of(entries);
    }

    /** Whether a box holds a number Python reads the same way: a whole number, a decimal, or a fraction not over 0. */
    public static boolean isNumber(String text) {
        String trimmed = text.trim();
        if (!NUMBER.matcher(trimmed).matches()) {
            return false;
        }
        int slash = trimmed.indexOf('/');
        return slash < 0 || Double.parseDouble(trimmed.substring(slash + 1)) != 0;
    }

    /** The boxes that do not hold a number, as "S" with the place of the box (0 to 3, row by row) in each list. */
    public static Map<String, List<Integer>> problems(Map<String, List<String>> entries) {
        Map<String, List<Integer>> problems = new LinkedHashMap<>();
        entries.forEach((matrix, numbers) -> {
            List<Integer> wrong = new ArrayList<>();
            for (int i = 0; i < numbers.size(); i++) {
                if (!isNumber(numbers.get(i))) {
                    wrong.add(i);
                }
            }
            if (!wrong.isEmpty()) {
                problems.put(matrix, wrong);
            }
        });
        return problems;
    }

    /** The script with each matrix's two lines holding the numbers typed in its boxes; every box must hold a number. */
    public static String write(String script, Map<String, List<String>> entries) {
        String result = script;
        for (String matrix : entries.keySet()) {
            List<String> numbers = entries.get(matrix).stream().map(String::trim).toList();
            String indent = " ".repeat((matrix + " = np.array([").length());
            String lines = matrix + " = np.array([[" + numbers.get(0) + ", " + numbers.get(1) + "],\n" + indent + "["
                    + numbers.get(2) + ", " + numbers.get(3) + "]])";
            result = linesOf(matrix).matcher(result).replaceFirst(Matcher.quoteReplacement(lines));
        }
        return result;
    }
}
