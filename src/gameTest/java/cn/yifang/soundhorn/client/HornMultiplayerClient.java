package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.SoundHorn;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlayStreamingSourceEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class HornMultiplayerClient {
    private static final String ROLE = System.getProperty("soundhorn.multiplayerSmoke", "");
    private static final java.util.concurrent.atomic.AtomicInteger heard = new java.util.concurrent.atomic.AtomicInteger();
    private static int ticksSinceJoin;
    private static int ticksSinceFirstBlast;
    private static int held;
    private static int reconnects;

    @SubscribeEvent public static void sound(PlayStreamingSourceEvent event) {
        if (!ROLE.isEmpty() && !event.getSound().isRelative()
                && event.getSound().getLocation().equals(SoundHorn.id("electric.steel"))) heard.incrementAndGet();
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || (!ROLE.equals("A") && !ROLE.equals("B"))) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) {
            // The quick-play connection can time out while the test clients start.
            if (mc.screen instanceof DisconnectedScreen && reconnects++ < 2) {
                String address = "127.0.0.1:25579";
                ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(address),
                        new ServerData("Horn smoke test", address, false), false);
            }
            return;
        }
        if (mc.getSingleplayerServer() != null) return;
        ticksSinceJoin++;
        if (heard.get() > 0) ticksSinceFirstBlast++;
        var horn = mc.player.getMainHandItem();
        if (ROLE.equals("A") && held == 0 && mc.isWindowActive() && mc.screen == null
                && horn.is(SoundHorn.HORN.get()) && HornParts.isSculk(horn) && mc.player.getY() == -60
                && horn.getDamageValue() < 24 && cn.yifang.soundhorn.HornItem.cooldownRemaining(horn, mc.level) == 0) {
            MicInput.enabled = false;
            mc.options.keyUse.setDown(true);
            mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
            held = 1;
        } else if (held > 0 && held < 43 && ++held == 42) {
            mc.options.keyUse.setDown(false);
            mc.gameMode.releaseUsingItem(mc.player);
            held = -8;
        }
        if (held < 0) held++;
        if (heard.get() == 12 && (ROLE.equals("B") || horn.getDamageValue() == 24)) {
            LogUtils.getLogger().info("SOUNDHORN_MULTIPLAYER_CLIENT_OK {} heard={}", ROLE, heard);
            mc.stop();
        } else if ((heard.get() == 0 && ticksSinceJoin > 6000) || ticksSinceFirstBlast > 2500) {
            LogUtils.getLogger().error("SOUNDHORN_MULTIPLAYER_CLIENT_FAILED {} held={} heard={} active={}",
                    ROLE, held, heard, mc.isWindowActive());
            mc.options.keyUse.setDown(false);
            mc.stop();
        }
    }
}
