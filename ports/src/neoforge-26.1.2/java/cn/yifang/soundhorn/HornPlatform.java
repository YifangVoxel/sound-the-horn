package cn.yifang.soundhorn;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class HornPlatform {
    private static final Map<Identifier, Consumer<?>> CLIENT_HANDLERS = new HashMap<>();
    private static PayloadRegistrar registrar;

    private HornPlatform() {}

    public static Path configDir() { return FMLPaths.CONFIGDIR.get(); }
    public static Path gameDir() { return FMLPaths.GAMEDIR.get(); }

    static boolean allowBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, BlockEntity blockEntity) {
        return !NeoForge.EVENT_BUS.post(new BreakBlockEvent(level, pos.immutable(), state, player)).isCanceled();
    }

    static void afterBreak(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, BlockEntity blockEntity) {}

    static void openMenu(ServerPlayer player, Component title, HornMenu.OpenData data) {
        player.openMenu(new SimpleMenuProvider(
                (id, inventory, owner) -> new HornMenu(id, inventory, data.selected(), true, data.sculk()), title),
                buffer -> HornMenu.OpenData.CODEC.encode(buffer, data));
    }

    static void registerPackets(PayloadRegistrar eventRegistrar) {
        registrar = eventRegistrar;
        try {
            HornNetwork.register();
            HornNetwork.registerClientboundTypes();
        } finally {
            registrar = null;
        }
    }

    static <T> void clientbound(HornNetwork.Message<T> message) {
        registrar.playToClient(message.type(), message.codec(), (packet, context) -> receive(packet));
    }

    @SuppressWarnings("unchecked")
    private static <T> void receive(HornNetwork.Packet<T> packet) {
        var handler = (Consumer<T>) CLIENT_HANDLERS.get(packet.type().id());
        if (handler != null) handler.accept(packet.value());
    }

    static <T> void listenServer(HornNetwork.Message<T> message, BiConsumer<ServerPlayer, T> handler) {
        registrar.playToServer(message.type(), message.codec(), (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) handler.accept(player, packet.value());
        });
    }

    static <T> void listenClient(HornNetwork.Message<T> message, Consumer<T> handler) {
        CLIENT_HANDLERS.put(message.type().id(), handler);
    }

    static void sendToServer(HornNetwork.Packet<?> packet) { net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(packet); }
    static void sendToPlayer(ServerPlayer player, HornNetwork.Packet<?> packet) { PacketDistributor.sendToPlayer(player, packet); }
}
