package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornSounds;
import cn.yifang.soundhorn.RecordedTapeItem;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.ForgeHooksClient;
import net.minecraftforge.client.event.sound.PlayStreamingSourceEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import java.util.concurrent.CompletableFuture;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class HornClientSmoke {
    private static boolean started;
    private static int skyFrames;
    private static final Set<String> STREAMED = ConcurrentHashMap.newKeySet();
    private static volatile SoundInstance launchedSound;

    @SubscribeEvent public static void stream(PlayStreamingSourceEvent event) {
        if (Boolean.getBoolean("soundhorn.smokeTest")
                && event.getSound().getLocation().getNamespace().equals(SoundHorn.ID)) {
            var sound = event.getSound();
            String path = sound.getLocation().getPath();
            if (path.equals("electric.wolf") && !sound.getSound().getPath().equals(SoundHorn.id("sounds/wolf.ogg"))) {
                path = "unexpected.wolf";
            }
            STREAMED.add(path + ":" + sound.getSource());
            if (path.equals("reverse.no_such") && sound.getSource() == net.minecraft.sounds.SoundSource.PLAYERS) {
                launchedSound = sound;
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("soundhorn.smokeTest")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.getSingleplayerServer() == null) return;
        if (Boolean.getBoolean("soundhorn.skySmoke")) {
            mc.options.pauseOnLostFocus = false;
            if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
            if (mc.screen != null) return;
            int frame = ++skyFrames;
            if (frame == 1) {
                var server = mc.getSingleplayerServer();
                server.execute(() -> {
                    var world = server.overworld();
                    world.setDayTime(6000);
                    world.getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                            new net.minecraft.world.phys.AABB(-64, -64, -64, 64, 30, 64))
                            .forEach(net.minecraft.world.entity.Entity::discard);
                });
            }
            if (frame == 25 || frame == 48 || frame == 86) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "blast-sky-" + frame + ".png",
                        mc.getMainRenderTarget(), message -> LogUtils.getLogger().info("{}", message.getString()));
            }
            if (frame == 26) BlastAtmosphere.update(mc.level.dimension(), true);
            if (frame == 49) BlastAtmosphere.update(mc.level.dimension(), false);
            if (frame == 88) mc.stop();
            return;
        }
        if (run == null && !started) {
            started = true;
            run = new Run(mc);
        }
        if (run == null) return;
        try {
            run.tick();
        } catch (RuntimeException error) {
            LogUtils.getLogger().error("SOUNDHORN_SMOKE_FAILED", error);
            run.stop();
        }
    }

    private static volatile Run run;

    private static final class Run {
        private final Minecraft mc;
        private final IntegratedServer server;
        private final CompletableFuture<Void> prepared;
        private final boolean configuredMic = MicInput.enabled;
        private final float configuredDistance = MicInput.soundDistanceScale;
        private final int configuredDevice = MicInput.device;
        private final net.minecraft.client.CameraType camera = Minecraft.getInstance().options.getCameraType();
        private int ticks;
        private Zombie target;
        private CompletableFuture<Result> result;
        private boolean microphone;
        private float voice;
        private volatile boolean tone;
        private int step;
        private UUID recording;
        private Vec3 launchStart;

        Run(Minecraft mc) {
            this.mc = mc;
            server = mc.getSingleplayerServer();
            prepared = server.submit(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                player.setGameMode(GameType.SURVIVAL);
                player.setHealth(player.getMaxHealth());
                player.getMainHandItem().removeTagKey("HornCooldownEnd");
                player.serverLevel().setDayTime(18000);
                player.serverLevel().getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false, server);
                player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                        new net.minecraft.world.phys.AABB(-16, -64, -16, 16, -45, 16))
                        .forEach(net.minecraft.world.entity.Entity::discard);
                player.teleportTo(player.serverLevel(), 0.5, -60, 0.5, 0, 0);
                setSculkTestWall(player, net.minecraft.world.level.block.Blocks.AIR);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(SoundHorn.HORN.get()));
                player.getInventory().setItem(1, new ItemStack(net.minecraft.world.item.Items.WOODEN_SWORD));
                target = EntityType.ZOMBIE.create(player.serverLevel());
                if (target == null) throw new IllegalStateException("Missing target");
                target.setBaby(false);
                target.removeAllGoals(goal -> true);
                target.targetSelector.removeAllGoals(goal -> true);
                target.setPersistenceRequired();
                target.moveTo(0.5, -60, 3.5, 0, 0);
                player.serverLevel().addFreshEntity(target);
            });
            MicInput.enabled = false;
        }

        void tick() {
            if (++ticks > 500) throw new IllegalStateException("Timed out at step " + step);
            if (step == 0 && prepared.isDone() && mc.screen == null && mc.player.getMainHandItem().is(SoundHorn.HORN.get())) {
                prepared.join();
                checkVolumeRange();
                CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(), true, mc.level.registryAccess());
                ItemStack sculk = CreativeModeTabs.allTabs().stream().flatMap(tab -> tab.getDisplayItems().stream())
                        .filter(stack -> stack.is(SoundHorn.HORN.get()) && HornParts.isSculk(stack))
                        .findFirst().orElseThrow(() -> new IllegalStateException("Missing creative sculk horn"));
                checkHornModel(mc.player.getMainHandItem(), "horn_model");
                checkHornModel(sculk, "horn_sculk_model");
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_MODELS_OK");
                Vec3 eye = mc.player.getEyePosition();
                BlastRoarEffects.play(eye.add(0, 0, 1), eye.add(0, 0, 24), new Vec3(0, 0, -1), 0.8F, 55.2);
                mc.player.getInventory().selected = 1;
                step = 22;
                ticks = 0;
            } else if (step == 22 && ticks == 12) {
                mc.player.getInventory().selected = 0;
                step = 23;
                ticks = 0;
            } else if (step == 23 && (ticks == 5 || ticks == 8 || ticks == 10 || ticks == 12 || ticks == 15 || ticks == 19)) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "horn-draw-" + ticks + ".png",
                        mc.getMainRenderTarget(), message -> LogUtils.getLogger().info("{}", message.getString()));
            } else if (step == 23 && ticks == 20) {
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                require(HornClient.usingHorn(mc.player), "The horn should charge after drawing");
                step = 24;
                ticks = 0;
            } else if (step == 24 && ticks == 14) {
                net.minecraft.client.KeyMapping.click(mc.options.keyAttack.getKey());
            } else if (step == 24 && ticks == 23) {
                require(!HornClient.usingHorn(mc.player) && mc.options.keyUse.isDown(),
                        "A single attack click must cancel and keep the horn idle until use is released");
                result = server.submit(() -> {
                    var player = server.getPlayerList().getPlayers().get(0);
                    require(!player.isUsingItem(), "The server must stop charging after the cancel packet");
                    require(cn.yifang.soundhorn.HornItem.cooldownRemaining(player.getMainHandItem(), player.level()) == 0,
                            "Canceling must not trigger cooldown");
                    return new Result(target.getHealth(), player.getMainHandItem().getDamageValue(), target.getZ());
                });
                mc.options.keyUse.setDown(false);
                step = 25;
                ticks = 0;
            } else if (step == 25 && result.isDone() && ticks >= 2) {
                Result canceled = result.join();
                require(canceled.health == 20 && canceled.damage == 0, "Canceling must not fire: " + canceled);
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_ATTACK_CANCEL_OK");
                result = null;
                begin();
            } else if (step == 1 && microphone && tone && ticks >= 13 && MicInput.volume() > 0.6F) {
                voice = MicInput.volume();
                tone = false;
            } else if (step == 1 && ticks >= 85) {
                require(HornClient.usingHorn(mc.player) && mc.player.getTicksUsingItem() > 60,
                        "The client should remain in the same charge after three seconds");
                if (microphone) {
                    require(voice > 0.6F && voice < 0.98F, "Sustained signal should land below full: " + voice);
                    require(HornClient.output(mc.player.getUseItem(), mc.player.getTicksUsingItem()) < 0.05F
                                    && MicInput.volume() < 0.05F,
                            "The meter should return to silence before release");
                }
                voice = MicInput.volume();
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
                require(!HornClient.usingHorn(mc.player), "Releasing the button should end the charge immediately");
                step = 2;
                ticks = 0;
            } else if (step == 1 && !microphone && ticks == 36) {
                server.execute(() -> target.setInvisible(true));
                mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
            } else if (step == 1 && !microphone && ticks == 62) {
                mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                server.execute(() -> target.setInvisible(false));
            } else if (step == 1 && !microphone && (ticks == 6 || ticks == 32 || ticks == 44 || ticks == 78)) {
                String name = switch (ticks) {
                    case 6 -> "horn-short-charge.png";
                    case 32 -> "horn-full-charge.png";
                    case 44 -> "horn-third-person-charge.png";
                    default -> "horn-held-charge.png";
                };
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, name, mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
            } else if (step == 2 && !microphone && ticks == 9) {
                require(HornPose.INSTANCE.getArmPose(mc.player, InteractionHand.MAIN_HAND, mc.player.getMainHandItem()) != null,
                        "The horn should use the authored idle arm after release");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "horn-resting.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
            } else if (step == 2 && ticks > 8 && result == null) {
                result = server.submit(() -> {
                    var player = server.getPlayerList().getPlayers().get(0);
                    return new Result(target.getHealth(), player.getMainHandItem().getDamageValue(), target.getZ());
                });
            } else if (step == 2 && result != null && result.isDone()) {
                Result observed = result.join();
                require(observed.damage == (microphone ? 3 : 1), "Durability " + observed);
                if (microphone) {
                    require(observed.health > 11F && observed.health < 11.5F,
                            "The microphone shot should use quiet release power: " + observed);
                } else {
                    require(observed.health < 12, "Damage " + observed);
                }
                require(observed.z > 3.7, "Knockback " + observed);
                if (microphone) {
                    require(STREAMED.containsAll(Set.of("electric.wolf:MASTER", "electric.wolf:PLAYERS")),
                            "The menu preview and fired horn should stream the replacement wolf sound: " + STREAMED);
                    LogUtils.getLogger().info("SOUNDHORN_SMOKE_MIC_OK {} volume={}", observed, voice);
                    LogUtils.getLogger().info("SOUNDHORN_SMOKE_AUDIO_OK {}", STREAMED);
                    mc.options.keyShift.setDown(true);
                    mc.options.keyUse.setDown(true);
                    try {
                        var click = ForgeHooksClient.onClickInput(1, mc.options.keyUse, InteractionHand.MAIN_HAND);
                        require(click.isCanceled(), "Sneak-use should open the menu through the horn input handler");
                    } finally {
                        mc.options.keyUse.setDown(false);
                        mc.options.keyShift.setDown(false);
                    }
                    ticks = 0;
                    step = 13;
                } else {
                    LogUtils.getLogger().info("SOUNDHORN_SMOKE_KEYS_OK {}", observed);
                    preparedSecondShot();
                }
            } else if (step == 3 && mc.screen instanceof HornScreen screen
                    && ticks >= 5
                    && screen.getMenu().getSlot(HornParts.TAPE_SLOT).getItem().is(ForgeRegistries.ITEMS.getValue(SoundHorn.id("wolf_tape")))) {
                require(screen.getTitle().getString().equals("铜喇叭 · 回声"), "Menu should use the renamed horn's title");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "copper-menu.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
                press(screen, "screen.soundhorn.preview");
                ticks = 0;
                step = 11;
            } else if (step == 11 && STREAMED.contains("electric.wolf:MASTER") && ticks > 5) {
                mc.player.closeContainer();
                ticks = 0;
                step = 12;
            } else if (step == 12 && mc.screen == null && ticks > 8) {
                require(mc.player.getMainHandItem().is(SoundHorn.HORN.get())
                        && HornParts.module(mc.player.getMainHandItem()) == HornParts.Module.ELECTRIC,
                        "Electric and tape should be synced before charge");
                begin();
                require(MicInput.volume() == 0F, "Each capture should start at zero");
            } else if (step == 13 && mc.screen instanceof HornScreen screen) {
                var menu = screen.getMenu();
                require(cn.yifang.soundhorn.HornItem.cooldownRemaining(mc.player.getMainHandItem(), mc.level) > 0, "Menu should open during cooldown");
                for (int slot = 0; slot < 4; slot++) {
                    mc.gameMode.handleInventoryMouseClick(menu.containerId, slot, 0, ClickType.QUICK_MOVE, mc.player);
                }
                ticks = 0;
                step = 4;
            } else if (step == 4 && mc.screen instanceof HornScreen screen
                    && screen.getMenu().getSlot(HornParts.MODULE_SLOT).getItem().is(SoundHorn.BASS.get())
                    && screen.getMenu().getSlot(HornParts.TAPE_SLOT).getItem().is(SoundHorn.BLANK.get())) {
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_COOLDOWN_MENU_OK");
                var recordButton = findButton(screen, Component.translatable("record.soundhorn.start").getString());
                var previewButton = findButton(screen, Component.translatable("screen.soundhorn.preview").getString());
                require(recordButton.visible && !previewButton.visible
                                && recordButton.getX() == previewButton.getX() && recordButton.getY() == previewButton.getY(),
                        "The blank tape should replace the preview button at the same position");
                tone = true;
                int recordX = recordButton.getX() + recordButton.getWidth() / 2;
                int recordY = recordButton.getY() + recordButton.getHeight() / 2;
                mc.setLastInputType(net.minecraft.client.InputType.MOUSE);
                require(screen.mouseClicked(recordX, recordY, 0) && screen.getFocused() == recordButton,
                        "Clicking record should start recording and focus the button");
                screen.mouseReleased(recordX, recordY, 0);
                moveCursor(0, 0);
                require(recordButton.getMessage().getString().equals(Component.translatable("record.soundhorn.progress", "3.0").getString()),
                        "The recording countdown should start at 3.0 seconds");
                ticks = 0;
                step = 5;
            } else if (step == 5 && mc.screen instanceof HornScreen screen) {
                if (ticks == 12) {
                    net.minecraft.client.Screenshot.grab(mc.gameDirectory, "horn-tape-recording.png", mc.getMainRenderTarget(),
                            message -> LogUtils.getLogger().info("{}", message.getString()));
                }
                var tape = screen.getMenu().getSlot(HornParts.TAPE_SLOT).getItem();
                recording = RecordedTapeItem.id(tape);
                if (recording == null) return;
                require(RecordedTapePlayback.exists(recording), "Recording should be stored locally before tape sync");
                require(tape.hasFoil() && !new ItemStack(SoundHorn.BLANK.get()).hasFoil(),
                        "Only the finished tape should gain an enchantment glint");
                require(screen.getFocused() == findButton(screen, Component.translatable("screen.soundhorn.preview").getString()),
                        "The preview button should inherit focus after recording");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "horn-tape-recorded.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
                tone = false;
                press(screen, "screen.soundhorn.preview");
                ticks = 0;
                step = 6;
            } else if (step == 6 && STREAMED.contains("recording:MASTER") && ticks > 8) {
                mc.player.closeContainer();
                MicInput.enabled = false;
                ticks = 0;
                step = 7;
            } else if (step == 7 && mc.screen == null && ticks > 8
                    && cn.yifang.soundhorn.HornItem.cooldownRemaining(mc.player.getMainHandItem(), mc.level) == 0) {
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                require(mc.player.isUsingItem(), "Recorded tape should still charge normally");
                ticks = 0;
                step = 8;
            } else if (step == 8 && ticks >= 32) {
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
                ticks = 0;
                step = 9;
            } else if (step == 9 && STREAMED.contains("recording:PLAYERS")) {
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_RECORDING_OK: captured, installed, previewed and fired {}", recording);
                previewNewContent();
                step = 10;
                ticks = 0;
            } else if (step == 10 && STREAMED.containsAll(Set.of("whale.steel:MASTER", "bass.burst:MASTER",
                    "garden.snap:MASTER", "reverse.no_such:MASTER"))) {
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_CONTENT_AUDIO_OK {}", STREAMED);
                prepareReverseShot();
            } else if (step == 14 && mc.screen == null
                    && HornParts.module(mc.player.getMainHandItem()) == HornParts.Module.REVERSE
                    && cn.yifang.soundhorn.HornItem.cooldownRemaining(mc.player.getMainHandItem(), mc.level) == 0 && mc.player.onGround()) {
                launchStart = mc.player.position();
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                require(mc.player.isUsingItem(), "Reverse horn should charge");
                ticks = 0;
                step = 15;
            } else if (step == 15 && ticks >= 46) {
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
                ticks = 0;
                step = 16;
            } else if (step == 16 && launchedSound != null && mc.player.getZ() < launchStart.z - 1.5
                    && mc.player.getY() > launchStart.y + 0.25) {
                require(launchedSound.isRelative() && launchedSound.getAttenuation() == SoundInstance.Attenuation.NONE
                                && launchedSound.getX() == 0 && launchedSound.getZ() == 0,
                        "The reverse horn's own audio should remain centered while launching");
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_MOVING_AUDIO_OK launch={} player={}",
                        launchStart, mc.player.position());
                prepareSculkShot();
            } else if (step == 17 && mc.screen instanceof HornScreen screen && ticks == 10) {
                require(HornParts.isSculk(screen.getMenu().copyHorn()), "Menu model must use the synchronized sculk horn");
                require(screen.getMenu().isSculk()
                                && screen.getTitle().getString().equals(net.minecraft.network.chat.Component.translatable("screen.soundhorn.sculk_title").getString()),
                        "The sculk horn must open its own menu: " + screen.getTitle().getString() + ", " + screen.getMenu().isSculk());
                var sound = HornSounds.release(HornParts.Module.BASIC, HornParts.Tape.DEFAULT, true);
                var entry = mc.getSoundManager().getSoundEvent(sound.getLocation());
                require(entry != null && entry.getSound(net.minecraft.util.RandomSource.create()).getLocation()
                                .getPath().contains("warden"), "The default sculk sound must resolve to Warden audio");
                var logo = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> button.getMessage().getString().equals(net.minecraft.network.chat.Component
                                .translatable("screen.soundhorn.community_action").getString()))
                        .findFirst().orElseThrow();
                screen.setFocused(logo);
                org.lwjgl.glfw.GLFW.glfwFocusWindow(mc.getWindow().getWindow());
                moveCursor(logo.getX() + logo.getWidth() / 2, logo.getY() + logo.getHeight() / 2);
                step = 20;
                ticks = 0;
            } else if (step == 20 && ticks == 6) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "sculk-menu.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
                moveCursor(0, 0);
            } else if (step == 20 && ticks == 12 && mc.screen instanceof HornScreen screen) {
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "sculk-menu-cursor-away.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
                MicInput.enabled = true;
                MicInput.soundDistanceScale = 1F;
                press(screen, "screen.soundhorn.input");
                step = 21;
                ticks = 0;
            } else if (step == 21 && ticks == 5 && mc.screen instanceof MicScreen settings) {
                press(settings, "mic.soundhorn.on");
                var slider = settings.children().stream()
                        .filter(net.minecraft.client.gui.components.AbstractSliderButton.class::isInstance)
                        .map(net.minecraft.client.gui.components.AbstractSliderButton.class::cast)
                        .filter(widget -> widget.getMessage().getString().equals(net.minecraft.network.chat.Component
                                .translatable("mic.soundhorn.distance", 100).getString()))
                        .findFirst().orElseThrow();
                slider.mouseClicked(slider.getX() + 1, slider.getY() + 5, 0);
                slider.mouseReleased(slider.getX() + 1, slider.getY() + 5, 0);
                require(MicInput.soundDistanceScale == 0.5F && slider.getMessage().getString()
                                .equals(Component.translatable("mic.soundhorn.distance", 50).getString()),
                        "The left endpoint should display and apply 50% distance");
                slider.mouseClicked(slider.getX() + slider.getWidth() - 1, slider.getY() + 5, 0);
                slider.mouseReleased(slider.getX() + slider.getWidth() - 1, slider.getY() + 5, 0);
                require(!MicInput.enabled && MicInput.soundDistanceScale == 1.5F && slider.getMessage().getString()
                                .equals(Component.translatable("mic.soundhorn.distance", 150).getString()),
                        "The automatic option and 150% distance slider should both apply");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "horn-input-settings.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
            } else if (step == 21 && ticks == 10 && mc.screen instanceof MicScreen settings) {
                settings.onClose();
                mc.player.closeContainer();
                step = 18;
                ticks = 0;
            } else if (step == 18 && ticks >= 5 && mc.screen == null && mc.level.getEntity(target.getId()) instanceof Zombie) {
                mc.options.keyUse.setDown(true);
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                step = 19;
                ticks = 0;
            } else if (step == 19 && ticks == 10) {
                var mob = mc.level.getEntity(target.getId());
                require(mob != null && mc.shouldEntityAppearGlowing(mob) && mob.getTeamColor() == cn.yifang.soundhorn.HornMath.SCULK_COLOR,
                        "A hostile mob must have the teal outline while charging");
                net.minecraft.client.Screenshot.grab(mc.gameDirectory, "sculk-sense.png", mc.getMainRenderTarget(),
                        message -> LogUtils.getLogger().info("{}", message.getString()));
                mc.options.keyUse.setDown(false);
                mc.gameMode.releaseUsingItem(mc.player);
                require(!mc.shouldEntityAppearGlowing(mob), "The outline must clear on release");
                LogUtils.getLogger().info("SOUNDHORN_SMOKE_SCULK_OK");
                stop();
            }
        }

        private void moveCursor(int guiX, int guiY) {
            var window = mc.getWindow();
            org.lwjgl.glfw.GLFW.glfwSetCursorPos(window.getWindow(),
                    guiX * (double) window.getScreenWidth() / window.getGuiScaledWidth(),
                    guiY * (double) window.getScreenHeight() / window.getGuiScaledHeight());
        }

        private void prepareSculkShot() {
            int targetId = target.getId();
            ItemStack sculk = CreativeModeTabs.allTabs().stream().flatMap(tab -> tab.getDisplayItems().stream())
                    .filter(stack -> stack.is(SoundHorn.HORN.get()) && HornParts.isSculk(stack))
                    .findFirst().orElseThrow().copy();
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                player.teleportTo(player.serverLevel(), 0.5, -60, 0.5, 0, 0);
                var mob = player.serverLevel().getEntity(targetId);
                if (mob instanceof Zombie zombie) {
                    zombie.setHealth(20);
                    zombie.setInvisible(false);
                    zombie.teleportTo(0.5, -60, 4.5);
                }
                setSculkTestWall(player, net.minecraft.world.level.block.Blocks.STONE);
                player.setItemSlot(EquipmentSlot.MAINHAND, sculk);
                openHornMenu(player, sculk);
            });
            step = 17;
            ticks = 0;
        }

        private static void setSculkTestWall(ServerPlayer player, net.minecraft.world.level.block.Block block) {
            for (int x = -1; x <= 1; x++) {
                for (int y = -60; y <= -58; y++) {
                    player.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(x, y, 3), block.defaultBlockState());
                }
            }
        }

        private void checkHornModel(ItemStack stack, String texture) {
            var model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
            var quads = model.getQuads(null, null, net.minecraft.util.RandomSource.create());
            var sprite = SoundHorn.id("item/" + texture);
            require(!quads.isEmpty() && quads.stream().allMatch(quad -> quad.getSprite().contents().name().equals(sprite)),
                    "Expected baked horn geometry with texture " + sprite + ", found " + quads.size() + " quads");
        }

        private void prepareReverseShot() {
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                player.getMainHandItem().removeTagKey("HornCooldownEnd");
                player.teleportTo(player.serverLevel(), -7.5, -60, 0.5, 0, 25);
                ItemStack horn = new ItemStack(SoundHorn.HORN.get());
                HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.REVERSE.get()));
                HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(ForgeRegistries.ITEMS.getValue(SoundHorn.id("no_such_tape"))));
                player.setItemSlot(EquipmentSlot.MAINHAND, horn);
            });
            ticks = 0;
            step = 14;
        }

        private static void openHornMenu(ServerPlayer player, ItemStack horn) {
            player.setShiftKeyDown(true);
            try {
                horn.getItem().use(player.level(), player, InteractionHand.MAIN_HAND);
            } finally {
                player.setShiftKeyDown(false);
            }
        }

        private static void press(net.minecraft.client.gui.screens.Screen screen, String translationKey) {
            String label = net.minecraft.network.chat.Component.translatable(translationKey).getString();
            Button button = findButton(screen, label);
            require(button.visible && button.active, "Expected usable button " + translationKey);
            button.onPress();
        }

        private static Button findButton(net.minecraft.client.gui.screens.Screen screen, String label) {
            return screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                    .filter(widget -> widget.getMessage().getString().equals(label)).findFirst().orElseThrow();
        }

        private void begin() {
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            require(mc.player.isUsingItem(), "Client did not begin holding the horn");
            step = 1;
            ticks = 0;
        }

        private void preparedSecondShot() {
            if (!MicInput.selectDevice("CABLE Output")) {
                LogUtils.getLogger().warn("SOUNDHORN_SMOKE_MIC_SKIPPED: no virtual cable");
                stop();
                return;
            }
            microphone = true;
            MicInput.enabled = true;
            server.execute(() -> {
                var player = server.getPlayerList().getPlayers().get(0);
                player.getMainHandItem().removeTagKey("HornCooldownEnd");
                ItemStack horn = player.getMainHandItem().copy();
                horn.setHoverName(net.minecraft.network.chat.Component.literal("铜喇叭 · 回声"));
                HornParts.set(horn, HornParts.MODULE_SLOT, new ItemStack(SoundHorn.ELECTRIC.get()));
                HornParts.set(horn, HornParts.TAPE_SLOT, new ItemStack(ForgeRegistries.ITEMS
                        .getValue(SoundHorn.id("wolf_tape"))));
                player.setItemSlot(EquipmentSlot.MAINHAND, horn);
                player.getInventory().setItem(9, new ItemStack(SoundHorn.BASS.get()));
                player.getInventory().setItem(10, new ItemStack(SoundHorn.BLANK.get()));
                player.teleportTo(player.serverLevel(), 0.5, -60, 0.5, 0, 0);
                player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class,
                                new net.minecraft.world.phys.AABB(-8, -63, -8, 9, -52, 15), mob -> mob != target)
                        .forEach(net.minecraft.world.entity.Entity::discard);
                target.setHealth(20);
                target.invulnerableTime = 0;
                target.setDeltaMovement(Vec3.ZERO);
                target.teleportTo(0.5, -60, 3.5);
                openHornMenu(player, horn);
            });
            tone = true;
            Thread output = new Thread(this::playTestTone, "Sound Horn test tone");
            output.setDaemon(true);
            output.start();
            result = null;
            step = 3;
            ticks = 0;
        }

        private void previewNewContent() {
            playPreview(HornParts.Module.WHALE, HornParts.Tape.STEEL);
            playPreview(HornParts.Module.BASS, HornParts.Tape.BURST);
            playPreview(HornParts.Module.GARDEN, HornParts.Tape.SNAP);
            playPreview(HornParts.Module.REVERSE, HornParts.Tape.NO_SUCH);
        }

        private void playPreview(HornParts.Module module, HornParts.Tape tape) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(HornSounds.release(module, tape, false), 1F, 0.6F));
        }

        private void playTestTone() {
            AudioFormat format = new AudioFormat(48_000, 16, 2, true, false);
            var info = new DataLine.Info(SourceDataLine.class, format);
            for (var device : AudioSystem.getMixerInfo()) {
                if (!device.getName().startsWith("CABLE Input")) continue;
                var mixer = AudioSystem.getMixer(device);
                if (!mixer.isLineSupported(info)) continue;
                try (SourceDataLine line = (SourceDataLine) mixer.getLine(info)) {
                    line.open(format, 7680);
                    line.start();
                    byte[] data = new byte[3840];
                    for (int sample = 0; sample < 960; sample++) {
                        short value = (short) (5200 * Math.sin(2 * Math.PI * 400 * sample / 48000));
                        for (int channel = 0; channel < 2; channel++) {
                            data[sample * 4 + channel * 2] = (byte) value;
                            data[sample * 4 + channel * 2 + 1] = (byte) (value >> 8);
                        }
                    }
                    byte[] silence = new byte[data.length];
                    while (run == this) line.write(tone ? data : silence, 0, data.length);
                    return;
                } catch (Exception error) {
                    LogUtils.getLogger().error("Virtual test audio failed", error);
                }
            }
        }

        void stop() {
            tone = false;
            MicInput.enabled = configuredMic;
            MicInput.soundDistanceScale = configuredDistance;
            MicInput.device = configuredDevice;
            MicInput.stop();
            mc.options.keyUse.setDown(false);
            mc.options.setCameraType(camera);
            run = null;
            mc.stop();
        }
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }

    private static void checkVolumeRange() {
        var calibration = new MicInput.Calibration(-50, -25, -15);
        var input = new MicInput.Level();
        for (int i = 0; i < 5; i++) input.add(1e-6);
        input.add(1);
        input.add(1);
        require(calibration.map(input.latest) == 0, "Two transient frames should not register above the gate");
        for (int i = 0; i < 5; i++) input.add(Math.pow(10, -2.5));
        require(Math.abs(calibration.map(input.latest) - 0.55F) < 0.001F, "Usual speech should reach the center of the meter");
        for (int i = 0; i < 5; i++) input.add(Math.pow(10, -1.8));
        float louder = calibration.map(input.latest);
        require(louder > 0.75F && louder < 1, "A stronger signal should leave headroom");
        for (int i = 0; i < 5; i++) input.add(Math.pow(10, -2.5));
        require(Math.abs(calibration.map(input.latest) - 0.55F) < 0.001F, "The meter should follow quieter speech");
        for (int i = 0; i < 5; i++) input.add(1e-6);
        require(calibration.map(input.latest) == 0, "Silence should clear the meter within five frames");
        require(calibration.map(new MicInput.Level().latest) == 0, "Next charge starts from zero");
        LogUtils.getLogger().info("SOUNDHORN_SMOKE_RANGE_OK normal=0.55 louder={} quiet=0", louder);
    }

    private record Result(float health, int damage, double z) {}
}
