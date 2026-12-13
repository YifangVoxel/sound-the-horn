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
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ComputeFovModifierEvent;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.MovementInputUpdateEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RegisterItemDecorationsEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.client.gui.overlay.VanillaGuiOverlay;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class HornClient {
    private static boolean charging;
    private static boolean waitForRelease;
    private static boolean suppressAttack;
    private static long session;
    private static SoundInstance chargeSound;
    private static final KeyMapping MUTE = new KeyMapping("key.soundhorn.mute",
            org.lwjgl.glfw.GLFW.GLFW_KEY_M, "key.categories.soundhorn");

    private HornClient() {}

    @Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
            event.enqueueWork(() -> {
                net.minecraft.client.gui.screens.MenuScreens.register(SoundHorn.MENU.get(), HornScreen::new);
                net.minecraft.client.renderer.item.ItemProperties.register(SoundHorn.HORN.get(), SoundHorn.id("sculk"),
                        (stack, level, entity, seed) -> HornParts.isSculk(stack) ? 1 : 0);
            });
        }

        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) { event.register(MUTE); }

        @SubscribeEvent public static void overlays(RegisterGuiOverlaysEvent event) {
            event.registerAbove(VanillaGuiOverlay.CROSSHAIR.id(), "charge",
                    (gui, graphics, partial, width, height) -> draw(graphics, width, height));
        }

        @SubscribeEvent public static void itemDecorations(RegisterItemDecorationsEvent event) {
            event.register(SoundHorn.HORN.get(), (graphics, font, stack, x, y) -> {
                Minecraft mc = Minecraft.getInstance();
                if (mc.level == null) return false;
                float progress = HornItem.cooldownProgress(stack, mc.level, mc.getFrameTime());
                if (progress <= 0) return false;
                int top = y + Mth.floor(16 * (1 - progress));
                int bottom = top + Mth.ceil(16 * progress);
                graphics.fill(RenderType.guiOverlay(), x, top, x + 16, bottom, 0x7FFFFFFF);
                return true;
            });
        }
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

    @SubscribeEvent public static void release(LivingEntityUseItemEvent.Stop event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getEntity() != mc.player || !event.getItem().is(SoundHorn.HORN.get())) return;
        if (charging && mc.screen == null && mc.isWindowActive()
                && mc.player.getMainHandItem() == event.getItem()) {
            ClientTapeTransfer.importLocal(RecordedTapeItem.id(HornParts.get(event.getItem(), HornParts.TAPE_SLOT)));
            HornNetwork.release(session, usesMicrophone() ? Math.round(MicInput.volume() * 1000) : -1);
            reset();
        } else {
            abort(mc);
        }
    }

    @SubscribeEvent public static void chargeFov(ComputeFovModifierEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!charging || event.getPlayer() != mc.player || !mc.options.getCameraType().isFirstPerson()
                || !usingHorn(mc.player) || mc.player.getUseItem() != mc.player.getMainHandItem()) return;
        float progress = HornMath.unit(mc.player.getTicksUsingItem() / (float) HornMath.FOCUS_TICKS);
        float strength = mc.options.fovEffectScale().get().floatValue();
        event.setNewFovModifier(event.getNewFovModifier() * (1F - 0.15F * progress * progress * strength));
    }

    @SubscribeEvent public static void drawCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.screen != null || !mc.options.getCameraType().isFirstPerson()
                || event.getCamera().getEntity() != player) return;
        float progress = HornPose.drawProgress(player, (float) event.getPartialTick());
        if (progress <= 0 || progress >= 1) return;
        float lift = pulse(progress, 0, 0.36F);
        float catchBounce = pulse(progress, 0.62F, 0.87F);
        float side = player.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        float strength = mc.options.screenEffectScale().get().floatValue();
        event.setPitch(event.getPitch() + (-0.8F * lift + 0.55F * catchBounce) * strength);
        event.setRoll(event.getRoll() + side * (0.45F * lift - 0.60F * catchBounce) * strength);
    }

    private static float pulse(float progress, float start, float end) {
        float fraction = HornMath.unit((progress - start) / (end - start));
        float sine = Mth.sin(Mth.PI * fraction);
        return sine * sine;
    }

    @SubscribeEvent public static void movement(MovementInputUpdateEvent event) {
        if (event.getEntity() instanceof LocalPlayer player && usingHorn(player) && !player.isPassenger()) {
            // Vanilla multiplies input by 0.2 after this event.
            event.getInput().leftImpulse *= 4F;
            event.getInput().forwardImpulse *= 4F;
        }
    }

    @SubscribeEvent public static void input(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.isAttack() && suppressAttack && mc.options.keyAttack.isDown()) {
            event.setCanceled(true);
            event.setSwingHand(false);
            return;
        }
        LocalPlayer player = mc.player;
        if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || player == null
                || !player.getMainHandItem().is(SoundHorn.HORN.get())) return;
        if (!waitForRelease) {
            if (!mc.options.keyShift.isDown() || player.isSpectator() || player.isUsingItem()) return;
            waitForRelease = true;
            HornNetwork.openMenu(player.getInventory().selected);
        }
        event.setCanceled(true);
        event.setSwingHand(false);
    }

    @SubscribeEvent public static void opening(ScreenEvent.Opening event) {
        if (charging) abort(Minecraft.getInstance());
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) HornPose.tick(Minecraft.getInstance());
        if (event.phase != TickEvent.Phase.START) return;
        Minecraft mc = Minecraft.getInstance();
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

    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) {
        MicInput.stop();
        stopChargeSound();
        BlastAtmosphere.clear();
        charging = false;
        waitForRelease = false;
        suppressAttack = false;
    }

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
