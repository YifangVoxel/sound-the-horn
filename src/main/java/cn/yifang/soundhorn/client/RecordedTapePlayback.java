package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.TapePackets;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import cn.yifang.soundhorn.HornSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.loading.FMLPaths;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class RecordedTapePlayback {
    private static final Path DIRECTORY = FMLPaths.GAMEDIR.get().resolve("soundhorn-recordings");

    private RecordedTapePlayback() {}

    private static Path file(UUID id) { return DIRECTORY.resolve(id + ".pcm"); }

    static void save(UUID id, byte[] data) throws IOException {
        if (data.length != MicInput.TAPE_BYTES) throw new IOException("Invalid recording length");
        Files.createDirectories(DIRECTORY);
        Files.write(file(id), data, java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
    }

    static boolean exists(UUID id) {
        try {
            return Files.size(file(id)) == TapePackets.AUDIO_BYTES;
        } catch (IOException error) {
            return false;
        }
    }

    static byte[] readLocal(UUID id) {
        try (var input = Files.newInputStream(file(id))) {
            byte[] audio = input.readNBytes(TapePackets.AUDIO_BYTES + 1);
            return audio.length == TapePackets.AUDIO_BYTES ? audio : null;
        } catch (IOException error) {
            return null;
        }
    }

    public static void setAllowed(boolean allowed) { ClientTapeTransfer.setAllowed(allowed); }

    public static void acknowledge(UUID id) { ClientTapeTransfer.acknowledge(id); }

    public static void receive(TapePackets.Audio packet) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) return;
        boolean preview = packet.request() != TapePackets.Audio.RELEASE;
        if (preview && !ClientTapeTransfer.acceptPreview(packet.request())) return;
        if (packet.data().length != TapePackets.AUDIO_BYTES) {
            if (preview) minecraft.gui.setOverlayMessage(Component.translatable("record.soundhorn.missing"), false);
            return;
        }
        minecraft.getSoundManager().play(new TapeSound(packet, preview, minecraft.player.getId() == packet.playerId()));
    }

    private static final class TapeSound extends AbstractTickableSoundInstance {
        private final byte[] audio;
        private final int playerId;
        private final net.minecraft.client.multiplayer.ClientLevel level;
        private Vec3 lastPosition;
        private final HornParts.Module module;
        private final int distance;
        TapeSound(TapePackets.Audio packet, boolean preview, boolean self) {
            super(HornSounds.RECORDING.get(), preview ? SoundSource.MASTER : SoundSource.PLAYERS,
                    SoundInstance.createUnseededRandom());
            this.audio = packet.data();
            this.module = packet.module();
            this.distance = packet.distance();
            this.playerId = packet.playerId();
            this.level = Minecraft.getInstance().level;
            this.lastPosition = packet.origin();
            this.pitch = packet.pitch();
            volume = 0.65F * MicInput.playbackVolume * HornMath.modulePlaybackGain(module);
            relative = preview || self;
            attenuation = relative ? Attenuation.NONE : Attenuation.LINEAR;
            tick();
        }

        @Override public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            var events = super.resolve(manager);
            if (!relative) sound = HornReverb.withDistance(sound, distance);
            return events;
        }

        @Override public void tick() {
            if (Minecraft.getInstance().level != level) {
                stop();
                return;
            }
            if (relative) return;
            if (level.getEntity(playerId) instanceof Player player) lastPosition = player.getEyePosition();
            x = lastPosition.x;
            y = lastPosition.y;
            z = lastPosition.z;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop) {
            return CompletableFuture.supplyAsync(() -> HornReverb.process(new PcmStream(audio), module),
                    net.minecraft.Util.backgroundExecutor());
        }
    }

    private static final class PcmStream implements AudioStream {
        private final byte[] audio;
        private int offset;

        PcmStream(byte[] audio) { this.audio = audio; }

        @Override public AudioFormat getFormat() { return MicInput.FORMAT; }
        @Override public void close() {}

        @Override
        public ByteBuffer read(int bytes) {
            int count = Math.min(bytes, audio.length - offset);
            if (count == 0) return null;
            var buffer = ByteBuffer.allocateDirect(count);
            buffer.put(audio, offset, count);
            offset += count;
            return buffer.flip();
        }
    }
}
