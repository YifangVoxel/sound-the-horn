package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.CustomData;
import java.util.List;
import java.util.UUID;

public final class RecordedTapeItem extends Item {
    private static final String RECORDING = "Recording";

    RecordedTapeItem() { super(SoundHorn.itemProperties("recorded_tape")); }

    @Nullable
    public static UUID id(ItemStack stack) {
        if (!stack.is(SoundHorn.RECORDED.get())) return null;
        var data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return data.read(RECORDING, net.minecraft.core.UUIDUtil.CODEC).orElse(null);
    }

    static ItemStack create(UUID id) {
        ItemStack stack = new ItemStack(SoundHorn.RECORDED.get());
        CustomData.update(DataComponents.CUSTOM_DATA, stack, data -> data.store(RECORDING, net.minecraft.core.UUIDUtil.CODEC, id));
        return stack;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return id(stack) != null || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("tooltip.soundhorn.tape_type").withStyle(ChatFormatting.LIGHT_PURPLE));
        lines.accept(Component.translatable("tooltip.soundhorn.recorded_tape").withStyle(ChatFormatting.GRAY));
    }
}
