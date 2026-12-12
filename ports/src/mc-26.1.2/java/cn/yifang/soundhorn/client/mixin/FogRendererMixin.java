package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastAtmosphere;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FogRenderer.class)
abstract class FogRendererMixin {
    @Inject(method = "computeFogColor", at = @At("TAIL"))
    private void soundhorn$tint(Camera camera, float partialTick, ClientLevel level, int viewDistance,
                                float darken, Vector4f output, CallbackInfo ci) {
        var color = new Vector3f(output.x, output.y, output.z);
        BlastAtmosphere.tintFog(camera, partialTick, color);
        output.set(color.x, color.y, color.z, output.w);
    }
}
