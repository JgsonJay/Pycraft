package dev.pycraft.network;

import dev.pycraft.PyCraft;
import dev.pycraft.PyCraftAdvancements;
import dev.pycraft.block.CodeBlock;
import dev.pycraft.block.CodeBlockEntity;
import dev.pycraft.block.SavedCopy;
import dev.pycraft.block.ScriptSource;
import dev.pycraft.client.ImageChoice;
import dev.pycraft.command.PlayerScriptHost;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockState;
import net.minecraft.registry.Registries;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/** Registers the packets between the editor screen and the server. */
public final class ServerNetworking {
    /** The whole console of a run refused because another script was still running; the editor recognises it. */
    public static final String ALREADY_RUNNING = "Another script is already running. Press Stop first.";
    /** The console of a Run for a block that is gone or too far away. */
    public static final String NOT_RUN = "This Code Block is gone or too far away, so the script was not run.";
    private static final double MAX_EDIT_DISTANCE_SQUARED = 8 * 8;
    private static final Runnable NOTHING = () -> { };

    private ServerNetworking() {
    }

    public static void register() {
        PayloadTypeRegistry.playS2C().register(OpenEditorPayload.ID, OpenEditorPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(ScriptOutputPayload.ID, ScriptOutputPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(RunScriptPayload.ID, RunScriptPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveScriptPayload.ID, SaveScriptPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(StopScriptPayload.ID, StopScriptPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(SaveCopyPayload.ID, SaveCopyPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(SaveScriptPayload.ID, (payload, context) ->
                pressDone(context.player(), payload.pos(), payload.script()));
        ServerPlayNetworking.registerGlobalReceiver(RunScriptPayload.ID, (payload, context) ->
                pressRun(context.player(), payload.pos(), payload.script()));
        ServerPlayNetworking.registerGlobalReceiver(StopScriptPayload.ID, (payload, context) -> pressStop());
        ServerPlayNetworking.registerGlobalReceiver(SaveCopyPayload.ID, (payload, context) ->
                saveCopy(context.player(), payload.pos(), payload.script(), payload.name()));
    }

    /** The editor's Done: saves the script into the Code Block. Returns whether it was saved. */
    public static boolean pressDone(ServerPlayerEntity player, BlockPos pos, String script) {
        return saveScript(player, pos, script);
    }

    /**
     * The editor's Run: saves the script into the Code Block and runs it. A block that is gone or more than 8 blocks
     * away is left as it is, and the editor's console says the script was not run.
     */
    public static void pressRun(ServerPlayerEntity player, BlockPos pos, String script) {
        if (saveScript(player, pos, script)) {
            runScript(player, pos, script);
        } else {
            sendOutput(player, pos, NOT_RUN, true);
        }
    }

    /** The editor's Stop: stops whatever script is running, from any block. */
    public static void pressStop() {
        PyCraft.PYTHON.stop();
    }

    /** Saves the script if the player is close enough to a Code Block; returns whether it was saved. */
    private static boolean saveScript(ServerPlayerEntity player, BlockPos pos, String script) {
        if (player.squaredDistanceTo(pos.toCenterPos()) > MAX_EDIT_DISTANCE_SQUARED
                || !(player.getServerWorld().getBlockEntity(pos) instanceof CodeBlockEntity codeBlock)) {
            return false;
        }
        codeBlock.setScript(script);
        return true;
    }

    /**
     * Saves the script into the Code Block at {@code pos}, as the Save button does, and puts a copy of the block
     * with that script, called {@code typedName}, in the player's inventory (or at their feet if it is full). The
     * copy is given even if the script did not change. Returns whether it was given: not for a name that is blank
     * or too long, or a block that is gone or too far away. Public so that the in-game tests can press Save.
     */
    public static boolean saveCopy(ServerPlayerEntity player, BlockPos pos, String script, String typedName) {
        Optional<String> name = SavedCopy.validName(typedName);
        if (name.isEmpty()) {
            return false;
        }
        if (!saveScript(player, pos, script)) {
            player.sendMessage(Text.translatable("pycraft.save.gone"), true);
            return false;
        }
        CodeBlockEntity codeBlock = (CodeBlockEntity) player.getServerWorld().getBlockEntity(pos);
        CodeBlock block = (CodeBlock) codeBlock.getCachedState().getBlock();
        player.getInventory().offerOrDrop(SavedCopy.of(block, codeBlock.getScript(), name.get()));
        player.sendMessage(Text.translatable("pycraft.save.saved", name.get()), true);
        return true;
    }

    /**
     * Runs the script for the player as their Run button does, from the Code Block at {@code pos}, and gives the
     * advancements that the run earns. Public so that the in-game tests can press Run without a client.
     */
    public static void runScript(ServerPlayerEntity player, BlockPos pos, String script) {
        // decided now: the block may be broken or replaced before the script ends
        BlockState block = player.getServerWorld().getBlockState(pos);
        RunRewards rewards = rewardsFor(player, block, script);
        boolean started = PyCraft.PYTHON.run(script, new PlayerScriptHost(player, pos, rewards.builds()),
                (output, finished) -> player.server.execute(() -> sendOutput(player, pos, output, finished)),
                new ScriptSource(player.getServerWorld().getRegistryKey(), pos),
                succeeded -> {
                    if (succeeded) {
                        player.server.execute(() -> {
                            if (!player.isDisconnected()) {
                                rewards.afterSuccess().run();
                            }
                        });
                    }
                });
        if (!started) {
            sendOutput(player, pos, ALREADY_RUNNING, true);
        }
    }

    /**
     * The advancements one run can earn.
     *
     * @param builds told what the script builds while it runs (on the script's thread), or null
     * @param afterSuccess run on the server thread when the script has ended with no error and no Stop
     */
    private record RunRewards(PlayerScriptHost.BuildListener builds, Runnable afterSuccess) {
    }

    private static RunRewards rewardsFor(ServerPlayerEntity player, BlockState block, String script) {
        if (block.isOf(PyCraft.CODE_BLOCK)) {
            return new RunRewards(null, PyCraftAdvancements.hasCode(script)
                    ? () -> PyCraftAdvancements.grant(player, PyCraftAdvancements.FIRST_SCRIPT)
                    : NOTHING);
        }
        if (block.isOf(PyCraft.GOLD_TRAIL)) {
            // Gold Trail runs until Stop, so it never "succeeds"; its advancements come with the blocks it places
            return new RunRewards(goldTrailAdvancements(player), NOTHING);
        }
        if (block.isOf(PyCraft.MATRIX_QUIZ)) {
            return matrixQuizAdvancement(player);
        }
        if (block.isOf(PyCraft.IMAGE_MAP)) {
            return imageMapAdvancements(player, script);
        }
        String operator = PyCraftAdvancements.patternOperator(Registries.BLOCK.getId(block.getBlock()));
        if (operator != null) {
            return patternOperatorAdvancements(player, operator);
        }
        return new RunRewards(null, NOTHING);
    }

    /**
     * Gives the Gold Trail advancement that each placed block earns: one for gold, a secret one for anything
     * else. A trail places a block many times a second, so each advancement is asked for once in a run.
     */
    private static PlayerScriptHost.BuildListener goldTrailAdvancements(ServerPlayerEntity player) {
        // only the script's own thread adds to this
        Set<Identifier> asked = new HashSet<>();
        return new PlayerScriptHost.BuildListener() {
            @Override
            public void onBlockSet(String blockId) {
                Identifier advancement = PyCraftAdvancements.forGoldTrailBlock(blockId);
                if (advancement != null && asked.add(advancement)) {
                    player.server.execute(() -> grantUnlessGone(player, advancement));
                }
            }
        };
    }

    /**
     * A Pattern operator counts as used when its script ends without an error after building the changed pattern
     * with from_array(); with no pattern nearby it builds nothing. Any operator earns Shapeshifter, and each one
     * fills in its own part of the secret Matrix Maniac.
     */
    private static RunRewards patternOperatorAdvancements(ServerPlayerEntity player, String operator) {
        AtomicBoolean changedAPattern = new AtomicBoolean();
        return new RunRewards(new PlayerScriptHost.BuildListener() {
            @Override
            public void onArrayBuilt() {
                changedAPattern.set(true);
            }
        }, () -> {
            if (changedAPattern.get()) {
                PyCraftAdvancements.grant(player, PyCraftAdvancements.SHAPESHIFTER);
                PyCraftAdvancements.grantCriterion(player, PyCraftAdvancements.MATRIX_MANIAC, operator);
            }
        });
    }

    /**
     * The Matrix Quiz earns Construction when its script ends without an error after check_quiz() found every
     * answer right; a score of 0, 1 or 2 out of 3 earns nothing. Answers typed on the Python code tab count too.
     */
    private static RunRewards matrixQuizAdvancement(ServerPlayerEntity player) {
        AtomicBoolean allRight = new AtomicBoolean();
        return new RunRewards(new PlayerScriptHost.BuildListener() {
            @Override
            public void onQuizChecked(int right, int questions) {
                if (questions > 0 && right == questions) {
                    allRight.set(true);
                }
            }
        }, () -> {
            if (allRight.get()) {
                PyCraftAdvancements.grant(player, PyCraftAdvancements.CONSTRUCTION);
            }
        });
    }

    /**
     * The Image Map earns its advancements when its script ends without an error after giving maps of a chosen
     * picture: gray or sheared (as its SHOW line says) earns the ordinary one, and a picture moved by the player's
     * own matrix with transform_image() earns Low Ranks (rank 0 or 1) or Map Manipulator (rank 2), both secret.
     * The original picture alone earns nothing.
     */
    private static RunRewards imageMapAdvancements(ServerPlayerEntity player, String script) {
        boolean pictureChosen = ImageChoice.chosen(script).isPresent();
        boolean builtInChange = ImageChoice.show(script)
                .filter(PyCraftAdvancements.BUILT_IN_IMAGE_CHANGES::contains).isPresent();
        AtomicBoolean mapsGiven = new AtomicBoolean();
        Set<Identifier> customMatrices = ConcurrentHashMap.newKeySet();
        return new RunRewards(new PlayerScriptHost.BuildListener() {
            @Override
            public void onMapGiven() {
                mapsGiven.set(true);
            }

            @Override
            public void onImageTransformed(int rank) {
                customMatrices.add(PyCraftAdvancements.forCustomMatrixRank(rank));
            }
        }, () -> {
            if (!pictureChosen || !mapsGiven.get()) {
                return;
            }
            if (builtInChange) {
                PyCraftAdvancements.grant(player, PyCraftAdvancements.IMAGE_TRANSFORM);
            }
            customMatrices.forEach(advancement -> PyCraftAdvancements.grant(player, advancement));
        });
    }

    private static void grantUnlessGone(ServerPlayerEntity player, Identifier advancement) {
        if (!player.isDisconnected()) {
            PyCraftAdvancements.grant(player, advancement);
        }
    }

    private static void sendOutput(ServerPlayerEntity player, BlockPos pos, String output, boolean finished) {
        if (player.isDisconnected()) {
            return;
        }
        String shown = output.length() > Limits.OUTPUT_LENGTH
                ? "... " + output.substring(output.length() - Limits.OUTPUT_LENGTH + 4)
                : output;
        ServerPlayNetworking.send(player, new ScriptOutputPayload(pos, shown, finished));
    }
}
