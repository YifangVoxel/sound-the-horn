package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornEnchantments;
import cn.yifang.soundhorn.HornItem;
import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornNetwork;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.RecordedTapeItem;
import cn.yifang.soundhorn.HornSounds;
import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public final class HornClient {
    private static boolean charging;
    private static boolean waitForRelease;
    private static boolean suppressAttack;
    private static boolean serverAllowsMicrophone = true;
    private static float serverMicrophoneCap = 1F;
    private static long session;
    private static SoundInstance chargeSound;
    private static final KeyMapping MUTE = new KeyMapping("key.soundhorn.mute",
            org.lwjgl.glfw.GLFW.GLFW_KEY_M, "key.categories.soundhorn");

    public static void register(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event) -> event.register(SoundHorn.MENU.get(), HornScreen::new));
        bus.addListener((RegisterKeyMappingsEvent event) -> event.register(MUTE));
        bus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
                (net.minecraft.server.packs.resources.ResourceManagerReloadListener) HornPose::reload));
        bus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            cn.yifang.soundhorn.client.mixin.ItemPropertiesAccessor.soundhorn$register(SoundHorn.HORN.get(),
                    SoundHorn.id("sculk"), (stack, level, entity, seed) -> HornParts.isSculk(stack) ? 1 : 0);
            HornNetwork.registerClient();
        }));
        var events = NeoForge.EVENT_BUS;
        events.addListener((ClientTickEvent.Pre event) -> tick(Minecraft.getInstance()));
        events.addListener((ClientTickEvent.Post event) -> {
            var client = Minecraft.getInstance();
            HornPose.tick(client);
            BlastAtmosphere.tick(client);
        });
        events.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> disconnect());
        events.addListener((RenderGuiEvent.Post event) -> {
            var gui = event.getGuiGraphics();
            draw(gui, gui.guiWidth(), gui.guiHeight());
        });
        events.addListener(HornClient::renderLevel);
    }

    private static void renderLevel(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (stage != RenderLevelStageEvent.Stage.AFTER_SKY && stage != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var frame = new HornRenderFrame(event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(true),
                event.getPoseStack().last().pose(), event.getProjectionMatrix(), event.getFrustum());
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) BlastAtmosphere.tintSky(frame);
        else {
            BlastRoarEffects.render(frame);
            HornRangePreview.render(frame);
        }
    }

    public static void drawCooldown(GuiGraphics graphics, ItemStack stack, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !stack.is(SoundHorn.HORN.get())) return;
        float progress = HornItem.cooldownProgress(stack, mc.level, mc.getTimer().getGameTimeDeltaPartialTick(true));
        if (progress <= 0) return;
        int top = y + Mth.floor(16 * (1 - progress));
        int bottom = top + Mth.ceil(16 * progress);
        graphics.fill(RenderType.guiOverlay(), x, top, x + 16, bottom, 0x7FFFFFFF);
    }

    public static void begin() {
        charging = true;
        HornNetwork.begin(++session);
        var mc = Minecraft.getInstance();
        HornPose.begin(mc.player);
        var sound = HornSounds.charge(HornParts.tape(mc.player.getUseItem()));
        if (sound != null) {
            chargeSound = new SimpleSoundInstance(sound.getLocation(), SoundSource.PLAYERS, MicInput.playbackVolume,
                    1F, SoundInstance.createUnseededRandom(), false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
            mc.getSoundManager().play(chargeSound);
        }
        if (usesMicrophone() && !MicInput.muted) MicInput.start();
    }

    public static void release(ItemStack item) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !item.is(SoundHorn.HORN.get())) return;
        if (charging && mc.screen == null && mc.isWindowActive()
                && mc.player.getMainHandItem() == item) {
            ClientTapeTransfer.importLocal(RecordedTapeItem.id(HornParts.get(item, HornParts.TAPE_SLOT)));
            HornNetwork.release(session, usesMicrophone() ? Math.round(MicInput.volume() * 1000) : -1);
            reset();
        } else {
            abort(mc);
        }
    }

    public static float chargeFov(LocalPlayer player, float fov) {
        Minecraft mc = Minecraft.getInstance();
        if (!charging || player != mc.player || !mc.options.getCameraType().isFirstPerson()
                || !usingHorn(mc.player) || mc.player.getUseItem() != mc.player.getMainHandItem()) return fov;
        float progress = HornMath.unit(mc.player.getTicksUsingItem() / (float) HornMath.FOCUS_TICKS);
        float strength = mc.options.fovEffectScale().get().floatValue();
        return fov * (1F - 0.15F * progress * progress * strength);
    }

    public static void drawCamera(net.minecraft.client.Camera camera, float partialTick, org.joml.Vector3f angles) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || !mc.options.getCameraType().isFirstPerson()
                || camera.getEntity() != player) return;
        float progress = HornPose.drawProgress(player, partialTick);
        if (progress <= 0 || progress >= 1) return;
        float lift = pulse(progress, 0, 0.36F);
        float catchBounce = pulse(progress, 0.62F, 0.87F);
        float side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        float strength = mc.options.screenEffectScale().get().floatValue();
        angles.x += (-0.8F * lift + 0.55F * catchBounce) * strength;
        angles.z += side * (0.45F * lift - 0.60F * catchBounce) * strength;
    }

    private static float pulse(float progress, float start, float end) {
        float fraction = HornMath.unit((progress - start) / (end - start));
        float sine = Mth.sin(Mth.PI * fraction);
        return sine * sine;
    }

    public static void movement(LocalPlayer player) {
        if (usingHorn(player) && !player.isPassenger()) {
            player.input.leftImpulse *= 4F;
            player.input.forwardImpulse *= 4F;
        }
    }

    public static boolean onAttack(Minecraft mc) {
        return suppressAttack && mc.options.keyAttack.isDown();
    }

    public static boolean onUse(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || !player.getMainHandItem().is(SoundHorn.HORN.get())) return false;
        if (!waitForRelease) {
            if (!mc.options.keyShift.isDown() || player.isSpectator() || player.isUsingItem()) return false;
            waitForRelease = true;
            HornNetwork.openMenu(player.getInventory().selected);
        }
        return true;
    }

    public static void opening() {
        if (charging) abort(Minecraft.getInstance());
    }

    private static void tick(Minecraft mc) {
        while (MUTE.consumeClick()) {
            if (mc.player == null || mc.screen != null) continue;
            MicInput.muted = !MicInput.muted;
            if (charging && usesMicrophone()) {
                if (MicInput.muted) MicInput.stop();
                else MicInput.start();
            }
            mc.player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                    MicInput.muted ? "mic.soundhorn.muted" : "mic.soundhorn.unmuted"), true);
        }
        if (!mc.options.keyUse.isDown()) waitForRelease = false;
        if (!mc.options.keyAttack.isDown()) suppressAttack = false;
        if (charging && (mc.player == null || !usingHorn(mc.player) || mc.player.getUseItem() != mc.player.getMainHandItem()
                || !mc.player.isAlive() || mc.screen != null || !mc.isWindowActive())) {
            abort(mc);
        } else if (charging && mc.options.keyAttack.consumeClick()) {
            // Vanilla drains attack clicks while using an item, before posting any attack event.
            while (mc.options.keyAttack.consumeClick()) {}
            suppressAttack = mc.options.keyAttack.isDown();
            abort(mc);
        }
    }

    private static void disconnect() {
        MicInput.stop();
        stopChargeSound();
        BlastAtmosphere.clear();
        charging = false;
        waitForRelease = false;
        suppressAttack = false;
        setInputPolicy(true, 1F);
    }

    public static void setInputPolicy(boolean allowed, float cap) {
        serverAllowsMicrophone = allowed;
        serverMicrophoneCap = Mth.clamp(cap, 0F, 1F);
    }

    public static boolean allowsMicrophone() { return serverAllowsMicrophone; }
    public static float microphoneOutput(float input) { return Math.min(input, serverMicrophoneCap); }

    static boolean usingHorn(LocalPlayer player) {
        return player != null && player.isUsingItem() && player.getUseItem().is(SoundHorn.HORN.get());
    }

    static float output(ItemStack horn, int ticks) {
        return usesMicrophone() ? HornEnchantments.output(horn, SoundHorn.microphoneOutput(MicInput.volume()))
                : HornEnchantments.automaticOutput(horn, ticks);
    }

    private static boolean usesMicrophone() {
        return MicInput.enabled && SoundHorn.allowsMicrophone();
    }

    private static void abort(Minecraft mc) {
        if (charging && mc.getConnection() != null) HornNetwork.cancel(session);
        if (usingHorn(mc.player)) {
            HornPose.cancel(mc.player);
            mc.player.stopUsingItem();
        }
        reset();
    }

    private static void reset() {
        if (charging) MicInput.stop();
        stopChargeSound();
        charging = false;
        waitForRelease = true;
    }

    private static void stopChargeSound() {
        if (chargeSound != null) {
            Minecraft.getInstance().getSoundManager().stop(chargeSound);
            chargeSound = null;
        }
    }

    private static void drawCancelHint(GuiGraphics graphics, int centerX, int y) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.keyAttack.isUnbound()) return;
        Component key = mc.options.keyAttack.getTranslatedKeyMessage().copy().withStyle(style -> style.withColor(0xF5D9A3));
        Component hint = Component.translatable("message.soundhorn.cancel_charge", key);
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(centerX, y, 0);
        pose.scale(0.60F, 0.60F, 1F);
        graphics.drawCenteredString(mc.font, hint, 0, 0, 0xFFFFFF);
        pose.popPose();
    }

    private static void draw(GuiGraphics gui, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || !charging || !usingHorn(mc.player)) return;
        int ticks = mc.player.getTicksUsingItem();
        boolean microphone = usesMicrophone();
        float volume = output(mc.player.getUseItem(), ticks);
        int x = width / 2 - 22;
        int y = height / 2 + 11;
        int iconColor = microphone && (MicInput.failed() || MicInput.muted) ? 0xD9FF9A83
                : ticks < (microphone ? HornMath.FULL_TICKS : HornMath.AUTO_FULL_TICKS) ? 0xBCD9E0EF : 0xE6F5D9A3;
        gui.fill(x - 9, y + 1, x - 7, y + 4, iconColor);
        gui.fill(x - 7, y, x - 6, y + 5, iconColor);
        gui.fill(x - 6, y - 1, x - 4, y + 6, iconColor);
        gui.fill(x, y, x + 44, y + 5, 0x88545A6A);
        gui.fill(x + 1, y + 1, x + 43, y + 4, 0x80212631);
        int fill = Math.round(volume * 42);
        for (int column = 0; column < fill; column++) {
            float t = column / 41F;
            int red = Math.round(178 + 68 * t);
            int green = Math.round(202 - 54 * t);
            int blue = Math.round(255 - 49 * t);
            gui.fill(x + 1 + column, y + 1, x + 2 + column, y + 4,
                    0xB8000000 | red << 16 | green << 8 | blue);
        }
        var horn = mc.player.getUseItem();
        float volumeLimit = HornMath.volumeLimit(HornParts.module(horn), HornParts.isSculk(horn));
        if (volumeLimit > 1F) {
            int limit = x + 1 + Math.round(42 / volumeLimit);
            gui.fill(limit, y + 1, limit + 1, y + 4, 0xE054E8D2);
        }
        drawCancelHint(gui, x + 22, y + 6);
    }
}
