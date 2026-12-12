package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector3f;

public final class BlastAtmosphere {
    private static ClientLevel level;
    private static boolean active;
    private static float previous;
    private static float strength;

    private BlastAtmosphere() {}

    public static void update(ResourceKey<Level> dimension, boolean darken) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null || current.dimension() != dimension) return;
        if (current != level) clear();
        level = current;
        active = darken;
    }

    static void clear() {
        level = null;
        active = false;
        previous = strength = 0;
    }

    public static void tick(Minecraft mc) {
        if (level == null) return;
        if (mc.level != level || mc.player == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        previous = strength;
        strength = active ? Math.min(1, strength + 0.085F) : Math.max(0, strength - 0.034F);
    }

    public static void tintFog(net.minecraft.client.Camera camera, float partialTick, org.joml.Vector3f color) {
        if (level == null || Minecraft.getInstance().level != level || camera.getFluidInCamera() != FogType.NONE) return;
        float amount = Mth.lerp(partialTick, previous, strength);
        color.mul(1 - 0.41F * amount, 1 - 0.47F * amount, 1 - 0.29F * amount);
    }

    public static int tintSky(net.minecraft.client.Camera camera, float partialTick, int color) {
        var rgb = new Vector3f((color >> 16) & 255, (color >> 8) & 255, color & 255);
        tintFog(camera, partialTick, rgb);
        return color & 0xFF000000 | Math.round(rgb.x) << 16 | Math.round(rgb.y) << 8 | Math.round(rgb.z);
    }
}
