package dev.pycraft.network;

import dev.pycraft.PyCraft;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** Client to server: save {@code script} into the Code Block at {@code pos} without running it. */
public record SaveScriptPayload(BlockPos pos, String script) implements CustomPayload {
    public static final Id<SaveScriptPayload> ID = new Id<>(PyCraft.id("save_script"));
    public static final PacketCodec<RegistryByteBuf, SaveScriptPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, SaveScriptPayload::pos,
            PacketCodecs.string(Limits.SCRIPT_LENGTH), SaveScriptPayload::script,
            SaveScriptPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
