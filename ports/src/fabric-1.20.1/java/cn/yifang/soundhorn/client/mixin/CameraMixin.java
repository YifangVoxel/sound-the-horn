package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.BlastRoarEffects;
import cn.yifang.soundhorn.client.HornClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
abstract class CameraMixin {
    @Inject(method = "bobHurt", at = @At("RETURN"))
    private void soundhorn$shake(PoseStack pose, float partial, CallbackInfo ci) {
        if (!Minecraft.getInstance().options.getCameraType().isFirstPerson()) return;
        var camera = ((GameRenderer) (Object) this).getMainCamera();
        var angles = new Vector3f();
        HornClient.drawCamera(camera, partial, angles);
        BlastRoarEffects.shake(camera, partial, angles);
        if (angles.lengthSquared() == 0) return;
        float radians = (float) (Math.PI / 180.0);
        pose.last().pose().rotateYXZ(angles.y * radians, -angles.x * radians, -angles.z * radians);
    }
}
