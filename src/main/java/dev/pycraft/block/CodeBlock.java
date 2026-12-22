package dev.pycraft.block;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.pycraft.PyCraft;
import dev.pycraft.network.OpenEditorPayload;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.block.BlockRenderType;
import net.minecraft.block.BlockState;
import net.minecraft.block.BlockWithEntity;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * A block that opens a Python script editor when right-clicked. A prewritten block is the same block
 * with a default script: its item carries that script, and so does a block placed by a command.
 */
public class CodeBlock extends BlockWithEntity {
    public static final String BLOCK_GONE = "Script stopped because its Code Block was removed.";

    public static final MapCodec<CodeBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            createSettingsCodec(),
            Codec.STRING.optionalFieldOf("default_script", "").forGetter(CodeBlock::getDefaultScript))
            .apply(instance, CodeBlock::new));

    private final String defaultScript;

    public CodeBlock(Settings settings, String defaultScript) {
        super(settings);
        this.defaultScript = defaultScript;
    }

    /** The script this kind of block starts with; empty for the plain Code Block. */
    public String getDefaultScript() {
        return defaultScript;
    }

    @Override
    protected MapCodec<CodeBlock> getCodec() {
        return CODEC;
    }

    @Override
    public BlockEntity createBlockEntity(BlockPos pos, BlockState state) {
        return new CodeBlockEntity(pos, state);
    }

    @Override
    protected BlockRenderType getRenderType(BlockState state) {
        return BlockRenderType.MODEL;
    }

    /** A script started from this block stops when the block is gone: broken, blown up or replaced. */
    @Override
    protected void onStateReplaced(BlockState state, World world, BlockPos pos, BlockState newState, boolean moved) {
        if (!world.isClient && !state.isOf(newState.getBlock())) {
            PyCraft.PYTHON.stopIfRunningFrom(new ScriptSource(world.getRegistryKey(), pos), BLOCK_GONE);
        }
        super.onStateReplaced(state, world, pos, newState, moved);
    }

    @Override
    protected ActionResult onUse(BlockState state, World world, BlockPos pos, PlayerEntity player,
            BlockHitResult hit) {
        if (!world.isClient && player instanceof ServerPlayerEntity serverPlayer
                && world.getBlockEntity(pos) instanceof CodeBlockEntity codeBlock) {
            ServerPlayNetworking.send(serverPlayer, new OpenEditorPayload(pos, codeBlock.getScript(),
                    codeBlock.getCustomName()));
        }
        return ActionResult.success(world.isClient);
    }
}
