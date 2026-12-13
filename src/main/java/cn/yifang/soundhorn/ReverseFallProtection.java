package cn.yifang.soundhorn;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;

import java.util.Map;
import java.util.WeakHashMap;

public final class ReverseFallProtection {
    private static final int MINIMUM_TICKS = 40;
    private static final int MAXIMUM_TICKS = 100;
    private static final Map<ServerPlayer, Integer> UNTIL = new WeakHashMap<>();

    private ReverseFallProtection() {}

    static void grant(ServerPlayer player, float output) {
        int ticks = MINIMUM_TICKS + Math.round((MAXIMUM_TICKS - MINIMUM_TICKS) * HornMath.unit(output));
        int expires = player.tickCount + ticks;
        UNTIL.merge(player, expires, Math::max);
    }

    public static float damage(ServerPlayer player, DamageSource source, float amount) {
        if (!source.is(DamageTypeTags.IS_FALL)) return amount;
        Integer expires = UNTIL.get(player);
        if (expires == null) return amount;
        if (player.tickCount < expires) return amount * 0.20F;
        UNTIL.remove(player);
        return amount;
    }
}
