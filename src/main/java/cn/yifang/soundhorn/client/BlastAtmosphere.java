package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.FogType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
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

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || level == null) return;
        var mc = Minecraft.getInstance();
        if (mc.level != level || mc.player == null) {
            clear();
            return;
        }
        if (mc.isPaused()) return;
        previous = strength;
        strength = active ? Math.min(1, strength + 0.085F) : Math.max(0, strength - 0.034F);
    }

    @SubscribeEvent
    public static void tintFog(ViewportEvent.ComputeFogColor event) {
        if (level == null || Minecraft.getInstance().level != level || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float amount = Mth.lerp((float) event.getPartialTick(), previous, strength);
        event.setRed(event.getRed() * (1 - 0.41F * amount));
        event.setGreen(event.getGreen() * (1 - 0.47F * amount));
        event.setBlue(event.getBlue() * (1 - 0.29F * amount));
    }

    @SubscribeEvent
    public static void tintSky(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || level == null
                || Minecraft.getInstance().level != level || level.effects().skyType() != DimensionSpecialEffects.SkyType.NORMAL
                || event.getCamera().getFluidInCamera() != FogType.NONE) return;
        float amount = Mth.lerp(event.getPartialTick(), previous, strength);
        if (amount <= 0) return;
        // Draw over the sky before terrain. Invert the projection to place the quad in view space.
        Matrix4f inverse = new Matrix4f(event.getProjectionMatrix()).invert();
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
