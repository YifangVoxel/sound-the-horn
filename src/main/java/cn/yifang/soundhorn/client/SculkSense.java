package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornParts;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;

public final class SculkSense {
    private SculkSense() {}

    public static boolean highlights(Entity entity) {
        if (!(entity instanceof Enemy) || !entity.isAlive()) return false;
        var minecraft = Minecraft.getInstance();
        var player = minecraft.player;
        int radius = HornMath.SCULK_SENSE_RADIUS;
        return player != null && minecraft.screen == null && !player.isSpectator()
                && minecraft.getCameraEntity() == player && entity.level() == player.level()
                && entity.distanceToSqr(player) <= radius * radius
                && HornClient.usingHorn(player) && HornParts.isSculk(player.getUseItem())
                && HornParts.module(player.getUseItem()) == HornParts.Module.BASIC;
    }
}
