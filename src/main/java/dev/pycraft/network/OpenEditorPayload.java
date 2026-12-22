package dev.pycraft.network;

import dev.pycraft.PyCraft;
import dev.pycraft.block.SavedCopy;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.math.BlockPos;

/**
 * Server to client: open the editor for the Code Block at {@code pos} showing {@code script}; {@code customName} is
 * the name of the saved copy it was placed from, or empty.
 */
public record OpenEditorPayload(BlockPos pos, String script, String customName) implements CustomPayload {
    public static final Id<OpenEditorPayload> ID = new Id<>(PyCraft.id("open_editor"));
    public static final PacketCodec<RegistryByteBuf, OpenEditorPayload> CODEC = PacketCodec.tuple(
            BlockPos.PACKET_CODEC, OpenEditorPayload::pos,
            PacketCodecs.string(Limits.SCRIPT_LENGTH), OpenEditorPayload::script,
            PacketCodecs.string(SavedCopy.MAX_NAME_LENGTH * 4), OpenEditorPayload::customName,
            OpenEditorPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
