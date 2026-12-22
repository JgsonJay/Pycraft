package dev.pycraft.network;

import dev.pycraft.PyCraft;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/** Server to client: everything the script at {@code pos} has printed so far. */
public record ScriptOutputPayload(BlockPos pos, String output, boolean finished) implements CustomPayload {
    public static final Id<ScriptOutputPayload> ID = new Id<>(PyCraft.id("script_output"));
    public static final PacketCodec<RegistryByteBuf, ScriptOutputPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, ScriptOutputPayload::pos,
            PacketCodecs.string(Limits.OUTPUT_LENGTH), ScriptOutputPayload::output,
            PacketCodecs.BOOL, ScriptOutputPayload::finished,
            ScriptOutputPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
