package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.SoundHorn;
import cn.yifang.soundhorn.client.HornPose;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ItemRenderer.class)
abstract class ItemRendererMixin {
    @Unique private LivingEntity soundhorn$owner;

    @WrapOperation(method = "renderStatic(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/world/level/Level;III)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/entity/ItemRenderer;render(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILnet/minecraft/client/resources/model/BakedModel;)V"))
    private void soundhorn$render(ItemRenderer renderer, ItemStack stack, ItemDisplayContext display, boolean left,
            PoseStack pose, MultiBufferSource buffers, int light, int overlay, BakedModel model,
            Operation<Void> original, LivingEntity owner) {
        var previous = soundhorn$owner;
        soundhorn$owner = owner;
        try {
            original.call(renderer, stack, display, left, pose, buffers, light, overlay, model);
        } finally {
            soundhorn$owner = previous;
        }
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/neoforged/neoforge/client/ClientHooks;handleCameraTransforms(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/item/ItemDisplayContext;Z)Lnet/minecraft/client/resources/model/BakedModel;"))
    private BakedModel soundhorn$transform(PoseStack pose, BakedModel model, ItemDisplayContext display, boolean left,
                                          Operation<BakedModel> original, ItemStack stack) {
        var owner = soundhorn$owner;
        if (owner != null && stack == owner.getMainHandItem() && stack.is(SoundHorn.HORN.get())
                && HornPose.transformHeld(owner, display, pose, left)) {
            return model;
        }
        return original.call(pose, model, display, left);
    }
}
