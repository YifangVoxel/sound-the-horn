package cn.yifang.soundhorn;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.nio.file.Path;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class HornPlatform {
    private HornPlatform() {}

    public static Path configDir() { return FabricLoader.getInstance().getConfigDir(); }
    public static Path gameDir() { return FabricLoader.getInstance().getGameDir(); }

    static boolean allowBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        return PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, blockEntity);
    }

    static void afterBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, blockEntity);
    }

    static void openMenu(ServerPlayer player, Component title, HornMenu.OpenData data) {
        player.openMenu(new ExtendedScreenHandlerFactory<HornMenu.OpenData>() {
            @Override public Component getDisplayName() { return title; }

            @Override public AbstractContainerMenu createMenu(int id, Inventory inventory, Player owner) {
                return new HornMenu(id, inventory, data.selected(), true, data.sculk());
            }

            @Override public HornMenu.OpenData getScreenOpeningData(ServerPlayer owner) { return data; }
        });
    }

    static <T> void clientbound(HornNetwork.Message<T> message) {
        PayloadTypeRegistry.playS2C().register(message.type(), message.codec());
    }

    static <T> void listenServer(HornNetwork.Message<T> message, BiConsumer<ServerPlayer, T> handler) {
        PayloadTypeRegistry.playC2S().register(message.type(), message.codec());
        ServerPlayNetworking.registerGlobalReceiver(message.type(),
                (packet, context) -> handler.accept(context.player(), packet.value()));
    }

    static <T> void listenClient(HornNetwork.Message<T> message, Consumer<T> handler) {
        ClientPlayNetworking.registerGlobalReceiver(message.type(), (packet, context) -> handler.accept(packet.value()));
    }

    static void sendToServer(HornNetwork.Packet<?> packet) {
        if (ClientPlayNetworking.canSend(packet.type())) ClientPlayNetworking.send(packet);
    }

    static void sendToPlayer(ServerPlayer player, HornNetwork.Packet<?> packet) {
        if (ServerPlayNetworking.canSend(player, packet.type())) ServerPlayNetworking.send(player, packet);
    }
}
