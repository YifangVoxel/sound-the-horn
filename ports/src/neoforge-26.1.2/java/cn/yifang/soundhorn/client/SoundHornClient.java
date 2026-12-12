package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornNetwork;
import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = SoundHorn.ID, dist = Dist.CLIENT)
public final class SoundHornClient {
    public SoundHornClient(IEventBus bus) {
        bus.addListener((RegisterMenuScreensEvent event) -> event.register(SoundHorn.MENU.get(), HornScreen::new));
        bus.addListener((RegisterKeyMappingsEvent event) -> event.register(HornClient.MUTE));
        bus.addListener((AddClientReloadListenersEvent event) -> event.addListener(SoundHorn.id("animations"),
                (ResourceManagerReloadListener) HornPose::reload));
        bus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(HornNetwork::registerClient));
        var events = NeoForge.EVENT_BUS;
        events.addListener((ClientTickEvent.Pre event) -> HornClient.tick(Minecraft.getInstance()));
        events.addListener((ClientTickEvent.Post event) -> {
            var client = Minecraft.getInstance();
            HornPose.tick(client);
            BlastAtmosphere.tick(client);
        });
        events.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> HornClient.disconnect());
        events.addListener((RenderGuiEvent.Post event) -> {
            var gui = event.getGuiGraphics();
            HornClient.draw(gui, gui.guiWidth(), gui.guiHeight());
        });
    }
}
