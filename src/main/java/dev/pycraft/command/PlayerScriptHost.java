package dev.pycraft.command;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.pycraft.python.BlockLookup;
import dev.pycraft.python.Coordinate;
import dev.pycraft.python.LayerLookup;
import dev.pycraft.python.Layers;
import dev.pycraft.python.MapPictures;
import dev.pycraft.python.ScriptHost;
import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.block.Block;
import net.minecraft.block.MapColor;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.MapIdComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.map.MapState;
import net.minecraft.registry.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

/**
 * Answers a script's requests for the player who pressed Run: commands run with that player's own
 * permissions, and the position that is read is theirs.
 *
 * <p>Scripts run on their own thread, but the world may only be touched from the server thread, so
 * each command is handed to the server thread and the script waits for the answer, for a limited time.
 */
public final class PlayerScriptHost implements ScriptHost {
    /** Told what a script builds or scores, on the script's own thread, so that advancements can be given for it. */
    public interface BuildListener {
        /** The script placed one block with set(); {@code blockId} is like "minecraft:gold_block". */
        default void onBlockSet(String blockId) {
        }

        /** The script wrote a matrix of blocks with from_array(). */
        default void onArrayBuilt() {
        }

        /** The script was given a map, for example of a picture with image_map(). */
        default void onMapGiven() {
        }

        /** The script moved a picture with transform_image(), by a matrix of this rank (0, 1 or 2). */
        default void onImageTransformed(int rank) {
        }

        /** The script checked its Matrix Quiz answers with check_quiz(), and {@code right} of them were right. */
        default void onQuizChecked(int right, int questions) {
        }
    }

    private static final long TIMEOUT_SECONDS = 10;

    private static final String NO_PERMISSION =
            "Minecraft does not allow this command here. Cheats may be turned off, or you may lack permission.";
    /** The permission level of a player with cheats on, which /setblock needs. */
    private static final int CHEATS_LEVEL = 2;

    /** Minecraft's map colours: 64 base colours (0 is see-through), each at 4 brightnesses, numbered 4 * base + brightness. */
    private static final int[] MAP_PALETTE = mapPalette(64);

    private final ServerPlayerEntity player;
    private final BlockPos codeBlock;
    /** Told what the script builds; null when nobody needs to know. */
    private final BuildListener builds;

    /** A host for a script that was not started from a Code Block. */
    public PlayerScriptHost(ServerPlayerEntity player) {
        this(player, null);
    }

    /** A host for a script started from the Code Block at codeBlock. */
    public PlayerScriptHost(ServerPlayerEntity player, BlockPos codeBlock) {
        this(player, codeBlock, null);
    }

    /**
     * A host for a script started from the Code Block at codeBlock, which tells {@code builds} what the script
     * builds.
     */
    public PlayerScriptHost(ServerPlayerEntity player, BlockPos codeBlock, BuildListener builds) {
        this.player = player;
        this.codeBlock = codeBlock == null ? null : codeBlock.toImmutable();
        this.builds = builds;
    }

    @Override
    public String run(String command) {
        return onServerThread(() -> runOnServerThread(command, false), reason -> reason);
    }

    @Override
    public String runSilently(String command) {
        return onServerThread(() -> runOnServerThread(command, true), reason -> reason);
    }

    @Override
    public double[] playerPosition() {
        // The position is read on the server thread, which is the only thread that may look at the world.
        return onServerThread(() -> player.isDisconnected() ? null : new double[] {player.getX(), player.getY(), player.getZ()},
                reason -> null);
    }

    @Override
    public Boolean isPlayerInAir() {
        // Minecraft's own on-the-ground flag; a player swimming in water or lava is in a fluid, not in the air.
        return onServerThread(() -> player.isDisconnected() ? null
                        : !player.isOnGround() && !player.isTouchingWater() && !player.isInLava(),
                reason -> null);
    }

    @Override
    public String playerFacing() {
        // Minecraft's own compass direction for where the player looks, ignoring up and down.
        return onServerThread(() -> player.isDisconnected() ? null : player.getHorizontalFacing().asString(),
                reason -> null);
    }

    @Override
    public int[] codeBlockPosition() {
        return codeBlock == null ? null : new int[] {codeBlock.getX(), codeBlock.getY(), codeBlock.getZ()};
    }

    /**
     * Reads the block at a position that may be relative to the player. The player's position is read in the same
     * step on the server thread, so a {@code ~} costs no extra round trip.
     */
    @Override
    public BlockLookup blockAt(Coordinate x, Coordinate y, Coordinate z) {
        return onServerThread(() -> player.isDisconnected()
                ? BlockLookup.failed(PLAYER_NOT_READABLE)
                : lookUpBlock(new BlockPos(x.resolve(player.getX()), y.resolve(player.getY()), z.resolve(player.getZ()))),
                BlockLookup::failed);
    }

    /** Reads the whole rectangle in one step on the server thread, with the player's position read in the same step. */
    @Override
    public LayerLookup layer(Coordinate x1, Coordinate y1, Coordinate z1, Coordinate x2, Coordinate y2, Coordinate z2) {
        return onServerThread(() -> player.isDisconnected()
                ? LayerLookup.failed(PLAYER_NOT_READABLE)
                : Layers.read(x1, y1, z1, x2, y2, z2, new double[] {player.getX(), player.getY(), player.getZ()},
                        (x, y, z) -> lookUpBlock(new BlockPos(x, y, z))),
                LayerLookup::failed);
    }

    /**
     * Writes the whole grid in one step on the server thread: it needs the same permission as /setblock, checks every
     * position first and places blocks only if all of them can be.
     */
    @Override
    public String fillLayer(Coordinate x, Coordinate y, Coordinate z, int rows, int columns, int[] values) {
        String error = writeLayer(x, y, z, rows, columns, values);
        if (error == null && builds != null) {
            builds.onArrayBuilt();
        }
        return error;
    }

    private String writeLayer(Coordinate x, Coordinate y, Coordinate z, int rows, int columns, int[] values) {
        return onServerThread(() -> {
            if (player.isDisconnected()) {
                return PLAYER_NOT_READABLE;
            }
            if (!player.hasPermissionLevel(CHEATS_LEVEL)) {
                return NO_PERMISSION;
            }
            ServerWorld world = player.getServerWorld();
            return Layers.write(x, y, z, new double[] {player.getX(), player.getY(), player.getZ()}, rows, columns,
                    values, (bx, by, bz) -> lookUpBlock(new BlockPos(bx, by, bz)),
                    (bx, by, bz, id) -> world.setBlockState(new BlockPos(bx, by, bz),
                            Registries.BLOCK.get(Identifier.of(id)).getDefaultState(), Block.NOTIFY_ALL));
        }, reason -> reason);
    }

    @Override
    public void imageTransformed(int rank) {
        if (builds != null) {
            builds.onImageTransformed(rank);
        }
    }

    @Override
    public void quizChecked(int right, int questions) {
        if (builds != null) {
            builds.onQuizChecked(right, questions);
        }
    }

    @Override
    public int[] mapPalette() {
        return MAP_PALETTE.clone();
    }

    /**
     * Makes a new map in the world's list of maps, locked so that it never redraws the land, with the picture's
     * colours, and puts it in the player's inventory (or at their feet if it is full). Like /give, it needs cheats.
     */
    @Override
    public String giveMap(byte[] colours, String name) {
        return onServerThread(() -> {
            if (player.isDisconnected()) {
                return PLAYER_NOT_READABLE;
            }
            if (!player.hasPermissionLevel(CHEATS_LEVEL)) {
                return NO_PERMISSION;
            }
            ServerWorld world = player.getServerWorld();
            MapState picture = MapState.of((byte) 0, true, world.getRegistryKey());
            System.arraycopy(colours, 0, picture.colors, 0, picture.colors.length);
            picture.markDirty();
            MapIdComponent id = world.increaseAndGetMapId();
            world.putMapState(id, picture);
            ItemStack map = new ItemStack(Items.FILLED_MAP);
            map.set(DataComponentTypes.MAP_ID, id);
            if (name != null) {
                map.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
            }
            if (!player.getInventory().insertStack(map)) {
                player.dropItem(map, false);
            }
            if (builds != null) {
                builds.onMapGiven();
            }
            return null;
        }, reason -> reason);
    }

    private static int[] mapPalette(int baseColours) {
        int[] palette = new int[256];
        Arrays.fill(palette, MapPictures.UNUSED);
        for (int base = 1; base < baseColours; base++) {
            MapColor colour = MapColor.get(base);
            if (colour == null || colour == MapColor.CLEAR) {
                continue;
            }
            for (MapColor.Brightness brightness : MapColor.Brightness.values()) {
                int red = ((colour.color >> 16) & 0xFF) * brightness.brightness / 255;
                int green = ((colour.color >> 8) & 0xFF) * brightness.brightness / 255;
                int blue = (colour.color & 0xFF) * brightness.brightness / 255;
                palette[base * 4 + brightness.id] = red << 16 | green << 8 | blue;
            }
        }
        return palette;
    }

    /** Minecraft's own {@code ~} counts from the player the same way, so the offset can travel in the command. */
    @Override
    public String setBlock(Coordinate x, Coordinate y, Coordinate z, String blockId) {
        String error = runSilently(
                "setblock " + x.inCommand() + " " + y.inCommand() + " " + z.inCommand() + " " + blockId);
        if (error == null && builds != null) {
            builds.onBlockSet(blockId);
        }
        return error;
    }

    @Override
    public BlockLookup blockAt(int x, int y, int z) {
        return onServerThread(() -> lookUpBlock(new BlockPos(x, y, z)), BlockLookup::failed);
    }

    /** Reads a block only if its chunk is already loaded, so a script can never force chunks to load. */
    private BlockLookup lookUpBlock(BlockPos pos) {
        ServerWorld world = player.getServerWorld();
        String where = "(" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + ")";
        if (!world.isInBuildLimit(pos)) {
            return BlockLookup.failed("The position " + where + " is outside the world. Height goes from y="
                    + world.getBottomY() + " to y=" + (world.getTopY() - 1) + ".");
        }
        if (!world.isChunkLoaded(pos)) {
            return BlockLookup.failed("The position " + where + " is not loaded. Move closer to it and try again.");
        }
        return BlockLookup.found(Registries.BLOCK.getId(world.getBlockState(pos).getBlock()).toString());
    }

    /**
     * Runs the work on the server thread and waits for it, for a limited time. If that is not possible,
     * {@code onFailure} turns the reason into the value to return instead.
     */
    private <T> T onServerThread(Supplier<T> work, Function<String, T> onFailure) {
        CompletableFuture<T> answer = new CompletableFuture<>();
        player.server.execute(() -> answer.complete(work.get()));
        try {
            return answer.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            return onFailure.apply("Minecraft did not answer within " + TIMEOUT_SECONDS
                    + " seconds, so the request was skipped.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return onFailure.apply("The script was stopped while waiting for Minecraft.");
        } catch (ExecutionException e) {
            return onFailure.apply("Internal error: " + e.getCause());
        }
    }

    private String runOnServerThread(String command, boolean silent) {
        MinecraftServer server = player.server;
        if (player.isDisconnected()) {
            return "The player who started this script has left the game.";
        }
        try {
            ServerCommandSource source = silent ? player.getCommandSource().withSilent() : player.getCommandSource();
            server.getCommandManager().getDispatcher().execute(command, source);
            return null;
        } catch (CommandSyntaxException e) {
            return isNothingToChange(e) ? null : describe(e);
        } catch (RuntimeException e) {
            return "The command failed: " + e;
        }
    }

    /** /setblock "fails" when the block is already exactly what was asked for; for a script that is success. */
    private static boolean isNothingToChange(CommandSyntaxException e) {
        return e.getRawMessage() instanceof Text message
                && message.getContent() instanceof TranslatableTextContent translatable
                && "commands.setblock.failed".equals(translatable.getKey());
    }

    private static String describe(CommandSyntaxException e) {
        if (e.getType() == CommandSyntaxException.BUILT_IN_EXCEPTIONS.dispatcherUnknownCommand()) {
            return NO_PERMISSION;
        }
        return e.getRawMessage().getString();
    }
}
