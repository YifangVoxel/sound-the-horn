package cn.yifang.soundhorn;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SculkShriekerBlock;

import java.util.List;

final class SculkShriekCoreItem extends Item {
    SculkShriekCoreItem() {
        super(SoundHorn.itemProperties("sculk_trim").rarity(Rarity.RARE));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        var pos = context.getClickedPos();
        var state = level.getBlockState(pos);
        if (!state.is(Blocks.SCULK_SHRIEKER) || state.getValue(SculkShriekerBlock.CAN_SUMMON)) {
            return InteractionResult.PASS;
        }
        var player = context.getPlayer();
        if (player == null || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())) {
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide()) {
            if (!level.setBlock(pos, state.setValue(SculkShriekerBlock.CAN_SUMMON, true), Block.UPDATE_ALL)) {
                return InteractionResult.FAIL;
            }
            context.getItemInHand().shrink(1);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, net.minecraft.world.item.component.TooltipDisplay display, java.util.function.Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(Component.translatable("tooltip.soundhorn.trim_use").withStyle(ChatFormatting.GRAY));
        lines.accept(Component.translatable("tooltip.soundhorn.trim_shrieker").withStyle(ChatFormatting.GRAY));
    }
}
