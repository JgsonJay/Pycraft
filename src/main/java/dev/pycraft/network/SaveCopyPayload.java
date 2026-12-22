package dev.pycraft.network;

import dev.pycraft.PyCraft;
import dev.pycraft.block.SavedCopy;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/**
 * Client to server: save {@code script} into the Code Block at {@code pos} and give the player a copy of the block
 * called {@code name}.
 */
public record SaveCopyPayload(BlockPos pos, String script, String name) implements CustomPayload {
    public static final Id<SaveCopyPayload> ID = new Id<>(PyCraft.id("save_copy"));
    public static final PacketCodec<RegistryByteBuf, SaveCopyPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, SaveCopyPayload::pos,
            PacketCodecs.string(Limits.SCRIPT_LENGTH), SaveCopyPayload::script,
            PacketCodecs.string(SavedCopy.MAX_NAME_LENGTH * 4), SaveCopyPayload::name,
            SaveCopyPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
