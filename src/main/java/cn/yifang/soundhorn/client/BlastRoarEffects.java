package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.util.ArrayDeque;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class BlastRoarEffects {
    private static final int SEGMENTS = 40;
    private static final Vec3 X_AXIS = new Vec3(1, 0, 0);
    private static final Vec3 Y_AXIS = new Vec3(0, 1, 0);
    private static final double[] COS = new double[SEGMENTS + 1];
    private static final double[] SIN = new double[SEGMENTS + 1];
    private static final double[] RIPPLE_COS = new double[SEGMENTS + 1];
    private static final double[] RIPPLE_SIN = new double[SEGMENTS + 1];
    private static final RenderType SURFACE = RenderType.debugQuads();
    private static final ArrayDeque<Wave> WAVES = new ArrayDeque<>();
    private static ClientLevel level;
    private static long renderTime;
    private static long lastFrame;

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double angle = i * 2 * Math.PI / SEGMENTS;
            COS[i] = Math.cos(angle);
            SIN[i] = Math.sin(angle);
            double rippleAngle = i * Math.PI * 12 / SEGMENTS;
            RIPPLE_COS[i] = Math.cos(rippleAngle);
            RIPPLE_SIN[i] = Math.sin(rippleAngle);
        }
    }

    private record RingPlane(Vec3 side, Vec3 up) {
        static RingPlane facing(Vec3 normal) {
            Vec3 side = normal.cross(Math.abs(normal.y) > 0.9 ? X_AXIS : Y_AXIS).normalize();
            return new RingPlane(side, normal.cross(side));
        }
    }

    private record Wave(Vec3 origin, Vec3 path, Vec3 normal, Vec3 impact, float power, long start,
                        double length, double radius, AABB bounds, RingPlane beamPlane, RingPlane impactPlane) {}

    private BlastRoarEffects() {}

    public static void play(Vec3 origin, Vec3 end, Vec3 normal, float power, double radius) {
        ClientLevel current = Minecraft.getInstance().level;
        if (current == null) return;
        if (level != current) WAVES.clear();
        level = current;
        if (WAVES.isEmpty()) lastFrame = System.nanoTime();
        if (WAVES.size() >= 6) WAVES.removeFirst();
        Vec3 path = end.subtract(origin);
        WAVES.addLast(new Wave(origin, path, normal, end.add(normal.scale(0.8)), power, renderTime,
                path.length(), radius, new AABB(origin, end).inflate(radius * 1.2 + 2),
                RingPlane.facing(path.normalize()), RingPlane.facing(normal)));
    }

    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (mc.isPaused() || mc.screen != null || !HornClient.usingHorn(player)
                || event.getCamera().getEntity() != player
                || HornParts.module(player.getUseItem()) != HornParts.Module.BLAST_ROAR) return;
        double ticks = player.getTicksUsingItem() + event.getPartialTick();
        double gain = (0.12 + 0.58 * HornMath.charge((float) ticks))
                * (0.5 + 0.5 * HornMath.blastPower(HornClient.output(player.getUseItem(), (int) ticks)));
        gain *= mc.options.screenEffectScale().get();
        event.setRoll(event.getRoll() + (float) (Math.sin(ticks * 1.52) * gain));
        event.setPitch(event.getPitch() + (float) (Math.sin(ticks * 1.89) * gain * 0.5));
        event.setYaw(event.getYaw() + (float) (Math.cos(ticks * 1.71) * gain * 0.35));
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || WAVES.isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (level != mc.level) {
            WAVES.clear();
            level = null;
            return;
        }
        long frame = System.nanoTime();
        // Chunk rebuilds can delay the next frame. Keep the leading pulse and flash visible after a stall.
        renderTime += Math.min(frame - lastFrame, 50_000_000L);
        lastFrame = frame;
        long now = renderTime;
        WAVES.removeIf(wave -> now - wave.start > 1_350_000_000L);
        if (WAVES.isEmpty()) return;
        var buffers = mc.renderBuffers().bufferSource();
        var out = buffers.getBuffer(SURFACE);
        Matrix4f matrix = event.getPoseStack().last().pose();
        Vec3 camera = event.getCamera().getPosition();
        for (Wave wave : WAVES) {
            if (event.getFrustum() != null && !event.getFrustum().isVisible(wave.bounds)) continue;
            double age = (now - wave.start) / 1e9;
            double travel = 0.08 + wave.length / 530;
            for (int pulse = 0; pulse < 5; pulse++) {
                double progress = (age - pulse * 0.056) / travel;
                if (progress < 0 || progress > 1 || wave.length < 0.1) continue;
                Vec3 center = wave.origin.add(wave.path.scale(progress)).subtract(camera);
                double radius = 0.75 + progress * (3 + 8 * wave.power) + pulse * 0.25;
                ring(out, matrix, center, wave.beamPlane, radius, 0.45 + radius * 0.055, 0x8B2DF0, 100);
                ring(out, matrix, center, wave.beamPlane, radius, 0.12 + radius * 0.027, 0xF1D6FF, 235);
                ring(out, matrix, center, wave.beamPlane, radius * 0.72, 0.09, 0xBB74FF, 155,
                        radius * 0.08, age * 31 - pulse);
            }
            if (wave.normal.lengthSqr() == 0) continue;
            Vec3 center = wave.impact.subtract(camera);
            for (int echo = 0; echo < 3; echo++) {
                double t = (age - echo * 0.095) / 0.63;
                if (t < 0 || t >= 1) continue;
                double size = wave.radius * (0.06 + (1 - (1 - t) * (1 - t)) * (1.04 - echo * 0.18));
                int alpha = (int) ((1 - t) * (225 - 40 * echo));
                ring(out, matrix, center, wave.impactPlane, size, 0.35 + size * 0.045, 0x9B3DFF, alpha / 2);
                ring(out, matrix, center, wave.impactPlane, size, 0.12 + size * 0.015, 0xEDC3FF, alpha);
            }
            if (age < 0.27) {
                double fade = 1 - age / 0.27;
                double flash = (1.5 + 4.5 * wave.power) * (1 - fade * 0.5);
                ring(out, matrix, center, wave.impactPlane, flash, flash, 0xE6CBFF, (int) (220 * fade));
                ring(out, matrix, center.add(wave.normal.scale(flash * 0.9)), wave.impactPlane,
                        flash * 0.55, flash * 0.55, 0xFFFFFF, (int) (180 * fade));
            }
        }
        buffers.endBatch(SURFACE);
    }

    private static void ring(VertexConsumer out, Matrix4f matrix, Vec3 center, RingPlane plane,
                             double radius, double width, int color, int alpha) {
        ring(out, matrix, center, plane, radius, width, color, alpha, 0, 0);
    }

    private static void ring(VertexConsumer out, Matrix4f matrix, Vec3 center, RingPlane plane,
                             double radius, double width, int color, int alpha, double ripple, double phase) {
        Vec3 side = plane.side;
        Vec3 up = plane.up;
        double sinPhase = ripple == 0 ? 0 : Math.sin(phase);
        double cosPhase = ripple == 0 ? 0 : Math.cos(phase);
        double from = radius + ripple * sinPhase;
        for (int i = 0; i < SEGMENTS; i++) {
            double to = ripple == 0 ? radius
                    : radius + ripple * (sinPhase * RIPPLE_COS[i + 1] + cosPhase * RIPPLE_SIN[i + 1]);
            rimVertex(out, matrix, center, side, up, i, from + width, color, alpha);
            rimVertex(out, matrix, center, side, up, i + 1, to + width, color, alpha);
            rimVertex(out, matrix, center, side, up, i + 1, Math.max(0, to - width), color, alpha);
            rimVertex(out, matrix, center, side, up, i, Math.max(0, from - width), color, alpha);
            from = to;
        }
    }

    private static void rimVertex(VertexConsumer out, Matrix4f matrix, Vec3 center, Vec3 side, Vec3 up,
                                  int sample, double radius, int color, int alpha) {
        double c = COS[sample] * radius;
        double s = SIN[sample] * radius;
        out.vertex(matrix, (float) (center.x + side.x * c + up.x * s),
                        (float) (center.y + side.y * c + up.y * s), (float) (center.z + side.z * c + up.z * s))
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, alpha).endVertex();
    }
}
