package cn.yifang.soundhorn.client;

import cn.yifang.soundhorn.SoundHorn;
import cn.yifang.soundhorn.HornParts;
import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.HornSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import cn.yifang.soundhorn.HornParts.Module;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.TickableSoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.sound.sampled.AudioFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.ArrayList;
import java.util.List;

@Mod.EventBusSubscriber(modid = SoundHorn.ID, value = Dist.CLIENT)
public final class HornReverb {
    private static final int MAX_SPATIAL_SOUNDS = 4;
    private static final long START_GRACE_NANOS = 250_000_000L;
    private static final List<Playback> spatial = new ArrayList<>(MAX_SPATIAL_SOUNDS);
    private static Playback preview;

    private HornReverb() {}

    public static void playRelease(Module module, HornParts.Tape tape, boolean sculk, float pitch,
                                   int playerId, int distance, Vec3 origin) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var sound = HornSounds.release(module, tape, sculk);
        if (sound != null) {
            boolean centered = mc.player != null && mc.player.getId() == playerId;
            mc.getSoundManager().play(new ReleasedSound(sound, pitch, mc.level, playerId, centered, distance, origin));
        }
    }

    static Sound withDistance(Sound sound, int distance) {
        int adjusted = Math.round(distance * MicInput.soundDistanceScale);
        return new Sound(sound.getLocation().toString(), sound.getVolume(), sound.getPitch(), sound.getWeight(),
                sound.getType(), sound.shouldStream(), sound.shouldPreload(), adjusted);
    }

    @SubscribeEvent
    public static void play(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null || !sound.getLocation().getNamespace().equals(SoundHorn.ID)) return;
        if (sound.getLocation().getPath().startsWith("charge_")) return;
        if (MicInput.playbackVolume == 0) {
            event.setSound(null);
            return;
        }
        ReleasedSound release = sound instanceof ReleasedSound emitted ? emitted : null;
        boolean isPreview = release == null && sound.getSource() == SoundSource.MASTER && sound.isRelative();
        String path = sound.getLocation().getPath();
        for (Module module : Module.values()) {
            if (path.startsWith(module.key() + ".")) {
                sound = new ProcessedSound(sound, module, MicInput.playbackVolume);
                break;
            }
        }
        long now = System.nanoTime();
        var playback = new Playback(sound, release, now);
        if (isPreview) preview = playback;
        else {
            spatial.removeIf(entry -> !entry.active(now));
            if (spatial.size() >= MAX_SPATIAL_SOUNDS) {
                event.setSound(null);
                return;
            }
            spatial.add(playback);
        }
        event.setSound(sound);
    }

    public static void moveReleaseSound(int playerId, Vec3 position) {
        for (Playback playback : spatial) {
            ReleasedSound release = playback.release();
            if (release != null && !release.isRelative() && release.playerId == playerId) {
                release.lastServerPosition = position;
            }
        }
    }

    static boolean previewing() { return preview != null && preview.active(System.nanoTime()); }

    static boolean stopPreview() {
        ClientTapeTransfer.cancelPreview();
        boolean wasActive = previewing();
        if (preview != null) {
            Minecraft.getInstance().getSoundManager().stop(preview.sound());
            preview = null;
        }
        return wasActive;
    }

    private record Playback(SoundInstance sound, ReleasedSound release, long started) {
        boolean active(long now) {
            return now - started < START_GRACE_NANOS || Minecraft.getInstance().getSoundManager().isActive(sound);
        }
    }

    private static final class ReleasedSound extends AbstractTickableSoundInstance {
        private final ClientLevel level;
        private final int playerId;
        private final int distance;
        private Vec3 lastServerPosition;

        ReleasedSound(net.minecraft.sounds.SoundEvent sound, float pitch, ClientLevel level, int playerId,
                      boolean centered, int distance, Vec3 origin) {
            super(sound, SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.level = level;
            this.playerId = playerId;
            this.distance = distance;
            this.pitch = pitch;
            relative = centered;
            attenuation = centered ? Attenuation.NONE : Attenuation.LINEAR;
            volume = 0.65F;
            lastServerPosition = origin;
            tick();
        }

        @Override public void tick() {
            if (level != Minecraft.getInstance().level) {
                stop();
                return;
            }
            if (relative) return;
            Entity emitter = level.getEntity(playerId);
            Vec3 position = emitter == null ? lastServerPosition : emitter.getEyePosition();
            x = position.x;
            y = position.y;
            z = position.z;
        }
    }

    private static final class ProcessedSound extends AbstractTickableSoundInstance {
        private final SoundInstance original;
        private final Module module;
        private final float gain;

        ProcessedSound(SoundInstance original, Module module, float gain) {
            super(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(original.getLocation()),
                    original.getSource(), SoundInstance.createUnseededRandom());
            this.original = original;
            this.module = module;
            this.gain = gain;
            relative = original.isRelative();
            attenuation = original.getAttenuation();
        }

        @Override public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            var resolved = original.resolve(manager);
            sound = original instanceof ReleasedSound release ? withDistance(original.getSound(), release.distance)
                    : original.getSound();
            return resolved;
        }
        @Override public float getVolume() {
            return original.getVolume() * gain * HornMath.modulePlaybackGain(module);
        }
        @Override public float getPitch() { return original.getPitch(); }
        @Override public double getX() { return original.getX(); }
        @Override public double getY() { return original.getY(); }
        @Override public double getZ() { return original.getZ(); }
        @Override public boolean canPlaySound() { return original.canPlaySound(); }

        @Override public void tick() {
            if (original instanceof TickableSoundInstance moving) {
                moving.tick();
                if (moving.isStopped()) stop();
            }
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound selected, boolean loop) {
            return library.getStream(selected.getPath(), false).thenApply(source -> process(source, module));
        }
    }

    static AudioStream process(AudioStream source, Module module) {
        if (module == Module.BASIC || source.getFormat().getSampleSizeInBits() != 16) return source;
        HornFilter.Effect effect = switch (module) {
            case WHALE -> HornFilter.Effect.WHALE;
            case ELECTRIC -> HornFilter.Effect.ELECTRIC;
            case BASS -> HornFilter.Effect.BASS;
            case BLAST_ROAR -> HornFilter.Effect.BLAST_ROAR;
            case GARDEN -> HornFilter.Effect.GARDEN;
            case REVERSE -> HornFilter.Effect.REVERSE;
            case BASIC -> throw new IllegalArgumentException("Basic audio is unprocessed");
        };
        return new ReverbStream(module == Module.REVERSE ? new ReverseStream(source) : source, effect);
    }

    private static final class ReverseStream implements AudioStream {
        private final AudioStream source;
        private ByteBuffer reversed;

        ReverseStream(AudioStream source) { this.source = source; }
        @Override public AudioFormat getFormat() { return source.getFormat(); }
        @Override public void close() throws IOException { source.close(); }

        @Override public ByteBuffer read(int bytes) throws IOException {
            if (reversed == null) {
                int frame = getFormat().getFrameSize();
                int limit = (int) (getFormat().getSampleRate() * 8) * frame;
                var audio = new java.io.ByteArrayOutputStream();
                byte[] scratch = new byte[8192];
                while (audio.size() < limit) {
                    ByteBuffer chunk = source.read(Math.min(scratch.length, limit - audio.size()) / frame * frame);
                    if (chunk == null || !chunk.hasRemaining()) break;
                    int remaining = Math.min(chunk.remaining(), limit - audio.size());
                    while (remaining > 0) {
                        int count = Math.min(remaining, scratch.length);
                        chunk.get(scratch, 0, count);
                        audio.write(scratch, 0, count);
                        remaining -= count;
                    }
                }
                byte[] data = audio.toByteArray();
                reversed = ByteBuffer.allocateDirect(data.length);
                for (int i = data.length - frame; i >= 0; i -= frame) reversed.put(data, i, frame);
                reversed.flip();
            }
            if (!reversed.hasRemaining()) return null;
            int count = Math.min(bytes, reversed.remaining());
            ByteBuffer out = reversed.slice(reversed.position(), count);
            reversed.position(reversed.position() + count);
            return out;
        }
    }

    private static final class ReverbStream implements AudioStream {
        private final AudioStream source;
        private final AudioFormat format;
        private final HornFilter filter;
        private final int frameSize;
        private final int channels;
        private final int fadeBytes;
        private final ByteOrder order;
        private int tailBytes;
        private boolean ended;

        ReverbStream(AudioStream source, HornFilter.Effect effect) {
            this.source = source;
            format = source.getFormat();
            frameSize = format.getFrameSize();
            channels = format.getChannels();
            filter = new HornFilter(effect, format.getSampleRate(), channels);
            tailBytes = Math.round(format.getSampleRate() * effect.tailSeconds) * frameSize;
            fadeBytes = Math.max(frameSize, Math.round(format.getSampleRate() * 0.06F) * frameSize);
            order = format.isBigEndian() ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN;
        }

        @Override public AudioFormat getFormat() { return format; }

        @Override
        public ByteBuffer read(int bytes) throws IOException {
            bytes -= bytes % frameSize;
            ByteBuffer dry = ended ? null : source.read(bytes);
            int dryBytes = dry == null ? 0 : dry.remaining();
            dryBytes -= dryBytes % frameSize;
            if (dryBytes < bytes) ended = true;
            int tail = ended ? Math.min(tailBytes, bytes - dryBytes) : 0;
            if (dryBytes + tail == 0) return null;
            tailBytes -= tail;
            if (dry != null) dry.order(order);
            ByteBuffer output = ByteBuffer.allocateDirect(dryBytes + tail).order(order);
            for (int i = 0; i < dryBytes + tail; i += Short.BYTES) {
                short input = i < dryBytes ? dry.getShort() : 0;
                int channel = i / Short.BYTES % channels;
                short sample = filter.sample(input, channel);
                if (i >= dryBytes) {
                    int remaining = tailBytes + dryBytes + tail - i / frameSize * frameSize;
                    sample = (short) Math.round(sample * Math.min(1F, (float) remaining / fadeBytes));
                }
                output.putShort(sample);
            }
            return output.flip();
        }

        @Override public void close() throws IOException { source.close(); }
    }
}
