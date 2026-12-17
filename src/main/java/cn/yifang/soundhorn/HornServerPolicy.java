package cn.yifang.soundhorn;

import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.util.Properties;

final class HornServerPolicy {
    static final int PVP_OFF = 0;
    static final int PVP_DAMAGE = 1;
    static final int PVP_DAMAGE_AND_KNOCKBACK = 2;

    private static int instancePvp = PVP_DAMAGE_AND_KNOCKBACK;
    private static int pvp = PVP_DAMAGE_AND_KNOCKBACK;
    private static boolean cooldownEnabled = true;

    private HornServerPolicy() {}

    static void load(Properties instance, Properties world) {
        instancePvp = HornSettingsFiles.pvpMode(instance, PVP_DAMAGE_AND_KNOCKBACK);
        pvp = HornSettingsFiles.pvpMode(world, instancePvp);
        cooldownEnabled = true;
    }

    static void reset() {
        instancePvp = PVP_DAMAGE_AND_KNOCKBACK;
        pvp = instancePvp;
        cooldownEnabled = true;
    }

    static int pvp() { return pvp; }
    static boolean allowsPvpDamage() { return pvp >= PVP_DAMAGE; }
    static boolean allowsPvpKnockback() { return pvp == PVP_DAMAGE_AND_KNOCKBACK; }

    static void setPvp(MinecraftServer server, Integer mode) throws IOException {
        HornSettingsFiles.writePvp(server, mode);
        pvp = mode == null ? instancePvp : mode;
    }

    static boolean cooldownEnabled() { return cooldownEnabled; }
    static void setCooldownEnabled(boolean enabled) { cooldownEnabled = enabled; }
}
