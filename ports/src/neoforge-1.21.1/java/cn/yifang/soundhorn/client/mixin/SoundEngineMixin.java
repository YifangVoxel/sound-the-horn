package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornReverb;
import cn.yifang.soundhorn.client.HornSoundStream;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;


@Mixin(SoundEngine.class)
abstract class SoundEngineMixin {
    @Shadow public abstract void play(SoundInstance sound);
    @Unique private boolean soundhorn$replaying;

    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void soundhorn$process(SoundInstance sound, CallbackInfo ci) {
        if (soundhorn$replaying) return;
        SoundInstance replacement = HornReverb.filter(sound);
        if (replacement == sound) return;
        ci.cancel();
        if (replacement == null) return;
        soundhorn$replaying = true;
        try {
            play(replacement);
        } finally {
            soundhorn$replaying = false;
        }
    }

    @WrapOperation(method = "play", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/resources/sounds/Sound;shouldStream()Z"))
    private boolean soundhorn$needsStream(Sound selected, Operation<Boolean> original, SoundInstance sound) {
        return sound instanceof HornSoundStream || original.call(selected);
    }

}
