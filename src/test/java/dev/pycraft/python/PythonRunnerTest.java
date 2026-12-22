package dev.pycraft.python;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/** One runner is shared by all tests, as in the game: GraalPy allows one native-module context per JVM. */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class PythonRunnerTest {
    private static final PythonRunner RUNNER = new PythonRunner();

    private static final ScriptHost NO_COMMANDS = command -> "no commands in this test";

    private static CompletableFuture<String> start(String script) {
        return start(script, NO_COMMANDS);
    }

    private static CompletableFuture<String> start(String script, ScriptHost commands) {
        CompletableFuture<String> result = new CompletableFuture<>();
        boolean started = RUNNER.run(script, commands, (output, finished) -> {
            if (finished) {
                result.complete(output);
            }
        });
        assertTrue(started, "runner should be idle");
        return result;
    }

    /** Runs the script to its end and returns what the runner reported: whether it succeeded. */
    private static boolean succeeds(String script) throws Exception {
        CompletableFuture<Boolean> succeeded = new CompletableFuture<>();
        CompletableFuture<String> ended = new CompletableFuture<>();
        assertTrue(RUNNER.run(script, NO_COMMANDS, (output, finished) -> {
            if (finished) {
                ended.complete(output);
            }
        }, null, succeeded::complete), "runner should be idle");
        ended.get(60, TimeUnit.SECONDS);
        assertTrue(succeeded.isDone(), "success is reported before the last output");
        return succeeded.join();
    }

    private static String runToEnd(String script) throws Exception {
        return start(script).get(60, TimeUnit.SECONDS);
    }

    @Test
    @Order(1)
    void firstRunNeverShowsEngineStartupNotices() throws Exception {
        List<String> everythingShown = new CopyOnWriteArrayList<>();
        CompletableFuture<String> result = new CompletableFuture<>();
        assertTrue(RUNNER.run("print(2 + 3)", NO_COMMANDS, (output, finished) -> {
            everythingShown.add(output);
            if (finished) {
                result.complete(output);
            }
        }));
        assertEquals("5\n", result.get(60, TimeUnit.SECONDS));
        for (String shown : everythingShown) {
            assertFalse(shown.contains("polyglot") || shown.contains("WARNING"), shown);
        }
    }

    @Test
    @Order(2)
    void syntaxErrorIsReportedNotThrown() throws Exception {
        String output = runToEnd("print(2 +");
        assertTrue(output.contains("SyntaxError"), output);
    }

    @Test
    @Order(3)
    void runtimeErrorShowsTracebackWithLineNumber() throws Exception {
        String output = runToEnd("x = 1\nprint(1 / 0)");
        assertTrue(output.contains("ZeroDivisionError"), output);
        assertTrue(output.contains("line 2"), output);
    }

    @Test
    @Order(4)
    void scriptsDoNotShareVariables() throws Exception {
        runToEnd("secret = 42");
        assertTrue(runToEnd("print(secret)").contains("NameError"));
    }

    @Test
    @Order(5)
    void numpyWorks() throws Exception {
        String output = runToEnd("import numpy as np\nprint(np.array([[1, 2], [3, 4]]) @ np.array([[0, 1], [1, 0]]))");
        assertEquals("[[2 1]\n [4 3]]\n", output);
    }

    @Test
    @Order(6)
    void stopCancelsInfiniteLoopAndRunnerStillWorks() throws Exception {
        CompletableFuture<String> loop = start("print('started')\nwhile True:\n    pass");
        Thread.sleep(1500);
        assertTrue(RUNNER.isRunning());
        RUNNER.stop();
        String output = loop.get(30, TimeUnit.SECONDS);
        assertTrue(output.contains("Script stopped."), output);
        assertEquals("still works\n", runToEnd("print('still works')"));
    }

    @Test
    @Order(7)
    void secondScriptIsRefusedWhileOneIsRunning() throws Exception {
        CompletableFuture<String> sleeper = start("import time\ntime.sleep(2)");
        assertFalse(RUNNER.run("print(1)", NO_COMMANDS, (output, finished) -> { }));
        sleeper.get(30, TimeUnit.SECONDS);
    }

    @Test
    @Order(8)
    void outputFloodIsCappedAndCanBeStopped() throws Exception {
        CompletableFuture<String> flood = start("while True:\n    print('x' * 100)");
        Thread.sleep(1500);
        RUNNER.stop();
        String output = flood.get(30, TimeUnit.SECONDS);
        assertTrue(output.contains("output truncated"), "output was not capped");
        assertTrue(output.endsWith("... (output truncated)\nScript stopped.\n"),
                "the console must still say the script stopped: ..." + output.substring(Math.max(0, output.length() - 80)));
        assertTrue(output.length() < 70_000, "output length " + output.length());
    }

    @Test
    @Order(9)
    void stopInterruptsASleepingScript() throws Exception {
        CompletableFuture<String> sleeper = start("import time\ntime.sleep(1000)");
        Thread.sleep(1000);
        RUNNER.stop();
        assertTrue(sleeper.get(30, TimeUnit.SECONDS).contains("Script stopped."));
    }

    @Test
    @Order(10)
    void waitingForKeyboardInputDoesNotHangTheGame() throws Exception {
        String output = runToEnd("input('name? ')");
        assertTrue(output.contains("EOFError") || output.contains("Error"), output);
    }

    @Test
    @Order(11)
    void runawayRecursionIsAnErrorNotACrash() throws Exception {
        String output = runToEnd("def f():\n    f()\nf()");
        assertTrue(output.contains("RecursionError"), output);
    }

    @Test
    @Order(12)
    void stopWhenNothingIsRunningDoesNothing() throws Exception {
        RUNNER.stop();
        assertEquals("ok\n", runToEnd("print('ok')"));
    }

    @Test
    @Order(13)
    void slowOutputListenerDoesNotBlockTheScript() throws Exception {
        CompletableFuture<String> result = new CompletableFuture<>();
        long started = System.nanoTime();
        assertTrue(RUNNER.run("for i in range(200):\n    print(i)", NO_COMMANDS, (output, finished) -> {
            if (!finished) {
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            } else {
                result.complete(output);
            }
        }));
        String output = result.get(30, TimeUnit.SECONDS);
        assertTrue(output.endsWith("199\n"), output);
        assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 10_000);
    }

    /** Runs a script whose commands are recorded and succeed; returns the commands that were sent. */
    private static List<String> commandsSentBy(String script) throws Exception {
        List<String> sent = new CopyOnWriteArrayList<>();
        start(script, command -> {
            sent.add(command);
            return null;
        }).get(60, TimeUnit.SECONDS);
        return sent;
    }

    @Test
    @Order(14)
    void giveAppleSendsTheGiveCommandWithTheFullItemId() throws Exception {
        assertEquals(List.of("give @s minecraft:apple 1"),
                commandsSentBy("from minecraft import give\ngive(\"apple\")"));
    }

    @Test
    @Order(15)
    void giveAcceptsFriendlyAndFullyQualifiedNames() throws Exception {
        assertEquals(List.of("give @s minecraft:golden_apple 1", "give @s minecraft:apple 1"),
                commandsSentBy("import minecraft\nminecraft.give(\"Golden Apple\")\nminecraft.give(\"minecraft:apple\")"));
    }

    @Test
    @Order(16)
    void giveRejectsNamesThatCouldChangeTheCommandAndSendsNothing() throws Exception {
        String script = String.join("\n",
                "from minecraft import give, MinecraftError",
                "for name in ['', '   ', 'apple; kill @a', 'apple[count=99]', 'apple @s', 'apple#x', 'A:B:C']:",
                "    try:",
                "        give(name)",
                "        print('ACCEPTED', repr(name))",
                "    except MinecraftError:",
                "        pass");
        assertEquals(List.of(), commandsSentBy(script));
        assertEquals("", runToEnd(script));
    }

    @Test
    @Order(17)
    void minecraftRefusalBecomesAnErrorTheScriptCanCatch() throws Exception {
        String script = "import minecraft\ntry:\n    minecraft.give('appel')\n"
                + "except minecraft.MinecraftError as e:\n    print('caught:', e)";
        String output = start(script, command -> "Unknown item 'minecraft:appel'").get(60, TimeUnit.SECONDS);
        assertEquals("caught: Unknown item 'minecraft:appel'\n", output);
    }

    @Test
    @Order(18)
    void unhandledRefusalShowsAsATracebackNamingTheLine() throws Exception {
        String output = start("from minecraft import give\n\ngive('appel')", command -> "Unknown item")
                .get(60, TimeUnit.SECONDS);
        assertTrue(output.contains("MinecraftError: Unknown item"), output);
        assertTrue(output.contains("line 3"), output);
    }

    @Test
    @Order(19)
    void giveNeedsTextNotANumber() throws Exception {
        String output = runToEnd("from minecraft import give\ngive(5)");
        assertTrue(output.contains("TypeError"), output);
    }

    @Test
    @Order(20)
    void scriptsCannotReachJavaThroughTheBridge() throws Exception {
        String output = runToEnd("import java\njava.type('java.lang.System').exit(0)");
        assertTrue(output.contains("Error"), output);
    }

    @Test
    @Order(21)
    void giveWithACountSendsThatCount() throws Exception {
        assertEquals(List.of("give @s minecraft:apple 5", "give @s minecraft:apple 64", "give @s minecraft:apple 1"),
                commandsSentBy("from minecraft import give\ngive('apple', 5)\ngive('apple', 64)\ngive('apple', count=1)"));
    }

    @Test
    @Order(22)
    void giveRefusesCountsOutsideOneToSixtyFourAndSendsNothing() throws Exception {
        String script = String.join("\n",
                "from minecraft import give",
                "for count in [0, -1, 65, 1000, 10**30]:",
                "    try:",
                "        give('apple', count)",
                "        print('ACCEPTED', count)",
                "    except ValueError as problem:",
                "        print(problem)");
        assertEquals(List.of(), commandsSentBy(script));
        String output = runToEnd(script);
        assertTrue(output.contains("count must be from 1 to 64, not 65"), output);
        assertFalse(output.contains("ACCEPTED"), output);
    }

    @Test
    @Order(23)
    void giveRefusesCountsThatAreNotWholeNumbers() throws Exception {
        String script = String.join("\n",
                "from minecraft import give",
                "for count in [2.5, '5', True, None]:",
                "    try:",
                "        give('apple', count)",
                "        print('ACCEPTED', count)",
                "    except TypeError:",
                "        print('type error')");
        assertEquals(List.of(), commandsSentBy(script));
        assertEquals("type error\n".repeat(4), runToEnd(script));
    }

    @Test
    @Order(24)
    void announceSendsATitleCommandToTheSelectedPlayer() throws Exception {
        assertEquals(List.of("title @s title {\"text\":\"Round 1\"}"),
                commandsSentBy("from minecraft import announce\nannounce('Round 1')"));
    }

    @Test
    @Order(25)
    void announceShowsQuotesAndSelectorsAsPlainText() throws Exception {
        assertEquals(List.of("title @s title {\"text\":\"say \\\"hi\\\" @a \\\\ x\"}"),
                commandsSentBy("from minecraft import announce\nannounce('say \"hi\" @a \\\\ x')"));
    }

    @Test
    @Order(26)
    void announceRefusesEmptyOrOverlongTextAndNonText() throws Exception {
        String script = String.join("\n",
                "from minecraft import announce, MinecraftError",
                "for text in ['', '   ', 'x' * 201]:",
                "    try:",
                "        announce(text)",
                "        print('ACCEPTED')",
                "    except MinecraftError:",
                "        print('refused')",
                "for other in [None, True, ['a'], b'x']:",
                "    try:",
                "        announce(other)",
                "        print('ACCEPTED')",
                "    except TypeError:",
                "        print('type error')");
        assertEquals(List.of(), commandsSentBy(script));
        assertEquals("refused\nrefused\nrefused\n" + "type error\n".repeat(4), runToEnd(script));
    }

    @Test
    @Order(68)
    void announceShowsNumbersAsTextLikePrintDoes() throws Exception {
        String script = "import minecraft as mc\nimport numpy as np\n"
                + "mc.announce(10)\nmc.announce(0)\nmc.announce(-3)\nmc.announce(2.5)\nmc.announce(np.int64(7))";
        assertEquals(List.of("title @s title {\"text\":\"10\"}", "title @s title {\"text\":\"0\"}",
                        "title @s title {\"text\":\"-3\"}", "title @s title {\"text\":\"2.5\"}",
                        "title @s title {\"text\":\"7\"}"),
                commandsSentBy(script));
    }

    @Test
    @Order(69)
    void countdownAnnouncesTenDownToZeroInOrderAndThenEnds() throws Exception {
        // the real script waits a second between numbers; here the wait is shortened so the test is quick
        String script = dev.pycraft.PrewrittenScripts.load("countdown").replace("time.sleep(1)", "time.sleep(0.01)");
        assertTrue(script.contains("time.sleep(0.01)"), "the test must shorten the wait it is replacing");
        List<String> expected = new java.util.ArrayList<>();
        for (int i = 10; i >= 0; i--) {
            expected.add("title @s title {\"text\":\"" + i + "\"}");
        }
        assertEquals(expected, commandsSentBy(script));
        assertEquals("", runToEnd(script.replace("mc.announce(i)", "pass")));
    }

    @Test
    @Order(27)
    void oneImportGivesAccessToEveryFunctionInThreeStyles() throws Exception {
        String script = String.join("\n",
                "import minecraft",
                "minecraft.give('apple')",
                "minecraft.announce('A')",
                "",
                "from minecraft import *",
                "give('stick', 2)",
                "announce('B')",
                "",
                "import minecraft as mc",
                "mc.give('dirt')");
        assertEquals(List.of("give @s minecraft:apple 1", "title @s title {\"text\":\"A\"}",
                        "give @s minecraft:stick 2", "title @s title {\"text\":\"B\"}",
                        "give @s minecraft:dirt 1"),
                commandsSentBy(script));
    }

    @Test
    @Order(28)
    void starImportExportsOnlyThingsMeantForPlayers() throws Exception {
        String names = runToEnd("from minecraft import *\nprint(sorted(n for n in dir() if not n.startswith('_')))");
        assertEquals("['MAX_GIVE_COUNT', 'MinecraftError', 'announce', 'block_position', 'chat', 'check_quiz', 'facing', 'from_array', 'from_points', 'get', 'give', 'image_map', 'is_air', 'load_image', 'player_position', 'plot_map', 'quiz_shape', 'rel', 'to_array', 'to_points', 'transform_image']\n", names);
    }

    @Test
    @Order(28)
    void anOldCamelCaseNameSaysItsNewName() throws Exception {
        String output = runToEnd("import minecraft as mc\ntry:\n    mc.toArray\nexcept AttributeError as error:\n    print(error)");
        assertEquals("mc.toArray is now mc.to_array\n", output);
    }

    /** A host that reports a fixed position and ignores commands. */
    private static ScriptHost standingAt(double x, double y, double z) {
        return new ScriptHost() {
            @Override
            public String run(String command) {
                return null;
            }

            @Override
            public double[] playerPosition() {
                return new double[] {x, y, z};
            }
        };
    }

    @Test
    @Order(29)
    void playerPositionReturnsTheBlockAsATupleOfWholeNumbers() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "position = mc.player_position()",
                "print(position)",
                "print(type(position).__name__, [type(v).__name__ for v in position])",
                "x, y, z = position",
                "print(x + y + z)");
        assertEquals("(100, 64, 7)\ntuple ['int', 'int', 'int']\n171\n",
                start(script, standingAt(100.5, 64.0, 7.99)).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(30)
    void playerPositionRoundsDownSoNegativeCoordinatesAreTheBlockUnderThePlayer() throws Exception {
        String script = "import minecraft as mc\nprint(mc.player_position())";
        assertEquals("(-1, 0, -4)\n", start(script, standingAt(-0.5, 0.0, -3.25)).get(60, TimeUnit.SECONDS));
        assertEquals("(-5, -64, 100)\n", start(script, standingAt(-5.0, -64.0, 100.0)).get(60, TimeUnit.SECONDS));
        assertEquals("(100, 64, -1)\n", start(script, standingAt(100.999, 64.001, -0.001)).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(32)
    void playerPositionWorksAsANumpyVector() throws Exception {
        String script = "import minecraft as mc\nimport numpy as np\n"
                + "print((np.array(mc.player_position()) * 2).tolist())";
        assertEquals("[2, 128, -8]\n", start(script, standingAt(1.5, 64.0, -3.25)).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(31)
    void playerPositionIsAnErrorWhenThePlayerCannotBeRead() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "try:",
                "    mc.player_position()",
                "    print('NO ERROR')",
                "except mc.MinecraftError as problem:",
                "    print('caught:', problem)");
        String output = start(script, NO_COMMANDS).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("caught: The player's position could not be read"), output);
    }

    /** A host with a few blocks that stands at a fixed spot and records which blocks were asked about. */
    private static final class WorldStub implements ScriptHost {
        final List<String> asked = new CopyOnWriteArrayList<>();
        final List<String> commands = new CopyOnWriteArrayList<>();
        volatile String commandFailure;
        volatile Boolean inAir = false;
        /** Stops the running script once this many commands were sent; 0 means never. */
        volatile int stopAfter;
        /** How far up the player is teleported right after each block is looked up; 0 means they stay put. */
        volatile double teleportUpAfterLookup;
        final List<String> silentCommands = new CopyOnWriteArrayList<>();
        private final double[] position;

        WorldStub(double x, double y, double z) {
            position = new double[] {x, y, z};
        }

        @Override
        public String run(String command) {
            commands.add(command);
            if (stopAfter > 0 && commands.size() >= stopAfter) {
                RUNNER.stop();
            }
            return commandFailure;
        }

        @Override
        public String runSilently(String command) {
            silentCommands.add(command);
            return run(command);
        }

        @Override
        public double[] playerPosition() {
            return position;
        }

        @Override
        public Boolean isPlayerInAir() {
            return inAir;
        }

        @Override
        public BlockLookup blockAt(int x, int y, int z) {
            asked.add(x + "," + y + "," + z);
            if (x == 999) {
                return BlockLookup.failed("The position (999, " + y + ", " + z + ") is not loaded.");
            }
            BlockLookup found = BlockLookup.found(y < 64 ? "minecraft:stone" : "minecraft:air");
            position[1] += teleportUpAfterLookup;
            return found;
        }
    }

    @Test
    @Order(33)
    void getReturnsTheBlockNameAtAFixedPosition() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        String script = "import minecraft as mc\nprint(mc.get(0, 63, 0))\nprint(mc.get(5, 64, -7))";
        assertEquals("minecraft:stone\nminecraft:air\n", start(script, world).get(60, TimeUnit.SECONDS));
        assertEquals(List.of("0,63,0", "5,64,-7"), world.asked);
    }

    @Test
    @Order(34)
    void tildeMeansThePlayersPositionAndAcceptsOffsets() throws Exception {
        WorldStub world = new WorldStub(100.5, 64.0, -0.5);
        String script = String.join("\n",
                "import minecraft as mc",
                "mc.get('~', '~', '~')",
                "mc.get('~1', '~-2', '~')",
                "mc.get('~0.5', '~ ', 10)",
                "mc.get(7, '~-1', '~3')");
        start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals(List.of("100,64,-1", "101,62,-1", "101,64,10", "7,63,2"), world.asked);
    }

    @Test
    @Order(35)
    void getRoundsDecimalsDownAndAcceptsNumpyIntegers() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        String script = "import minecraft as mc\nimport numpy as np\n"
                + "mc.get(1.9, -0.1, 2)\nmc.get(np.int64(3), np.int32(4), 5)";
        start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals(List.of("1,-1,2", "3,4,5"), world.asked);
    }

    @Test
    @Order(36)
    void getRefusesBadCoordinatesWithoutAskingTheGame() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        String script = String.join("\n",
                "import minecraft as mc",
                "bad = ['5', '~x', '~~', '', float('nan'), float('inf'), 10**10, -10**10]",
                "for value in bad:",
                "    try:",
                "        mc.get(value, 0, 0)",
                "        print('ACCEPTED', repr(value))",
                "    except ValueError:",
                "        print('value error')",
                "for value in [None, True, [1], 2j]:",
                "    try:",
                "        mc.get(0, value, 0)",
                "        print('ACCEPTED', repr(value))",
                "    except TypeError:",
                "        print('type error')");
        String output = start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals("value error\n".repeat(8) + "type error\n".repeat(4), output);
        assertEquals(List.of(), world.asked);
    }

    @Test
    @Order(37)
    void getRaisesAnErrorTheScriptCanCatchWhenTheAreaIsNotLoaded() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        String script = String.join("\n",
                "import minecraft as mc",
                "try:",
                "    mc.get(999, 70, 0)",
                "except mc.MinecraftError as problem:",
                "    print('caught:', problem)");
        assertEquals("caught: The position (999, 70, 0) is not loaded.\n", start(script, world).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(38)
    void relativeCoordinatesNeedThePlayerToBeReadable() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "try:",
                "    mc.get('~', '~', '~')",
                "except mc.MinecraftError as problem:",
                "    print('caught')");
        assertEquals("caught\n", start(script, NO_COMMANDS).get(60, TimeUnit.SECONDS));
    }

    private static List<String> blocksAskedBy(String script, double x, double y, double z) throws Exception {
        WorldStub world = new WorldStub(x, y, z);
        start(script, world).get(60, TimeUnit.SECONDS);
        return world.asked;
    }

    @Test
    @Order(39)
    void tildeCanBeWrittenWithoutQuotesInsideLibraryCalls() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "mc.get(~, ~-1, ~)",
                "mc.get( ~ ,~+2,~3 )  # a ~ in a comment is ignored",
                "mc.get(0, ~0.5, ~-0.5)",
                "mc.get(z=~, y=~1, x=~)");
        assertEquals(List.of("100,63,-1", "100,66,2", "0,64,-1", "100,65,-1"),
                blocksAskedBy(script, 100.5, 64.0, -0.5));
    }

    @Test
    @Order(40)
    void tildeStaysPythonsBitwiseNotEverywhereElse() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "print(~5, ~-1, [~1, ~-1], max(~1, ~2))",
                "print('~', '~-1')",
                "print(mc.get(abs(~5), 0, 0))");
        WorldStub world = new WorldStub(0, 0, 0);
        assertEquals("-6 0 [-2, 0] -2\n~ ~-1\nminecraft:stone\n", start(script, world).get(60, TimeUnit.SECONDS));
        assertEquals(List.of("6,0,0"), world.asked); // abs(~5) is abs(-6): inside a nested call, ~ is Python's
    }

    @Test
    @Order(41)
    void tildeWorksWithEveryWayOfImportingTheLibraryAsAModule() throws Exception {
        assertEquals(List.of("0,-1,0"), blocksAskedBy("import minecraft\nminecraft.get(~, ~-1, ~)", 0, 0, 0));
        assertEquals(List.of("0,-1,0"), blocksAskedBy("import minecraft as m\nm.get(~, ~-1, ~)", 0, 0, 0));
    }

    @Test
    @Order(42)
    void aBareTildeOutsideTheLibraryIsStillAnOrdinarySyntaxError() throws Exception {
        String output = runToEnd("def f(a, b):\n    pass\nf(~, 1)");
        assertTrue(output.contains("SyntaxError"), output);
    }

    @Test
    @Order(43)
    void errorsAfterATranslatedTildeStillReportTheRightLine() throws Exception {
        String output = start("import minecraft as mc\nmc.get(~, ~-1, ~)\n1 / 0", new WorldStub(0, 0, 0))
                .get(60, TimeUnit.SECONDS);
        assertTrue(output.contains("ZeroDivisionError"), output);
        assertTrue(output.contains("line 3"), output);
    }

    @Test
    @Order(47)
    void getAnswersAirAsNormalAndReadsOnlyTheBlockAskedAbout() throws Exception {
        // at y = 64 the block you are in is air; nothing may quietly look at another block instead
        WorldStub world = new WorldStub(0.5, 64.0, 0.5);
        String script = String.join("\n",
                "import minecraft as mc",
                "i = 0",
                "print(mc.get(~, ~, ~))",
                "print(mc.get('~', '~', '~'))",
                "print(mc.get(~, ~i, ~))",
                "print(mc.get(mc.rel(), mc.rel(), mc.rel()))",
                "print(mc.get(~, ~-1, ~))",
                "print(mc.get(~, ~5, ~))",
                "print(mc.get(~, ~, 3))",
                "print(mc.get(0, 70, 0))");
        assertEquals("minecraft:air\nminecraft:air\nminecraft:air\nminecraft:air\nminecraft:stone\n"
                        + "minecraft:air\nminecraft:air\nminecraft:air\n",
                start(script, world).get(60, TimeUnit.SECONDS));
        assertEquals(List.of("0,64,0", "0,64,0", "0,64,0", "0,64,0", "0,63,0", "0,69,0", "0,64,3", "0,70,0"),
                world.asked);
    }

    @Test
    @Order(59)
    void getAtTheCurrentBlockReturnsItWhenItIsNotAir() throws Exception {
        WorldStub world = new WorldStub(0.5, 60.0, 0.5);
        String output = start("import minecraft as mc\nprint(mc.get(~, ~, ~))", world).get(60, TimeUnit.SECONDS);
        assertEquals("minecraft:stone\n", output);
        assertEquals(List.of("0,60,0"), world.asked);
    }

    private static List<String> commandsSentBy(String script, WorldStub world) throws Exception {
        start(script, world).get(60, TimeUnit.SECONDS);
        return world.commands;
    }

    @Test
    @Order(48)
    void setPlacesABlockAtFixedAndRelativePositions() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "mc.set(1, 2, 3, 'Stone')",
                "mc.set(~, ~3, ~, 'diamond_block')",
                "mc.set(0, '~-1', ~1, 'minecraft:oak_planks')",
                "mc.set(1.9, -0.1, 2, 'Oak Planks')");
        assertEquals(List.of("setblock 1 2 3 minecraft:stone", "setblock 100 67 -1 minecraft:diamond_block",
                        "setblock 0 63 0 minecraft:oak_planks", "setblock 1 -1 2 minecraft:oak_planks"),
                commandsSentBy(script, new WorldStub(100.5, 64.0, -0.5)));
    }

    @Test
    @Order(49)
    void setRefusesBadBlockNamesAndCoordinatesAndSendsNothing() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "for name in ['', '  ', 'stone; kill @a', 'stone[facing=north]', 'stone{x:1}', 'a:b:c', 'stone#']:",
                "    try:",
                "        mc.set(0, 0, 0, name)",
                "        print('ACCEPTED', repr(name))",
                "    except mc.MinecraftError:",
                "        print('refused')",
                "for coordinate in ['5', '~x', float('nan'), 10**10]:",
                "    try:",
                "        mc.set(coordinate, 0, 0, 'stone')",
                "        print('ACCEPTED', repr(coordinate))",
                "    except ValueError:",
                "        print('value error')",
                "for bad in [None, 5, ['stone']]:",
                "    try:",
                "        mc.set(0, 0, 0, bad)",
                "        print('ACCEPTED', repr(bad))",
                "    except TypeError:",
                "        print('type error')");
        WorldStub world = new WorldStub(0, 0, 0);
        assertEquals("refused\n".repeat(7) + "value error\n".repeat(4) + "type error\n".repeat(3),
                start(script, world).get(60, TimeUnit.SECONDS));
        assertEquals(List.of(), world.commands);
    }

    @Test
    @Order(50)
    void setRaisesAnErrorTheScriptCanCatchWhenMinecraftRefuses() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        world.commandFailure = "Unknown block type 'minecraft:grass'";
        String script = String.join("\n",
                "import minecraft as mc",
                "try:",
                "    mc.set(0, 64, 0, 'grass')",
                "except mc.MinecraftError as problem:",
                "    print('caught:', problem)");
        assertEquals("caught: Unknown block type 'minecraft:grass'\n", start(script, world).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(51)
    void starImportDoesNotReplacePythonsOwnSetButSetStillWorksAsMcSet() throws Exception {
        WorldStub world = new WorldStub(0, 0, 0);
        String script = String.join("\n",
                "import minecraft as mc",
                "from minecraft import *",
                "print(sorted(set([3, 1, 3])))",
                "mc.set(0, 0, 0, 'stone')");
        assertEquals("[1, 3]\n", start(script, world).get(60, TimeUnit.SECONDS));
        assertEquals(List.of("setblock 0 0 0 minecraft:stone"), world.commands);
    }

    private static List<String> setCommandsFor(String loop) throws Exception {
        return commandsSentBy("import minecraft as mc\n" + loop, new WorldStub(100.5, 64.0, -0.5));
    }

    private static List<String> columnOfDiamond(int from, int to) {
        List<String> expected = new java.util.ArrayList<>();
        for (int y = from; y <= to; y++) {
            expected.add("setblock 100 " + y + " -1 minecraft:diamond_block");
        }
        return expected;
    }

    @Test
    @Order(52)
    void tildeFollowedByALoopVariableMakesAColumnAboveThePlayer() throws Exception {
        // the example from the student: ~i must mean "i blocks above me", not Python's bitwise-NOT
        assertEquals(columnOfDiamond(64, 73),
                setCommandsFor("for i in range(10):\n    mc.set(~, ~i, ~, 'diamond_block')"));
    }

    @Test
    @Order(53)
    void tildeAcceptsAnyOffsetExpressionIncludingSpacesAndArithmetic() throws Exception {
        assertEquals(columnOfDiamond(65, 74),
                setCommandsFor("for i in range(10):\n    mc.set(~, ~i + 1, ~, 'diamond_block')"));
        assertEquals(columnOfDiamond(65, 74),
                setCommandsFor("for i in range(1, 11):\n    mc.set(~, ~ i, ~, 'diamond_block')"));
        assertEquals(columnOfDiamond(55, 64).reversed(),
                setCommandsFor("for i in range(10):\n    mc.set(~, ~-i, ~, 'diamond_block')"));
        assertEquals(List.of("setblock 100 64 -1 minecraft:diamond_block", "setblock 100 68 -1 minecraft:diamond_block"),
                setCommandsFor("for i in range(2):\n    mc.set(~, ~(i * 4), ~, 'diamond_block')"));
        assertEquals(List.of("setblock 100 66 -1 minecraft:diamond_block"),
                setCommandsFor("mc.set(~, ~max(1, 2, 0), ~, 'diamond_block')"));
    }

    @Test
    @Order(54)
    void tildeOffsetsCanBeDecimalsAndWorkOnEveryAxis() throws Exception {
        assertEquals(List.of("setblock 100 64 -1 minecraft:stone", "setblock 101 64 -1 minecraft:stone",
                        "setblock 101 64 -2 minecraft:stone"),
                setCommandsFor("for i in range(3):\n    mc.set(~i / 2, ~, ~-i / 2, 'stone')"));
    }

    @Test
    @Order(55)
    void relIsThePlainFunctionBehindTilde() throws Exception {
        assertEquals(List.of("setblock 100 66 -1 minecraft:stone", "setblock 100 64 -1 minecraft:stone"),
                setCommandsFor("mc.set(mc.rel(), mc.rel(2), mc.rel(0), 'stone')\nn = 0\n"
                        + "mc.set(~, mc.rel(n), ~, 'stone')"));
        String output = runToEnd("import minecraft as mc\nfor bad in ['a', None, True, float('nan')]:\n"
                + "    try:\n        mc.rel(bad)\n        print('ACCEPTED')\n"
                + "    except (TypeError, ValueError) as problem:\n        print(type(problem).__name__)");
        assertEquals("TypeError\nTypeError\nTypeError\nValueError\n", output);
    }

    @Test
    @Order(56)
    void tildeInsideKeywordArgumentsMultiLineCallsAndNestedLibraryCalls() throws Exception {
        WorldStub world = new WorldStub(100.5, 64.0, -0.5);
        String script = String.join("\n",
                "import minecraft as mc",
                "for i in range(2):",
                "    mc.get(z=~,",
                "           y=~i,",
                "           x=~)",
                "    mc.set(~, ~i + 5, ~, mc.get(~, ~-1, ~))");
        start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals(List.of("100,64,-1", "100,63,-1", "100,65,-1", "100,63,-1"), world.asked.subList(0, 4));
        assertEquals(List.of("setblock 100 69 -1 minecraft:stone", "setblock 100 70 -1 minecraft:stone"),
                world.commands);
    }

    @Test
    @Order(58)
    void tildeStillIsPythonsOperatorEverywhereOutsideLibraryCallArguments() throws Exception {
        String output = runToEnd("import minecraft as mc\ni = 3\nprint(~i, ~ i, [~i], max(~i, 0), abs(~i))");
        assertEquals("-4 -4 [-4] 0 4\n", output);
    }


    @Test
    @Order(60)
    void isAirReturnsARealBooleanThatFollowsThePlayer() throws Exception {
        WorldStub world = new WorldStub(0, 64, 0);
        String script = String.join("\n",
                "import minecraft as mc",
                "answer = mc.is_air()",
                "print(answer, type(answer).__name__)",
                "print('jumping' if mc.is_air() else 'standing')");
        assertEquals("False bool\nstanding\n", start(script, world).get(60, TimeUnit.SECONDS));
        world.inAir = true;
        assertEquals("True bool\njumping\n", start(script, world).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(61)
    void isAirIsAnErrorWhenThePlayerCannotBeRead() throws Exception {
        String script = String.join("\n",
                "import minecraft as mc",
                "try:",
                "    mc.is_air()",
                "    print('NO ERROR')",
                "except mc.MinecraftError as problem:",
                "    print('caught:', problem)");
        String output = start(script, NO_COMMANDS).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("caught: Whether the player is in the air could not be read"), output);
    }

    @Test
    @Order(62)
    void goldTrailPlacesGoldUnderThePlayerWhileTheyAreOnTheGround() throws Exception {
        WorldStub world = new WorldStub(100.5, 64.0, -0.5);
        world.stopAfter = 3;
        String output = start(dev.pycraft.PrewrittenScripts.load("gold_trail"), world).get(60, TimeUnit.SECONDS);
        assertTrue(output.contains("Script stopped."), output);
        assertTrue(world.commands.size() >= 3, world.commands.toString());
        assertEquals(List.of("setblock 100 63 -1 minecraft:gold_block"),
                world.commands.stream().distinct().toList());
    }

    @Test
    @Order(63)
    void goldTrailPlacesNothingWhileThePlayerIsInTheAir() throws Exception {
        WorldStub world = new WorldStub(100.5, 64.0, -0.5);
        world.inAir = true;
        CompletableFuture<String> running = start(dev.pycraft.PrewrittenScripts.load("gold_trail"), world);
        Thread.sleep(800);
        RUNNER.stop();
        assertTrue(running.get(30, TimeUnit.SECONDS).contains("Script stopped."));
        assertEquals(List.of(), world.commands);
    }

    @Test
    @Order(63)
    void goldTrailNeverPlacesGoldInTheAirWhenThePlayerTeleportsMidStep() throws Exception {
        // the 2026-11-30 in-game check: a /tp between reading the ground and placing the gold left gold floating
        // in the air, because ~ was read again for the gold. The player is still "on the ground" just after a /tp.
        WorldStub world = new WorldStub(100.5, 64.0, -0.5);
        world.teleportUpAfterLookup = 10;
        world.stopAfter = 1;
        String output = start(dev.pycraft.PrewrittenScripts.load("gold_trail"), world).get(60, TimeUnit.SECONDS);
        assertTrue(output.contains("Script stopped."), output);
        assertEquals(List.of("setblock 100 63 -1 minecraft:gold_block"), world.commands);
    }

    @Test
    @Order(64)
    void setAndAnnounceAreSilentButGiveKeepsItsChatMessage() throws Exception {
        WorldStub world = new WorldStub(0, 64, 0);
        String script = "import minecraft as mc\nmc.give('apple')\nmc.set(0, 1, 2, 'stone')\nmc.announce('Hi')";
        start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals(List.of("give @s minecraft:apple 1", "setblock 0 1 2 minecraft:stone",
                "title @s title {\"text\":\"Hi\"}"), world.commands);
        assertEquals(List.of("setblock 0 1 2 minecraft:stone", "title @s title {\"text\":\"Hi\"}"),
                world.silentCommands);
    }

    /** A host that can handle ~ in one step, like the real one: it records what it was asked and never needs the position. */
    private static final class OneStepHost implements ScriptHost {
        final List<String> requests = new CopyOnWriteArrayList<>();
        volatile int positionReads;

        @Override
        public String run(String command) {
            requests.add("run " + command);
            return null;
        }

        @Override
        public double[] playerPosition() {
            positionReads++;
            return new double[] {0, 0, 0};
        }

        @Override
        public BlockLookup blockAt(Coordinate x, Coordinate y, Coordinate z) {
            requests.add("get " + x.inCommand() + " " + y.inCommand() + " " + z.inCommand());
            return BlockLookup.found("minecraft:stone");
        }

        @Override
        public String setBlock(Coordinate x, Coordinate y, Coordinate z, String blockId) {
            requests.add("set " + x.inCommand() + " " + y.inCommand() + " " + z.inCommand() + " " + blockId);
            return null;
        }
    }

    @Test
    @Order(65)
    void tildeIsHandedToTheGameAsADistanceWithoutAnExtraRoundTripForThePosition() throws Exception {
        OneStepHost host = new OneStepHost();
        String script = String.join("\n",
                "import minecraft as mc",
                "for i in range(2):",
                "    mc.set(~, ~i + 1, 7.9, 'stone')",
                "mc.get(~0.5, ~-1, -3)",
                "mc.set(0, 64, '~2', 'gold_block')");
        start(script, host).get(60, TimeUnit.SECONDS);
        assertEquals(List.of("set ~ ~1.0 7 minecraft:stone", "set ~ ~2.0 7 minecraft:stone", "get ~0.5 ~-1.0 -3",
                "set 0 64 ~2.0 minecraft:gold_block"), host.requests);
        assertEquals(0, host.positionReads, "the script must not read the position on its own");
    }

    @Test
    @Order(66)
    void coordinateWritesTildeAsMinecraftDoesAndNeverInScientificNotation() {
        assertEquals("~", Coordinate.relative(0).inCommand());
        assertEquals("~-1.0", Coordinate.relative(-1).inCommand());
        assertEquals("~0.000010", Coordinate.relative(0.00001).inCommand());
        assertEquals("~10000000", Coordinate.relative(1e7).inCommand());
        assertEquals("-5", Coordinate.absolute(-5).inCommand());
        assertEquals(100, Coordinate.relative(0.5).resolve(99.75));
        assertEquals(-2, Coordinate.relative(-1.5).resolve(-0.25));
        assertEquals(7, Coordinate.absolute(7).resolve(12345.6));
    }

    @Test
    @Order(67)
    void goldTrailPlacesNothingWhenTheBlockUnderThePlayerIsAirEvenOnTheGround() throws Exception {
        // at y = 70 the block below is air: past a ledge, or after the block under the player was broken
        WorldStub world = new WorldStub(100.5, 70.0, -0.5);
        CompletableFuture<String> running = start(dev.pycraft.PrewrittenScripts.load("gold_trail"), world);
        Thread.sleep(800);
        RUNNER.stop();
        assertTrue(running.get(30, TimeUnit.SECONDS).contains("Script stopped."));
        assertEquals(List.of(), world.commands);
        assertTrue(world.asked.stream().distinct().toList().equals(List.of("100,69,-1")), world.asked.toString());
    }

    private static double secondsTaken(String script) throws Exception {
        long begin = System.nanoTime();
        runToEnd(script);
        return (System.nanoTime() - begin) / 1e9;
    }

    @Test
    @Order(70)
    void sleepingAWholeNumberOfSecondsTakesThatLongNotOneSecondMore() throws Exception {
        // GraalPy 24.2.2 made time.sleep(1) take 2 seconds; the library's start-up code corrects it
        double whole = secondsTaken("import time\ntime.sleep(1)");
        assertTrue(whole > 0.95 && whole < 1.45, "time.sleep(1) took " + whole + " s");
        double imported = secondsTaken("from time import sleep\nsleep(True)");
        assertTrue(imported > 0.95 && imported < 1.45, "sleep(True) took " + imported + " s");
        double fraction = secondsTaken("import time\ntime.sleep(0.3)");
        assertTrue(fraction > 0.28 && fraction < 0.6, "time.sleep(0.3) took " + fraction + " s");
    }

    @Test
    @Order(71)
    void sleepStillRefusesBadValuesTheWayPythonDoes() throws Exception {
        String script = String.join("\n",
                "import time",
                "for bad in [-1, -0.5, 'a', None, [1]]:",
                "    try:",
                "        time.sleep(bad)",
                "        print('ACCEPTED', repr(bad))",
                "    except (ValueError, TypeError) as problem:",
                "        print(type(problem).__name__)");
        assertEquals("ValueError\nValueError\nTypeError\nTypeError\nTypeError\n", runToEnd(script));
    }

    @Test
    @Order(72)
    void theRealCountdownTakesAboutElevenSecondsNotTwentyTwo() throws Exception {
        long begin = System.nanoTime();
        start(dev.pycraft.PrewrittenScripts.load("countdown"), new WorldStub(0, 64, 0)).get(60, TimeUnit.SECONDS);
        double seconds = (System.nanoTime() - begin) / 1e9;
        assertTrue(seconds > 10.0 && seconds < 12.5, "the countdown took " + seconds + " s");
    }

    /**
     * A world made of a few concrete blocks at y = 64 (anything else is air), standing at (0.5, 65, 0.5):
     *   x:     0      1      2
     *   z = 0  white  red    black
     *   z = 1  lime   stone  blue
     * so seen from above, with north (smaller z) at the top, it reads as the two rows above.
     */
    private static final class ColourWorld implements ScriptHost {
        final List<String> asked = new CopyOnWriteArrayList<>();
        final List<String> commands = new CopyOnWriteArrayList<>();
        private final java.util.Map<String, String> blocks = java.util.Map.of(
                "0,64,0", "minecraft:white_concrete", "1,64,0", "minecraft:red_concrete", "2,64,0", "minecraft:black_concrete",
                "0,64,1", "minecraft:lime_concrete", "1,64,1", "minecraft:stone", "2,64,1", "minecraft:blue_concrete");

        @Override
        public String run(String command) {
            commands.add(command);
            return null;
        }

        @Override
        public double[] playerPosition() {
            return new double[] {0.5, 65.0, 0.5};
        }

        @Override
        public BlockLookup blockAt(int x, int y, int z) {
            asked.add(x + "," + y + "," + z);
            if (x > 50) {
                return BlockLookup.failed("The position (" + x + ", " + y + ", " + z + ") is not loaded.");
            }
            return BlockLookup.found(blocks.getOrDefault(x + "," + y + "," + z, "minecraft:air"));
        }
    }

    private static String inColourWorld(String script) throws Exception {
        return start("import minecraft as mc\nimport numpy as np\n" + script, new ColourWorld()).get(60, TimeUnit.SECONDS);
    }

    @Test
    @Order(73)
    void toArrayGivesANumpyArrayOfColourNumbersWithNorthWestFirst() throws Exception {
        String output = inColourWorld(String.join("\n",
                "A = mc.to_array(0, 64, 0, 2, 64, 1)",
                "print(type(A).__name__, A.dtype.kind, A.shape)",
                "print(A.tolist())",
                "print(A[0, 0], A[0, -1], A[-1, 0], A[-1, -1])"));
        assertEquals("ndarray i (2, 3)\n[[0, 14, 15], [5, -1, 11]]\n0 15 5 11\n", output);
    }

    @Test
    @Order(74)
    void toArrayGivesTheSameArrayWhicheverCornersAreGivenFirst() throws Exception {
        String output = inColourWorld(String.join("\n",
                "a = mc.to_array(0, 64, 0, 2, 64, 1)",
                "b = mc.to_array(2, 64, 1, 0, 64, 0)",
                "c = mc.to_array(2, 64, 0, 0, 64, 1)",
                "print(np.array_equal(a, b), np.array_equal(a, c))"));
        assertEquals("True True\n", output);
    }

    @Test
    @Order(75)
    void toArrayWorksWithTildeAndWithNumpyOperations() throws Exception {
        String output = inColourWorld(String.join("\n",
                "A = mc.to_array(~-0.5, ~-1, ~-0.5, ~1.5, ~-1, ~0.5)",
                "print(A.tolist())",
                "print(np.fliplr(A).tolist())",
                "print((A @ np.ones(3, dtype=int)).tolist(), int(A.max()))"));
        assertEquals("[[0, 14, 15], [5, -1, 11]]\n[[15, 14, 0], [11, -1, 5]]\n[29, 15] 15\n", output);
    }

    @Test
    @Order(76)
    void aSingleBlockIsAOneByOneArrayAndAreasWithNoColourBlocksAreAllMinusOne() throws Exception {
        String output = inColourWorld(String.join("\n",
                "print(mc.to_array(1, 64, 0, 1, 64, 0).tolist())",
                "print(mc.to_array(10, 64, 10, 11, 64, 12).tolist())"));
        assertEquals("[[14]]\n[[-1, -1], [-1, -1], [-1, -1]]\n", output);
    }

    @Test
    @Order(77)
    void toArrayRefusesDifferentHeightsTooBigAreasUnloadedAreasAndBadCoordinates() throws Exception {
        ColourWorld world = new ColourWorld();
        String script = String.join("\n",
                "import minecraft as mc",
                "def attempt(label, call):",
                "    try:",
                "        call()",
                "        print(label, 'NO ERROR')",
                "    except mc.MinecraftError as problem:",
                "        print(label, 'MinecraftError:', problem)",
                "    except (ValueError, TypeError) as problem:",
                "        print(label, type(problem).__name__)",
                "attempt('heights', lambda: mc.to_array(0, 64, 0, 2, 65, 1))",
                "attempt('too-big', lambda: mc.to_array(0, 64, 0, 128, 64, 0))",
                "attempt('unloaded', lambda: mc.to_array(49, 64, 0, 52, 64, 0))",
                "attempt('bad-text', lambda: mc.to_array('5', 64, 0, 2, 64, 1))",
                "attempt('none', lambda: mc.to_array(0, None, 0, 2, 64, 1))");
        String output = start(script, world).get(60, TimeUnit.SECONDS);
        assertTrue(output.contains("heights MinecraftError: to_array reads one flat layer, so both corners need the same y, but they are y = 64 and y = 65."), output);
        assertTrue(output.contains("too-big MinecraftError: to_array reads at most 128 x 128 blocks, but this area is 129 blocks"), output);
        assertTrue(output.contains("unloaded MinecraftError: The position (51, 64, 0) is not loaded."), output);
        assertTrue(output.contains("bad-text ValueError"), output);
        assertTrue(output.contains("none TypeError"), output);
        assertFalse(output.contains("NO ERROR"), output);
        assertFalse(world.asked.stream().anyMatch(at -> at.endsWith(",65,0") || at.startsWith("128,")),
                "nothing may be read for the refused heights and sizes: " + world.asked);
    }

    @Test
    @Order(78)
    void theLargestAllowedAreaIsReadInFull() throws Exception {
        String output = inColourWorld("A = mc.to_array(-77, 64, -77, 50, 64, 50)\nprint(A.shape, int((A == 0).sum()))");
        assertEquals("(128, 128) 1\n", output);
    }

    @Test
    @Order(79)
    void printStillWorksAfterStoppingASleepingOrPrintingScriptManyTimes() throws Exception {
        // Stopping a script interrupts the worker thread. If that ever closed the engine's output, every later print
        // would fail with BrokenPipeError until the game was restarted.
        for (int attempt = 1; attempt <= 20; attempt++) {
            String busy = attempt % 2 == 0 ? "import time\ntime.sleep(1000)" : "while True:\n    print('x' * 50)";
            CompletableFuture<String> running = start(busy);
            Thread.sleep(150 + 37 * (attempt % 5));
            RUNNER.stop();
            assertTrue(running.get(30, TimeUnit.SECONDS).contains("Script stopped."), "attempt " + attempt);
            assertEquals("still printing " + attempt + "\n", runToEnd("print('still printing', " + attempt + ")"),
                    "attempt " + attempt);
        }
    }

    @Test
    @Order(80)
    void scriptOutputBehavesLikeNormalPythonOutput() throws Exception {
        String script = String.join("\n",
                "import sys",
                "print('a', 'b', sep='-', end='|')",
                "sys.stdout.write('c\\n')",
                "print('to stderr', file=sys.stderr)",
                "sys.stdout.flush()",
                "print(sys.stdout.writable(), sys.stdout.encoding)",
                "try:",
                "    sys.stdout.write(5)",
                "except TypeError:",
                "    print('type error')",
                "sys.stdout = None",
                "print('ignored')");
        assertTrue(runToEnd(script).startsWith("a-b|c\nto stderr\nTrue utf-8\ntype error\n"));
        // a script that replaced sys.stdout must not break the next script's output
        assertEquals("back to normal\n", runToEnd("print('back to normal')"));
    }

    @Test
    @Order(81)
    void aScriptStopsOnlyWhenItsOwnSourceGoesAwayAndSaysWhy() throws Exception {
        CompletableFuture<String> output = new CompletableFuture<>();
        assertTrue(RUNNER.run("import time\nwhile True:\n    time.sleep(0.05)", NO_COMMANDS, (text, finished) -> {
            if (finished) {
                output.complete(text);
            }
        }, "block A"));
        Thread.sleep(500);
        RUNNER.stopIfRunningFrom("block B", "B was removed");
        Thread.sleep(500);
        assertTrue(RUNNER.isRunning(), "removing another block must not stop the script");
        RUNNER.stopIfRunningFrom("block A", "Its block was removed.");
        assertEquals("Its block was removed.\n", output.get(30, TimeUnit.SECONDS));
        // the reason belongs to that one stop: a later plain Stop says the usual thing
        CompletableFuture<String> next = start("import time\ntime.sleep(1000)");
        Thread.sleep(300);
        RUNNER.stop();
        assertEquals("Script stopped.\n", next.get(30, TimeUnit.SECONDS));
    }

    @Test
    @Order(82)
    void stoppingWhilePythonIsStillStartingSkipsTheScriptAndLeavesTheEngineWorking() throws Exception {
        // A new runner, so Python is really still starting when Stop comes. Stop used to interrupt the start-up
        // itself: the script then ran unstopped and the minecraft module was missing until the game restarted.
        PythonRunner fresh = new PythonRunner();
        fresh.warmUp();
        CompletableFuture<String> first = new CompletableFuture<>();
        assertTrue(fresh.run("import time\nwhile True:\n    time.sleep(0.05)", NO_COMMANDS, (text, finished) -> {
            if (finished) {
                first.complete(text);
            }
        }));
        fresh.stop();
        assertEquals("Script stopped.\n", first.get(60, TimeUnit.SECONDS));
        CompletableFuture<String> second = new CompletableFuture<>();
        assertTrue(fresh.run("import minecraft as mc\nprint('works', mc.rel(2))", NO_COMMANDS, (text, finished) -> {
            if (finished) {
                second.complete(text);
            }
        }));
        assertEquals("works ~+2\n", second.get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(83)
    void scriptsRunInTheComputersOwnPythonWithNumpy() throws Exception {
        String output = runToEnd("import sys, numpy\nprint(sys.implementation.name, sys.version_info[0], numpy.__name__)");
        assertEquals("cpython 3 numpy\n", output);
    }

    @Test
    @Order(84)
    void matplotlibDrawsAndSavesAPlotInTheScriptFolder() throws Exception {
        String script = String.join("\n",
                "import os",
                "import matplotlib",
                "matplotlib.use('Agg')",
                "import matplotlib.pyplot as plt",
                "import numpy as np",
                "x = np.linspace(0, 6.28, 50)",
                "plt.plot(x, np.sin(x))",
                "plt.savefig('plot.png')",
                "print(os.path.getsize('plot.png') > 1000, matplotlib.get_backend())",
                "os.remove('plot.png')");
        assertEquals("true agg\n", runToEnd(script).toLowerCase());
    }

    private static boolean pythonHas(String module) throws Exception {
        String python = new PythonLocator(null).find().orElseThrow();
        Process check = new ProcessBuilder(python, "-c", "import " + module).redirectErrorStream(true).start();
        check.getOutputStream().close();
        check.getInputStream().readAllBytes();
        return check.waitFor() == 0;
    }

    @Test
    @Order(85)
    void scipyWorksWhenItIsInstalled() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(pythonHas("scipy"),
                "SciPy is not installed in this computer's Python (python3 -m pip install scipy)");
        String output = runToEnd("from scipy import linalg\nprint(round(float(linalg.det([[1, 2], [3, 4]])), 6))");
        assertEquals("-2.0\n", output);
    }

    @Test
    @Order(86)
    void stopEndsTheScriptsPythonProcess() throws Exception {
        CompletableFuture<Long> processId = new CompletableFuture<>();
        CompletableFuture<String> output = new CompletableFuture<>();
        assertTrue(RUNNER.run("import os, time\nprint(os.getpid())\ntime.sleep(1000)", NO_COMMANDS, (text, finished) -> {
            if (!text.isBlank() && !processId.isDone()) {
                processId.complete(Long.parseLong(text.trim().split("\\s+")[0]));
            }
            if (finished) {
                output.complete(text);
            }
        }));
        long pid = processId.get(30, TimeUnit.SECONDS);
        assertTrue(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "the script's process should be running");
        RUNNER.stop();
        assertTrue(output.get(30, TimeUnit.SECONDS).endsWith("Script stopped.\n"));
        Thread.sleep(200);
        assertFalse(ProcessHandle.of(pid).map(ProcessHandle::isAlive).orElse(false), "the process must be gone");
    }

    @Test
    @Order(87)
    void aWrongPythonSettingGivesAClearMessageInTheConsole() throws Exception {
        java.nio.file.Path settings = java.nio.file.Files.createTempFile("pycraft", ".properties");
        java.nio.file.Files.writeString(settings, "python=/no/such/python3\n");
        PythonRunner broken = new PythonRunner(new PythonLocator(settings), null);
        CompletableFuture<String> output = new CompletableFuture<>();
        assertTrue(broken.run("print('never')", NO_COMMANDS, (text, finished) -> {
            if (finished) {
                output.complete(text);
            }
        }));
        String message = output.get(30, TimeUnit.SECONDS);
        assertTrue(message.contains("/no/such/python3") && message.contains("could not be started"), message);
        assertFalse(message.contains("never"), message);
    }

    @Test
    @Order(88)
    void theChosenPythonIsWrittenToTheSettingsFile() throws Exception {
        java.nio.file.Path folder = java.nio.file.Files.createTempDirectory("pycraft-settings");
        java.nio.file.Path settings = folder.resolve("pycraft.properties");
        String python = new PythonLocator(settings).find().orElseThrow();
        String written = java.nio.file.Files.readString(settings);
        assertTrue(written.contains("python=" + python), written);
        assertEquals(python, new PythonLocator(settings).find().orElseThrow(), "the setting is read back");
    }

    private static List<String> placedBy(String script) throws Exception {
        ColourWorld world = new ColourWorld();
        start("import minecraft as mc\nimport numpy as np\n" + script, world).get(60, TimeUnit.SECONDS);
        return world.commands;
    }

    @Test
    @Order(89)
    void fromArrayPlacesConcreteFromTheNorthWestCornerAndLeavesMinusOneAlone() throws Exception {
        assertEquals(List.of("setblock 10 64 20 minecraft:white_concrete", "setblock 11 64 20 minecraft:red_concrete",
                        "setblock 10 64 21 minecraft:lime_concrete"),
                placedBy("mc.from_array([[0, 14], [5, -1]], 10, 64, 20)"));
    }

    @Test
    @Order(90)
    void fromArrayTakesNumpyArraysWholeNumberFloatsAndTilde() throws Exception {
        // np.eye gives floats; the player stands at (0.5, 65, 0.5), so ~0.5 ~-1 ~ is the block (1, 64, 0)
        assertEquals(List.of("setblock 1 64 0 minecraft:orange_concrete", "setblock 2 64 0 minecraft:white_concrete",
                        "setblock 1 64 1 minecraft:white_concrete", "setblock 2 64 1 minecraft:orange_concrete"),
                placedBy("mc.from_array(np.eye(2), ~0.5, ~-1, ~)"));
    }

    @Test
    @Order(91)
    void toArrayThenFromArrayWritesAMirroredCopy() throws Exception {
        // the stand-in world reads [[0, 14, 15], [5, -1, 11]]; mirrored west to east it is [[15, 14, 0], [11, -1, 5]]
        assertEquals(List.of("setblock 20 64 0 minecraft:black_concrete", "setblock 21 64 0 minecraft:red_concrete",
                        "setblock 22 64 0 minecraft:white_concrete", "setblock 20 64 1 minecraft:blue_concrete",
                        "setblock 22 64 1 minecraft:lime_concrete"),
                placedBy("A = mc.to_array(0, 64, 0, 2, 64, 1)\nmc.from_array(np.fliplr(A), 20, 64, 0)"));
    }

    @Test
    @Order(91)
    void fromArrayPlacesTerracottaFrom16To32() throws Exception {
        assertEquals(List.of("setblock 0 64 0 minecraft:white_terracotta", "setblock 1 64 0 minecraft:red_terracotta",
                        "setblock 2 64 0 minecraft:terracotta"),
                placedBy("mc.from_array([[16, 30, 32]], 0, 64, 0)"));
    }

    @Test
    @Order(92)
    void fromArrayRefusesBadArraysAndPlacesNothing() throws Exception {
        ColourWorld world = new ColourWorld();
        String script = String.join("\n",
                "import minecraft as mc",
                "import numpy as np",
                "bad = [[[33]], [[-2]], [[2.5]], [[float('nan')]], np.zeros((2, 2, 2)), [], [[]], [[1, 2], [3]],",
                "       'abc', np.array([[True]]), np.zeros((1, 129)), [[1j]], [['red']]]",
                "for value in bad:",
                "    try:",
                "        mc.from_array(value, 0, 64, 0)",
                "        print('ACCEPTED', repr(value))",
                "    except (ValueError, TypeError) as problem:",
                "        print(type(problem).__name__)");
        String output = start(script, world).get(60, TimeUnit.SECONDS);
        assertFalse(output.contains("ACCEPTED"), output);
        assertEquals(13, output.lines().count(), output);
        assertTrue(output.startsWith("ValueError\nValueError\nValueError\nValueError\nValueError\n"), output);
        assertEquals(List.of(), world.commands);
    }

    @Test
    @Order(93)
    void fromArrayPlacesNothingIfAnyPartIsNotLoaded() throws Exception {
        ColourWorld world = new ColourWorld();
        String script = "import minecraft as mc\ntry:\n    mc.from_array([[1, 2, 3, 4]], 49, 64, 0)\n"
                + "except mc.MinecraftError as problem:\n    print('caught:', problem)";
        String output = start(script, world).get(60, TimeUnit.SECONDS);
        assertEquals("caught: The position (51, 64, 0) is not loaded. Nothing was placed.\n", output);
        assertEquals(List.of(), world.commands);
    }

    /**
     * A world that remembers the blocks scripts place, so that one script can read what another built. Scripts run
     * from a Code Block at codeBlock, by a player facing the given direction; by default the block is at (0, 65, 3)
     * and the player faces north, so Pattern builds its square from (1, 64, 1).
     */
    private static final class MemoryWorld implements ScriptHost {
        final java.util.Map<String, String> blocks = new java.util.concurrent.ConcurrentHashMap<>();
        volatile int[] codeBlock = {0, 65, 3};
        volatile String facing = "north";
        final List<String> chat = new CopyOnWriteArrayList<>();
        final List<byte[]> maps = new CopyOnWriteArrayList<>();
        final List<String> mapNames = new CopyOnWriteArrayList<>();
        /** Each check_quiz() as "right/questions", for the Construction advancement. */
        final List<String> quizScores = new CopyOnWriteArrayList<>();

        /** The rank of each matrix transform_image() used, for the Image Map's secret advancements. */
        final List<Integer> transformRanks = new CopyOnWriteArrayList<>();

        @Override
        public void imageTransformed(int rank) {
            transformRanks.add(rank);
        }

        @Override
        public void quizChecked(int right, int questions) {
            quizScores.add(right + "/" + questions);
        }

        /** Map colours for the tests: white 10, black 20, Matplotlib's blue 30 and orange 40, gray 50; the rest unused. */
        @Override
        public int[] mapPalette() {
            int[] palette = new int[256];
            java.util.Arrays.fill(palette, MapPictures.UNUSED);
            palette[10] = 0xFFFFFF;
            palette[20] = 0x000000;
            palette[30] = 0x1F77B4;
            palette[40] = 0xFF7F0E;
            palette[50] = 0x646464;
            return palette;
        }

        @Override
        public String giveMap(byte[] colours, String name) {
            maps.add(colours);
            mapNames.add(name);
            return null;
        }

        /** How many pixels of a given map have the map colour number. */
        long pixelsOf(int map, int colour) {
            byte[] colours = maps.get(map);
            return java.util.stream.IntStream.range(0, colours.length).filter(i -> colours[i] == colour).count();
        }

        @Override
        public int[] codeBlockPosition() {
            return codeBlock;
        }

        @Override
        public String playerFacing() {
            return facing;
        }

        @Override
        public String run(String command) {
            String[] parts = command.split(" ");
            if (parts[0].equals("setblock")) {
                blocks.put(parts[1] + "," + parts[2] + "," + parts[3], parts[4]);
            } else if (parts[0].equals("tellraw")) {
                chat.add(command);
            }
            return null;
        }

        @Override
        public double[] playerPosition() {
            return new double[] {0.5, 65.0, 0.5};
        }

        @Override
        public BlockLookup blockAt(int x, int y, int z) {
            return BlockLookup.found(blocks.getOrDefault(x + "," + y + "," + z, "minecraft:air"));
        }

        /** The colour letters of the 5 x 5 square at (1, 64, 1), row by row from the north-west: W, R, B or ?. */
        String square() {
            return square(1, 1);
        }

        /** The colour letters of the 5 x 5 square at y = 64 whose north-west corner is (west, north). */
        String square(int west, int north) {
            return layer(west, north, 5, 5);
        }

        /** The colour letters of an area at y = 64, row by row from the north-west: W, R, B, g for grass, or ?. */
        String layer(int west, int north, int width, int height) {
            StringBuilder rows = new StringBuilder();
            for (int row = 0; row < height; row++) {
                for (int column = 0; column < width; column++) {
                    String id = blocks.getOrDefault((west + column) + ",64," + (north + row), "?");
                    rows.append(switch (id) {
                        case "minecraft:white_concrete" -> 'W';
                        case "minecraft:red_concrete" -> 'R';
                        case "minecraft:blue_concrete" -> 'B';
                        case "minecraft:grass_block" -> 'g';
                        default -> '?';
                    });
                }
                rows.append('\n');
            }
            return rows.toString();
        }
    }

    @Test
    @Order(94)
    void patternBuildsTheSquareAndPatternFlipReplacesItWithItsTranspose() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String patternOutput = start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        // white diagonal, red below it (south-west), blue above it (north-east); A[0, 0] one block east and south
        assertEquals("WBBBB\nRWBBB\nRRWBB\nRRRWB\nRRRRW\n", world.square());
        assertTrue(patternOutput.startsWith("[[ 0 11 11 11 11]"), patternOutput);

        world.codeBlock = new int[] {9, 65, 9};   // Pattern Flip is a few blocks away and finds the square itself
        world.facing = "west";
        String flipOutput = start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        assertEquals("WRRRR\nBWRRR\nBBWRR\nBBBWR\nBBBBW\n", world.square());
        assertTrue(flipOutput.contains("A =\n[[ 0 11 11 11 11]") && flipOutput.contains("A.T =\n[[ 0 14 14 14 14]"),
                flipOutput);
        assertEquals(25, world.blocks.size(), "only the 5 x 5 square is touched");
    }

    @Test
    @Order(95)
    void patternFlipTwiceGivesTheOriginalBack() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        String original = world.square();
        start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        assertEquals(original, world.square(), "(A.T).T is A");
    }

    @Test
    @Order(96)
    void patternBuildsOnThePlayersRightWhicheverWayTheyFace() throws Exception {
        // the Pattern block is at (0, 65, 0); the expected north-west corner of the square for each facing
        java.util.Map<String, int[]> corners = java.util.Map.of(
                "north", new int[] {1, -2}, "east", new int[] {-2, 1}, "south", new int[] {-5, -2},
                "west", new int[] {-2, -5});
        for (var facing : corners.entrySet()) {
            MemoryWorld world = new MemoryWorld();
            world.codeBlock = new int[] {0, 65, 0};
            world.facing = facing.getKey();
            start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
            assertEquals("WBBBB\nRWBBB\nRRWBB\nRRRWB\nRRRRW\n", world.square(facing.getValue()[0], facing.getValue()[1]),
                    "facing " + facing.getKey());
            assertEquals(25, world.blocks.size(), "facing " + facing.getKey());
        }
    }

    @Test
    @Order(97)
    void patternFlipSaysSoAndPlacesNothingWhenThereIsNoSquareNearby() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("No pattern found within 10 blocks"), output);
        assertEquals(0, world.blocks.size());
    }

    @Test
    @Order(126)
    void everyPatternOperatorSaysInChatWhenThereIsNoPatternNearby() throws Exception {
        // the console is on the Python code tab, which a player on the Overview tab or back in the game does not see
        for (String operator : List.of("Flip", "Rotate", "Shear", "Scale", "Inverse")) {
            MemoryWorld world = new MemoryWorld();
            start(dev.pycraft.PrewrittenScripts.load("pattern_" + operator.toLowerCase()), world).get(60, TimeUnit.SECONDS);
            assertEquals(1, world.chat.size(), operator);
            assertEquals("Pattern " + operator + ": no pattern found within 10 blocks of this block. Run the Pattern "
                    + "block first, then run this block near its square, at the same height.", chatText(world.chat.get(0)));
            assertEquals(0, world.blocks.size(), operator);
        }
    }

    @Test
    @Order(98)
    void blockPositionAndFacingAnswerForTheScriptsBlockAndPlayer() throws Exception {
        MemoryWorld world = new MemoryWorld();
        world.facing = "east";
        assertEquals("(0, 65, 3) east\n",
                start("import minecraft as mc\nprint(mc.block_position(), mc.facing())", world).get(60, TimeUnit.SECONDS));
        world.codeBlock = null;
        assertEquals("caught: This script was not started from a Code Block, so it has no block position.\n",
                start("import minecraft as mc\ntry:\n    mc.block_position()\nexcept mc.MinecraftError as problem:\n"
                        + "    print('caught:', problem)", world).get(60, TimeUnit.SECONDS));
    }

    @Test
    @Order(99)
    void patternFlipFindsASquareInColoursAStudentChose() throws Exception {
        MemoryWorld world = new MemoryWorld();
        // the colour change the Pattern script suggests: yellow (4) below the diagonal instead of red
        String pattern = dev.pycraft.PrewrittenScripts.load("pattern").replace("= 0, 14, 11", "= 0, 4, 11");
        start(pattern, world).get(60, TimeUnit.SECONDS);
        start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        assertEquals("minecraft:yellow_concrete", world.blocks.get("2,64,1"), "yellow now above the diagonal");
        assertEquals("minecraft:blue_concrete", world.blocks.get("1,64,2"), "blue now below it");
    }

    @Test
    @Order(100)
    void patternRotateTurnsTheSquareCounterClockwiseAsSeenFromAbove() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        world.codeBlock = new int[] {9, 65, 9};   // Pattern Rotate is a few blocks away and finds the square itself
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_rotate"), world).get(60, TimeUnit.SECONDS);
        // blue was in the north-east (top right); a quarter turn counter-clockwise takes it to the north-west
        assertEquals("BBBBW\nBBBWR\nBBWRR\nBWRRR\nWRRRR\n", world.square());
        assertTrue(output.contains("A =\n[[ 0 11 11 11 11]") && output.contains("rotated =\n[[11 11 11 11  0]"), output);
        assertEquals(25, world.blocks.size(), "only the 5 x 5 square is touched");
    }

    @Test
    @Order(101)
    void patternRotateFourTimesGivesTheOriginalBackAndPatternFlipStillFindsATurnedSquare() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        String original = world.square();
        java.util.List<String> turns = new java.util.ArrayList<>();
        for (int turn = 0; turn < 4; turn++) {
            start(dev.pycraft.PrewrittenScripts.load("pattern_rotate"), world).get(60, TimeUnit.SECONDS);
            turns.add(world.square());
        }
        assertEquals(original, turns.get(3), "four quarter turns are a full turn");
        assertEquals("WRRRR\nBWRRR\nBBWRR\nBBBWR\nBBBBW\n", turns.get(1), "a half turn swaps red and blue");

        // after a quarter turn the white line runs the other way and the matrix is symmetric, so Pattern Flip
        // finds the turned square but its transpose looks the same
        start(dev.pycraft.PrewrittenScripts.load("pattern_rotate"), world).get(60, TimeUnit.SECONDS);
        String flipOutput = start(dev.pycraft.PrewrittenScripts.load("pattern_flip"), world).get(60, TimeUnit.SECONDS);
        assertTrue(flipOutput.startsWith("A ="), flipOutput);
        assertEquals(turns.get(0), world.square());
    }

    @Test
    @Order(103)
    void flipThenRotateDiffersFromRotateThenFlip() throws Exception {
        MemoryWorld rotateFirst = new MemoryWorld();
        MemoryWorld flipFirst = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), rotateFirst).get(60, TimeUnit.SECONDS);
        start(dev.pycraft.PrewrittenScripts.load("pattern"), flipFirst).get(60, TimeUnit.SECONDS);
        for (String demo : java.util.List.of("pattern_rotate", "pattern_flip")) {
            start(dev.pycraft.PrewrittenScripts.load(demo), rotateFirst).get(60, TimeUnit.SECONDS);
        }
        for (String demo : java.util.List.of("pattern_flip", "pattern_rotate")) {
            start(dev.pycraft.PrewrittenScripts.load(demo), flipFirst).get(60, TimeUnit.SECONDS);
        }
        // the order matters: blue ends up in the north-west corner one way and red the other way
        assertEquals("BBBBW\nBBBWR\nBBWRR\nBWRRR\nWRRRR\n", rotateFirst.square());
        assertEquals("RRRRW\nRRRWB\nRRWBB\nRWBBB\nWBBBB\n", flipFirst.square());
    }

    @Test
    @Order(104)
    void patternShearSlantsTheSquareInPlaceAndPutsTheGroundBack() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        world.codeBlock = new int[] {9, 65, 9};
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_shear"), world).get(60, TimeUnit.SECONDS);
        // the square was at x 1 to 5, z 1 to 5; around its centre (3, 64, 3) each row slides east by how far north
        // it is, so the white diagonal stands upright; where the square was and the new shape is not becomes grass
        assertEquals("??ggWBBBB\n??gRWBBB?\n??RRWBB??\n?RRRWBg??\nRRRRWgg??\n", world.layer(-1, 1, 9, 5));
        assertTrue(output.contains("sheared =\n[[-1 -1 -1 -1  0 11 11 11 11]"), output);
    }

    @Test
    @Order(105)
    void shearThenRotateGivesADifferentShapeFromRotateThenShear() throws Exception {
        MemoryWorld shearFirst = new MemoryWorld();
        MemoryWorld rotateFirst = new MemoryWorld();
        for (MemoryWorld world : java.util.List.of(shearFirst, rotateFirst)) {
            start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        }
        for (String demo : java.util.List.of("pattern_shear", "pattern_rotate")) {
            start(dev.pycraft.PrewrittenScripts.load(demo), shearFirst).get(60, TimeUnit.SECONDS);
        }
        for (String demo : java.util.List.of("pattern_rotate", "pattern_shear")) {
            start(dev.pycraft.PrewrittenScripts.load(demo), rotateFirst).get(60, TimeUnit.SECONDS);
        }
        // R @ S turns the wide slanted shape on its side: 9 rows tall and 5 wide, around the same centre (3, 3)
        assertEquals(java.util.Set.of(-1, 0, 1, 2, 3, 4, 5, 6, 7), concreteRows(shearFirst));
        // S @ R slants the turned square: 5 rows tall, with blue on the left and red on the right
        assertEquals(java.util.Set.of(1, 2, 3, 4, 5), concreteRows(rotateFirst));
        assertEquals("??ggBBBBW\n??gBBBWR?\n??BBWRR??\n?BWRRRg??\nWRRRRgg??\n", rotateFirst.layer(-1, 1, 9, 5));
    }

    @Test
    @Order(107)
    void patternScaleMakesEachBlockA2By2GroupAroundTheSameCentre() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        world.codeBlock = new int[] {9, 65, 9};
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_scale"), world).get(60, TimeUnit.SECONDS);
        // the square was at x 1 to 5, z 1 to 5; twice as wide and tall around the same centre, it is at -1 to 8
        StringBuilder expected = new StringBuilder();
        for (String row : List.of("WBBBB", "RWBBB", "RRWBB", "RRRWB", "RRRRW")) {
            String doubled = row.replaceAll("(.)", "$1$1") + "\n";
            expected.append(doubled).append(doubled);
        }
        assertEquals(expected.toString(), world.layer(-1, -1, 10, 10));
        assertEquals(100, world.blocks.size(), "4 times the 25 blocks, and nothing else touched");
        assertTrue(output.contains("scaled =\n[[ 0  0 11 11 11 11 11 11 11 11]"), output);
        assertEquals(1, world.chat.size(), "the script ran to its end and sent its maths message: " + output);
    }

    @Test
    @Order(108)
    void patternScaleRefusesAPatternThatIsAlreadyTooBigToScaleAgain() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        start(dev.pycraft.PrewrittenScripts.load("pattern_scale"), world).get(60, TimeUnit.SECONDS);
        java.util.Map<String, String> scaledOnce = new java.util.HashMap<>(world.blocks);
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_scale"), world).get(60, TimeUnit.SECONDS);
        // 10 x 10 may still be scaled to 20 x 20, which fits; a sheared and scaled pattern (18 wide) may not
        assertEquals(scaledOnce.size() * 4, world.blocks.size(), "a 10 x 10 pattern scales once more");
        world.chat.clear();
        String tooBig = start(dev.pycraft.PrewrittenScripts.load("pattern_scale"), world).get(60, TimeUnit.SECONDS);
        assertTrue(tooBig.startsWith("The closest pattern is more than 10 blocks across"), output + tooBig);
        assertEquals(1, world.chat.size(), "chat says why nothing was scaled, with no maths");
        assertTrue(chatText(world.chat.get(0)).startsWith("Pattern Scale: the closest pattern is more than 10 blocks "
                + "across, too big to scale again."), world.chat.toString());
    }

    /** Runs a demo block's script in the world, from the block at the given position, and returns its output. */
    private static String runDemo(String demo, MemoryWorld world, int... block) throws Exception {
        if (block.length > 0) {
            world.codeBlock = block;
        }
        return start(dev.pycraft.PrewrittenScripts.load(demo), world).get(60, TimeUnit.SECONDS);
    }

    /** The operators' history lives in the folder scripts run in, shared by every test; each inverse test starts empty. */
    private static void forgetPatternHistory() throws Exception {
        runToEnd("import os\nif os.path.exists('pattern_history.json'):\n    os.remove('pattern_history.json')");
    }

    @Test
    @Order(109)
    void patternInverseUndoesTheLatestChangeFirstThenTheOneBefore() throws Exception {
        forgetPatternHistory();
        MemoryWorld world = new MemoryWorld();
        runDemo("pattern", world);
        String square = world.square();
        runDemo("pattern_shear", world, 9, 65, 9);
        String sheared = world.layer(-1, 1, 9, 5);
        runDemo("pattern_flip", world);
        assertNotEquals(sheared, world.layer(-1, 1, 9, 5), "the flip changed the sheared shape");

        runDemo("pattern_inverse", world);
        assertEquals(sheared, world.layer(-1, 1, 9, 5), "the first undo takes back the flip");
        assertTrue(chatText(world.chat.get(world.chat.size() - 1)).startsWith("Pattern Inverse: undid Pattern Flip"),
                world.chat.toString());
        runDemo("pattern_inverse", world);
        assertEquals(square, world.square(), "the second undo takes back the shear");
        assertEquals(25, world.blocks.values().stream().filter(block -> block.endsWith("_concrete")).count(),
                "only the square is left; grass is everywhere else the changes reached");
        String message = chatText(world.chat.get(world.chat.size() - 1));
        assertTrue(message.contains("undid Pattern Shear") && message.contains("inv(S) = [[1, -1], [0, 1]]")
                && message.contains("inv(S) @ S = I"), message);

        int messages = world.chat.size();
        String output = runDemo("pattern_inverse", world);
        assertTrue(output.startsWith("Nothing to undo"), output);
        assertEquals(square, world.square(), "with nothing left to undo, the square stays");
        assertEquals(messages + 1, world.chat.size(), "and chat says so, where the player is looking");
        assertTrue(chatText(world.chat.get(messages)).startsWith("Pattern Inverse: nothing to undo"), world.chat.toString());
    }

    @Test
    @Order(110)
    void patternInverseUndoesRotateAndScaleWithTheirInverseMatrices() throws Exception {
        forgetPatternHistory();
        MemoryWorld world = new MemoryWorld();
        runDemo("pattern", world);
        String square = world.square();
        runDemo("pattern_rotate", world, 9, 65, 9);
        runDemo("pattern_scale", world);
        assertEquals(100, world.blocks.size());

        runDemo("pattern_inverse", world);
        String message = chatText(world.chat.get(world.chat.size() - 1));
        assertTrue(message.contains("inv(K) = [[0.5, 0.0], [0.0, 0.5]]") && message.contains("= 0.25")
                && message.contains("100 blocks became 25"), message);
        assertEquals("BBBBW\nBBBWR\nBBWRR\nBWRRR\nWRRRR\n", world.square(), "back to the turned square");
        assertEquals(75, world.blocks.values().stream().filter(block -> block.equals("minecraft:grass_block")).count(),
                "grass where the scaled pattern was");

        runDemo("pattern_inverse", world);
        message = chatText(world.chat.get(world.chat.size() - 1));
        assertTrue(message.contains("inv(R) = [[0, 1], [-1, 0]]"), message);
        assertEquals(square, world.square(), "a quarter turn clockwise undoes the counter-clockwise one");
    }

    @Test
    @Order(111)
    void patternInverseLeavesAPatternAloneOnceItIsRebuiltAndOnlyUndoesTheClosestPattern() throws Exception {
        forgetPatternHistory();
        MemoryWorld world = new MemoryWorld();
        runDemo("pattern", world);
        runDemo("pattern_rotate", world, 9, 65, 9);
        runDemo("pattern", world, 0, 65, 3);     // Pattern builds a new square over the turned one
        String rebuilt = world.square();
        assertTrue(runDemo("pattern_inverse", world, 9, 65, 9).startsWith("Nothing to undo"));
        assertEquals(rebuilt, world.square(), "the rebuilt square is not turned back");

        runDemo("pattern", world, 12, 65, 3);    // a second square from x 13, which Shear changes
        runDemo("pattern_shear", world, 15, 65, 9);
        String farSheared = world.layer(11, 1, 9, 5);
        runDemo("pattern_rotate", world, 3, 65, 9);
        runDemo("pattern_inverse", world, 3, 65, 9);
        assertEquals(rebuilt, world.square(), "the first square's turn is undone");
        assertEquals(farSheared, world.layer(11, 1, 9, 5), "the second square keeps its shear");
    }

    /** Scripts in these tests draw without opening a window. */
    private static final String NO_WINDOWS = "import matplotlib\nmatplotlib.use('Agg')\n";

    @Test
    @Order(112)
    void plotMapGivesAMapOfTheCurrentGraphInTheMapsOwnColours() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(NO_WINDOWS + "import matplotlib.pyplot as plt\nimport minecraft as mc\n"
                + "plt.plot([0, 1], [0, 1], color='tab:blue', linewidth=4)\n"
                + "print(plt.gcf().get_size_inches())\nmc.plot_map()\nprint(plt.gcf().get_size_inches())",
                world).get(60, TimeUnit.SECONDS);
        assertEquals(1, world.maps.size(), output);
        assertEquals(128 * 128, world.maps.get(0).length);
        assertTrue(world.pixelsOf(0, 10) > 128 * 128 / 2, "the background is white");
        assertTrue(world.pixelsOf(0, 30) > 100, "the line is Matplotlib's blue");
        assertEquals(0, world.pixelsOf(0, 40), "nothing is orange");
        assertEquals("[6.4 4.8]\n[6.4 4.8]\n", output, "the figure keeps its own size for plt.show()");
    }

    @Test
    @Order(113)
    void plotMapFitsATitleWiderThanTheMapInsteadOfCuttingItOff() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(NO_WINDOWS + "import matplotlib.pyplot as plt\nimport minecraft as mc\nplt.plot([0, 1], [0, 1])\n"
                + "plt.title('a title much wider than one small map can show')\nmc.plot_map()", world).get(60, TimeUnit.SECONDS);
        byte[] colours = world.maps.get(0);
        for (int row = 0; row < 128; row++) {
            assertEquals(10, colours[row * 128], "the left edge is background, row " + row);
            assertEquals(10, colours[row * 128 + 127], "the right edge is background, row " + row);
        }
        assertTrue(world.pixelsOf(0, 20) > 50, "the title and axes are drawn in dark colours");
    }

    @Test
    @Order(116)
    void matrixQuizGivesFourMapsAndScoresTheUnchangedTemplateZero() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(NO_WINDOWS + dev.pycraft.PrewrittenScripts.load("matrix_quiz"), world).get(60, TimeUnit.SECONDS);
        assertEquals(4, world.maps.size(), "the original and the three results: " + output);
        assertTrue(output.endsWith("0/3 correct.\n"), output);
        assertTrue(chatText(world.chat.get(0)).equals("Matrix Quiz: 0/3 correct."), world.chat.toString());
        assertEquals(4, world.chat.size(), "the score and a hint for each of the three");
        assertEquals(List.of("0/3"), world.quizScores, "the mod is told the score, which earns no advancement");
    }

    @Test
    @Order(117)
    void matrixQuizScoresTheRightMatricesTypedInItsBoxesThreeOutOfThree() throws Exception {
        // the numbers as a player types them in the boxes, written into the script as Run does
        String script = dev.pycraft.client.QuizInputs.write(dev.pycraft.PrewrittenScripts.load("matrix_quiz"),
                java.util.Map.of("S", List.of("1", "1", "0", "1"), "R", List.of("0", "-1", "1", "0"),
                        "K", List.of("2", " 0", "0/1", "4/2")));
        MemoryWorld world = new MemoryWorld();
        String output = start(NO_WINDOWS + script, world).get(60, TimeUnit.SECONDS);
        assertEquals("3/3 correct.\n", output);
        assertTrue(chatText(world.chat.get(0)).startsWith("Matrix Quiz: 3/3 correct."), world.chat.toString());
        assertEquals(1, world.chat.size());
        assertEquals(List.of("3/3"), world.quizScores, "the mod is told every answer was right");
    }

    /** Makes images/test_picture.png in the scripts folder: 64 x 32, its left half Matplotlib's blue, its right half white. */
    private static void makeTestPicture() throws Exception {
        runToEnd("import os\nimport numpy as np\nfrom PIL import Image\nos.makedirs('images', exist_ok=True)\n"
                + "picture = np.full((32, 64, 3), 255, dtype=np.uint8)\npicture[:, :32] = [0x1F, 0x77, 0xB4]\n"
                + "Image.fromarray(picture).save('images/test_picture.png')");
    }

    /** Runs the Image Map script on the test picture with SHOW set to one version, in a new world. */
    private static MemoryWorld runImageMap(String show) throws Exception {
        MemoryWorld world = new MemoryWorld();
        String script = dev.pycraft.client.ImageChoice.withShow(dev.pycraft.client.ImageChoice.withImage(
                dev.pycraft.PrewrittenScripts.load("image_map"), "images/test_picture.png"), show);
        assertEquals("image has shape (32, 64, 3)\n", start(script, world).get(60, TimeUnit.SECONDS));
        return world;
    }

    @Test
    @Order(118)
    void imageMapRunButtonsEachGiveOnlyTheirOwnVersionOfThePicture() throws Exception {
        makeTestPicture();
        MemoryWorld original = runImageMap("original");
        assertEquals(List.of("Picture (original)"), original.mapNames, "a small picture fits one map");
        assertEquals(32 * 32, original.pixelsOf(0, 30), "the blue half, as it is");
        assertEquals(32 * 32, original.pixelsOf(0, 10), "the white half");
        assertEquals(128 * 128 - 64 * 32, original.pixelsOf(0, 0), "see-through around the picture");
        assertTrue(chatText(original.chat.get(0)).startsWith("Image Map: your picture is on a map in your inventory"),
                original.chat.toString());

        MemoryWorld gray = runImageMap("gray");
        assertEquals(List.of("Picture (gray)"), gray.mapNames);
        assertEquals(0, gray.pixelsOf(0, 30), "no blue left in the gray picture");
        assertEquals(32 * 32, gray.pixelsOf(0, 50), "the blue half became a gray as bright as it looks (100)");
        assertEquals(32 * 32, gray.pixelsOf(0, 10), "and white stays white");

        MemoryWorld sheared = runImageMap("sheared");
        assertEquals(List.of("Picture (sheared)"), sheared.mapNames);
        assertTrue(sheared.pixelsOf(0, 30) > 900, "the sheared picture still shows the blue half");
        assertTrue(chatText(sheared.chat.get(0)).contains("your picture sheared (each pixel's position times S)"),
                sheared.chat.toString());
    }

    @Test
    @Order(123)
    void transformImageMovesEveryPixelByTheMatrixAndLeavesNoGapsWhenEnlarging() throws Exception {
        makeTestPicture();
        String output = runToEnd("import minecraft as mc\nimport numpy as np\n"
                + "image = mc.load_image('images/test_picture.png')\n"
                + "same = mc.transform_image(image, np.eye(2))\n"
                + "print(same.shape, np.array_equal(same[:, :, :3], image))\n"
                + "large = mc.transform_image(image, [[2, 0], [0, 2]])\n"
                + "print(large.shape, large[:, :, 3].min(), (large[:, :64, 2] == 180).all(), (large[:, 64:, 2] == 255).all())\n"
                + "turned = mc.transform_image(image, [[0, -1], [1, 0]])\n"
                + "print(turned.shape, np.array_equal(turned[:, :, :3], np.rot90(image)))\n"
                + "huge = mc.transform_image(image, [[100, 0], [0, 100]])\nprint(huge.shape)\n"
                + "try:\n    mc.transform_image(image, [1, 2, 3])\nexcept TypeError as problem:\n    print(problem)");
        assertEquals("(32, 64, 4) True\n(64, 128, 4) 255 True True\n(64, 32, 4) True\n(256, 512, 4)\n"
                + "transform_image needs a 2 x 2 matrix of numbers, like np.array([[1, 0.5], [0, 1]])\n", output,
                "the identity changes nothing; twice the size is solid; a quarter turn is np.rot90; at most 512 pixels");
    }

    @Test
    @Order(124)
    void transformImageSquashesThePictureOntoALineOrADotWhenTheMatrixHasNoInverse() throws Exception {
        makeTestPicture();
        String output = runToEnd("import minecraft as mc\nimport numpy as np\n"
                + "image = mc.load_image('images/test_picture.png')\n"
                + "line = mc.transform_image(image, [[1, 0], [0, 0]])\n"
                + "print(line.shape, line[0, 0], line[0, -1])\n"
                + "slanted = mc.transform_image(image, [[1, 1], [1, 1]])\n"
                + "print(slanted.shape[0] == slanted.shape[1], int((slanted[:, :, 3] > 0).sum()) == slanted.shape[0])\n"
                + "dot = mc.transform_image(image, np.zeros((2, 2)))\nprint(dot.shape, dot[0, 0])");
        // rank 1: a row 1 pixel tall, or a diagonal with one pixel in each row; rank 0: one pixel, the average colour
        assertEquals("(1, 64, 4) [ 31 119 180 255] [255 255 255 255]\nTrue True\n(1, 1, 4) [143 187 218 255]\n", output);
    }

    @Test
    @Order(125)
    void imageMapRunCustomUsesTheMatrixFromTheNumberBoxesAndExplainsItsDeterminantOrRank() throws Exception {
        makeTestPicture();
        String script = dev.pycraft.client.ImageChoice.withShow(dev.pycraft.client.ImageChoice.withImage(
                dev.pycraft.PrewrittenScripts.load("image_map"), "images/test_picture.png"), "custom");
        MemoryWorld doubled = new MemoryWorld();
        start(dev.pycraft.client.QuizInputs.write(script, Map.of("M", List.of("2", "0", "0", "2"))), doubled)
                .get(60, TimeUnit.SECONDS);
        assertEquals(List.of("Picture (custom)"), doubled.mapNames);
        assertEquals(64 * 64, doubled.pixelsOf(0, 30), "the blue half, twice as wide and tall, with no gaps");
        assertEquals(64 * 64, doubled.pixelsOf(0, 10));
        assertTrue(chatText(doubled.chat.get(0)).contains("changed by M (det(M) = 4, so areas are 4 times as large)"),
                doubled.chat.toString());
        assertEquals(List.of(2), doubled.transformRanks, "the mod is told M has full rank, for Map Manipulator");

        MemoryWorld squashed = new MemoryWorld();
        start(dev.pycraft.client.QuizInputs.write(script, Map.of("M", List.of("1", "0", "0", "0"))), squashed)
                .get(60, TimeUnit.SECONDS);
        assertEquals(32, squashed.pixelsOf(0, 30), "a line one pixel thick: 32 blue pixels");
        assertEquals(128 * 128 - 64, squashed.pixelsOf(0, 0));
        assertTrue(chatText(squashed.chat.get(0)).contains("squashed onto a line by M (det(M) = 0 and M has rank 1"),
                squashed.chat.toString());
        assertEquals(List.of(1), squashed.transformRanks, "the mod is told M has rank 1, for Low Ranks");
    }

    @Test
    @Order(121)
    void loadImageGivesOneMapForEvery512PixelsRoundedUpAndAtMost4EachWay() throws Exception {
        String output = runToEnd("import os\nimport numpy as np\nfrom PIL import Image\nimport minecraft as mc\n"
                + "os.makedirs('images', exist_ok=True)\n"
                + "for width, height in [(1024, 1536), (1000, 1000), (4032, 3024), (5000, 100), (64, 32)]:\n"
                + "    Image.new('RGB', (width, height), 'white').save('images/size_test.png')\n"
                + "    print(mc.load_image('images/size_test.png').shape)");
        assertEquals("(384, 256, 3)\n(256, 256, 3)\n(384, 512, 3)\n(10, 512, 3)\n(32, 64, 3)\n", output,
                "2 x 3 maps; 2 x 2; a phone photo 4 x 3; a long strip 4 x 1; small pictures are not enlarged");
    }

    @Test
    @Order(122)
    void imageMapSplitsALargePictureIntoMapsNamedByRowAndColumn() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start("import minecraft as mc\nimport numpy as np\n"
                + "picture = np.full((300, 200, 3), 255)\npicture[:, :100] = [0x1F, 0x77, 0xB4]\n"
                + "print(mc.image_map(picture, name='Cat'))", world).get(60, TimeUnit.SECONDS);
        assertEquals("(3, 2)\n", output, "300 pixels down need 3 maps, 200 across need 2");
        assertEquals(List.of("Cat: row 1, column 1", "Cat: row 1, column 2", "Cat: row 2, column 1",
                "Cat: row 2, column 2", "Cat: row 3, column 1", "Cat: row 3, column 2"), world.mapNames);
        long blue = 0;
        long white = 0;
        for (int map = 0; map < 6; map++) {
            blue += world.pixelsOf(map, 30);
            white += world.pixelsOf(map, 10);
        }
        assertEquals(300 * 100, blue, "every pixel of the blue half is on one of the maps");
        assertEquals(300 * 100, white);
// centred on 3 x 2 maps (384 x 256 pixels): 42 see-through rows above and below, 28 columns at each side, so the
        // bottom-left map holds the last 86 rows of the blue half and is see-through elsewhere
        assertEquals(86 * 100, world.pixelsOf(4, 30));
        assertEquals(128 * 128 - 86 * 100, world.pixelsOf(4, 0));
    }

    @Test
    @Order(119)
    void imageMapAsksForAPictureBeforeOneIsChosen() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(dev.pycraft.PrewrittenScripts.load("image_map"), world).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("Choose a picture first"), output);
        assertEquals(0, world.maps.size());
    }

    @Test
    @Order(120)
    void toPointsGivesXYAndColourOfEachPixelAndFromPointsTurnsThemBack() throws Exception {
        makeTestPicture();
        String output = runToEnd("import minecraft as mc\nimport numpy as np\n"
                + "image = mc.load_image('images/test_picture.png')\npoints = mc.to_points(image)\n"
                + "print(points.shape, points[:, 0], points[:, -1])\n"
                + "print(np.array_equal(mc.from_points(points)[:, :, :3], image), mc.from_points(points)[:, :, 3].min())");
        // the top-left pixel is at x -31.5, y 15.5 from the middle, and blue; the bottom-right one white
        assertEquals("(5, 2048) [-31.5  15.5  31.  119.  180. ] [ 31.5 -15.5 255.  255.  255. ]\nTrue 255\n", output);
    }

    @Test
    @Order(115)
    void plotMapSaysWhatToDoWhenThereIsNoGraphYet() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(NO_WINDOWS + "import minecraft as mc\ntry:\n    mc.plot_map()\n"
                + "except ValueError as problem:\n    print(problem)", world).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("there is no graph to put on a map yet"), output);
        assertEquals(0, world.maps.size());
    }

    @Test
    @Order(114)
    void plotMapDemoGivesAMapWithTheBlueAndOrangeWaves() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(NO_WINDOWS + dev.pycraft.PrewrittenScripts.load("plot_map"), world).get(60, TimeUnit.SECONDS);
        assertEquals("The map is in your inventory.\n", output);
        assertEquals(1, world.maps.size());
        assertTrue(world.pixelsOf(0, 30) > 100 && world.pixelsOf(0, 40) > 100, "both waves show");
        assertTrue(chatText(world.chat.get(0)).startsWith("Plot Map: your graph is on a map"), world.chat.toString());
    }

    /** The z of every row holding concrete; the grass the scripts put back where the square was does not count. */
    private static java.util.Set<Integer> concreteRows(MemoryWorld world) {
        java.util.Set<Integer> rows = new java.util.TreeSet<>();
        world.blocks.forEach((position, block) -> {
            if (block.endsWith("_concrete")) {
                rows.add(Integer.parseInt(position.split(",")[2]));
            }
        });
        return rows;
    }

    @Test
    @Order(106)
    void theOperatorsWorkOnThePatternClosestToTheirBlock() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        String near = world.square();
        world.codeBlock = new int[] {12, 65, 3};   // a second Pattern square from x 13, east of the first
        start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
        world.codeBlock = new int[] {10, 65, 3};   // 7 blocks from the first square's centre, 5 from the second's
        start(dev.pycraft.PrewrittenScripts.load("pattern_rotate"), world).get(60, TimeUnit.SECONDS);
        assertEquals(near, world.square(), "the farther square is left alone");
        assertEquals("BBBBW\nBBBWR\nBBWRR\nBWRRR\nWRRRR\n", world.square(13, 1), "the closer one turned");
    }

    @Test
    @Order(102)
    void patternRotateSaysSoAndPlacesNothingWhenThereIsNoSquareNearby() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start(dev.pycraft.PrewrittenScripts.load("pattern_rotate"), world).get(60, TimeUnit.SECONDS);
        assertTrue(output.startsWith("No pattern found within 10 blocks"), output);
        assertEquals(0, world.blocks.size());
    }

    @Test
    void chatSendsAMessageOnlyToTheSelectedPlayer() throws Exception {
        assertEquals(List.of("tellraw @s [\"\",{\"text\":\"det = 1\"}]", "tellraw @s [\"\",{\"text\":\"3\"}]"),
                commandsSentBy("import minecraft as mc\nmc.chat('det = 1')\nmc.chat(3)"));
    }

    @Test
    void chatShowsTheTitleInGoldTheNamedVariablesInRedAndTheNumbersInBlue() throws Exception {
        assertEquals(List.of("tellraw @s [\"\",{\"text\":\"Demo: \",\"color\":\"gold\"},{\"text\":\"det(\"},"
                        + "{\"text\":\"A.T\",\"color\":\"red\"},{\"text\":\") = \"},{\"text\":\"-1\",\"color\":\"blue\"},"
                        + "{\"text\":\" and \"},{\"text\":\"A\",\"color\":\"red\"},{\"text\":\" is a matrix, not Abc or A2\"}]"),
                commandsSentBy("import minecraft as mc\n"
                        + "mc.chat('det(A.T) = -1 and A is a matrix, not Abc or A2', title='Demo', highlight=['A', 'A.T'])"));
    }

    @Test
    void chatRefusesAHighlightThatIsNotAListOfNames() throws Exception {
        MemoryWorld world = new MemoryWorld();
        String output = start("import minecraft as mc\ntry:\n    mc.chat('R', highlight='R')\n"
                + "except TypeError as problem:\n    print('caught:', problem)", world).get(60, TimeUnit.SECONDS);
        assertEquals("caught: highlight must be a list of names, like chat(\"det(R) = 1\", highlight=[\"R\"])\n", output);
        assertEquals(List.of(), world.chat);
    }

    /** The words of a tellraw message, without its colours. */
    private static String chatText(String command) {
        StringBuilder text = new StringBuilder();
        JsonParser.parseString(command.substring(command.indexOf('['))).getAsJsonArray().forEach(part ->
                text.append(part.isJsonObject() ? part.getAsJsonObject().get("text").getAsString() : part.getAsString()));
        return text.toString();
    }

    @Test
    void eachPatternOperatorExplainsItsMathsInChat() throws Exception {
        java.util.Map<String, List<String>> expected = java.util.Map.of(
                "pattern_flip", List.of("transpose A.T", "(A.T).T = A"),
                "pattern_rotate", List.of("R @ v", "[[0, -1], [1, 0]]", "det(R) = 1", "R @ R @ R @ R = I"),
                "pattern_shear", List.of("S @ v", "[[1, 1], [0, 1]]", "det(S) = 1", "25 blocks"),
                "pattern_scale", List.of("np.kron(A, ones)", "K @ v", "[[2, 0], [0, 2]]", "det(K) = 4",
                        "25 blocks became 100"));
        for (var operator : expected.entrySet()) {
            MemoryWorld world = new MemoryWorld();
            start(dev.pycraft.PrewrittenScripts.load("pattern"), world).get(60, TimeUnit.SECONDS);
            start(dev.pycraft.PrewrittenScripts.load(operator.getKey()), world).get(60, TimeUnit.SECONDS);
            assertEquals(1, world.chat.size(), operator.getKey() + " sends one message: " + world.chat);
            String message = chatText(world.chat.get(0));
            for (String part : operator.getValue()) {
                assertTrue(message.contains(part), operator.getKey() + " mentions " + part + ": " + message);
            }
            // Flip's message has no numbers, so only Rotate, Shear and Scale have blue in it
            boolean hasNumbers = !operator.getKey().equals("pattern_flip");
            assertTrue(world.chat.get(0).contains("\"color\":\"gold\"") && world.chat.get(0).contains("\"color\":\"red\"")
                    && world.chat.get(0).contains("\"color\":\"blue\"") == hasNumbers, operator.getKey() + " is coloured: " + world.chat);
        }
    }

    @Test
    void aPatternOperatorSendsNoMathsWhenThereIsNoPattern() throws Exception {
        MemoryWorld world = new MemoryWorld();
        start(dev.pycraft.PrewrittenScripts.load("pattern_shear"), world).get(60, TimeUnit.SECONDS);
        assertEquals(1, world.chat.size(), "only the message that no pattern was found");
        assertFalse(chatText(world.chat.get(0)).contains("det("), world.chat.toString());
    }

    @Test
    @Order(127)
    void aScriptWithNoErrorsSucceedsEvenWithoutOutput() throws Exception {
        assertTrue(succeeds("print('hello')"));
        assertTrue(succeeds("x = 2 + 3"), "no output is needed");
        assertTrue(succeeds("import minecraft as mc\nspot = mc.rel(2)"), "using the library");
        assertTrue(succeeds("print('leaving')\nexit()"), "leaving with exit() is not an error");
    }

    @Test
    @Order(128)
    void aScriptWithAnErrorDoesNotSucceed() throws Exception {
        assertFalse(succeeds("print('before')\nprint(1 / 0)"), "an error while running");
        assertFalse(succeeds("print('never runs'\n"), "an error before running (SyntaxError)");
        assertFalse(succeeds("import minecraft as mc\nmc.give('apple', count='many')"), "an error from the library");
        assertFalse(succeeds("raise KeyboardInterrupt"));
    }

    @Test
    @Order(129)
    void aStoppedScriptDoesNotSucceed() throws Exception {
        CompletableFuture<Boolean> succeeded = new CompletableFuture<>();
        CompletableFuture<String> ended = new CompletableFuture<>();
        assertTrue(RUNNER.run("import time\nprint('started', flush=True)\ntime.sleep(1000)", NO_COMMANDS,
                (output, finished) -> {
                    if (output.contains("started")) {
                        RUNNER.stop();
                    }
                    if (finished) {
                        ended.complete(output);
                    }
                }, null, succeeded::complete));
        assertTrue(ended.get(60, TimeUnit.SECONDS).contains("Script stopped."));
        assertFalse(succeeded.join());
    }
}
