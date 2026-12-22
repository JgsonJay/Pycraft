package dev.pycraft.network;

import dev.pycraft.PyCraft;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** Client to server: save {@code script} into the Code Block at {@code pos} and run it. */
public record RunScriptPayload(BlockPos pos, String script) implements CustomPayload {
    public static final Id<RunScriptPayload> ID = new Id<>(PyCraft.id("run_script"));
    public static final PacketCodec<RegistryByteBuf, RunScriptPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, RunScriptPayload::pos,
            PacketCodecs.string(Limits.SCRIPT_LENGTH), RunScriptPayload::script,
            RunScriptPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
