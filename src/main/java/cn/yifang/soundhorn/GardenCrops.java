package cn.yifang.soundhorn;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.PitcherCropBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;

final class GardenCrops {
    private GardenCrops() {}

    static boolean canBreak(BlockState state) {
        if (state.is(Blocks.MELON_STEM) || state.is(Blocks.ATTACHED_MELON_STEM)
                || state.is(Blocks.PUMPKIN_STEM) || state.is(Blocks.ATTACHED_PUMPKIN_STEM)) return false;
        if (state.getBlock() instanceof CropBlock crop) return crop.isMaxAge(state);
        if (state.is(Blocks.NETHER_WART)) return state.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
        if (state.is(Blocks.COCOA)) return state.getValue(CocoaBlock.AGE) == CocoaBlock.MAX_AGE;
        if (state.is(Blocks.SWEET_BERRY_BUSH)) {
            return state.getValue(SweetBerryBushBlock.AGE) == SweetBerryBushBlock.MAX_AGE;
        }
        if (state.is(Blocks.PITCHER_CROP)) return state.getValue(PitcherCropBlock.AGE) == PitcherCropBlock.MAX_AGE;
        return true;
    }
}
