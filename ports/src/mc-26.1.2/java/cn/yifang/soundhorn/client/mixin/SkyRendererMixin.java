package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastAtmosphere;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
abstract class SkyRendererMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void soundhorn$tintSky(ClientLevel level, float partialTick, Camera camera, SkyRenderState state, CallbackInfo ci) {
        state.skyColor = BlastAtmosphere.tintSky(camera, partialTick, state.skyColor);
        state.sunriseAndSunsetColor = BlastAtmosphere.tintSky(camera, partialTick, state.sunriseAndSunsetColor);
    }
}
