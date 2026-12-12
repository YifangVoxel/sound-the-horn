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

final class PresetTapeItem extends Item {
    final HornParts.Tape tape;
    private final boolean treasure;

    PresetTapeItem(HornParts.Tape tape, boolean treasure) {
        super(treasure ? new Properties().rarity(net.minecraft.world.item.Rarity.RARE) : new Properties());
        this.tape = tape;
        this.treasure = treasure;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        String type = treasure ? "tooltip.soundhorn.treasure_tape_type" : "tooltip.soundhorn.tape_type";
        lines.add(Component.translatable(type).withStyle(ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable("tooltip.soundhorn.tape_copy").withStyle(ChatFormatting.WHITE));
        if (HornSounds.charge(tape) != null) {
            lines.add(Component.translatable("tooltip.soundhorn.tape_charge").withStyle(ChatFormatting.GRAY));
        }
        if (!treasure) {
            lines.add(Component.translatable("tooltip.soundhorn.tape_source." + tape.key()).withStyle(ChatFormatting.GRAY));
        }
    }
}
