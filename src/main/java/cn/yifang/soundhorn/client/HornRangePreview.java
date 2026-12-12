package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Local aiming guide. The server independently evaluates the same range on release. */
@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class HornRangePreview {
    private static final int ARC_STEPS = 24;
    private static final int RING_STEPS = 48;
    private static final double[] RING_COS = new double[RING_STEPS + 1];
    private static final double[] RING_SIN = new double[RING_STEPS + 1];
    private static final Vec3 X_AXIS = new Vec3(1, 0, 0);
    private static final Vec3 Y_AXIS = new Vec3(0, 1, 0);
    private static final Vec3 Z_AXIS = new Vec3(0, 0, 1);
    private static final RenderType SURFACE = RenderType.debugQuads();

    static {
        for (int sample = 0; sample <= RING_STEPS; sample++) {
            double angle = sample * Math.PI / ARC_STEPS;
            RING_COS[sample] = Math.cos(angle);
            RING_SIN[sample] = Math.sin(angle);
        }
    }

    private HornRangePreview() {}

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.options.hideGui || mc.screen != null || !HornClient.usingHorn(player)
                || event.getCamera().getEntity() != player) return;

        float partial = event.getPartialTick();
        int ticks = player.getTicksUsingItem();
        float charge = HornMath.charge(ticks + partial);
        HornParts.Module module = HornParts.module(player.getUseItem());
        if (module == HornParts.Module.REVERSE) return;
        boolean sculk = HornParts.isSculk(player.getUseItem());
        float volume = HornClient.output(player.getUseItem(), ticks);
        double range = HornMath.range(module, charge);
        Vec3 eye = player.getEyePosition(partial);
        Vec3 forward = player.getViewVector(partial);
        // Use yaw for the horizontal basis so the preview stays stable when aiming straight up or down.
        double yaw = Math.toRadians(player.getViewYRot(partial));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(forward);
        Vec3 camera = event.getCamera().getPosition();
        Vec3 base = eye.subtract(camera).subtract(up.scale(0.63));
        int color = switch (module) {
            case BASIC -> sculk ? HornMath.SCULK_COLOR : 0xFFB45F;
            case WHALE -> 0x69E7F6;
            case ELECTRIC -> 0xFFDF56;
            case BASS -> 0xFF5263;
            case GARDEN -> 0x8ADE61;
            case REVERSE -> 0xF586DA;
            case BLAST_ROAR -> 0xC18AFF;
        };
        int opacity = Math.round(125 + 115 * charge);
        var buffers = mc.renderBuffers().bufferSource();
        VertexConsumer vertices = buffers.getBuffer(SURFACE);
        Matrix4f pose = event.getPoseStack().last().pose();
        if (sculk && module == HornParts.Module.BASIC) {
            double radius = HornMath.sculkRadius(volume);
            Vec3 start = eye.subtract(camera).add(forward.scale(0.5));
            Vec3 end = eye.subtract(camera).add(forward.scale(HornMath.sculkLength(volume)));
            Vec3 previous = end.add(right.scale(radius));
            for (int step = 1; step <= ARC_STEPS; step++) {
                Vec3 offset = circlePoint(Vec3.ZERO, right, up, radius, step * 2);
                Vec3 next = end.add(offset);
                stripe(vertices, pose, previous, next, right, up, 0.03, color, opacity);
                if (step % (ARC_STEPS / 4) == 0) {
                    stripe(vertices, pose, start.add(offset), next, right, forward, 0.02, color, opacity / 2);
                }
                previous = next;
            }
        } else if (module == HornParts.Module.GARDEN) {
            double radius = HornMath.gardenRadius(volume, sculk);
            Vec3 center = player.getPosition(partial).subtract(camera).add(0, 0.055, 0);
            Vec3 previous = center.add(radius, 0, 0);
            for (int step = 1; step <= RING_STEPS; step++) {
                Vec3 tip = center.add(radius * RING_COS[step], 0, radius * RING_SIN[step]);
                stripe(vertices, pose, previous, tip, X_AXIS, Z_AXIS, 0.035, color, opacity);
                previous = tip;
            }
        } else if (module == HornParts.Module.BLAST_ROAR) {
            double radius = HornMath.blastCraterRadius(volume, sculk);
            Vec3 end = eye.add(forward.scale(HornMath.blastLength(volume, sculk)));
            var hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Vec3 normal = Vec3.atLowerCornerOf(HornMath.blastCraterFace(forward, hit.getDirection()).getNormal());
                Vec3 axis = Math.abs(normal.y) > 0.5 ? X_AXIS : Y_AXIS;
                Vec3 side = normal.cross(axis).normalize();
                Vec3 vertical = normal.cross(side);
                Vec3 center = hit.getLocation().subtract(camera).add(normal.scale(0.075));
                Vec3 previous = center.add(side.scale(radius));
                for (int step = 1; step <= RING_STEPS; step++) {
                    Vec3 next = circlePoint(center, side, vertical, radius, step);
                    stripe(vertices, pose, previous, next, side, vertical, 0.075, color, opacity);
                    previous = next;
                }
            }
        } else if (module == HornParts.Module.ELECTRIC) {
            double reach = reach(player, eye, forward, range);
            drawBeam(vertices, pose, base, forward, right, reach, color, opacity);
        } else {
            double halfAngle = HornMath.halfAngle(module, charge);
            drawFan(vertices, pose, player, eye, base, forward, right, halfAngle, range, color, opacity);
        }
        buffers.endBatch(SURFACE);
    }

    private static Vec3 circlePoint(Vec3 center, Vec3 side, Vec3 up, double radius, int sample) {
        double across = radius * RING_COS[sample];
        double vertical = radius * RING_SIN[sample];
        return center.add(side.x * across + up.x * vertical, side.y * across + up.y * vertical,
                side.z * across + up.z * vertical);
    }

    private static void drawFan(VertexConsumer out, Matrix4f pose, LocalPlayer player, Vec3 eye, Vec3 base,
                                Vec3 forward, Vec3 right, double halfAngle, double range, int color, int alpha) {
        Vec3 previous = null;
        Vec3 start = base.add(forward.scale(0.45));
        for (int step = 0; step <= ARC_STEPS; step++) {
            double angle = halfAngle * (2.0 * step / ARC_STEPS - 1);
            Vec3 ray = forward.scale(Math.cos(angle)).add(right.scale(Math.sin(angle)));
            Vec3 tip = base.add(ray.scale(reach(player, eye, ray, range)));
            if (previous != null) {
                quad(out, pose, start, previous, tip, start, color, alpha / 9);
                stripe(out, pose, previous, tip, right, forward, 0.035, color, alpha);
            }
            if (step == 0 || step == ARC_STEPS) {
                stripe(out, pose, start, tip, right, forward, 0.032, color, alpha);
            }
            previous = tip;
        }
    }

    private static void drawBeam(VertexConsumer out, Matrix4f pose, Vec3 base, Vec3 forward, Vec3 right,
                                 double range, int color, int alpha) {
        if (range <= 0.45) return;
        Vec3 start = base.add(forward.scale(0.45));
        Vec3 end = base.add(forward.scale(range));
        Vec3 side = right.scale(0.28);
        quad(out, pose, start.add(side), start.subtract(side), end.subtract(side), end.add(side), color, alpha / 9);
        stripe(out, pose, start.add(side), end.add(side), right, forward, 0.028, color, alpha);
        stripe(out, pose, start.subtract(side), end.subtract(side), right, forward, 0.028, color, alpha);
        stripe(out, pose, end.subtract(side), end.add(side), right, forward, 0.055, color, alpha);
    }

    private static double reach(LocalPlayer player, Vec3 eye, Vec3 direction, double range) {
        Vec3 end = eye.add(direction.scale(range));
        var hit = player.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return Math.max(0, eye.distanceTo(hit.getLocation()) - 0.025);
    }

    private static void stripe(VertexConsumer out, Matrix4f pose, Vec3 start, Vec3 end, Vec3 right, Vec3 forward,
                               double width, int color, int alpha) {
        Vec3 along = end.subtract(start);
        double across = along.dot(forward);
        double ahead = along.dot(right);
        Vec3 side = new Vec3(right.x * across - forward.x * ahead, right.y * across - forward.y * ahead,
                right.z * across - forward.z * ahead).normalize().scale(width);
        vertex(out, pose, start.x + side.x, start.y + side.y, start.z + side.z, color, alpha);
        vertex(out, pose, start.x - side.x, start.y - side.y, start.z - side.z, color, alpha);
        vertex(out, pose, end.x - side.x, end.y - side.y, end.z - side.z, color, alpha);
        vertex(out, pose, end.x + side.x, end.y + side.y, end.z + side.z, color, alpha);
    }

    private static void quad(VertexConsumer out, Matrix4f pose, Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int alpha) {
        vertex(out, pose, a, color, alpha);
        vertex(out, pose, b, color, alpha);
        vertex(out, pose, c, color, alpha);
        vertex(out, pose, d, color, alpha);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, Vec3 point, int color, int alpha) {
        vertex(out, pose, point.x, point.y, point.z, color, alpha);
    }

    private static void vertex(VertexConsumer out, Matrix4f pose, double x, double y, double z, int color, int alpha) {
        out.vertex(pose, (float) x, (float) y, (float) z)
                .color((color >> 16) & 255, (color >> 8) & 255, color & 255, alpha).endVertex();
    }
}
