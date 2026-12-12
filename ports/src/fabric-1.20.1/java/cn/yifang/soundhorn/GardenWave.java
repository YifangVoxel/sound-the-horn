package cn.yifang.soundhorn;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.TallGrassBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.Comparator;
import java.util.List;
import java.util.stream.StreamSupport;

final class GardenWave {
    private GardenWave() {}

    static void use(ServerPlayer player, double radius) {
        var level = player.serverLevel();
        GameType mode = player.gameMode.getGameModeForPlayer();
        if (mode != GameType.SURVIVAL && mode != GameType.CREATIVE) return;
        BlockPos center = player.blockPosition();
        int extent = (int) Math.ceil(radius);
        var candidates = StreamSupport.stream(BlockPos.betweenClosed(center.offset(-extent, -1, -extent),
                        center.offset(extent, 3, extent)).spliterator(), false)
                .filter(pos -> horizontalDistanceSquared(player, pos) <= radius * radius)
                .map(BlockPos::immutable)
                .sorted(Comparator.comparingDouble((BlockPos pos) -> horizontalDistanceSquared(player, pos))
                        .thenComparingInt(pos -> -pos.getY()))
                .toList();
        int processed = 0;
        var allowedPlants = HornRules.gardenPlants();
        ItemStack shears = new ItemStack(Items.SHEARS);
        for (BlockPos pos : candidates) {
            if (processed == 32) break;
            if (!level.hasChunkAt(pos) || !player.mayInteract(level, pos)) continue;
            var state = level.getBlockState(pos);
            if (!state.is(allowedPlants)) continue;
            Block block = state.getBlock();
            boolean column = state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE);
            if (column && level.getBlockState(pos.above()).is(block)) continue;
            if (!column && !state.is(BlockTags.LEAVES) && pos.getY() > center.getY() + 1) continue;
            if (block instanceof CropBlock crop && !crop.isMaxAge(state)) continue;
            if (block instanceof DoublePlantBlock && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) continue;
            if (level.getBlockEntity(pos) != null || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos, state, null)
                    || !level.getBlockState(pos).equals(state)) continue;
            if (block instanceof DoublePlantBlock) {
                var upper = level.getBlockState(pos.above());
                if (upper.is(block) && (!player.mayInteract(level, pos.above())
                        || !PlayerBlockBreakEvents.BEFORE.invoker().beforeBlockBreak(level, player, pos.above(), upper, null)
                        || !level.getBlockState(pos.above()).equals(upper)
                        || !level.getBlockState(pos).equals(state))) continue;
            }
            // Keep the normal loot table, using shears for grasses that otherwise usually drop nothing.
            boolean shearable = block instanceof TallGrassBlock || state.is(Blocks.TALL_GRASS) || state.is(Blocks.LARGE_FERN);
            List<ItemStack> drops = mode == GameType.CREATIVE ? List.of()
                    : Block.getDrops(state, level, pos, null, player, shearable ? shears : ItemStack.EMPTY);
            if (!level.destroyBlock(pos, false, player)) continue;
            PlayerBlockBreakEvents.AFTER.invoker().afterBlockBreak(level, player, pos, state, null);
            drops.forEach(stack -> Block.popResource(level, pos, stack));
            processed++;
        }
    }

    private static double horizontalDistanceSquared(ServerPlayer player, BlockPos pos) {
        double x = pos.getX() + 0.5 - player.getX();
        double z = pos.getZ() + 0.5 - player.getZ();
        return x * x + z * z;
    }
}
