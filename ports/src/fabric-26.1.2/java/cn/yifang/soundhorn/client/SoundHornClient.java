package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornNetwork;
import cn.yifang.soundhorn.SoundHorn;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;

public final class SoundHornClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        MenuScreens.register(SoundHorn.MENU.get(), HornScreen::new);
        KeyMappingHelper.registerKeyMapping(HornClient.MUTE);
        HudElementRegistry.addLast(SoundHorn.id("charge"), (gui, tick) -> HornClient.draw(gui, gui.guiWidth(), gui.guiHeight()));
        ClientTickEvents.START_CLIENT_TICK.register(HornClient::tick);
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            HornPose.tick(client);
            BlastAtmosphere.tick(client);
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> HornClient.disconnect());
        ResourceLoader.get(PackType.CLIENT_RESOURCES).registerReloadListener(SoundHorn.id("animations"),
                (ResourceManagerReloadListener) HornPose::reload);
        HornNetwork.registerClient();
    }
}
