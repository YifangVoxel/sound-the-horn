package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastRoarEffects;
import cn.yifang.soundhorn.client.HornClient;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class CameraMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void soundhorn$shake(CameraRenderState state, float partial, CallbackInfo ci) {
        var camera = (Camera) (Object) this;
        if (!net.minecraft.client.Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        var angles = new Vector3f();
        HornClient.drawCamera(camera, partial, angles);
        BlastRoarEffects.shake(camera, partial, angles);
        if (angles.lengthSquared() == 0) return;
        float radians = (float) (Math.PI / 180.0);
        // Terrain and entities share the world projection, while chunk culling keeps the base camera.
        state.projectionMatrix.rotateYXZ(angles.y * radians, -angles.x * radians, -angles.z * radians);
    }
}
