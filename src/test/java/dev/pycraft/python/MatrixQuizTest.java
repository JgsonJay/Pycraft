package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

class MatrixQuizTest {
    /** A 2 x N array flattened row by row, as check_quiz receives it. */
    private static double[] flat(double[][] points) {
        double[] flat = Arrays.copyOf(points[0], 2 * points[0].length);
        System.arraycopy(points[1], 0, flat, points[0].length, points[1].length);
        return flat;
    }

    private static double[] times(double[][] matrix) {
        return flat(MatrixQuiz.transformed(matrix));
    }

    @Test
    void theHouseIsAClosedOutlineOfPointsAtMostAQuarterApart() {
        double[][] house = MatrixQuiz.HOUSE;
        int last = house[0].length - 1;
        assertEquals(0, house[0][0]);
        assertEquals(house[0][0], house[0][last], "it ends where it starts");
        assertEquals(house[1][0], house[1][last]);
        for (int i = 1; i <= last; i++) {
            assertTrue(Math.hypot(house[0][i] - house[0][i - 1], house[1][i] - house[1][i - 1]) <= 0.25 + 1e-9,
                    "points " + (i - 1) + " and " + i + " are close");
        }
    }

    @Test
    void theRightMatricesScoreThreeOutOfThree() {
        List<String> results = MatrixQuiz.check(List.of(times(new double[][] {{1, 1}, {0, 1}}),
                times(new double[][] {{0, -1}, {1, 0}}), times(new double[][] {{2, 0}, {0, 2}})));
        assertEquals(Arrays.asList(null, null, null), results);
    }

    @Test
    void wrongAnswersGetAHintAndTheAnswersAreNotGivenAway() {
        double[] identity = times(new double[][] {{1, 0}, {0, 1}});
        double[] clockwise = times(new double[][] {{0, 1}, {-1, 0}});
        List<String> results = MatrixQuiz.check(List.of(identity, clockwise, new double[3]));
        assertTrue(results.get(0).startsWith("sheared is not right yet: a shear keeps y"), results.get(0));
        assertTrue(results.get(1).startsWith("rotated is not right yet"), "a clockwise turn is not counter-clockwise");
        assertTrue(results.get(2).startsWith("scaled should be a 2 x " + MatrixQuiz.HOUSE[0].length), results.get(2));
        for (String hint : results) {
            assertTrue(!hint.contains("[[1, 1]") && !hint.contains("[[0, -1]") && !hint.contains("[[2, 0]"), hint);
        }
    }

    @Test
    void aMissingAnswerIsWrongNotAnError() {
        List<String> results = MatrixQuiz.check(Arrays.asList(null, null));
        assertEquals(3, results.size());
        results.forEach(hint -> assertTrue(hint.contains("should be a 2 x"), hint));
        assertNull(MatrixQuiz.check(List.of(times(new double[][] {{1, 1}, {0, 1}}))).get(0));
    }
}
