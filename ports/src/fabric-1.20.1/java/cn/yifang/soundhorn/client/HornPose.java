
package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.io.IOException;
import java.util.Map;
import java.util.WeakHashMap;

public final class HornPose {
    private static final Map<LivingEntity, Playback> PLAYBACKS = new WeakHashMap<>();
    private static HornAnimation.Sequence firstPerson;
    private static HornAnimation.Sequence thirdPerson;
    private static LocalPlayer lastPlayer;
    private static int lastSlot = -1;
    private static boolean hadHorn;
    private static boolean hadSculk;
    private static boolean drawPending;
    private static int drawTicks = -1;
    private static final float DRAW_TO_RAISE = 0.12F;
    private static final float LOWER_TIME = 0.16F;
    // Grip point relative to the center of the baked OBJ, in model pixels.
    private static final Vector3f MODEL_GRIP = new Vector3f(0, -4.432F, 1.874F);
    private HornPose() {}

    static void register() {
        ResourceManagerHelper.get(PackType.CLIENT_RESOURCES).registerReloadListener(new SimpleSynchronousResourceReloadListener() {
            @Override public net.minecraft.resources.ResourceLocation getFabricId() { return SoundHorn.id("animations"); }

            @Override public void onResourceManagerReload(ResourceManager resources) {
                try {
                    var first = HornAnimation.load(resources, "first_person");
                    var third = HornAnimation.load(resources, "third_person");
                    firstPerson = first;
                    thirdPerson = third;
                } catch (IOException | RuntimeException error) {
                    LogUtils.getLogger().error("Could not load horn animations", error);
                }
            }
        });
        HornModel.register();
    }

    static void tick(Minecraft minecraft) {
        tickDraw(minecraft.player);
        RemoteChargeSound.tickPlayers(minecraft);
        if (minecraft.level == null) {
            PLAYBACKS.clear();
            return;
        }
        for (var player : minecraft.level.players()) {
            if (usingHorn(player)) PLAYBACKS.computeIfAbsent(player, key -> new Playback());
        }
        PLAYBACKS.entrySet().removeIf(entry -> {
            LivingEntity entity = entry.getKey();
            return entity.level() != minecraft.level || entity.isRemoved() || !entity.isAlive()
                    || !entity.getMainHandItem().is(SoundHorn.HORN.get()) || entry.getValue().tick(usingHorn(entity));
        });
    }

    private static void tickDraw(LocalPlayer player) {
        if (player == null || !player.isAlive()) {
            lastPlayer = null;
            drawPending = false;
            drawTicks = -1;
            return;
        }
        ItemStack held = player.getMainHandItem();
        int slot = player.getInventory().selected;
        boolean horn = held.is(SoundHorn.HORN.get());
        boolean sculk = horn && HornParts.isSculk(held);
        if (lastPlayer != player || !horn || !hadHorn || slot != lastSlot || sculk != hadSculk) {
            drawPending = horn && !usingHorn(player);
            drawTicks = -1;
            PLAYBACKS.remove(player);
        } else if (drawTicks >= 0 && (firstPerson == null || firstPerson.draw() == null
                || ++drawTicks >= Math.ceil(firstPerson.draw().duration() * 20))) {
            drawTicks = -1;
        }
        lastPlayer = player;
        lastSlot = slot;
        hadHorn = horn;
        hadSculk = sculk;
    }

    static void begin(LocalPlayer player) {
        if (player == lastPlayer && drawTicks >= 0 && firstPerson != null && firstPerson.draw() != null) {
            float time = (drawTicks + Minecraft.getInstance().getFrameTime()) / 20F;
            var playback = new Playback();
            var frame = sample(firstPerson.draw(), time, false);
            var ready = sample(firstPerson.raise(), 0, false).rotation();
            Vector3f rotation = frame.rotation();
            // Keep the current pose but take the short path into the raise animation.
            rotation.set(ready.x + Mth.wrapDegrees(rotation.x - ready.x),
                    ready.y + Mth.wrapDegrees(rotation.y - ready.y),
                    ready.z + Mth.wrapDegrees(rotation.z - ready.z));
            playback.drawPose = frame;
            PLAYBACKS.put(player, playback);
        }
        drawPending = false;
        drawTicks = -1;
    }

    static void cancel(LocalPlayer player) {
        Playback playback = PLAYBACKS.get(player);
        if (playback != null && !playback.releasing) playback.canceling = true;
    }

    static float drawProgress(LocalPlayer player, float partialTick) {
        if (player != lastPlayer || drawTicks < 0 || firstPerson == null || firstPerson.draw() == null
                || player.getInventory().selected != lastSlot || !player.getMainHandItem().is(SoundHorn.HORN.get())) return 0;
        return (drawTicks + partialTick) / (20F * firstPerson.draw().duration());
    }

    private static boolean usingHorn(LivingEntity entity) {
        return entity.isUsingItem() && entity.getUseItem().is(SoundHorn.HORN.get());
    }

    public static void poseArm(HumanoidModel<?> model, LivingEntity entity) {
        // Forge 1.20.1 selects the vanilla TOOT_HORN arm pose while the horn is in use.
        if (thirdPerson == null || !entity.getMainHandItem().is(SoundHorn.HORN.get()) || usingHorn(entity)) return;
        Vector3f rotation = sample(thirdPerson, entity, Minecraft.getInstance().getFrameTime(), true).rotation();
        boolean right = entity.getMainArm() == HumanoidArm.RIGHT;
        var arm = right ? model.rightArm : model.leftArm;
        int sign = right ? 1 : -1;
        arm.xRot = rotation.x * Mth.DEG_TO_RAD;
        arm.yRot = sign * rotation.y * Mth.DEG_TO_RAD;
        arm.zRot = sign * rotation.z * Mth.DEG_TO_RAD;
    }

    public static boolean applyHandTransform(PoseStack pose, LocalPlayer player, HumanoidArm arm, ItemStack item,
                                           float partialTick, float equipProgress, float swingProgress) {
        if (firstPerson == null || arm != player.getMainArm() || item != player.getMainHandItem()) return false;
        if (drawPending && firstPerson.draw() != null && !usingHorn(player)) {
            drawPending = false;
            drawTicks = 0;
        }
        if (drawTicks < 0 && !PLAYBACKS.containsKey(player)) return false;
        int sign = arm == HumanoidArm.RIGHT ? 1 : -1;
        float dip = drawTicks >= 0 ? 0 : 0.60F * equipProgress;
        pose.translate(sign * 0.56F, -0.52F - dip, -0.72F);
        return true;
    }

    private static HornAnimation.Pose sample(HornAnimation.Sequence sequence, LivingEntity entity,
                                             float partialTick, boolean arm) {
        Playback playback = PLAYBACKS.get(entity);
        if (playback == null) return sample(sequence.idle(), 0, arm);
        if (playback.releasing) {
            float elapsed = (playback.ticks + partialTick) / 20;
            var start = sampleHeld(sequence, playback, playback.heldTicks / 20F, arm);
            if (playback.canceling) {
                float fraction = Mth.clamp(elapsed / LOWER_TIME, 0, 1);
                return start.blend(sample(sequence.idle(), 0, arm), (float) Mth.smoothstep(fraction));
            }
            return start.blend(sample(sequence.release(), elapsed, arm), Mth.clamp(elapsed / 0.09F, 0, 1));
        }
        return sampleHeld(sequence, playback, (playback.ticks + partialTick) / 20, arm);
    }

    private static HornAnimation.Pose sampleHeld(HornAnimation.Sequence sequence, Playback playback, float time,
                                                boolean arm) {
        float raiseTime = sequence.raise().duration();
        if (sequence == firstPerson && playback.drawPose != null && time < DRAW_TO_RAISE) {
            float weight = (float) Mth.smoothstep(time / DRAW_TO_RAISE);
            return playback.drawPose.blend(sample(sequence.raise(), time, arm), weight);
        }
        if (time < raiseTime) return sample(sequence.raise(), time, arm);
        return sample(sequence.charge(), (time - raiseTime) % sequence.charge().duration(), arm);
    }

    private static HornAnimation.Pose sample(HornAnimation.Clip clip, float time, boolean arm) {
        return (arm ? clip.arm() : clip.horn()).sample(time);
    }

    private static final class Playback {
        private int ticks = -1;
        private int heldTicks;
        private boolean releasing;
        private boolean canceling;
        private HornAnimation.Pose drawPose;

        boolean tick(boolean held) {
            if (held == releasing) {
                heldTicks = Math.max(0, ticks + 1);
                ticks = -1;
                releasing = !held;
                if (held) canceling = false;
            }
            ticks++;
            float releaseTime = canceling ? LOWER_TIME : Math.max(firstPerson == null ? 0 : firstPerson.release().duration(),
                    thirdPerson == null ? 0 : thirdPerson.release().duration());
            return releasing && ticks >= Math.ceil(releaseTime * 20);
        }
    }

    public static boolean transformHeld(LivingEntity owner, ItemDisplayContext context, PoseStack pose, boolean left) {
        if (context.firstPerson() && firstPerson != null) {
            applyFirstPerson(owner, pose, left);
        } else if (thirdPerson != null && (context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND)) {
            applyThirdPerson(owner, pose, left);
        } else {
            return false;
        }
        return true;
    }

    private static void applyFirstPerson(LivingEntity owner, PoseStack pose, boolean left) {
        Minecraft mc = Minecraft.getInstance();
        float partialTick = mc.getFrameTime();
        var frame = owner == mc.player && drawTicks >= 0 && firstPerson.draw() != null
                ? sample(firstPerson.draw(), (drawTicks + partialTick) / 20F, false)
                : sample(firstPerson, owner, partialTick, false);
        Vector3f position = frame.position();
        int sign = left ? -1 : 1;
        // Place the authored camera-space motion around Minecraft's right-hand grip.
        pose.translate(sign * (-position.x - 12F) / 16, (position.y + 7.5F) / 16, (position.z + 2F) / 16);
        applyHorn(pose, frame, left, 0.52F);
    }

    private static void applyThirdPerson(LivingEntity owner, PoseStack pose, boolean left) {
        var frame = sample(thirdPerson, owner, Minecraft.getInstance().getFrameTime(), false);
        Vector3f position = frame.position();
        int sign = left ? -1 : 1;
        // Undo ItemInHandLayer's default orientation and move from the arm pivot to the authored grip.
        pose.translate(-sign / 16F, -0.125F, 0.625F);
        pose.mulPose(Axis.YP.rotationDegrees(-180));
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(sign * (position.x - 1) / 16, (9 - position.y) / 16, (position.z - 2.5F) / 16);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        applyHorn(pose, frame, left, 1.058F);
    }

    private static void applyHorn(PoseStack pose, HornAnimation.Pose frame, boolean left, float size) {
        Vector3f rotation = frame.rotation();
        int sign = left ? -1 : 1;
        pose.mulPose(new Quaternionf().rotationZYX(sign * rotation.z * Mth.DEG_TO_RAD,
                -sign * rotation.y * Mth.DEG_TO_RAD, -rotation.x * Mth.DEG_TO_RAD));
        Vector3f scale = frame.scale();
        pose.scale(size * scale.x, size * scale.y, size * scale.z);
        pose.translate(-MODEL_GRIP.x / 16, -MODEL_GRIP.y / 16, -MODEL_GRIP.z / 16);
    }
}

