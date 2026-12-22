package dev.pycraft.block;

import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/** The Code Block a running script was started from: which world (dimension) and where in it. */
public record ScriptSource(RegistryKey<World> world, BlockPos pos) {
    public ScriptSource {
        pos = pos.toImmutable();
    }
}
