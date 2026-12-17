package cn.yifang.soundhorn;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;

final class HornLifecycle {
    private HornLifecycle() {}

    static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher, access, environment) -> HornCommands.register(dispatcher,
                net.minecraft.commands.Commands.hasPermission(net.minecraft.commands.Commands.LEVEL_GAMEMASTERS), source -> source.getLevel().isPvpAllowed()));
        ServerLifecycleEvents.SERVER_STARTING.register(HornRules::load);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> {
            HornUse.stopped();
            HornRules.reset();
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            HornUse.skyTick(server);
            for (var player : server.getPlayerList().getPlayers()) {
                HornUse.tick(player);
                HornManual.tick(player);
            }
        });
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            HornManual.join(handler.player);
            HornNetwork.sendInputPolicy(handler.player);
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> HornUse.logout(handler.player));
        ServerPlayerEvents.COPY_FROM.register((original, replacement, alive) -> HornManual.copy(original, replacement));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).is(SoundHorn.HORN.get())) {
                return InteractionResult.PASS;
            }
            return SoundHorn.HORN.get().use(level, player, hand);
        });
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (hand != InteractionHand.MAIN_HAND || !player.getItemInHand(hand).is(SoundHorn.HORN.get())) {
                return InteractionResult.PASS;
            }
            var result = SoundHorn.HORN.get().use(level, player, hand);
            return level.isClientSide() && result.consumesAction() ? InteractionResult.SUCCESS : result;
        });
    }
}
