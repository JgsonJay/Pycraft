package dev.pycraft.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.pycraft.PrewrittenScripts;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class QuizInputsTest {
    private static final String QUIZ = PrewrittenScripts.load("matrix_quiz");

    @Test
    void theBoxesStartAsTheIdentityMatricesOfTheScript() {
        Map<String, List<String>> identity = Map.of("S", List.of("1", "0", "0", "1"), "R", List.of("1", "0", "0", "1"),
                "K", List.of("1", "0", "0", "1"));
        assertEquals(Optional.of(identity), QuizInputs.read(QUIZ));
    }

    @Test
    void whatIsTypedIsWrittenIntoTheMatrixLinesAndReadBackTheSame() {
        Map<String, List<String>> typed = Map.of("S", List.of("1", "1", "0", "1"), "R", List.of("0", "-1", "1", "0"),
                "K", List.of("1/2", "0", "0", "-0.5"));
        String script = QuizInputs.write(QUIZ, typed);
        assertTrue(script.contains("R = np.array([[0, -1],\n              [1, 0]])"), script);
        assertTrue(script.contains("K = np.array([[1/2, 0],\n              [0, -0.5]])"), script);
        assertEquals(Optional.of(typed), QuizInputs.read(script));
        // only the numbers change; the new ones are longer by 1 (-1), 2 (1/2) and 3 (-0.5) characters
        assertEquals(QUIZ.length() + 6, script.length());
    }

    @Test
    void onlyNumbersPythonReadsTheSameWayAreAccepted() {
        for (String number : List.of("1", "-1", "0.5", ".5", "2.", "1/2", "-3/4", " 7 ")) {
            assertTrue(QuizInputs.isNumber(number), number);
        }
        for (String notANumber : List.of("", "-", "a", "1/0", "1/0.0", "1e5", "(1)", "1+1", "--1", "1/2/3", "np.pi")) {
            assertFalse(QuizInputs.isNumber(notANumber), notANumber);
        }
    }

    @Test
    void problemsNameEachBoxThatIsNotANumber() {
        Map<String, List<String>> typed = Map.of("S", List.of("1", "x", "0", "1"), "R", List.of("0", "-1", "1", "0"),
                "K", List.of("", "0", "0", "2"));
        assertEquals(Map.of("S", List.of(1), "K", List.of(0)), QuizInputs.problems(typed));
    }

    @Test
    void aScriptWhoseMatrixLinesWereRewrittenHasNoBoxes() {
        assertEquals(Optional.empty(), QuizInputs.read(QUIZ.replace("R = np.array([[1, 0],", "R = np.eye(2)\nX = ([[1, 0],")));
    }
}
