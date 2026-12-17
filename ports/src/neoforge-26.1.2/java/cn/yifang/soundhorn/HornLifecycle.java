package cn.yifang.soundhorn;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

final class HornLifecycle {
    private HornLifecycle() {}

    static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RegisterCommandsEvent event) -> HornCommands.register(event.getDispatcher(),
                net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS), source -> source.getLevel().isPvpAllowed()));
        bus.addListener((ServerStartingEvent event) -> HornRules.load(event.getServer()));
        bus.addListener((ServerStoppedEvent event) -> {
            HornUse.stopped();
            HornRules.reset();
        });
        bus.addListener((ServerTickEvent.Post event) -> {
            var server = event.getServer();
            HornUse.skyTick(server);
            for (var player : server.getPlayerList().getPlayers()) {
                HornUse.tick(player);
                HornManual.tick(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) {
                HornManual.join(player);
                HornNetwork.sendInputPolicy(player);
            }
        });
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) HornUse.logout(player);
        });
        bus.addListener((PlayerEvent.Clone event) -> {
            if (event.getOriginal() instanceof ServerPlayer previous && event.getEntity() instanceof ServerPlayer player) {
                HornManual.copy(previous, player);
            }
        });
        bus.addListener((PlayerInteractEvent.RightClickBlock event) -> {
            if (event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().is(SoundHorn.HORN.get())) {
                event.setUseBlock(net.minecraft.util.TriState.FALSE);
                event.setUseItem(net.minecraft.util.TriState.TRUE);
            }
        });
        bus.addListener((PlayerInteractEvent.EntityInteract event) -> {
            if (prioritizeHorn(event)) {
                event.setCancellationResult(InteractionResult.PASS);
                event.setCanceled(true);
            }
        });
        bus.addListener((PlayerInteractEvent.EntityInteractSpecific event) -> {
            if (prioritizeHorn(event)) {
                event.setCancellationResult(InteractionResult.PASS);
                event.setCanceled(true);
            }
        });
    }

    private static boolean prioritizeHorn(PlayerInteractEvent event) {
        return event.getHand() == InteractionHand.MAIN_HAND && event.getItemStack().is(SoundHorn.HORN.get());
    }
}
