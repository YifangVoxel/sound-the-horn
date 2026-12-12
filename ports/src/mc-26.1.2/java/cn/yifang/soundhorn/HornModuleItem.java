package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import java.util.List;

final class HornModuleItem extends Item {
    final HornParts.Module module;

    HornModuleItem(String name, HornParts.Module module) {
        super(SoundHorn.itemProperties(name));
        this.module = module;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return module == HornParts.Module.BLAST_ROAR || super.isFoil(stack);
    }

    @Override
    public Component getName(ItemStack stack) {
        Component name = super.getName(stack);
        return module == HornParts.Module.BLAST_ROAR ? name.copy().withStyle(ChatFormatting.YELLOW) : name;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("tooltip.soundhorn.module_type").withStyle(ChatFormatting.AQUA));
        lines.accept(Component.translatable("screen.soundhorn." + module.key()).withStyle(ChatFormatting.WHITE));
        for (String detail : Component.translatable("tooltip.soundhorn.balance." + module.key()).getString().split("\n")) {
            lines.accept(Component.literal(detail).withStyle(ChatFormatting.GRAY));
        }
    }
}
