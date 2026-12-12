package cn.yifang.soundhorn.client;

import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;

import java.util.concurrent.CompletableFuture;

public interface HornSoundStream {
    CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean loop);
}
