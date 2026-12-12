package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastAtmosphere;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    @Shadow private static float fogRed;
    @Shadow private static float fogGreen;
    @Shadow private static float fogBlue;

    @Inject(method = "setupColor", at = @At(value = "INVOKE", ordinal = 1,
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;clearColor(FFFF)V"))
    private static void soundhorn$tint(Camera camera, float partial, ClientLevel level, int distance,
                                       float bossTint, CallbackInfo ci) {
        var color = new Vector3f(fogRed, fogGreen, fogBlue);
        BlastAtmosphere.tintFog(camera, partial, color);
        fogRed = color.x;
        fogGreen = color.y;
        fogBlue = color.z;
    }
}
