package dev.pycraft.gametest;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.server.world.ServerWorld;

/**
 * A stand-in player with the permission level a test asks for. Fabric's FakePlayer always reports level 0, so
 * it could never use commands such as /give (level 2, the level a player gets when cheats are on).
 */
final class TestPlayer extends FakePlayer {
    private final int permissionLevel;

    TestPlayer(ServerWorld world, GameProfile profile, int permissionLevel) {
        super(world, profile);
        this.permissionLevel = permissionLevel;
    }

    @Override
    protected int getPermissionLevel() {
        return permissionLevel;
    }
}
