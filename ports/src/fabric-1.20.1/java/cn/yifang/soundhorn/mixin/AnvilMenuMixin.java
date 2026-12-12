package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AnvilMenu.class)
abstract class AnvilMenuMixin {
    @Inject(method = "createResult", at = @At("TAIL"))
    private void soundhorn$protectParts(CallbackInfo ci) {
        AnvilMenu menu = (AnvilMenu) (Object) this;
        if (!menu.getSlot(0).getItem().is(SoundHorn.HORN.get()) || !menu.getSlot(1).getItem().is(SoundHorn.HORN.get())) {
            return;
        }
        menu.getSlot(2).set(ItemStack.EMPTY);
        menu.broadcastChanges();
    }
}
