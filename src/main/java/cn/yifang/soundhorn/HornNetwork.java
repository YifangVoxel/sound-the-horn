package cn.yifang.soundhorn;

import cn.yifang.soundhorn.client.HornCooldownClient;
import cn.yifang.soundhorn.client.RecordedTapePlayback;
import cn.yifang.soundhorn.client.HornReverb;
import cn.yifang.soundhorn.client.BlastRoarEffects;
import cn.yifang.soundhorn.client.BlastAtmosphere;
import net.minecraft.network.chat.Component;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class HornNetwork {
    private static final String VERSION = "17";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            SoundHorn.id("main"), () -> VERSION, VERSION::equals, VERSION::equals);
    private static final Map<ServerPlayer, ReleaseAudio> RELEASE_AUDIO = new HashMap<>();
    private static final int RELEASE_AUDIO_TICKS = 100;

    private HornNetwork() {}

    static void register() {
        CHANNEL.registerMessage(0, Release.class, (msg, buffer) -> {
            buffer.writeVarLong(msg.session());
            buffer.writeVarInt(msg.intensity());
        }, buffer -> new Release(buffer.readVarLong(), buffer.readVarInt()), (msg, supplier) -> {
                    var context = supplier.get();
                    ServerPlayer player = context.getSender();
                    if (player != null) context.enqueueWork(() -> HornUse.complete(player, msg.session(), msg.intensity()));
                    context.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Cancel.class, (msg, buffer) -> buffer.writeVarLong(msg.session()),
                buffer -> new Cancel(buffer.readVarLong()), (msg, supplier) -> {
            var context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) context.enqueueWork(() -> HornUse.cancel(player, msg.session()));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(2, TapePackets.Upload.class, TapePackets.Upload::write, TapePackets.Upload::read, (msg, supplier) -> {
            var context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) context.enqueueWork(() -> HornRecordings.receive(player, msg,
                    id -> CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TapeAck(id)),
                    key -> player.displayClientMessage(Component.translatable(key), true)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(3, TapePackets.Audio.class, TapePackets.Audio::write, TapePackets.Audio::read, (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecordedTapePlayback.receive(msg)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(4, Begin.class, (msg, buffer) -> buffer.writeVarLong(msg.session()),
                buffer -> new Begin(buffer.readVarLong()), (msg, supplier) -> {
            var context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) context.enqueueWork(() -> HornUse.expectStart(player, msg.session()));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(5, OpenMenu.class, (msg, buffer) -> buffer.writeVarInt(msg.selected()),
                buffer -> new OpenMenu(buffer.readVarInt()), (msg, supplier) -> {
            var context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) context.enqueueWork(() -> HornItem.openMenu(player, msg.selected()));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(6, BlastVisual.class, (msg, buffer) -> {
            buffer.writeDouble(msg.origin().x);
            buffer.writeDouble(msg.origin().y);
            buffer.writeDouble(msg.origin().z);
            buffer.writeVector3f(msg.end().subtract(msg.origin()).toVector3f());
            buffer.writeVector3f(msg.normal().toVector3f());
            buffer.writeFloat(msg.power());
            buffer.writeFloat(msg.craterRadius());
        }, buffer -> {
            var origin = new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
            return new BlastVisual(origin, origin.add(new Vec3(buffer.readVector3f())),
                    new Vec3(buffer.readVector3f()), buffer.readFloat(), buffer.readFloat());
        }, (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    BlastRoarEffects.play(msg.origin(), msg.end(), msg.normal(), msg.power(), msg.craterRadius())));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(7, BlastSky.class, (msg, buffer) -> {
            buffer.writeResourceLocation(msg.dimension().location());
            buffer.writeBoolean(msg.active());
        }, buffer -> new BlastSky(ResourceKey.create(Registries.DIMENSION, buffer.readResourceLocation()),
                buffer.readBoolean()), (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    BlastAtmosphere.update(msg.dimension(), msg.active())));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(8, PlayRelease.class, (msg, buffer) -> {
            buffer.writeEnum(msg.module());
            buffer.writeEnum(msg.tape());
            buffer.writeBoolean(msg.sculk());
            buffer.writeFloat(msg.pitch());
            buffer.writeVarInt(msg.playerId());
            buffer.writeVarInt(msg.distance());
            buffer.writeDouble(msg.origin().x);
            buffer.writeDouble(msg.origin().y);
            buffer.writeDouble(msg.origin().z);
        }, buffer -> new PlayRelease(buffer.readEnum(HornParts.Module.class), buffer.readEnum(HornParts.Tape.class),
                buffer.readBoolean(), buffer.readFloat(), buffer.readVarInt(), buffer.readVarInt(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())), (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                    HornReverb.playRelease(msg.module(), msg.tape(), msg.sculk(), msg.pitch(), msg.playerId(),
                            msg.distance(), msg.origin())));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(9, MoveReleaseAudio.class, (msg, buffer) -> {
            buffer.writeVarInt(msg.playerId());
            buffer.writeDouble(msg.position().x);
            buffer.writeDouble(msg.position().y);
            buffer.writeDouble(msg.position().z);
        }, buffer -> new MoveReleaseAudio(buffer.readVarInt(),
                new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble())), (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> HornReverb.moveReleaseSound(msg.playerId(), msg.position())));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(10, OpenManual.class, (msg, buffer) -> {
            buffer.writeLong(msg.discovered());
            buffer.writeBoolean(msg.recording() != null);
            if (msg.recording() != null) buffer.writeUUID(msg.recording());
        }, buffer -> new OpenManual(buffer.readLong(), buffer.readBoolean() ? buffer.readUUID() : null),
                (msg, supplier) -> {
                    var context = supplier.get();
                    context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () ->
                            cn.yifang.soundhorn.client.HornManualScreen.open(msg.discovered(), msg.recording())));
                    context.setPacketHandled(true);
                }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(11, TapePackets.Preview.class, TapePackets.Preview::write, TapePackets.Preview::read, (msg, supplier) -> {
            var context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player != null) context.enqueueWork(() -> HornRecordings.preview(player, msg,
                    audio -> CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), audio)));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(12, TapeAck.class, (msg, buffer) -> buffer.writeUUID(msg.id()),
                buffer -> new TapeAck(buffer.readUUID()), (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> RecordedTapePlayback.acknowledge(msg.id())));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
        CHANNEL.registerMessage(13, TapePolicy.class, (msg, buffer) -> {
            buffer.writeBoolean(msg.allowed());
            buffer.writeBoolean(msg.pvp());
            buffer.writeBoolean(msg.cooldown());
        }, buffer -> new TapePolicy(buffer.readBoolean(), buffer.readBoolean(), buffer.readBoolean()), (msg, supplier) -> {
            var context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> {
                RecordedTapePlayback.setAllowed(msg.allowed());
                cn.yifang.soundhorn.client.SculkSense.setPlayerTargets(msg.pvp());
                HornCooldownClient.setEnabled(msg.cooldown());
            }));
            context.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }

    static void sendInputPolicy(ServerPlayer player) {
        boolean pvp = HornServerPolicy.allowsPvpDamage() && player.serverLevel().getServer().isPvpAllowed();
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new TapePolicy(HornRules.allowRecordedTapes(), pvp, HornServerPolicy.cooldownEnabled()));
    }

    public static void begin(long session) { CHANNEL.sendToServer(new Begin(session)); }
    /** -1 selects automatic charging. Otherwise the value is calibrated intensity in thousandths. */
    public static void release(long session, int intensity) { CHANNEL.sendToServer(new Release(session, intensity)); }
    public static void cancel(long session) { CHANNEL.sendToServer(new Cancel(session)); }
    public static void record(int menu, UUID id, byte[] audio) {
        TapePackets.upload(menu, id, audio, CHANNEL::sendToServer);
    }
    public static void previewTape(int request, UUID id) { CHANNEL.sendToServer(new TapePackets.Preview(request, id)); }
    public static void openMenu(int selected) { CHANNEL.sendToServer(new OpenMenu(selected)); }

    static void openManual(ServerPlayer player, long discovered, UUID recording) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenManual(discovered, recording));
    }

    static void playRecording(ServerPlayer player, UUID id, HornParts.Module module, float pitch, int distance) {
        HornRecordings.play(player, id, module, pitch, distance, player.serverLevel().players(),
                (listener, audio) -> CHANNEL.send(PacketDistributor.PLAYER.with(() -> listener), audio));
    }

    static void playRelease(ServerPlayer player, HornParts.Module module, HornParts.Tape tape, boolean sculk,
                            float pitch, int distance) {
        var level = player.serverLevel();
        var origin = player.getEyePosition();
        var packet = new PlayRelease(module, tape, sculk, pitch, player.getId(), distance, origin);
        double maximum = distance * HornMath.MAX_SOUND_DISTANCE_SCALE;
        for (ServerPlayer listener : level.players()) {
            if (listener.getEyePosition().distanceToSqr(origin) <= maximum * maximum) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> listener), packet);
                if (listener != player) {
                    var follow = RELEASE_AUDIO.computeIfAbsent(player, ignored -> new ReleaseAudio(level, origin));
                    follow.started = level.getServer().getTickCount();
                    follow.listeners.add(listener);
                }
            }
        }
    }

    // Clients outside the server's entity tracking distance still need the sound's position.
    static void tickReleaseAudio(int tick) {
        var entries = RELEASE_AUDIO.entrySet().iterator();
        while (entries.hasNext()) {
            var entry = entries.next();
            var player = entry.getKey();
            var follow = entry.getValue();
            if (player.isRemoved() || player.serverLevel() != follow.level || tick - follow.started >= RELEASE_AUDIO_TICKS) {
                entries.remove();
                continue;
            }
            var position = player.getEyePosition();
            if (position.distanceToSqr(follow.lastPosition) < 0.0004) continue;
            follow.lastPosition = position;
            var packet = new MoveReleaseAudio(player.getId(), position);
            for (ServerPlayer listener : follow.listeners) {
                if (!listener.isRemoved() && listener.serverLevel() == follow.level) {
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> listener), packet);
                }
            }
        }
    }

    static void clearReleaseAudio() {
        RELEASE_AUDIO.clear();
        HornRecordings.clear();
    }

    static void blastVisual(ServerPlayer player, Vec3 origin, Vec3 end, Vec3 normal, float power, float craterRadius) {
        var packet = new BlastVisual(origin, end, normal, power, craterRadius);
        for (ServerPlayer viewer : player.serverLevel().players()) {
            if (viewer == player || viewer.distanceToSqr(origin) <= 96 * 96 || viewer.distanceToSqr(end) <= 128 * 128) {
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), packet);
            }
        }
    }

    static void blastSky(ServerPlayer player, boolean active) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new BlastSky(player.level().dimension(), active));
    }

    private record Begin(long session) {}
    private record Release(long session, int intensity) {}
    private record Cancel(long session) {}
    private record MoveReleaseAudio(int playerId, Vec3 position) {}
    private static final class ReleaseAudio {
        final ServerLevel level;
        final Set<ServerPlayer> listeners = new HashSet<>();
        Vec3 lastPosition;
        int started;

        ReleaseAudio(ServerLevel level, Vec3 origin) {
            this.level = level;
            lastPosition = origin;
        }
    }
    private record TapeAck(UUID id) {}
    private record TapePolicy(boolean allowed, boolean pvp, boolean cooldown) {}
    private record PlayRelease(HornParts.Module module, HornParts.Tape tape, boolean sculk, float pitch,
                               int playerId, int distance, Vec3 origin) {}
    private record OpenMenu(int selected) {}
    private record OpenManual(long discovered, UUID recording) {}
    private record BlastVisual(Vec3 origin, Vec3 end, Vec3 normal, float power, float craterRadius) {}
    private record BlastSky(ResourceKey<Level> dimension, boolean active) {}
}
