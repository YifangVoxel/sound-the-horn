package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornParts;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.lang.ref.WeakReference;

public final class SculkSense {
    private static WeakReference<Object> playerTargetConnection = new WeakReference<>(null);

    private SculkSense() {}

    public static void setPlayerTargets(boolean enabled) {
        playerTargetConnection = new WeakReference<>(enabled ? Minecraft.getInstance().getConnection() : null);
    }

    public static boolean highlights(Entity entity) {
        if (!entity.isAlive()) return false;
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        int radius = HornMath.SCULK_SENSE_RADIUS;
        return player != null && entity != player && !entity.isSpectator()
                && (entity instanceof Enemy || entity instanceof Player other
                        && minecraft.getConnection() != null && minecraft.getConnection() == playerTargetConnection.get()
                        && !other.isCreative() && !player.isAlliedTo(other) && player.canHarmPlayer(other))
                && minecraft.screen == null && !player.isSpectator()
                && minecraft.getCameraEntity() == player && entity.level() == player.level()
                && entity.distanceToSqr(player) <= radius * radius
                && HornClient.usingHorn(player) && HornParts.isSculk(player.getUseItem())
                && HornParts.module(player.getUseItem()) == HornParts.Module.BASIC;
    }
}
