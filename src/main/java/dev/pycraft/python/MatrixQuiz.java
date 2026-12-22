package dev.pycraft.python;

import java.util.ArrayList;
import java.util.List;

/**
 * The Matrix Quiz: the outline it transforms (a house with a chimney) and the three transformations it asks for.
 * The answers live here, in the mod, so they are not in the script the player edits.
 */
public final class MatrixQuiz {
    /** The corners of the house, in order round the outline and back to the start: walls, roof and chimney. */
    private static final double[][] CORNERS = {
        {0, 0}, {4, 0}, {4, 3}, {3.5, 3.5}, {3.5, 4.5}, {3, 4.5}, {3, 4}, {2, 5}, {0, 3}, {0, 0},
    };

    /** Points along each side of the outline, this far apart at most, so it plots as a dotted line like a drawing. */
    private static final double POINT_SPACING = 0.25;

    /** How close each coordinate of an answer must be to the right one. */
    private static final double TOLERANCE = 1e-6;

    /** The outline as a 2 x N array: row 0 holds the x of each point, row 1 the y. */
    public static final double[][] HOUSE = outline();

    /** One question: the name of the variable that holds the answer, the matrix that gives it, and a hint. */
    record Task(String name, double[][] matrix, String hint) {
    }

    static final List<Task> TASKS = List.of(
            new Task("sheared", new double[][] {{1, 1}, {0, 1}},
                    "a shear keeps y and adds y to x. Which S gives S @ [x, y] = [x + y, y]?"),
            new Task("rotated", new double[][] {{0, -1}, {1, 0}},
                    "after a quarter turn counter-clockwise, where do [1, 0] and [0, 1] go? They are the columns of R."),
            new Task("scaled", new double[][] {{2, 0}, {0, 2}},
                    "scaling by 2 doubles both x and y, so K has 2 on its diagonal and 0 elsewhere."));

    private MatrixQuiz() {
    }

    /**
     * Checks the player's answers, one per task in order, each a 2 x N array flattened row by row (all x, then all y).
     * For each, null if it is right, else what to look at.
     */
    public static List<String> check(List<double[]> answers) {
        List<String> results = new ArrayList<>();
        for (int i = 0; i < TASKS.size(); i++) {
            Task task = TASKS.get(i);
            double[] answer = i < answers.size() ? answers.get(i) : null;
            if (answer == null || answer.length != 2 * HOUSE[0].length) {
                results.add(task.name() + " should be a 2 x " + HOUSE[0].length
                        + " array like house: the matrix times house, as in M @ house.");
            } else if (!matches(answer, transformed(task.matrix()))) {
                results.add(task.name() + " is not right yet: " + task.hint());
            } else {
                results.add(null);
            }
        }
        return results;
    }

    private static boolean matches(double[] answer, double[][] expected) {
        int points = expected[0].length;
        for (int i = 0; i < points; i++) {
            if (Math.abs(answer[i] - expected[0][i]) > TOLERANCE
                    || Math.abs(answer[points + i] - expected[1][i]) > TOLERANCE) {
                return false;
            }
        }
        return true;
    }

    /** M @ HOUSE. */
    static double[][] transformed(double[][] matrix) {
        int points = HOUSE[0].length;
        double[][] result = new double[2][points];
        for (int i = 0; i < points; i++) {
            result[0][i] = matrix[0][0] * HOUSE[0][i] + matrix[0][1] * HOUSE[1][i];
            result[1][i] = matrix[1][0] * HOUSE[0][i] + matrix[1][1] * HOUSE[1][i];
        }
        return result;
    }

    private static double[][] outline() {
        List<double[]> points = new ArrayList<>();
        for (int corner = 0; corner + 1 < CORNERS.length; corner++) {
            double[] from = CORNERS[corner];
            double[] to = CORNERS[corner + 1];
            int steps = (int) Math.ceil(Math.hypot(to[0] - from[0], to[1] - from[1]) / POINT_SPACING);
            for (int step = 0; step < steps; step++) {
                double along = (double) step / steps;
                points.add(new double[] {from[0] + along * (to[0] - from[0]), from[1] + along * (to[1] - from[1])});
            }
        }
        points.add(CORNERS[CORNERS.length - 1]);
        double[][] house = new double[2][points.size()];
        for (int i = 0; i < points.size(); i++) {
            house[0][i] = points.get(i)[0];
            house[1][i] = points.get(i)[1];
        }
        return house;
    }
}
