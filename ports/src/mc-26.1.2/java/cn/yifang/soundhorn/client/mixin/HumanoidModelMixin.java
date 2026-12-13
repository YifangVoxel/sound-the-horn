package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.HornPose;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
abstract class HumanoidModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/model/HumanoidModel;setupAttackAnimation(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V"))
    private void soundhorn$pose(HumanoidRenderState state, CallbackInfo ci) {
        var level = Minecraft.getInstance().level;
        if (level != null && state instanceof AvatarRenderState avatar && level.getEntity(avatar.id) instanceof LivingEntity entity) {
            HornPose.poseArm((HumanoidModel<?>) (Object) this, entity);
        }
    }
}
