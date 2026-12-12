package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornReverb;
import cn.yifang.soundhorn.client.HornSoundStream;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.client.sounds.SoundEngine.PlayResult;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.concurrent.CompletableFuture;

@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow public abstract PlayResult play(SoundInstance sound);
    @Unique private boolean soundhorn$replaying;

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void soundhorn$process(SoundInstance sound, CallbackInfoReturnable<PlayResult> ci) {
        if (soundhorn$replaying) return;
        SoundInstance replacement = HornReverb.filter(sound);
        if (replacement == sound) return;
        if (replacement == null) {
            ci.setReturnValue(PlayResult.NOT_STARTED);
            return;
        }
        soundhorn$replaying = true;
        try {
            ci.setReturnValue(play(replacement));
        } finally {
            soundhorn$replaying = false;
        }
    }

    @WrapOperation(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/sounds/Sound;shouldStream()Z"))
    private boolean soundhorn$needsStream(Sound selected, Operation<Boolean> original, SoundInstance sound) {
        return sound instanceof HornSoundStream || original.call(selected);
    }

    @WrapOperation(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/sounds/SoundBufferLibrary;getStream(Lnet/minecraft/resources/Identifier;Z)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<AudioStream> soundhorn$stream(SoundBufferLibrary library, Identifier id,
            boolean loop, Operation<CompletableFuture<AudioStream>> original, SoundInstance sound) {
        if (sound instanceof HornSoundStream stream) return stream.getStream(library, sound.getSound(), loop);
        return original.call(library, id, loop);
    }
}
