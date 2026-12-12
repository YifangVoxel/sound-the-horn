package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.SoundHorn;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.crafting.RepairItemRecipe;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RepairItemRecipe.class)
abstract class RepairItemRecipeMixin {
    @Inject(method = "matches(Lnet/minecraft/world/inventory/CraftingContainer;Lnet/minecraft/world/level/Level;)Z",
            at = @At("HEAD"), cancellable = true)
    private void soundhorn$protectParts(CraftingContainer grid, Level level, CallbackInfoReturnable<Boolean> result) {
        for (int i = 0; i < grid.getContainerSize(); i++) {
            if (grid.getItem(i).is(SoundHorn.HORN.get())) {
                result.setReturnValue(false);
                return;
            }
        }
    }
}
