package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import org.joml.Matrix4f;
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

    public static void tintSky(WorldRenderContext context) {
        if (level == null
                || Minecraft.getInstance().level != level || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL
                || context.camera().getFluidInCamera() != FogType.NONE) return;
        float amount = Mth.lerp(context.tickDelta(), previous, strength);
        if (amount <= 0) return;
        // Draw over the sky before terrain. Invert the projection to place the quad in view space.
        Matrix4f inverse = new Matrix4f(context.projectionMatrix()).invert();
        var buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        vertex(buffer, inverse, -1, -1, amount);
        vertex(buffer, inverse, 1, -1, amount);
        vertex(buffer, inverse, 1, 1, 0.78F * amount);
        vertex(buffer, inverse, -1, 1, 0.78F * amount);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.SRC_COLOR,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        try {
            BufferUploader.drawWithShader(buffer.end());
        } finally {
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
            RenderSystem.defaultBlendFunc();
        }
    }

    private static void vertex(com.mojang.blaze3d.vertex.VertexConsumer buffer, Matrix4f inverse, float x, float y, float amount) {
        var point = inverse.transformProject(new Vector3f(x, y, 0.9F));
        buffer.vertex(point.x(), point.y(), point.z())
                .color(1 - 0.43F * amount, 1 - 0.49F * amount, 1 - 0.30F * amount, 1F).endVertex();
    }
}
