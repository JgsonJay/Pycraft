package dev.pycraft.gametest;

import dev.pycraft.PrewrittenScripts;
import dev.pycraft.PyCraft;
import dev.pycraft.PyCraftAdvancements;
import dev.pycraft.block.CodeBlock;
import dev.pycraft.block.CodeBlockEntity;
import dev.pycraft.block.ScriptSource;
import dev.pycraft.client.ImageChoice;
import dev.pycraft.client.QuizInputs;
import dev.pycraft.command.PlayerScriptHost;
import dev.pycraft.network.ServerNetworking;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.advancement.AdvancementFrame;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.network.ClientConnection;
import net.minecraft.network.NetworkSide;
import net.minecraft.network.packet.c2s.common.SyncedClientOptions;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ConnectedClientData;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;

/**
 * Tests that run inside a real Minecraft server, with a stand-in player in a real world.
 *
 * <p>Scripts run on one shared Python runner that allows a single script at a time, and Minecraft runs tests
 * of the same batch together, so every test that runs a script has a batch of its own.
 */
public class PyCraftGameTests implements FabricGameTest {
    private static final String IMPORT = "import minecraft as mc\n";
    /**
     * The test server ticks as fast as it can, far faster than 20 a second, while Python starts and answers in
     * real time. A limit in ticks therefore has to be large; a test only takes as long as it needs.
     */
    private static final int WAIT_TICKS = 200_000;
    private static final long SCRIPT_TIME_LIMIT_NANOS = 60_000_000_000L;
    private static final long ADVANCEMENT_WAIT_NANOS = 500_000_000L;

    // ---------------------------------------------------------------- helpers

    /** A new stand-in player, different in every test so that no inventory or position is shared. */
    private static ServerPlayerEntity newPlayer(TestContext context, int permissionLevel) {
        return new TestPlayer(context.getWorld(), new GameProfile(UUID.randomUUID(), "pycraft-test"), permissionLevel);
    }

    /** A stand-in player with the permission level of cheats being on (2), standing at {@code position}. */
    private static ServerPlayerEntity commandPlayerAt(TestContext context, Vec3d position) {
        ServerPlayerEntity player = newPlayer(context, 2);
        player.refreshPositionAndAngles(position.x, position.y, position.z, 0, 0);
        player.setOnGround(true);
        return player;
    }

    private static Vec3d centreOf(TestContext context, int x, int y, int z) {
        BlockPos block = context.getAbsolutePos(new BlockPos(x, y, z));
        return new Vec3d(block.getX() + 0.5, block.getY(), block.getZ() + 0.5);
    }

    private static CompletableFuture<String> run(TestContext context, ServerPlayerEntity player, String script) {
        if (PyCraft.PYTHON.isRunning()) {
            PyCraft.PYTHON.stop();
            context.throwGameTestException("Another script was still running when this test started");
        }
        CompletableFuture<String> output = new CompletableFuture<>();
        PyCraft.PYTHON.run(script, new PlayerScriptHost(player), (text, finished) -> {
            if (finished) {
                output.complete(text);
            }
        });
        return output;
    }

    /** Runs a script as if started from the Code Block at {@code blockPos}, like pressing Run in its editor. */
    private static CompletableFuture<String> runFromBlock(TestContext context, ServerPlayerEntity player, String script,
            BlockPos blockPos) {
        CompletableFuture<String> output = new CompletableFuture<>();
        boolean started = PyCraft.PYTHON.run(script, new PlayerScriptHost(player, blockPos), (text, finished) -> {
            if (finished) {
                output.complete(text);
            }
        }, new ScriptSource(context.getWorld().getRegistryKey(), blockPos));
        context.assertTrue(started, "no other script may be running when this test starts");
        return output;
    }

    /**
     * Waits (the server keeps ticking) until the script finishes, then runs the checks on the server thread and
     * completes the test. A script that takes more than a minute of real time is stopped and fails the test, so
     * one broken test cannot hold up the others.
     */
    private static void afterScript(TestContext context, CompletableFuture<String> output,
            java.util.function.Consumer<String> checks) {
        long started = System.nanoTime();
        boolean[] handled = {false};
        context.runAtEveryTick(() -> {
            if (handled[0]) {
                return;
            }
            if (output.isDone()) {
                handled[0] = true;
                checks.accept(output.join());
                context.complete();
            } else if (System.nanoTime() - started > SCRIPT_TIME_LIMIT_NANOS) {
                handled[0] = true;
                PyCraft.PYTHON.stop();
                context.throwGameTestException("the script did not finish within 60 seconds");
            }
        });
    }

    /** TestContext.assertEquals takes (actual, expected); this takes the usual (expected, actual). */
    private static <T> void equal(TestContext context, T expected, T actual, String message) {
        context.assertEquals(actual, expected, message);
    }

    private static void assertContains(TestContext context, String output, String expected) {
        context.assertTrue(output.contains(expected), "expected the output to contain '" + expected + "' but it was:\n" + output);
    }

    private static double millisPerCall(TestContext context, String benchmarkOutput, String name) {
        for (String line : benchmarkOutput.split("\n")) {
            if (line.startsWith(name + " ")) {
                return Double.parseDouble(line.substring(name.length()).trim().split(" ")[0]);
            }
        }
        context.throwGameTestException("no timing for " + name + " in:\n" + benchmarkOutput);
        return 0;
    }

    private static String quote(BlockPos pos) {
        return pos.getX() + ", " + pos.getY() + ", " + pos.getZ();
    }

    // ---------------------------------------------------------------- mc.give

    @GameTest(batchId = "pycraft-give", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void giveFiveApplesPutsFiveApplesInTheInventory(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        afterScript(context, run(context, player, IMPORT + "mc.give('apple', 5)"), output -> {
            equal(context, 5, player.getInventory().count(Items.APPLE), "apples in the inventory");
            equal(context, "", output, "script output");
        });
    }

    @GameTest(batchId = "pycraft-give-unknown", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void giveWithAnUnknownItemFailsAndGivesNothing(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        String script = IMPORT + "try:\n    mc.give('appel')\nexcept mc.MinecraftError as problem:\n    print('caught:', problem)";
        afterScript(context, run(context, player, script), output -> {
            assertContains(context, output, "caught: Unknown item");
            context.assertTrue(player.getInventory().isEmpty(), "the inventory should still be empty");
        });
    }

    @GameTest(batchId = "pycraft-give-no-cheats", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void commandsAreRefusedWithAClearMessageWhenTheStandInPlayerIsNotAnOperator(TestContext context) {
        ServerPlayerEntity player = newPlayer(context, 0);
        String script = IMPORT + "try:\n    mc.give('apple')\nexcept mc.MinecraftError as problem:\n    print('caught:', problem)";
        afterScript(context, run(context, player, script), output -> {
            assertContains(context, output, "Cheats may be turned off");
            context.assertTrue(player.getInventory().isEmpty(), "nothing should have been given");
        });
    }

    // ---------------------------------------------------------------- mc.set and mc.get

    @GameTest(batchId = "pycraft-set-get", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void setPlacesABlockThatGetReadsBack(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        BlockPos target = context.getAbsolutePos(new BlockPos(4, 2, 4));
        String script = IMPORT + "mc.set(" + quote(target) + ", 'Diamond Block')\n"
                + "mc.set(" + quote(target) + ", 'Diamond Block')\n"   // the same block again is not an error
                + "print(mc.get(" + quote(target) + "))";
        afterScript(context, run(context, player, script), output -> {
            equal(context, "minecraft:diamond_block\n", output, "script output");
            context.assertTrue(context.getWorld().getBlockState(target).isOf(Blocks.DIAMOND_BLOCK), "the block in the world");
        });
    }

    @GameTest(batchId = "pycraft-set-loop", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void aLoopWithTildeBuildsAColumnAboveThePlayer(TestContext context) {
        Vec3d standing = centreOf(context, 3, 1, 3);
        ServerPlayerEntity player = commandPlayerAt(context, standing);
        BlockPos feet = BlockPos.ofFloored(standing);
        String script = IMPORT + "for i in range(1, 6):\n    mc.set(~, ~i, ~, 'diamond_block')";
        afterScript(context, run(context, player, script), output -> {
            equal(context, "", output, "script output");
            for (int i = 1; i <= 5; i++) {
                context.assertTrue(context.getWorld().getBlockState(feet.up(i)).isOf(Blocks.DIAMOND_BLOCK),
                        "diamond block " + i + " above the player");
            }
            context.assertFalse(context.getWorld().getBlockState(feet).isOf(Blocks.DIAMOND_BLOCK), "the player's own block");
            context.assertFalse(context.getWorld().getBlockState(feet.up(6)).isOf(Blocks.DIAMOND_BLOCK), "a sixth block");
        });
    }

    @GameTest(batchId = "pycraft-tilde-decimals", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void tildeWithDecimalsCountsFromTheExactPlayerPositionForSetAndGet(TestContext context) {
        // standing 0.75 into one block and 0.25 into another, so that decimal offsets cross block borders
        Vec3d base = centreOf(context, 3, 1, 3);
        Vec3d standing = new Vec3d(Math.floor(base.x) + 0.75, base.y + 0.5, Math.floor(base.z) + 0.25);
        ServerPlayerEntity player = commandPlayerAt(context, standing);
        BlockPos expected = new BlockPos((int) Math.floor(standing.x + 0.5), (int) Math.floor(standing.y + 2.0),
                (int) Math.floor(standing.z - 0.5));
        BlockPos notExpected = expected.west();
        String script = IMPORT + "mc.set(~0.5, ~2, ~-0.5, 'diamond_block')\nprint(mc.get(~0.5, ~2, ~-0.5))\n"
                + "print(mc.get(~-0.5, ~2, ~-0.5))";
        afterScript(context, run(context, player, script), output -> {
            equal(context, "minecraft:diamond_block\nminecraft:air\n", output, "script output");
            context.assertTrue(context.getWorld().getBlockState(expected).isOf(Blocks.DIAMOND_BLOCK),
                    "the block at " + expected);
            context.assertFalse(context.getWorld().getBlockState(notExpected).isOf(Blocks.DIAMOND_BLOCK),
                    "the block at " + notExpected);
        });
    }

    @GameTest(batchId = "pycraft-set-errors", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void setAndGetRefuseUnknownBlocksUnloadedAreasAndHeightsOutsideTheWorld(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        ServerWorld world = context.getWorld();
        BlockPos nearby = context.getAbsolutePos(new BlockPos(5, 2, 5));
        BlockPos unloaded = new BlockPos(100_000, 64, 100_000);
        context.assertFalse(world.isChunkLoaded(unloaded), "the far position must start out unloaded");
        String script = String.join("\n",
                IMPORT.trim(),
                "def attempt(label, call):",
                "    try:",
                "        call()",
                "        print(label, 'NO ERROR')",
                "    except mc.MinecraftError as problem:",
                "        print(label, problem)",
                "attempt('unknown-block', lambda: mc.set(" + quote(nearby) + ", 'grass'))",
                "attempt('set-unloaded', lambda: mc.set(100000, 64, 100000, 'stone'))",
                "attempt('get-unloaded', lambda: mc.get(100000, 64, 100000))",
                "attempt('set-too-high', lambda: mc.set(" + nearby.getX() + ", 5000, " + nearby.getZ() + ", 'stone'))",
                "attempt('get-too-low', lambda: mc.get(" + nearby.getX() + ", -5000, " + nearby.getZ() + "))");
        afterScript(context, run(context, player, script), output -> {
            assertContains(context, output, "unknown-block Unknown block type");
            assertContains(context, output, "set-unloaded That position is not loaded");
            assertContains(context, output, "get-unloaded The position (100000, 64, 100000) is not loaded");
            assertContains(context, output, "set-too-high ");
            assertContains(context, output, "get-too-low The position");
            context.assertFalse(output.contains("NO ERROR"), "every call should have been refused:\n" + output);
            context.assertFalse(world.isChunkLoaded(unloaded), "asking about a far position must not load its chunk");
            context.assertTrue(world.getBlockState(nearby).isAir(), "the unknown block must not have been placed");
        });
    }

    // ---------------------------------------------------------------- player position and is_air

    @GameTest(batchId = "pycraft-position", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void playerPositionIsTheBlockTheStandInPlayerIsInAlsoBelowZero(TestContext context) {
        // x = -0.5 is in block -1, and z = -3.25 is in block -4: rounded down, not towards zero
        ServerPlayerEntity player = commandPlayerAt(context, new Vec3d(-0.5, 64.25, -3.25));
        afterScript(context, run(context, player, IMPORT + "print(mc.player_position())"), output ->
                equal(context, "(-1, 64, -4)\n", output, "script output"));
    }

    @GameTest(batchId = "pycraft-is-air-ground", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void isAirIsFalseOnTheGround(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        player.setOnGround(true);
        afterScript(context, run(context, player, IMPORT + "print(mc.is_air())"), output ->
                equal(context, "False\n", output, "script output"));
    }

    @GameTest(batchId = "pycraft-is-air-jump", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void isAirIsTrueWhileJumpingOrFalling(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        player.setOnGround(false);
        afterScript(context, run(context, player, IMPORT + "print(mc.is_air())"), output ->
                equal(context, "True\n", output, "script output"));
    }

    // ---------------------------------------------------------------- mc.announce

    @GameTest(batchId = "pycraft-announce", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void announceRunsTheTitleCommandWithoutAnError(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        afterScript(context, run(context, player, IMPORT + "mc.announce('Round \"1\" @a')"), output ->
                equal(context, "", output, "script output"));
    }

    // ---------------------------------------------------------------- mc.to_array

    @GameTest(batchId = "pycraft-to-array", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void toArrayReadsRealConcreteAsNumbersWithNorthWestFirst(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos northWest = context.getAbsolutePos(new BlockPos(1, 1, 1));
        // seen from above with north at the top:  white  red    black
        //                                          lime   stone  blue
        Block[][] pattern = {
                {Blocks.WHITE_CONCRETE, Blocks.RED_CONCRETE, Blocks.BLACK_CONCRETE},
                {Blocks.LIME_CONCRETE, Blocks.STONE, Blocks.BLUE_CONCRETE}};
        for (int row = 0; row < pattern.length; row++) {
            for (int column = 0; column < pattern[row].length; column++) {
                world.setBlockState(northWest.add(column, 0, row), pattern[row][column].getDefaultState());
            }
        }
        BlockPos southEast = northWest.add(2, 0, 1);
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 4, 1, 4));
        String script = IMPORT + "import numpy as np\n"
                + "A = mc.to_array(" + quote(southEast) + ", " + quote(northWest) + ")\n"
                + "print(A.tolist(), A.shape)";
        afterScript(context, run(context, player, script), output ->
                equal(context, "[[0, 14, 15], [5, -1, 11]] (2, 3)\n", output, "script output"));
    }

    @GameTest(batchId = "pycraft-to-array-terracotta", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void toArrayAndFromArrayUseTerracottaAndIgnoreWool(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos northWest = context.getAbsolutePos(new BlockPos(1, 1, 1));
        world.setBlockState(northWest, Blocks.RED_TERRACOTTA.getDefaultState());
        world.setBlockState(northWest.east(), Blocks.TERRACOTTA.getDefaultState());
        world.setBlockState(northWest.east(2), Blocks.RED_WOOL.getDefaultState());
        BlockPos copy = northWest.south(2);
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 4, 1, 4));
        String script = IMPORT + "A = mc.to_array(" + quote(northWest) + ", " + quote(northWest.east(2)) + ")\n"
                + "print(A.tolist())\n"
                + "mc.from_array([[16, 31]], " + quote(copy) + ")";
        afterScript(context, run(context, player, script), output -> {
            equal(context, "[[30, 32, -1]]\n", output, "red terracotta, plain terracotta, wool");
            context.assertTrue(world.getBlockState(copy).isOf(Blocks.WHITE_TERRACOTTA), "16 is white terracotta");
            context.assertTrue(world.getBlockState(copy.east()).isOf(Blocks.BLACK_TERRACOTTA), "31 is black terracotta");
        });
    }

    @GameTest(batchId = "pycraft-to-array-unloaded", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void toArrayRefusesAnUnloadedAreaWithoutLoadingIt(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        BlockPos unloaded = new BlockPos(200_000, 64, 200_000);
        context.assertFalse(context.getWorld().isChunkLoaded(unloaded), "the far area must start out unloaded");
        String script = IMPORT + "try:\n    mc.to_array(200000, 64, 200000, 200003, 64, 200003)\n"
                + "except mc.MinecraftError as problem:\n    print('caught:', problem)";
        afterScript(context, run(context, player, script), output -> {
            assertContains(context, output, "caught: The position (200000, 64, 200000) is not loaded");
            context.assertFalse(context.getWorld().isChunkLoaded(unloaded), "reading must not load the chunk");
        });
    }

    @GameTest(batchId = "pycraft-from-array", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void toArrayAndFromArrayMirrorARealConcretePatternWithNumpy(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos original = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockPos copy = original.east(4);
        Block[][] pattern = {
                {Blocks.WHITE_CONCRETE, Blocks.RED_CONCRETE, Blocks.BLACK_CONCRETE},
                {Blocks.LIME_CONCRETE, Blocks.STONE, Blocks.BLUE_CONCRETE}};
        for (int row = 0; row < 2; row++) {
            for (int column = 0; column < 3; column++) {
                world.setBlockState(original.add(column, 0, row), pattern[row][column].getDefaultState());
            }
        }
        // the stone reads as -1, and -1 must leave the copy's block as it is
        world.setBlockState(copy.add(1, 0, 1), Blocks.GLASS.getDefaultState());
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 4, 1, 5));
        String script = IMPORT + "import numpy as np\n"
                + "A = mc.to_array(" + quote(original) + ", " + quote(original.add(2, 0, 1)) + ")\n"
                + "mc.from_array(np.fliplr(A), " + quote(copy) + ")\n"
                + "print(mc.to_array(" + quote(copy) + ", " + quote(copy.add(2, 0, 1)) + ").tolist())";
        Block[][] mirrored = {
                {Blocks.BLACK_CONCRETE, Blocks.RED_CONCRETE, Blocks.WHITE_CONCRETE},
                {Blocks.BLUE_CONCRETE, Blocks.GLASS, Blocks.LIME_CONCRETE}};
        afterScript(context, run(context, player, script), output -> {
            equal(context, "[[15, 14, 0], [11, -1, 5]]\n", output, "the copy read back");
            for (int row = 0; row < 2; row++) {
                for (int column = 0; column < 3; column++) {
                    BlockPos at = copy.add(column, 0, row);
                    context.assertTrue(world.getBlockState(at).isOf(mirrored[row][column]),
                            "row " + row + " column " + column + " should be " + mirrored[row][column]);
                }
            }
        });
    }

    @GameTest(batchId = "pycraft-from-array-refused", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void fromArrayChangesNothingWithoutCheatsOrInAnUnloadedArea(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos target = context.getAbsolutePos(new BlockPos(2, 1, 2));
        BlockPos unloaded = new BlockPos(300_000, 64, 300_000);
        ServerPlayerEntity withoutCheats = newPlayer(context, 0);
        withoutCheats.refreshPositionAndAngles(target.getX() + 0.5, target.getY() + 1, target.getZ() + 0.5, 0, 0);
        String script = IMPORT + "for corner in [(" + quote(target) + "), (300000, 64, 300000)]:\n"
                + "    try:\n        mc.from_array([[14, 14]], *corner)\n"
                + "    except mc.MinecraftError as problem:\n        print('refused:', problem)";
        afterScript(context, run(context, withoutCheats, script), output -> {
            equal(context, 2L, output.lines().filter(line -> line.startsWith("refused: Minecraft does not allow")).count(),
                    "both writes refused for lack of permission:\n" + output);
            context.assertTrue(world.getBlockState(target).isAir(), "nothing placed");
            context.assertFalse(world.isChunkLoaded(unloaded), "no chunk loaded");
        });
    }

    @GameTest(batchId = "pycraft-from-array-unloaded", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void fromArrayPlacesNothingWhenPartOfTheAreaIsNotLoaded(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        BlockPos unloaded = new BlockPos(300_000, 64, 300_000);
        String script = IMPORT + "try:\n    mc.from_array([[14, 14]], 300000, 64, 300000)\n"
                + "except mc.MinecraftError as problem:\n    print('caught:', problem)";
        afterScript(context, run(context, player, script), output -> {
            assertContains(context, output, "caught: The position (300000, 64, 300000) is not loaded");
            assertContains(context, output, "Nothing was placed.");
            context.assertFalse(world.isChunkLoaded(unloaded), "no chunk loaded");
        });
    }

    @GameTest(batchId = "pycraft-pattern-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void patternThenPatternFlipTransposesARealConcreteSquare(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 1, 2, 1));
        player.setYaw(-90);   // facing east, so the player's right is south
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(3, 2, 1));
        BlockPos flipBlock = context.getAbsolutePos(new BlockPos(6, 2, 6));
        // A[0, 0] is the north-west corner of the square, south of the Pattern block in the ground under it
        BlockPos corner = patternBlock.add(-2, -1, 1);
        CompletableFuture<String> built = runFromBlock(context, player, PrewrittenScripts.load("pattern"), patternBlock);
        int[] phase = {0};
        CompletableFuture<?>[] flipped = {null};
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (phase[0] == 0 && built.isDone()) {
                checkSquare(context, world, corner, false);
                flipped[0] = runFromBlock(context, player, PrewrittenScripts.load("pattern_flip"), flipBlock);
                phase[0] = 1;
            } else if (phase[0] == 1 && flipped[0].isDone()) {
                checkSquare(context, world, corner, true);
                context.complete();
            } else if (System.nanoTime() - started > 2 * SCRIPT_TIME_LIMIT_NANOS) {
                context.throwGameTestException("the demo scripts did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-pattern-rotate-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void patternThenPatternRotateTurnsARealConcreteSquareCounterClockwise(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 1, 2, 1));
        player.setYaw(-90);   // facing east, so the player's right is south
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(3, 2, 1));
        BlockPos rotateBlock = context.getAbsolutePos(new BlockPos(6, 2, 6));
        BlockPos corner = patternBlock.add(-2, -1, 1);
        CompletableFuture<String> built = runFromBlock(context, player, PrewrittenScripts.load("pattern"), patternBlock);
        int[] phase = {0};
        CompletableFuture<?>[] rotated = {null};
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (phase[0] == 0 && built.isDone()) {
                checkSquare(context, world, corner, false);
                rotated[0] = runFromBlock(context, player, PrewrittenScripts.load("pattern_rotate"), rotateBlock);
                phase[0] = 1;
            } else if (phase[0] == 1 && rotated[0].isDone()) {
                // blue moves from the north-east to the north-west; the white line now runs from south-west to north-east
                for (int row = 0; row < 5; row++) {
                    for (int column = 0; column < 5; column++) {
                        Block expected = row + column == 4 ? Blocks.WHITE_CONCRETE
                                : row + column < 4 ? Blocks.BLUE_CONCRETE : Blocks.RED_CONCRETE;
                        BlockPos at = corner.add(column, 0, row);
                        context.assertTrue(world.getBlockState(at).isOf(expected), "after the turn, row " + row
                                + " column " + column + " should be " + expected + " but is " + world.getBlockState(at));
                    }
                }
                context.complete();
            } else if (System.nanoTime() - started > 2 * SCRIPT_TIME_LIMIT_NANOS) {
                context.throwGameTestException("the demo scripts did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-pattern-shear-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void patternThenPatternShearSlantsARealSquareAndPutsGrassBack(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 1, 2, 1));
        player.setYaw(-90);   // facing east, so the player's right is south
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(3, 2, 1));
        BlockPos shearBlock = context.getAbsolutePos(new BlockPos(6, 2, 8));
        BlockPos corner = patternBlock.add(-2, -1, 1);
        CompletableFuture<String> built = runFromBlock(context, player, PrewrittenScripts.load("pattern"), patternBlock);
        int[] phase = {0};
        CompletableFuture<?>[] sheared = {null};
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (phase[0] == 0 && built.isDone()) {
                checkSquare(context, world, corner, false);
                sheared[0] = runFromBlock(context, player, PrewrittenScripts.load("pattern_shear"), shearBlock);
                phase[0] = 1;
            } else if (phase[0] == 1 && sheared[0].isDone()) {
                for (int row = 0; row < 5; row++) {
                    int slide = 2 - row;   // rows north of the middle slide east, rows south of it west
                    for (int column = 0; column < 5; column++) {
                        Block expected = row == column ? Blocks.WHITE_CONCRETE
                                : row > column ? Blocks.RED_CONCRETE : Blocks.BLUE_CONCRETE;
                        BlockPos at = corner.add(column + slide, 0, row);
                        context.assertTrue(world.getBlockState(at).isOf(expected), "after the shear, row " + row
                                + " column " + column + " should be " + expected + " but is " + world.getBlockState(at));
                    }
                    for (int column = 0; column < 5; column++) {
                        boolean stillCovered = column >= slide && column < slide + 5;
                        BlockPos at = corner.add(column, 0, row);
                        context.assertTrue(stillCovered || world.getBlockState(at).isOf(Blocks.GRASS_BLOCK),
                                "where the square was and the new shape is not, at row " + row + " column " + column
                                        + ", grass should be back, but there is " + world.getBlockState(at));
                    }
                }
                context.complete();
            } else if (System.nanoTime() - started > 2 * SCRIPT_TIME_LIMIT_NANOS) {
                context.throwGameTestException("the demo scripts did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-pattern-scale-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void patternThenPatternScaleMakesEachConcreteBlockA2By2Group(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 3, 2, 3));
        player.setYaw(-90);   // facing east, so the player's right is south
        // 2 blocks further in than the other Pattern tests, so the scaled pattern stays inside the test area
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(5, 2, 3));
        BlockPos scaleBlock = context.getAbsolutePos(new BlockPos(10, 2, 10));
        BlockPos corner = patternBlock.add(-2, -1, 1);
        CompletableFuture<String> built = runFromBlock(context, player, PrewrittenScripts.load("pattern"), patternBlock);
        int[] phase = {0};
        CompletableFuture<?>[] scaled = {null};
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (phase[0] == 0 && built.isDone()) {
                checkSquare(context, world, corner, false);
                scaled[0] = runFromBlock(context, player, PrewrittenScripts.load("pattern_scale"), scaleBlock);
                phase[0] = 1;
            } else if (phase[0] == 1 && scaled[0].isDone()) {
                // around the same centre, the 10 x 10 pattern starts 2 blocks further west and north
                BlockPos scaledCorner = corner.add(-2, 0, -2);
                for (int row = 0; row < 10; row++) {
                    for (int column = 0; column < 10; column++) {
                        int entryRow = row / 2;
                        int entryColumn = column / 2;
                        Block expected = entryRow == entryColumn ? Blocks.WHITE_CONCRETE
                                : entryRow > entryColumn ? Blocks.RED_CONCRETE : Blocks.BLUE_CONCRETE;
                        BlockPos at = scaledCorner.add(column, 0, row);
                        context.assertTrue(world.getBlockState(at).isOf(expected), "after the scale, row " + row
                                + " column " + column + " should be " + expected + " but is " + world.getBlockState(at));
                    }
                }
                context.complete();
            } else if (System.nanoTime() - started > 2 * SCRIPT_TIME_LIMIT_NANOS) {
                context.throwGameTestException("the demo scripts did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-pattern-inverse-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void patternThenShearThenInverseGivesTheRealSquareBack(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 1, 2, 1));
        player.setYaw(-90);   // facing east, so the player's right is south
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(3, 2, 1));
        BlockPos operatorBlock = context.getAbsolutePos(new BlockPos(6, 2, 8));
        BlockPos corner = patternBlock.add(-2, -1, 1);
        List<String> steps = List.of("pattern", "pattern_shear", "pattern_inverse");
        int[] step = {0};
        CompletableFuture<?>[] running = {runFromBlock(context, player, PrewrittenScripts.load("pattern"), patternBlock)};
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (step[0] < steps.size() - 1 && running[0].isDone()) {
                step[0]++;
                running[0] = runFromBlock(context, player, PrewrittenScripts.load(steps.get(step[0])), operatorBlock);
            } else if (step[0] == steps.size() - 1 && running[0].isDone()) {
                checkSquare(context, world, corner, false);
                context.assertTrue(world.getBlockState(corner.add(5, 0, 0)).isOf(Blocks.GRASS_BLOCK),
                        "grass is back where the slanted top row reached past the square");
                context.complete();
            } else if (System.nanoTime() - started > 3 * SCRIPT_TIME_LIMIT_NANOS) {
                context.throwGameTestException("the demo scripts did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-plot-map-demo", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void plotMapPutsALockedMapOfTheGraphInThePlayersInventory(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 1, 2, 1));
        BlockPos block = context.getAbsolutePos(new BlockPos(3, 2, 1));
        CompletableFuture<String> output = runFromBlock(context, player,
                "import matplotlib\nmatplotlib.use('Agg')\n" + PrewrittenScripts.load("plot_map"), block);
        afterScript(context, output, text -> {
            equal(context, "The map is in your inventory.\n", text, "the script's output");
            net.minecraft.item.ItemStack map = player.getInventory().main.stream()
                    .filter(stack -> stack.isOf(net.minecraft.item.Items.FILLED_MAP)).findFirst().orElse(null);
            context.assertTrue(map != null, "a filled map is in the inventory");
            net.minecraft.item.map.MapState state = world.getMapState(map.get(net.minecraft.component.DataComponentTypes.MAP_ID));
            context.assertTrue(state != null && state.locked, "the map is saved in the world and locked");
            java.util.Set<Byte> colours = new java.util.HashSet<>();
            for (byte colour : state.colors) {
                colours.add(colour);
            }
            context.assertTrue(colours.size() >= 3, "the map shows a graph in several colours, not " + colours);
        });
    }

    /** White on the diagonal; red below it and blue above it, or the other way round once flipped. */
    private static void checkSquare(TestContext context, ServerWorld world, BlockPos corner, boolean flipped) {
        for (int row = 0; row < 5; row++) {
            for (int column = 0; column < 5; column++) {
                Block expected = row == column ? Blocks.WHITE_CONCRETE
                        : (row > column) != flipped ? Blocks.RED_CONCRETE : Blocks.BLUE_CONCRETE;
                BlockPos at = corner.add(column, 0, row);
                context.assertTrue(world.getBlockState(at).isOf(expected), (flipped ? "after the flip, " : "")
                        + "row " + row + " column " + column + " should be " + expected + " but is " + world.getBlockState(at));
            }
        }
    }

    // ---------------------------------------------------------------- Gold Trail

    @GameTest(batchId = "pycraft-gold-trail", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void goldTrailLeavesGoldUnderThePlayerOnlyWhileTheyAreOnTheGround(TestContext context) {
        Vec3d start = centreOf(context, 1, 2, 1);
        ServerPlayerEntity player = commandPlayerAt(context, start);
        ServerWorld world = context.getWorld();
        BlockPos firstSpot = BlockPos.ofFloored(start).down();
        world.setBlockState(firstSpot, Blocks.STONE.getDefaultState());
        Vec3d airborneAt = start.add(4, 0, 0);
        BlockPos airborneSpot = BlockPos.ofFloored(airborneAt).down();
        CompletableFuture<String> output = run(context, player, PrewrittenScripts.load("gold_trail"));

        // 0: wait for the first gold block, then jump away; 1: wait a real second in the air; 2: stop and finish
        int[] phase = {0};
        long started = System.nanoTime();
        long[] airborneSince = {0};
        context.runAtEveryTick(() -> {
            if (phase[0] == 0 && System.nanoTime() - started > SCRIPT_TIME_LIMIT_NANOS) {
                PyCraft.PYTHON.stop();
                context.throwGameTestException("no gold appeared under the player within 60 seconds");
            }
            switch (phase[0]) {
                case 0 -> {
                    if (world.getBlockState(firstSpot).isOf(Blocks.GOLD_BLOCK)) {
                        player.setOnGround(false);
                        player.refreshPositionAndAngles(airborneAt.x, airborneAt.y, airborneAt.z, 0, 0);
                        airborneSince[0] = System.nanoTime();
                        phase[0] = 1;
                    }
                }
                case 1 -> {
                    if (System.nanoTime() - airborneSince[0] > 1_500_000_000L) {
                        context.assertFalse(output.isDone(), "the script should still be running: " + output.getNow(""));
                        context.assertFalse(world.getBlockState(airborneSpot).isOf(Blocks.GOLD_BLOCK), "no gold while in the air");
                        PyCraft.PYTHON.stop();
                        phase[0] = 2;
                    }
                }
                default -> {
                    if (output.isDone()) {
                        context.assertTrue(output.join().contains("Script stopped."), "output: " + output.join());
                        context.complete();
                    }
                }
            }
        });
    }

    // ---------------------------------------------------------------- speed

    /**
     * Times each kind of library call with the server ticking at the normal 20 a second. The test server
     * normally ticks as fast as it can, which would hide any wait for the server thread.
     */
    @GameTest(batchId = "pycraft-speed", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void measureHowLongEachLibraryCallTakes(TestContext context) {
        var tickManager = context.getWorld().getServer().getTickManager();
        float originalTickRate = tickManager.getTickRate();
        tickManager.setTickRate(20.0f);
        Vec3d standing = centreOf(context, 3, 3, 3);
        BlockPos spot = BlockPos.ofFloored(standing);
        ServerPlayerEntity player = commandPlayerAt(context, standing);
        context.getWorld().setBlockState(spot.down(), Blocks.STONE.getDefaultState());
        String script = String.join("\n",
                IMPORT.trim(),
                "import time",
                "X, Y, Z = " + quote(spot),
                "def bench(name, calls, work):",
                "    work()",
                "    start = time.perf_counter()",
                "    for i in range(calls):",
                "        work()",
                "    print(f'{name:<34}{(time.perf_counter() - start) / calls * 1000:9.3f} ms per call')",
                "def python_only():",
                "    start = time.perf_counter()",
                "    for i in range(200000):",
                "        pass",
                "    print(f'{\"plain Python loop pass\":<34}{(time.perf_counter() - start) / 200000 * 1000:9.5f} ms per pass')",
                "python_only()",
                "bench('mc.is_air()', 100, lambda: mc.is_air())",
                "bench('mc.player_position()', 100, lambda: mc.player_position())",
                "bench('mc.get(x, y, z)', 100, lambda: mc.get(X, Y, Z))",
                "bench('mc.get(~, ~-1, ~)', 100, lambda: mc.get(~, ~-1, ~))",
                "bench('mc.set(x, y, z, block)', 100, lambda: mc.set(X, Y, Z, 'stone'))",
                "bench('mc.set(~, ~-1, ~, block)', 100, lambda: mc.set(~, ~-1, ~, 'gold_block'))",
                "def gold_trail_pass():",
                "    if not mc.is_air():",
                "        mc.set(~, ~-1, ~, 'gold_block')",
                "bench('Gold Trail loop pass', 100, gold_trail_pass)");
        // the same round trip with no Python involved: a plain thread asks the server thread and waits
        CompletableFuture<String> javaOnly = new CompletableFuture<>();
        var server = context.getWorld().getServer();
        Thread plainThread = new Thread(() -> {
            try {
                for (int i = 0; i < 20; i++) {
                    CompletableFuture.supplyAsync(() -> 0, server).join();
                }
                long begin = System.nanoTime();
                for (int i = 0; i < 200; i++) {
                    CompletableFuture.supplyAsync(() -> 0, server).join();
                }
                javaOnly.complete(String.format("%-34s%9.3f ms per call", "plain thread asks the server",
                        (System.nanoTime() - begin) / 200 / 1_000_000.0));
            } catch (RuntimeException e) {
                javaOnly.completeExceptionally(e);
            }
        });
        plainThread.setDaemon(true);
        plainThread.start();
        CompletableFuture<String> output = javaOnly.thenCompose(line -> run(context, player, line == null ? script : script)
                .thenApply(text -> line + "\n" + text));
        long started = System.nanoTime();
        context.runAtEveryTick(() -> {
            if (output.isDone()) {
                tickManager.setTickRate(originalTickRate);
                org.slf4j.LoggerFactory.getLogger("pycraft-speed").info(
                        "\nSpeed (server at 20 ticks a second, was {} a second):\n{}", originalTickRate, output.join());
                // A ~ must not cost an extra round trip to the server thread (about 4 ms each). If the position were
                // read in a separate step again, these would take about twice as long as the fixed-number calls.
                double fixedSet = millisPerCall(context, output.join(), "mc.set(x, y, z, block)");
                double tildeSet = millisPerCall(context, output.join(), "mc.set(~, ~-1, ~, block)");
                double fixedGet = millisPerCall(context, output.join(), "mc.get(x, y, z)");
                double tildeGet = millisPerCall(context, output.join(), "mc.get(~, ~-1, ~)");
                context.assertTrue(tildeSet < fixedSet * 1.6, "mc.set with ~ took " + tildeSet + " ms against " + fixedSet);
                context.assertTrue(tildeGet < fixedGet * 1.6, "mc.get with ~ took " + tildeGet + " ms against " + fixedGet);
                context.complete();
            } else if (System.nanoTime() - started > 4 * SCRIPT_TIME_LIMIT_NANOS) {
                tickManager.setTickRate(originalTickRate);
                PyCraft.PYTHON.stop();
                context.throwGameTestException("the speed script did not finish in time");
            }
        });
    }

    @GameTest(batchId = "pycraft-gold-trail-ledge", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void goldTrailDoesNotBuildABridgeOverAGapAndResumesOnSolidGround(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos ground = context.getAbsolutePos(new BlockPos(2, 1, 2));
        BlockPos overTheGap = ground.east();
        world.setBlockState(ground, Blocks.STONE.getDefaultState());
        // the player's feet are at the top of the ground, but past its edge, over nothing, still flagged as on the
        // ground: the moment after running off a ledge, when the old script built a bridge of gold
        Vec3d pastTheEdge = new Vec3d(overTheGap.getX() + 0.5, ground.getY() + 1, overTheGap.getZ() + 0.5);
        Vec3d onTheGround = new Vec3d(ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5);
        ServerPlayerEntity player = commandPlayerAt(context, pastTheEdge);
        CompletableFuture<String> output = run(context, player, PrewrittenScripts.load("gold_trail"));

        // 0: stay over the gap for a real second; 1: step onto the ground and wait for gold there; 2: stop and finish
        int[] phase = {0};
        long started = System.nanoTime();
        long[] phaseStarted = {started};
        context.runAtEveryTick(() -> {
            long now = System.nanoTime();
            switch (phase[0]) {
                case 0 -> {
                    if (now - phaseStarted[0] > 1_000_000_000L) {
                        context.assertFalse(output.isDone(), "the script should still be running: " + output.getNow(""));
                        context.assertTrue(world.getBlockState(overTheGap).isAir(), "no gold may appear over the gap");
                        player.refreshPositionAndAngles(onTheGround.x, onTheGround.y, onTheGround.z, 0, 0);
                        phaseStarted[0] = now;
                        phase[0] = 1;
                    }
                }
                case 1 -> {
                    if (world.getBlockState(ground).isOf(Blocks.GOLD_BLOCK)) {
                        context.assertTrue(world.getBlockState(overTheGap).isAir(), "still no gold over the gap");
                        PyCraft.PYTHON.stop();
                        phase[0] = 2;
                    } else if (now - phaseStarted[0] > SCRIPT_TIME_LIMIT_NANOS) {
                        PyCraft.PYTHON.stop();
                        context.throwGameTestException("the ground never turned to gold");
                    }
                }
                default -> {
                    if (output.isDone()) {
                        context.assertTrue(output.join().contains("Script stopped."), "output: " + output.join());
                        context.complete();
                    }
                }
            }
        });
    }

    @GameTest(batchId = "pycraft-countdown", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void countdownRunsToTheEndAndTheTitleCommandAcceptsEveryNumber(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        // the real script waits a second between numbers; the wait is shortened so the test is quick
        String script = PrewrittenScripts.load("countdown").replace("time.sleep(1)", "time.sleep(0.05)");
        afterScript(context, run(context, player, script), output -> equal(context, "", output, "script output"));
    }

    @GameTest(batchId = "pycraft-break-running", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void breakingACodeBlockStopsTheScriptStartedFromIt(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos block = context.getAbsolutePos(new BlockPos(2, 1, 2));
        world.setBlockState(block, PyCraft.CODE_BLOCK.getDefaultState());
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 4, 1, 4));
        CompletableFuture<String> output = runFromBlock(context, player,
                "import time\nwhile True:\n    time.sleep(0.05)", block);
        long started = System.nanoTime();
        boolean[] broken = {false};
        context.runAtEveryTick(() -> {
            if (!broken[0] && System.nanoTime() - started > 500_000_000L) {
                context.assertFalse(output.isDone(), "the script should still be running before the block is broken");
                world.breakBlock(block, true);
                broken[0] = true;
            } else if (broken[0] && output.isDone()) {
                equal(context, CodeBlock.BLOCK_GONE + "\n", output.join(), "script output");
                context.complete();
            } else if (System.nanoTime() - started > SCRIPT_TIME_LIMIT_NANOS) {
                PyCraft.PYTHON.stop();
                context.throwGameTestException("the script did not stop after its Code Block was broken");
            }
        });
    }

    @GameTest(batchId = "pycraft-break-other", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void breakingADifferentCodeBlockLeavesTheScriptRunning(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos running = context.getAbsolutePos(new BlockPos(1, 1, 1));
        BlockPos other = context.getAbsolutePos(new BlockPos(3, 1, 1));
        world.setBlockState(running, PyCraft.CODE_BLOCK.getDefaultState());
        world.setBlockState(other, PyCraft.GOLD_TRAIL.getDefaultState());
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 4, 1, 4));
        CompletableFuture<String> output = runFromBlock(context, player,
                "import time\nwhile True:\n    time.sleep(0.05)", running);
        long started = System.nanoTime();
        int[] phase = {0};
        context.runAtEveryTick(() -> {
            long elapsed = System.nanoTime() - started;
            if (phase[0] == 0 && elapsed > 300_000_000L) {
                world.breakBlock(other, true);
                phase[0] = 1;
            } else if (phase[0] == 1 && elapsed > 1_300_000_000L) {
                context.assertFalse(output.isDone(), "breaking another block must not stop the script: " + output.getNow(""));
                PyCraft.PYTHON.stop();
                phase[0] = 2;
            } else if (phase[0] == 2 && output.isDone()) {
                equal(context, "Script stopped.\n", output.join(), "script output after pressing Stop");
                context.complete();
            }
        });
    }

    // ---------------------------------------------------------------- blocks and items

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void goldTrailItemStartsWithItsScriptAndTheCodeBlockStartsEmpty(TestContext context) {
        ItemStack goldTrail = new ItemStack(Registries.ITEM.get(Identifier.of("pycraft", "gold_trail")));
        ItemStack codeBlock = new ItemStack(Registries.ITEM.get(Identifier.of("pycraft", "code_block")));
        equal(context, PrewrittenScripts.load("gold_trail"), goldTrail.get(PyCraft.SCRIPT_COMPONENT), "Gold Trail script");
        ItemStack countdown = new ItemStack(Registries.ITEM.get(Identifier.of("pycraft", "countdown")));
        equal(context, PrewrittenScripts.load("countdown"), countdown.get(PyCraft.SCRIPT_COMPONENT), "Countdown script");
        context.assertTrue(codeBlock.get(PyCraft.SCRIPT_COMPONENT) == null, "a plain Code Block item carries no script");
        context.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void theModHasItsOwnCreativeTabWithItsBlocksAndTheyAreNotInFunctionalBlocks(TestContext context) {
        ServerWorld world = context.getWorld();
        ItemGroups.updateDisplayContext(world.getEnabledFeatures(), false, world.getRegistryManager());
        ItemGroup tab = Registries.ITEM_GROUP.get(PyCraft.CREATIVE_TAB);
        context.assertTrue(tab != null, "the PyCraft tab is registered");
        equal(context, "PyCraft", tab.getDisplayName().getString(), "tab name");
        context.assertTrue(tab.getIcon().isOf(PyCraft.CODE_BLOCK.asItem()), "the tab's icon is the Code Block");
        List<String> inTab = tab.getDisplayStacks().stream().map(stack -> Registries.ITEM.getId(stack.getItem()).toString()).toList();
        equal(context, List.of("pycraft:code_block", "pycraft:gold_trail", "pycraft:countdown", "pycraft:pattern",
                "pycraft:pattern_flip", "pycraft:pattern_rotate", "pycraft:pattern_shear", "pycraft:pattern_scale",
                "pycraft:pattern_inverse", "pycraft:plot_map", "pycraft:matrix_quiz",
                "pycraft:image_map"), inTab, "items in the tab");
        boolean inFunctional = Registries.ITEM_GROUP.get(ItemGroups.FUNCTIONAL).getDisplayStacks().stream()
                .anyMatch(stack -> Registries.ITEM.getId(stack.getItem()).getNamespace().equals("pycraft"));
        context.assertFalse(inFunctional, "the mod's blocks should be only in their own tab");
        context.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void aBlockPlacedByACommandStartsWithItsDefaultScript(TestContext context) {
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 2, 2));
        context.getWorld().setBlockState(pos, PyCraft.GOLD_TRAIL.getDefaultState());
        context.getWorld().setBlockState(pos.east(), PyCraft.CODE_BLOCK.getDefaultState());
        equal(context, PrewrittenScripts.load("gold_trail"),
                ((CodeBlockEntity) context.getWorld().getBlockEntity(pos)).getScript(), "Gold Trail script");
        equal(context, PyCraft.CODE_BLOCK_STARTER,
                ((CodeBlockEntity) context.getWorld().getBlockEntity(pos.east())).getScript(), "Code Block script");
        context.complete();
    }

    /** In Survival or Creative, a broken block drops nothing, even with a script of the player's own in it. */
    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void brokenBlocksDropNothingInSurvivalOrCreative(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity creative = newPlayer(context, 2);
        creative.changeGameMode(GameMode.CREATIVE);
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 3, 2));
        for (Block block : List.of(PyCraft.CODE_BLOCK, PyCraft.GOLD_TRAIL)) {
            world.setBlockState(pos, block.getDefaultState());
            ((CodeBlockEntity) world.getBlockEntity(pos)).setScript("print('edited')");
            world.breakBlock(pos, true);
            world.setBlockState(pos, block.getDefaultState());
            ((CodeBlockEntity) world.getBlockEntity(pos)).setScript("print('edited')");
            context.assertTrue(creative.interactionManager.tryBreakBlock(pos), block + " is broken in Creative");
            equal(context, 0, world.getEntitiesByType(EntityType.ITEM, new net.minecraft.util.math.Box(pos).expand(3),
                    item -> true).size(), "items dropped by " + block);
        }
        context.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void saveGivesANamedCopyThatKeepsTheScriptAndDoesNotStack(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 3, 2));
        world.setBlockState(pos, PyCraft.GOLD_TRAIL.getDefaultState());
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 3, 4));

        // the block's own name is allowed: the copy is still a separate item
        context.assertTrue(ServerNetworking.saveCopy(player, pos, "print('edited')", " Gold Trail "), "saved");
        equal(context, "print('edited')", ((CodeBlockEntity) world.getBlockEntity(pos)).getScript(),
                "the block itself keeps the script too");
        ItemStack copy = onlyCopyIn(context, player, PyCraft.GOLD_TRAIL);
        equal(context, "Gold Trail", copy.getName().getString(), "the copy's name");
        context.assertTrue(copy.contains(DataComponentTypes.CUSTOM_NAME), "the name is the player's, as in an anvil");
        equal(context, "print('edited')", copy.get(PyCraft.SCRIPT_COMPONENT), "script on the copy");
        equal(context, 1, copy.getMaxCount(), "copies do not stack");
        context.assertFalse(ItemStack.areItemsAndComponentsEqual(copy, new ItemStack(PyCraft.GOLD_TRAIL)),
                "the copy differs from a new Gold Trail");

        // placed, the copy is a Gold Trail with the saved script, and its editor shows the name
        BlockPos placedAt = pos.east(2);
        world.setBlockState(placedAt.down(), Blocks.STONE.getDefaultState());
        BlockHitResult onTopOfStone = new BlockHitResult(Vec3d.ofCenter(placedAt.down()).add(0, 0.5, 0), Direction.UP,
                placedAt.down(), false);
        ActionResult placed = ((BlockItem) copy.getItem()).place(
                new ItemPlacementContext(player, Hand.MAIN_HAND, copy, onTopOfStone));
        context.assertTrue(placed.isAccepted(), "the copy can be placed");
        context.assertTrue(world.getBlockState(placedAt).isOf(PyCraft.GOLD_TRAIL), "the copy is a Gold Trail");
        CodeBlockEntity placedBlock = (CodeBlockEntity) world.getBlockEntity(placedAt);
        equal(context, "print('edited')", placedBlock.getScript(), "script after placing the copy");
        equal(context, "Gold Trail", placedBlock.getCustomName(), "name after placing the copy");
        context.complete();
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void saveGivesACopyEvenIfNothingChangedButNotWithABlankName(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 3, 2));
        world.setBlockState(pos, PyCraft.CODE_BLOCK.getDefaultState());
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 3, 4));

        context.assertFalse(ServerNetworking.saveCopy(player, pos, PyCraft.CODE_BLOCK_STARTER, "   "), "blank name");
        equal(context, 0, copiesIn(player, PyCraft.CODE_BLOCK).size(), "copies after a blank name");

        context.assertTrue(ServerNetworking.saveCopy(player, pos, PyCraft.CODE_BLOCK_STARTER, "My script"), "saved");
        ItemStack copy = onlyCopyIn(context, player, PyCraft.CODE_BLOCK);
        equal(context, "My script", copy.getName().getString(), "the copy's name");
        equal(context, PyCraft.CODE_BLOCK_STARTER, copy.get(PyCraft.SCRIPT_COMPONENT), "the unchanged script");
        context.complete();
    }

    private static List<ItemStack> copiesIn(ServerPlayerEntity player, Block block) {
        return player.getInventory().main.stream().filter(stack -> stack.isOf(block.asItem())).toList();
    }

    private static ItemStack onlyCopyIn(TestContext context, ServerPlayerEntity player, Block block) {
        List<ItemStack> copies = copiesIn(player, block);
        equal(context, 1, copies.size(), "copies of " + block + " in the inventory");
        return copies.get(0);
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void bothBlocksMineLikeStoneWithAPickaxeAndBreakWithoutOne(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 2, 2));
        for (Block block : List.of(PyCraft.CODE_BLOCK, PyCraft.GOLD_TRAIL)) {
            var state = block.getDefaultState();
            context.assertTrue(state.isIn(BlockTags.PICKAXE_MINEABLE), block + " is mineable with a pickaxe");
            equal(context, Blocks.STONE.getDefaultState().getHardness(world, pos), state.getHardness(world, pos),
                    block + " hardness equals stone");
            context.assertFalse(state.isToolRequired(), block + " needs no tool");
            context.assertTrue(new ItemStack(Items.IRON_PICKAXE).getMiningSpeedMultiplier(state) > 1.0f,
                    "a pickaxe is faster on " + block);
            equal(context, 1.0f, ItemStack.EMPTY.getMiningSpeedMultiplier(state), "a bare hand on " + block);
        }
        context.complete();
    }

    // ---------------------------------------------------------------- the editor's buttons, as the server gets them

    /**
     * Run, Done and Save arrive from the client with a block position, which a player could send for any block. The
     * server must refuse a block more than 8 blocks away, or one that is gone, and change nothing.
     */
    @GameTest(batchId = "pycraft-editor-buttons", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void editorButtonsDoNothingForABlockThatIsGoneOrMoreThan8BlocksAway(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos pos = context.getAbsolutePos(new BlockPos(2, 2, 2));
        world.setBlockState(pos, PyCraft.CODE_BLOCK.getDefaultState());
        CodeBlockEntity block = (CodeBlockEntity) world.getBlockEntity(pos);
        block.setScript("print('original')");

        ServerPlayerEntity far = commandPlayerAt(context, Vec3d.ofBottomCenter(pos).add(0, 0, 9));
        context.assertFalse(ServerNetworking.pressDone(far, pos, "print('changed')"), "Done from 9 blocks away");
        context.assertFalse(ServerNetworking.saveCopy(far, pos, "print('changed')", "Copy"), "Save from 9 blocks away");
        ServerNetworking.pressRun(far, pos, "print('changed')");
        context.assertFalse(PyCraft.PYTHON.isRunning(), "Run from 9 blocks away starts no script");
        equal(context, "print('original')", block.getScript(), "the script after Done, Save and Run from 9 blocks away");
        equal(context, 0, copiesIn(far, PyCraft.CODE_BLOCK).size(), "copies given from 9 blocks away");

        ServerPlayerEntity near = commandPlayerAt(context, Vec3d.ofBottomCenter(pos).add(0, 0, 7));
        BlockPos gone = pos.east(2);
        context.assertFalse(ServerNetworking.pressDone(near, gone, "print('x')"), "Done for a block that is gone");
        context.assertFalse(ServerNetworking.saveCopy(near, gone, "print('x')", "Copy"), "Save for a block that is gone");
        ServerNetworking.pressRun(near, gone, "print('x')");
        context.assertFalse(PyCraft.PYTHON.isRunning(), "Run for a block that is gone starts no script");
        context.assertTrue(world.getBlockState(gone).isAir(), "nothing appears where the block is gone");

        context.assertTrue(ServerNetworking.pressDone(near, pos, "print('changed')"), "Done from 7 blocks away");
        equal(context, "print('changed')", block.getScript(), "the script after Done from 7 blocks away");
        context.complete();
    }

    @GameTest(batchId = "pycraft-editor-stop", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void stopEndsTheRunningScript(TestContext context) {
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        CompletableFuture<String> output = run(context, player, "import time\nwhile True:\n    time.sleep(0.05)");
        long started = System.nanoTime();
        boolean[] pressed = {false};
        context.runAtEveryTick(() -> {
            // a second for Python to start, so Stop ends a running script, not one still starting
            if (!pressed[0] && System.nanoTime() - started > 1_000_000_000L) {
                pressed[0] = true;
                ServerNetworking.pressStop();
            }
        });
        afterScript(context, output, text -> assertContains(context, text, "Script stopped."));
    }

    // ---------------------------------------------------------------- chunks unloading during a run

    /**
     * A script started from a Code Block keeps running when the chunk its block is in unloads (nothing ties a script
     * to a chunk), and the library tells it the area is no longer loaded instead of loading it again or answering
     * air. The block's chunk is kept loaded with a forced chunk, as /forceload does, and then let go.
     */
    @GameTest(batchId = "pycraft-chunk-unload", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void aScriptKeepsRunningAndIsToldWhenItsBlocksChunkUnloads(TestContext context) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = commandPlayerAt(context, centreOf(context, 2, 1, 2));
        BlockPos block = new BlockPos(200_000, 64, 200_000);
        ChunkPos chunk = new ChunkPos(block);
        context.assertFalse(world.isChunkLoaded(block), "the far block's chunk must start out unloaded");
        world.setChunkForced(chunk.x, chunk.z, true);
        String script = String.join("\n",
                IMPORT.trim(),
                "import time",
                "x, y, z = mc.block_position()",
                "print('reads', mc.get(x, y, z))",
                "for _ in range(600):",
                "    try:",
                "        mc.get(x, y, z)",
                "    except mc.MinecraftError as problem:",
                "        print('unloaded:', problem)",
                "        break",
                "    time.sleep(0.05)",
                "else:",
                "    print('never unloaded')",
                "time.sleep(0.5)",
                "print('still running after its chunk unloaded')");
        long[] startedAt = {0};
        boolean[] letGo = {false};
        boolean[] handled = {false};
        @SuppressWarnings("unchecked")
        CompletableFuture<String>[] output = new CompletableFuture[1];
        context.runAtEveryTick(() -> {
            if (handled[0]) {
                return;
            }
            long now = System.nanoTime();
            if (output[0] == null) {
                if (world.isChunkLoaded(block)) {
                    world.setBlockState(block, PyCraft.CODE_BLOCK.getDefaultState());
                    output[0] = runFromBlock(context, player, script, block);
                    startedAt[0] = now;
                }
                return;
            }
            // two seconds for Python to start and read the block while it is loaded, then the chunk is let go
            if (!letGo[0] && now - startedAt[0] > 2_000_000_000L) {
                letGo[0] = true;
                world.setChunkForced(chunk.x, chunk.z, false);
            }
            if (output[0].isDone()) {
                handled[0] = true;
                world.setChunkForced(chunk.x, chunk.z, false);
                String text = output[0].join();
                assertContains(context, text, "reads pycraft:code_block");
                assertContains(context, text, "unloaded: The position (200000, 64, 200000) is not loaded");
                assertContains(context, text, "still running after its chunk unloaded");
                context.assertFalse(text.contains("was removed"), "unloading is not removing the block:\n" + text);
                context.assertFalse(world.isChunkLoaded(block), "the library must not load the chunk again");
                context.complete();
            } else if (now - startedAt[0] > SCRIPT_TIME_LIMIT_NANOS) {
                handled[0] = true;
                world.setChunkForced(chunk.x, chunk.z, false);
                PyCraft.PYTHON.stop();
                context.throwGameTestException("the script did not finish within 60 seconds");
            }
        });
    }

    // ---------------------------------------------------------------- advancements

    /**
     * A player who can earn advancements: Fabric never gives them to its stand-in players (FakePlayer), so these
     * tests use an ordinary player who joins the server over a connection that leads nowhere. Remove them with
     * {@link #leave} when the test is over.
     */
    private static ServerPlayerEntity joinedPlayer(TestContext context) {
        return joinedPlayer(context, 0);
    }

    /** A {@link #joinedPlayer} with the given permission level: 2 is a player with cheats on, who may place blocks. */
    private static ServerPlayerEntity joinedPlayer(TestContext context, int permissionLevel) {
        MinecraftServer server = context.getWorld().getServer();
        GameProfile profile = new GameProfile(UUID.randomUUID(), "pycraft-joined");
        ServerPlayerEntity player = new ServerPlayerEntity(server, context.getWorld(), profile,
                SyncedClientOptions.createDefault()) {
            @Override
            protected int getPermissionLevel() {
                return permissionLevel;
            }
        };
        ClientConnection connection = new ClientConnection(NetworkSide.SERVERBOUND);
        // the channel gives the connection somewhere to send packets; nothing reads them
        EmbeddedChannel channel = new EmbeddedChannel(connection);
        context.assertTrue(channel.isOpen(), "the stand-in connection is open");
        server.getPlayerManager().onPlayerConnect(connection, player, ConnectedClientData.createDefault(profile, false));
        return player;
    }

    private static void leave(ServerPlayerEntity player) {
        player.server.getPlayerManager().remove(player);
    }

    private static boolean has(ServerPlayerEntity player, Identifier id) {
        AdvancementEntry advancement = player.server.getAdvancementLoader().get(id);
        return advancement != null && player.getAdvancementTracker().getProgress(advancement).isDone();
    }

    private static boolean hasFirstScript(ServerPlayerEntity player) {
        return has(player, PyCraftAdvancements.FIRST_SCRIPT);
    }

    /** Every advancement a player earns by running scripts. */
    private static final List<Identifier> EARNED_BY_RUNNING = List.of(PyCraftAdvancements.FIRST_SCRIPT,
            PyCraftAdvancements.GOLD_TRAIL, PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.SHAPESHIFTER,
            PyCraftAdvancements.MATRIX_MANIAC, PyCraftAdvancements.CONSTRUCTION, PyCraftAdvancements.IMAGE_TRANSFORM,
            PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.MAP_MANIPULATOR);

    private static Set<Identifier> earnedBy(ServerPlayerEntity player) {
        return EARNED_BY_RUNNING.stream().filter(id -> has(player, id)).collect(Collectors.toSet());
    }

    /**
     * One press of Run: the kind of block, where it stands, its script, and exactly which of the advancements in
     * {@link #EARNED_BY_RUNNING} the player must have once the script has ended.
     */
    private record RunStep(Block block, BlockPos pos, String script, Set<Identifier> earnedAfter) {
    }

    /**
     * Presses Run, as the editor does, for each step in turn. After each script has ended it waits a little of
     * real time (an advancement is given on a later tick than the one the script ends in, and one that should
     * not come needs time to come wrongly), then checks the player's advancements.
     */
    private static void runSteps(TestContext context, ServerPlayerEntity player, List<RunStep> steps) {
        equal(context, Set.of(), earnedBy(player), "a new player's advancements");
        // the step that is running or has just ended; -1 before the first
        int[] current = {-1};
        long[] startedAt = {0};
        long[] endedAt = {0};
        context.runAtEveryTick(() -> {
            long now = System.nanoTime();
            if (current[0] >= steps.size()) {
                return;
            }
            if (current[0] >= 0) {
                if (PyCraft.PYTHON.isRunning()) {
                    if (now - startedAt[0] > SCRIPT_TIME_LIMIT_NANOS) {
                        PyCraft.PYTHON.stop();
                        context.throwGameTestException("step " + current[0] + " did not finish within 60 seconds");
                    }
                    return;
                }
                if (endedAt[0] == 0) {
                    endedAt[0] = now;
                }
                if (now - endedAt[0] < ADVANCEMENT_WAIT_NANOS) {
                    return;
                }
                RunStep ended = steps.get(current[0]);
                equal(context, ended.earnedAfter(), earnedBy(player), "advancements after step " + current[0]
                        + " (" + ended.block().getName().getString() + ")");
            }
            current[0]++;
            endedAt[0] = 0;
            if (current[0] == steps.size()) {
                leave(player);
                context.complete();
                return;
            }
            RunStep next = steps.get(current[0]);
            context.getWorld().setBlockState(next.pos(), next.block().getDefaultState());
            startedAt[0] = now;
            ServerNetworking.runScript(player, next.pos(), next.script());
        });
    }

    /** Runs each script in turn in one block of the given kind; {@code earned} says if Hello, World! is then earned. */
    private static void runInTurn(TestContext context, Block block, List<String> scripts, List<Boolean> earned) {
        BlockPos pos = context.getAbsolutePos(new BlockPos(3, 2, 2));
        List<RunStep> steps = new ArrayList<>();
        for (int i = 0; i < scripts.size(); i++) {
            steps.add(new RunStep(block, pos, scripts.get(i),
                    earned.get(i) ? Set.of(PyCraftAdvancements.FIRST_SCRIPT) : Set.of()));
        }
        runSteps(context, joinedPlayer(context), steps);
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void theAdvancementsLoadAndCanBeGivenOnce(TestContext context) {
        ServerPlayerEntity player = joinedPlayer(context);
        var loader = context.getWorld().getServer().getAdvancementLoader();
        context.assertTrue(loader.get(PyCraft.id("root")) != null, "the PyCraft tab's root advancement loads");
        context.assertTrue(loader.get(PyCraftAdvancements.FIRST_SCRIPT) != null, "the first-script advancement loads");
        context.assertFalse(hasFirstScript(player), "not earned yet");
        PyCraftAdvancements.grant(player, PyCraftAdvancements.FIRST_SCRIPT);
        context.assertTrue(hasFirstScript(player), "earned after it is given");
        PyCraftAdvancements.grant(player, PyCraftAdvancements.FIRST_SCRIPT);
        context.assertTrue(hasFirstScript(player), "giving it again changes nothing");
        leave(player);
        context.complete();
    }

    @GameTest(batchId = "pycraft-advancement-code-block", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void firstScriptAdvancementNeedsCodeThatRunsWithoutErrors(TestContext context) {
        runInTurn(context, PyCraft.CODE_BLOCK,
                List.of("", "# only a comment", PyCraft.CODE_BLOCK_STARTER, "print(1 / 0)", "print('unfinished'",
                        "x = 2 + 3"),
                List.of(false, false, false, false, false, true));
    }

    @GameTest(batchId = "pycraft-advancement-demo-block", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void firstScriptAdvancementIsNotGivenForADemoBlock(TestContext context) {
        runInTurn(context, PyCraft.COUNTDOWN, List.of("print('fine, but not in a Code Block')"), List.of(false));
    }

    /**
     * Presses Run on a Gold Trail block holding {@code script}, with the player standing on stone, and waits for
     * the trail's first block. Then {@code earned} must be the player's and {@code notEarned} must not be.
     */
    private static void runTrail(TestContext context, String script, Block trail, Identifier earned,
            Identifier notEarned) {
        ServerWorld world = context.getWorld();
        ServerPlayerEntity player = joinedPlayer(context, 2);
        BlockPos ground = context.getAbsolutePos(new BlockPos(2, 1, 2));
        world.setBlockState(ground, Blocks.STONE.getDefaultState());
        player.refreshPositionAndAngles(ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5, 0, 0);
        player.setOnGround(true);
        BlockPos block = context.getAbsolutePos(new BlockPos(4, 2, 2));
        world.setBlockState(block, PyCraft.GOLD_TRAIL.getDefaultState());
        context.assertFalse(has(player, earned), "not earned before running");

        ServerNetworking.runScript(player, block, script);
        long started = System.nanoTime();
        // when the advancement was first seen; the script runs on a little so a wrong one has time to come too
        long[] earnedAt = {0};
        boolean[] done = {false};
        context.runAtEveryTick(() -> {
            long now = System.nanoTime();
            if (done[0]) {
                return;
            }
            if (earnedAt[0] == 0 && has(player, earned)) {
                earnedAt[0] = now;
            }
            boolean timedOut = now - started > SCRIPT_TIME_LIMIT_NANOS;
            if ((earnedAt[0] != 0 && now - earnedAt[0] > ADVANCEMENT_WAIT_NANOS) || timedOut) {
                done[0] = true;
                PyCraft.PYTHON.stop();
                boolean laid = world.getBlockState(ground).isOf(trail);
                boolean other = has(player, notEarned);
                boolean firstScript = hasFirstScript(player);
                leave(player);
                context.assertFalse(timedOut, "the advancement " + earned + " did not come within 60 seconds");
                context.assertTrue(laid, "it comes only once the ground is " + trail);
                context.assertFalse(other, notEarned + " must not be earned by this trail");
                context.assertFalse(firstScript, "a demo block does not earn Hello, World!");
                context.complete();
            }
        });
    }

    @GameTest(batchId = "pycraft-advancement-gold-trail", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void aGoldTrailEarnsMidasTouchAndNotTheSecret(TestContext context) {
        runTrail(context, PrewrittenScripts.load("gold_trail"), Blocks.GOLD_BLOCK,
                PyCraftAdvancements.GOLD_TRAIL, PyCraftAdvancements.OWN_PATH);
    }

    @GameTest(batchId = "pycraft-advancement-own-path", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void aTrailOfAnotherBlockEarnsTheSecretAndNotMidasTouch(TestContext context) {
        String script = PrewrittenScripts.load("gold_trail");
        // the change the script's own comments suggest; the comment line keeps its "gold_block"
        String changed = script.replace("mc.set(x, y - 1, z, \"gold_block\")", "mc.set(x, y - 1, z, \"diamond_block\")");
        context.assertFalse(changed.equals(script), "the Gold Trail script still has the line this test changes");
        runTrail(context, changed, Blocks.DIAMOND_BLOCK, PyCraftAdvancements.OWN_PATH, PyCraftAdvancements.GOLD_TRAIL);
    }

    @GameTest(templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void theSecretAdvancementLoadsAsAHiddenChallenge(TestContext context) {
        AdvancementEntry secret = context.getWorld().getServer().getAdvancementLoader().get(PyCraftAdvancements.OWN_PATH);
        context.assertTrue(secret != null, "the secret advancement loads, so its icon is a real item");
        var display = secret.value().display().orElseThrow();
        context.assertTrue(display.isHidden(), "it is hidden until earned");
        equal(context, AdvancementFrame.CHALLENGE, display.getFrame(), "frame");
        context.complete();
    }

    @GameTest(batchId = "pycraft-advancement-pattern", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void anyOperatorEarnsShapeshifterAndAllFourEarnMatrixManiac(TestContext context) {
        ServerPlayerEntity player = joinedPlayer(context, 2);
        Vec3d standing = centreOf(context, 3, 2, 3);
        player.refreshPositionAndAngles(standing.x, standing.y, standing.z, -90, 0);   // facing east: right is south
        // as in the Pattern Scale test, far enough in for the 10 x 10 scaled pattern
        BlockPos patternBlock = context.getAbsolutePos(new BlockPos(5, 2, 3));
        BlockPos operatorBlock = context.getAbsolutePos(new BlockPos(10, 2, 10));
        // high above the ground, so the layer under it has no pattern to find
        BlockPos farFromAnyPattern = context.getAbsolutePos(new BlockPos(1, 30, 1));
        Set<Identifier> none = Set.of();
        Set<Identifier> shapeshifter = Set.of(PyCraftAdvancements.SHAPESHIFTER);
        runSteps(context, player, List.of(
                new RunStep(PyCraft.PATTERN_FLIP, farFromAnyPattern, PrewrittenScripts.load("pattern_flip"), none),
                new RunStep(PyCraft.PATTERN, patternBlock, PrewrittenScripts.load("pattern"), none),
                new RunStep(PyCraft.PATTERN_FLIP, operatorBlock, PrewrittenScripts.load("pattern_flip"), shapeshifter),
                new RunStep(PyCraft.PATTERN_FLIP, operatorBlock, PrewrittenScripts.load("pattern_flip"), shapeshifter),
                new RunStep(PyCraft.PATTERN_ROTATE, operatorBlock, PrewrittenScripts.load("pattern_rotate"), shapeshifter),
                new RunStep(PyCraft.PATTERN_SHEAR, operatorBlock, PrewrittenScripts.load("pattern_shear"), shapeshifter),
                // back to the 5 x 5 square, so the scale fits; undoing is not one of the four
                new RunStep(PyCraft.PATTERN_INVERSE, operatorBlock, PrewrittenScripts.load("pattern_inverse"), shapeshifter),
                new RunStep(PyCraft.PATTERN_SCALE, operatorBlock, PrewrittenScripts.load("pattern_scale"),
                        Set.of(PyCraftAdvancements.SHAPESHIFTER, PyCraftAdvancements.MATRIX_MANIAC))));
    }

    /** The quiz script with the numbers a player typed in its boxes, written in as Run does, drawing no windows. */
    private static String quizWith(Map<String, List<String>> typed) {
        return "import matplotlib\nmatplotlib.use('Agg')\n"
                + QuizInputs.write(PrewrittenScripts.load("matrix_quiz"), typed);
    }

    @GameTest(batchId = "pycraft-advancement-quiz", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void onlyEveryQuizAnswerRightInTheQuizBlockEarnsConstruction(TestContext context) {
        // maps, like /give, need cheats
        ServerPlayerEntity player = joinedPlayer(context, 2);
        BlockPos quizBlock = context.getAbsolutePos(new BlockPos(3, 2, 2));
        BlockPos codeBlock = context.getAbsolutePos(new BlockPos(5, 2, 2));
        List<String> identity = List.of("1", "0", "0", "1");
        String allRight = quizWith(Map.of("S", List.of("1", "1", "0", "1"), "R", List.of("0", "-1", "1", "0"),
                "K", List.of("2", "0", "0", "2")));
        runSteps(context, player, List.of(
                // the quiz as it comes: 0/3
                new RunStep(PyCraft.MATRIX_QUIZ, quizBlock, quizWith(Map.of()), Set.of()),
                // only the shear right: 1/3
                new RunStep(PyCraft.MATRIX_QUIZ, quizBlock, quizWith(Map.of("S", List.of("1", "1", "0", "1"),
                        "R", identity, "K", identity)), Set.of()),
                // every answer right, but in a plain Code Block: that is a script of one's own, not the quiz
                new RunStep(PyCraft.CODE_BLOCK, codeBlock, allRight, Set.of(PyCraftAdvancements.FIRST_SCRIPT)),
                new RunStep(PyCraft.MATRIX_QUIZ, quizBlock, allRight,
                        Set.of(PyCraftAdvancements.FIRST_SCRIPT, PyCraftAdvancements.CONSTRUCTION))));
    }

    /** The Image Map script showing one version of a small test picture, which the script first makes itself. */
    private static String imageMapShowing(String show, List<String> matrix) {
        String script = ImageChoice.withShow(ImageChoice.withImage(PrewrittenScripts.load("image_map"),
                "images/pycraft_test_picture.png"), show);
        return "import os\nimport numpy as np\nfrom PIL import Image\nos.makedirs('images', exist_ok=True)\n"
                + "Image.fromarray(np.full((16, 16, 3), 200, dtype=np.uint8)).save('images/pycraft_test_picture.png')\n"
                + QuizInputs.write(script, Map.of("M", matrix));
    }

    @GameTest(batchId = "pycraft-advancement-image-map", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void grayOrShearedEarnsTheImageMapAdvancementAndACustomMatrixASecretByItsRank(TestContext context) {
        // maps, like /give, need cheats
        ServerPlayerEntity player = joinedPlayer(context, 2);
        BlockPos imageBlock = context.getAbsolutePos(new BlockPos(3, 2, 2));
        List<String> identity = List.of("1", "0", "0", "1");
        Set<Identifier> lowRanks = Set.of(PyCraftAdvancements.LOW_RANKS);
        Set<Identifier> lowRanksAndChanged = Set.of(PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.IMAGE_TRANSFORM);
        runSteps(context, player, List.of(
                // no picture chosen: the script only says to choose one
                new RunStep(PyCraft.IMAGE_MAP, imageBlock,
                        ImageChoice.withShow(PrewrittenScripts.load("image_map"), "gray"), Set.of()),
                // the picture as it is: maps, but nothing changed
                new RunStep(PyCraft.IMAGE_MAP, imageBlock, imageMapShowing("original", identity), Set.of()),
                // a matrix of rank 1 earns only its secret, not the ordinary one
                new RunStep(PyCraft.IMAGE_MAP, imageBlock, imageMapShowing("custom", List.of("1", "1", "1", "1")),
                        lowRanks),
                new RunStep(PyCraft.IMAGE_MAP, imageBlock, imageMapShowing("sheared", identity), lowRanksAndChanged),
                new RunStep(PyCraft.IMAGE_MAP, imageBlock, imageMapShowing("custom", List.of("2", "0", "0", "2")),
                        Set.of(PyCraftAdvancements.LOW_RANKS, PyCraftAdvancements.IMAGE_TRANSFORM,
                                PyCraftAdvancements.MAP_MANIPULATOR))));
    }

    @GameTest(batchId = "pycraft-guide", templateName = FabricGameTest.EMPTY_STRUCTURE)
    public void theGuideShowsTheFirstObjectiveInTheSidebarOnceEvenWhenShownAgain(TestContext context) {
        var server = context.getWorld().getServer();
        dev.pycraft.GuideScoreboard.setStep(server, 0);   // other tests may have moved the guide on
        dev.pycraft.GuideScoreboard.show(server);
        dev.pycraft.GuideScoreboard.show(server);        // joining again must not add lines
        var scoreboard = server.getScoreboard();
        var sidebar = scoreboard.getObjectiveForSlot(net.minecraft.scoreboard.ScoreboardDisplaySlot.SIDEBAR);
        context.assertTrue(sidebar != null && sidebar.getName().equals(dev.pycraft.GuideScoreboard.OBJECTIVE),
                "the guide is in the sidebar");
        context.assertTrue(scoreboard.getScoreboardEntries(sidebar).stream().noneMatch(
                net.minecraft.scoreboard.ScoreboardEntry::hidden), "every line is drawn, none hidden");
        var lines = scoreboard.getScoreboardEntries(sidebar).stream()
                .sorted(java.util.Comparator.comparingInt(net.minecraft.scoreboard.ScoreboardEntry::value).reversed())
                .map(entry -> guideKey(entry.display(), entry.display().getString()))
                .toList();
        context.assertTrue(lines.equals(java.util.List.of("", "pycraft.guide.heading", "", "", "pycraft.guide.first.line1",
                "pycraft.guide.first.line2")), "the lines from the top: " + lines);
        context.complete();
    }

    /** The language key of a sidebar line, which may follow its icon; {@code otherwise} if it has none. */
    private static String guideKey(net.minecraft.text.Text line, String otherwise) {
        if (line.getContent() instanceof net.minecraft.text.TranslatableTextContent key) {
            return key.getKey();
        }
        return line.getSiblings().stream().map(part -> guideKey(part, null)).filter(java.util.Objects::nonNull)
                .findFirst().orElse(otherwise);
    }

    /** The icon character at the start of the guide's first objective line, or none. */
    private static String guideIcon(MinecraftServer server) {
        var scoreboard = server.getScoreboard();
        var guide = scoreboard.getNullableObjective(dev.pycraft.GuideScoreboard.OBJECTIVE);
        return scoreboard.getScoreboardEntries(guide).stream()
                .filter(entry -> !entry.display().getSiblings().isEmpty())
                .map(entry -> entry.display().getSiblings().get(0))
                .filter(part -> dev.pycraft.GuideScoreboard.ICON_FONT.equals(part.getStyle().getFont()))
                .map(net.minecraft.text.Text::getString).findFirst().orElse("none");
    }

    /** The guide's objective lines in the sidebar, from the top, as their language keys. */
    private static List<String> guideObjectiveLines(MinecraftServer server) {
        var scoreboard = server.getScoreboard();
        var guide = scoreboard.getNullableObjective(dev.pycraft.GuideScoreboard.OBJECTIVE);
        return scoreboard.getScoreboardEntries(guide).stream()
                .sorted(java.util.Comparator.comparingInt(net.minecraft.scoreboard.ScoreboardEntry::value).reversed())
                .map(entry -> guideKey(entry.display(), ""))
                .filter(key -> key.startsWith("pycraft.guide.") && !key.equals(dev.pycraft.GuideScoreboard.HEADING_KEY))
                .toList();
    }

    @GameTest(batchId = "pycraft-guide-next", templateName = FabricGameTest.EMPTY_STRUCTURE, tickLimit = WAIT_TICKS)
    public void theGuideMovesOnAsEachObjectiveIsDone(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        dev.pycraft.GuideScoreboard.setStep(server, 0);
        ServerPlayerEntity player = joinedPlayer(context);
        // a demo block is not the Code Block, so it does not finish the objective
        player.getInventory().insertStack(new ItemStack(PyCraft.GOLD_TRAIL));
        int[] phase = {0};
        int[] waited = {0};
        context.runAtEveryTick(() -> {
            waited[0]++;
            if (waited[0] < 3 * dev.pycraft.GuideScoreboard.CHECK_EVERY_TICKS) {
                return;
            }
            waited[0] = 0;
            switch (phase[0]++) {
                case 0 -> {
                    equal(context, dev.pycraft.GuideScoreboard.FIRST_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective with only a demo block in the inventory");
                    equal(context, "\uE000", guideIcon(server), "the first objective's icon");
                    player.getInventory().insertStack(new ItemStack(PyCraft.CODE_BLOCK));
                }
                case 1 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SECOND_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once the Code Block is in the inventory");
                    player.getInventory().clear();
                }
                case 2 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SECOND_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective after the Code Block is gone again: a done objective stays done");
                    dev.pycraft.GuideScoreboard.show(server);       // as on joining again
                    equal(context, dev.pycraft.GuideScoreboard.SECOND_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective after joining again");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.FIRST_SCRIPT);
                }
                case 3 -> {
                    equal(context, dev.pycraft.GuideScoreboard.THIRD_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once Hello, World! is earned");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.GOLD_TRAIL);
                }
                case 4 -> {
                    equal(context, dev.pycraft.GuideScoreboard.FOURTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once Midas' Touch is earned too");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.SHAPESHIFTER);
                }
                case 5 -> {
                    equal(context, dev.pycraft.GuideScoreboard.FIFTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once Shapeshifter is earned too");
                    equal(context, "\uE004", guideIcon(server), "the fifth objective's icon, the Matrix Quiz");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.CONSTRUCTION);
                }
                case 6 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SIXTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once Construction is earned too");
                    // a secret for a typed matrix is not Picture Perfect, so it does not finish the objective
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.MAP_MANIPULATOR);
                }
                case 7 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SIXTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective with Map Manipulator but not Picture Perfect");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.IMAGE_TRANSFORM);
                }
                case 8 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SEVENTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective once Picture Perfect is earned too");
                    // every advancement but one secret
                    for (Identifier id : EARNED_BY_RUNNING) {
                        if (!id.equals(PyCraftAdvancements.LOW_RANKS)) {
                            PyCraftAdvancements.grant(player, id);
                        }
                    }
                }
                case 9 -> {
                    equal(context, dev.pycraft.GuideScoreboard.SEVENTH_OBJECTIVE_KEYS, guideObjectiveLines(server),
                            "the objective with every advancement but Low Ranks");
                    PyCraftAdvancements.grant(player, PyCraftAdvancements.LOW_RANKS);
                }
                default -> {
                    equal(context, dev.pycraft.GuideScoreboard.ALL_DONE_KEYS, guideObjectiveLines(server),
                            "the lines once every advancement is earned");
                    equal(context, "none", guideIcon(server), "the closing lines have no icon");
                    equal(context, dev.pycraft.GuideScoreboard.OBJECTIVES.size() - 1,
                            dev.pycraft.GuideScoreboard.step(server), "the step of the closing lines");
                    leave(player);
                    context.complete();
                }
            }
        });
    }
}
