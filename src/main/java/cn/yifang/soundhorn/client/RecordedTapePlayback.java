package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornSounds;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import javax.annotation.Nullable;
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

    static boolean available() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server != null && !server.isPublished();
    }

    static void save(UUID id, byte[] data) throws IOException {
        if (data.length != MicInput.TAPE_BYTES) throw new IOException("Invalid recording length");
        Files.createDirectories(DIRECTORY);
        Files.write(file(id), data, java.nio.file.StandardOpenOption.CREATE_NEW, java.nio.file.StandardOpenOption.WRITE);
    }

    static boolean exists(UUID id) {
        try {
            return Files.size(file(id)) == MicInput.TAPE_BYTES;
        } catch (IOException error) {
            return false;
        }
    }

    static boolean preview(UUID id, HornParts.Module module) {
        return play(id, module, 1F, null, 16);
    }

    public static void play(UUID id, HornParts.Module module, float pitch, int playerId, int distance) {
        var level = Minecraft.getInstance().level;
        if (level != null && level.getEntity(playerId) instanceof Player player) play(id, module, pitch, player, distance);
    }

    private static boolean play(UUID id, HornParts.Module module, float pitch, @Nullable Player player, int distance) {
        if (!available() || !exists(id)) return false;
        Minecraft.getInstance().getSoundManager().play(new TapeSound(id, module, pitch, player, distance));
        return true;
    }

    private static final class TapeSound extends AbstractTickableSoundInstance {
        private final UUID id;
        private final HornParts.Module module;
        private final int distance;
        @Nullable private final Player player;

        TapeSound(UUID id, HornParts.Module module, float pitch, @Nullable Player player, int distance) {
            super(HornSounds.RECORDING.get(), player == null ? SoundSource.MASTER : SoundSource.PLAYERS,
                    SoundInstance.createUnseededRandom());
            this.id = id;
            this.module = module;
            this.distance = distance;
            this.player = player;
            this.pitch = pitch;
            volume = 0.65F * MicInput.playbackVolume * (module == HornParts.Module.BLAST_ROAR ? 1.25F : 1F);
            relative = player == null || player == Minecraft.getInstance().player;
            attenuation = relative ? Attenuation.NONE : Attenuation.LINEAR;
            tick();
        }

        @Override public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            var events = super.resolve(manager);
            if (!relative) sound = HornReverb.withDistance(sound, distance);
            return events;
        }

        @Override public void tick() {
            if (relative || player == null) return;
            if (player.isRemoved()) {
                stop();
                return;
            }
            x = player.getX();
            y = player.getEyeY();
            z = player.getZ();
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop) {
            return CompletableFuture.supplyAsync(() -> {
                byte[] audio = new byte[0];
                Path path = file(id);
                try (var input = Files.newInputStream(path)) {
                    byte[] bytes = input.readNBytes(MicInput.TAPE_BYTES + 1);
                    if (bytes.length == MicInput.TAPE_BYTES) audio = bytes;
                } catch (IOException error) {
                    LogUtils.getLogger().debug("Could not read horn tape", error);
                }
                AudioStream stream = new PcmStream(audio);
                return audio.length == 0 ? stream : HornReverb.process(stream, module);
            }, net.minecraft.Util.backgroundExecutor());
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
