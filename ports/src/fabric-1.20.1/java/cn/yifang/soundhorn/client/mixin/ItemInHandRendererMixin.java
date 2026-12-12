package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.SoundHorn;
import cn.yifang.soundhorn.client.HornPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Shadow public abstract void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext display,
            boolean left, PoseStack pose, MultiBufferSource buffers, int light);

    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void soundhorn$render(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
            float swing, ItemStack stack, float equip, PoseStack pose, MultiBufferSource buffers, int light,
            CallbackInfo ci) {
        if (!(player instanceof LocalPlayer local) || hand != InteractionHand.MAIN_HAND || !stack.is(SoundHorn.HORN.get())) {
            return;
        }
        var arm = local.getMainArm();
        boolean left = arm == HumanoidArm.LEFT;
        pose.pushPose();
        if (HornPose.applyHandTransform(pose, local, arm, stack, partial, equip, swing)) {
            renderItem(local, stack, left ? ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    : ItemDisplayContext.FIRST_PERSON_RIGHT_HAND, left, pose, buffers, light);
            ci.cancel();
        }
        pose.popPose();
    }
}
