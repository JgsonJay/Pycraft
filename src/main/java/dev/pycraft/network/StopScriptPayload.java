package dev.pycraft.network;

import dev.pycraft.PyCraft;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/** Client to server: stop the script that is running. */
public record StopScriptPayload() implements CustomPayload {
    public static final Id<StopScriptPayload> ID = new Id<>(PyCraft.id("stop_script"));
    public static final PacketCodec<RegistryByteBuf, StopScriptPayload> CODEC =
            PacketCodec.unit(new StopScriptPayload());

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
