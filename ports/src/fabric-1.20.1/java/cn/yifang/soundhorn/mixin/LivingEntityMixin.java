package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.HornUse;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LivingEntity.class)
abstract class LivingEntityMixin {
    @Inject(method = "knockback", at = @At("HEAD"), cancellable = true)
    private void soundhorn$knockback(double strength, double x, double z, CallbackInfo ci) {
        if (HornUse.suppressKnockback((LivingEntity) (Object) this)) ci.cancel();
    }
}
