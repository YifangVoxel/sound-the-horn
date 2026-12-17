package cn.yifang.soundhorn;

import cn.yifang.soundhorn.client.HornCooldownClient;
import cn.yifang.soundhorn.client.BlastAtmosphere;
import cn.yifang.soundhorn.client.BlastRoarEffects;
import cn.yifang.soundhorn.client.HornClient;
import cn.yifang.soundhorn.client.HornManualScreen;
import cn.yifang.soundhorn.client.HornReverb;
import cn.yifang.soundhorn.client.RecordedTapePlayback;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.crafting.display.RecipeDisplay;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

public final class HornNetwork {
    private static final Map<ServerPlayer, ReleaseAudio> RELEASE_AUDIO = new HashMap<>();
    private static final int RELEASE_AUDIO_TICKS = 100;

    private static final Message<Begin> BEGIN = message("begin",
            (b, msg) -> b.writeVarLong(msg.session()), b -> new Begin(b.readVarLong()));
    private static final Message<Release> RELEASE = message("release", (b, msg) -> {
        b.writeVarLong(msg.session());
        b.writeVarInt(msg.intensity());
    }, b -> new Release(b.readVarLong(), b.readVarInt()));
    private static final Message<Cancel> CANCEL = message("cancel",
            (b, msg) -> b.writeVarLong(msg.session()), b -> new Cancel(b.readVarLong()));
    private static final Message<TapePackets.Upload> RECORD = message("record", (b, msg) -> msg.write(b), TapePackets.Upload::read);
    private static final Message<TapePackets.Preview> PREVIEW_TAPE = message("preview_tape",
            (b, msg) -> msg.write(b), TapePackets.Preview::read);
    private static final Message<UUID> TAPE_ACK = message("tape_ack", (b, id) -> b.writeUUID(id), b -> b.readUUID());
    private static final Message<OpenMenu> OPEN_MENU = message("open_menu",
            (b, msg) -> b.writeVarInt(msg.selected()), b -> new OpenMenu(b.readVarInt()));
    private static final Message<OpenManual> OPEN_MANUAL = message("open_manual", (b, msg) -> {
        b.writeLong(msg.discovered());
        b.writeBoolean(msg.recording() != null);
        if (msg.recording() != null) b.writeUUID(msg.recording());
        for (String recipe : HornManual.RECIPES) {
            var display = msg.recipes().get(recipe);
            b.writeBoolean(display != null);
            if (display == null) continue;
            b.writeBoolean(display.isPresent());
            if (display.isPresent()) RecipeDisplay.STREAM_CODEC.encode(b, display.get());
        }
    }, b -> {
        long discovered = b.readLong();
        UUID recording = b.readBoolean() ? b.readUUID() : null;
        Map<String, Optional<RecipeDisplay>> recipes = new HashMap<>();
        for (String recipe : HornManual.RECIPES) {
            if (!b.readBoolean()) continue;
            recipes.put(recipe, b.readBoolean() ? Optional.of(RecipeDisplay.STREAM_CODEC.decode(b)) : Optional.empty());
        }
        return new OpenManual(discovered, recording, recipes);
    });
    private static final Message<TapePackets.Audio> PLAY_RECORDING = message("play_recording",
            (b, msg) -> msg.write(b), TapePackets.Audio::read);
    private static final Message<PlayRelease> PLAY_RELEASE = message("play_release", (b, msg) -> {
        b.writeEnum(msg.module());
        b.writeEnum(msg.tape());
        b.writeBoolean(msg.sculk());
        b.writeFloat(msg.pitch());
        b.writeVarInt(msg.playerId());
        b.writeVarInt(msg.distance());
        writePosition(b, msg.origin());
    }, b -> new PlayRelease(b.readEnum(HornParts.Module.class), b.readEnum(HornParts.Tape.class), b.readBoolean(),
            b.readFloat(), b.readVarInt(), b.readVarInt(), readPosition(b)));
    private static final Message<MoveReleaseAudio> MOVE_RELEASE = message("move_release", (b, msg) -> {
        b.writeVarInt(msg.playerId());
        writePosition(b, msg.position());
    }, b -> new MoveReleaseAudio(b.readVarInt(), readPosition(b)));
    private static final Message<BlastVisual> BLAST_VISUAL = message("blast_visual", (b, msg) -> {
        writePosition(b, msg.origin());
        b.writeVector3f(msg.end().subtract(msg.origin()).toVector3f());
        b.writeVector3f(msg.normal().toVector3f());
        b.writeFloat(msg.power());
        b.writeFloat(msg.craterRadius());
    }, b -> {
        Vec3 origin = readPosition(b);
        return new BlastVisual(origin, origin.add(new Vec3(b.readVector3f())), new Vec3(b.readVector3f()),
                b.readFloat(), b.readFloat());
    });
    private static final Message<BlastSky> BLAST_SKY = message("blast_sky", (b, msg) -> {
        b.writeIdentifier(msg.dimension().identifier());
        b.writeBoolean(msg.active());
    }, b -> new BlastSky(ResourceKey.create(Registries.DIMENSION, b.readIdentifier()), b.readBoolean()));
    private static final Message<Boolean> COOLDOWN_POLICY = message("cooldown_policy",
            (buffer, enabled) -> buffer.writeBoolean(enabled), buffer -> buffer.readBoolean());
    private static final Message<InputPolicy> INPUT_POLICY = message("input_policy", (b, msg) -> {
        b.writeBoolean(msg.allowed());
        b.writeFloat(msg.cap());
        b.writeBoolean(msg.recordings());
        b.writeBoolean(msg.pvp());
    }, b -> new InputPolicy(b.readBoolean(), b.readFloat(), b.readBoolean(), b.readBoolean()));

    static void register() {
        listen(BEGIN, (player, msg) -> HornUse.expectStart(player, msg.session()));
        listen(RELEASE, (player, msg) -> HornUse.complete(player, msg.session(), msg.intensity()));
        listen(CANCEL, (player, msg) -> HornUse.cancel(player, msg.session()));
        listen(OPEN_MENU, (player, msg) -> HornItem.openMenu(player, msg.selected()));
        listen(RECORD, HornNetwork::receiveTape);
        listen(PREVIEW_TAPE, HornNetwork::previewTape);
    }

    public static void registerClient() {
        listenClient(OPEN_MANUAL, msg -> HornManualScreen.open(msg.discovered(), msg.recording(), msg.recipes()));
        listenClient(PLAY_RECORDING, RecordedTapePlayback::receive);
        listenClient(TAPE_ACK, RecordedTapePlayback::acknowledge);
        listenClient(PLAY_RELEASE, msg ->
                HornReverb.playRelease(msg.module(), msg.tape(), msg.sculk(), msg.pitch(), msg.playerId(),
                        msg.distance(), msg.origin()));
        listenClient(MOVE_RELEASE, msg -> HornReverb.moveReleaseSound(msg.playerId(), msg.position()));
        listenClient(BLAST_VISUAL, msg ->
                BlastRoarEffects.play(msg.origin(), msg.end(), msg.normal(), msg.power(), msg.craterRadius()));
        listenClient(BLAST_SKY, msg -> BlastAtmosphere.update(msg.dimension(), msg.active()));
        listenClient(COOLDOWN_POLICY, HornCooldownClient::setEnabled);
        listenClient(INPUT_POLICY, msg -> {
            HornClient.setInputPolicy(msg.allowed(), msg.cap());
            RecordedTapePlayback.setAllowed(msg.recordings());
            cn.yifang.soundhorn.client.SculkSense.setPlayerTargets(msg.pvp());
        });
    }

    private HornNetwork() {}

    record Packet<T>(CustomPacketPayload.Type<Packet<T>> type, T value) implements CustomPacketPayload {}

    record Message<T>(CustomPacketPayload.Type<Packet<T>> type, StreamCodec<RegistryFriendlyByteBuf, Packet<T>> codec) {
        Packet<T> wrap(T value) { return new Packet<>(type, value); }
    }

    private static <T> Message<T> message(String id, BiConsumer<RegistryFriendlyByteBuf, T> write,
                                          Function<RegistryFriendlyByteBuf, T> read) {
        var type = new CustomPacketPayload.Type<Packet<T>>(SoundHorn.id("v16/" + id));
        return new Message<>(type, StreamCodec.of(
                (buffer, packet) -> write.accept(buffer, packet.value()),
                buffer -> new Packet<>(type, read.apply(buffer))));
    }

    static void registerClientboundTypes() {
        HornPlatform.clientbound(OPEN_MANUAL);
        HornPlatform.clientbound(PLAY_RECORDING);
        HornPlatform.clientbound(TAPE_ACK);
        HornPlatform.clientbound(PLAY_RELEASE);
        HornPlatform.clientbound(MOVE_RELEASE);
        HornPlatform.clientbound(BLAST_VISUAL);
        HornPlatform.clientbound(BLAST_SKY);
        HornPlatform.clientbound(INPUT_POLICY);
        HornPlatform.clientbound(COOLDOWN_POLICY);
    }

    private static <T> void listen(Message<T> message, BiConsumer<ServerPlayer, T> handler) {
        HornPlatform.listenServer(message, handler);
    }

    private static <T> void listenClient(Message<T> message, Consumer<T> handler) {
        HornPlatform.listenClient(message, handler);
    }

    private static <T> void send(Message<T> message, T value) {
        HornPlatform.sendToServer(message.wrap(value));
    }

    private static <T> void send(ServerPlayer player, Message<T> message, T value) {
        HornPlatform.sendToPlayer(player, message.wrap(value));
    }

    private static void writePosition(FriendlyByteBuf buffer, Vec3 position) {
        buffer.writeDouble(position.x);
        buffer.writeDouble(position.y);
        buffer.writeDouble(position.z);
    }

    private static Vec3 readPosition(FriendlyByteBuf buffer) {
        return new Vec3(buffer.readDouble(), buffer.readDouble(), buffer.readDouble());
    }

    public static void begin(long session) { send(BEGIN, new Begin(session)); }
    /** -1 selects automatic charging. Otherwise the value is calibrated intensity in thousandths. */
    public static void release(long session, int intensity) { send(RELEASE, new Release(session, intensity)); }
    public static void cancel(long session) { send(CANCEL, new Cancel(session)); }
    public static void record(int menu, UUID id, byte[] audio) {
        TapePackets.upload(menu, id, audio, msg -> send(RECORD, msg));
    }
    public static void previewTape(int request, UUID id) { send(PREVIEW_TAPE, new TapePackets.Preview(request, id)); }
    public static void openMenu(int selected) { send(OPEN_MENU, new OpenMenu(selected)); }

    static void openManual(ServerPlayer player, long discovered, UUID recording) {
        var manager = player.level().getServer().getRecipeManager();
        Map<String, Optional<RecipeDisplay>> recipes = new HashMap<>();
        for (String id : HornManual.RECIPES) {
            var key = ResourceKey.create(Registries.RECIPE, SoundHorn.id(id));
            manager.byKey(key).ifPresent(recipe -> recipes.put(id, recipe.value().display().stream().findFirst()));
        }
        send(player, OPEN_MANUAL, new OpenManual(discovered, recording, recipes));
    }

    static void sendInputPolicy(ServerPlayer player) {
        boolean pvp = HornServerPolicy.allowsPvpDamage() && player.level().isPvpAllowed();
        send(player, INPUT_POLICY, new InputPolicy(HornRules.ALLOW_MIC.get(), HornRules.microphoneOutput(1F),
                HornRules.allowRecordedTapes(), pvp));
        send(player, COOLDOWN_POLICY, HornServerPolicy.cooldownEnabled());
    }

    private static void receiveTape(ServerPlayer player, TapePackets.Upload msg) {
        HornRecordings.receive(player, msg, id -> send(player, TAPE_ACK, id),
                key -> player.sendOverlayMessage(Component.translatable(key)));
    }

    private static void previewTape(ServerPlayer player, TapePackets.Preview msg) {
        HornRecordings.preview(player, msg, audio -> send(player, PLAY_RECORDING, audio));
    }

    static void playRecording(ServerPlayer player, UUID id, HornParts.Module module, float pitch, int distance) {
        HornRecordings.play(player, id, module, pitch, distance, player.level().players(),
                (listener, audio) -> send(listener, PLAY_RECORDING, audio));
    }

    static void playRelease(ServerPlayer player, HornParts.Module module, HornParts.Tape tape, boolean sculk,
                            float pitch, int distance) {
        var level = player.level();
        var origin = player.getEyePosition();
        var packet = new PlayRelease(module, tape, sculk, pitch, player.getId(), distance, origin);
        double maximum = distance * HornMath.MAX_SOUND_DISTANCE_SCALE;
        for (ServerPlayer listener : level.players()) {
            if (listener.getEyePosition().distanceToSqr(origin) <= maximum * maximum) {
                send(listener, PLAY_RELEASE, packet);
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
            if (player.isRemoved() || player.level() != follow.level || tick - follow.started >= RELEASE_AUDIO_TICKS) {
                entries.remove();
                continue;
            }
            var position = player.getEyePosition();
            if (position.distanceToSqr(follow.lastPosition) < 0.0004) continue;
            follow.lastPosition = position;
            var packet = new MoveReleaseAudio(player.getId(), position);
            for (ServerPlayer listener : follow.listeners) {
                if (!listener.isRemoved() && listener.level() == follow.level) {
                    send(listener, MOVE_RELEASE, packet);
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
        for (ServerPlayer viewer : player.level().players()) {
            if (viewer == player || viewer.distanceToSqr(origin) <= 96 * 96 || viewer.distanceToSqr(end) <= 128 * 128) {
                send(viewer, BLAST_VISUAL, packet);
            }
        }
    }

    static void blastSky(ServerPlayer player, boolean active) {
        send(player, BLAST_SKY, new BlastSky(player.level().dimension(), active));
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
    private record PlayRelease(HornParts.Module module, HornParts.Tape tape, boolean sculk, float pitch,
                               int playerId, int distance, Vec3 origin) {}
    private record OpenMenu(int selected) {}
    private record OpenManual(long discovered, UUID recording, Map<String, Optional<RecipeDisplay>> recipes) {}
    private record BlastVisual(Vec3 origin, Vec3 end, Vec3 normal, float power, float craterRadius) {}
    private record BlastSky(ResourceKey<Level> dimension, boolean active) {}
    private record InputPolicy(boolean allowed, float cap, boolean recordings, boolean pvp) {}
}
