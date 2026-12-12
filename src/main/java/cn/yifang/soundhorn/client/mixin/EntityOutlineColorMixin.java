package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.HornMath;
import cn.yifang.soundhorn.client.SculkSense;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class EntityOutlineColorMixin {
    @Inject(method = {"getTeamColor", "m_19876_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void soundhorn$outlineColor(CallbackInfoReturnable<Integer> result) {
        if (SculkSense.highlights((Entity) (Object) this)) result.setReturnValue(HornMath.SCULK_COLOR);
    }
}
