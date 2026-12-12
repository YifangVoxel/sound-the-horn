package cn.yifang.soundhorn.mixin;

import cn.yifang.soundhorn.HornEnchantments;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

@Mixin(EnchantmentHelper.class)
abstract class EnchantmentHelperMixin {
    @ModifyReturnValue(method = "getAvailableEnchantmentResults", at = @At("RETURN"))
    private static List<EnchantmentInstance> soundhorn$filter(List<EnchantmentInstance> results, int power,
                                                              ItemStack stack, boolean allowTreasure) {
        if (!stack.is(Items.BOOK)) {
            results.removeIf(entry -> HornEnchantments.isHornEnchantment(entry.enchantment)
                    && !entry.enchantment.canEnchant(stack));
        }
        return results;
    }
}
