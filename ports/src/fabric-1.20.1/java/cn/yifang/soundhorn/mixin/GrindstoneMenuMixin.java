package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.GrindstoneMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GrindstoneMenu.class)
abstract class GrindstoneMenuMixin {
    @Shadow @Final private Container resultSlots;
    @Shadow @Final private Container repairSlots;

    @Inject(method = "createResult", at = @At("HEAD"), cancellable = true)
    private void soundhorn$protectParts(CallbackInfo ci) {
        if (!repairSlots.getItem(0).is(SoundHorn.HORN.get()) || !repairSlots.getItem(1).is(SoundHorn.HORN.get())) {
            return;
        }
        resultSlots.setItem(0, ItemStack.EMPTY);
        ((GrindstoneMenu) (Object) this).broadcastChanges();
        ci.cancel();
    }
}
