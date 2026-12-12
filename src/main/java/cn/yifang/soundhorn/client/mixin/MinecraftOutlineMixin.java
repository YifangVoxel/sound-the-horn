package cn.yifang.soundhorn.client.mixin;

import cn.yifang.soundhorn.client.SculkSense;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
abstract class MinecraftOutlineMixin {
    @Inject(method = {"shouldEntityAppearGlowing", "m_91314_"}, at = @At("HEAD"), cancellable = true, remap = false)
    private void soundhorn$highlight(Entity entity, CallbackInfoReturnable<Boolean> result) {
        if (SculkSense.highlights(entity)) result.setReturnValue(true);
    }
}
