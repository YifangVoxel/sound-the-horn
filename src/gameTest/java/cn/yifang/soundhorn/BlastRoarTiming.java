package cn.yifang.soundhorn;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SoundHorn.ID)
@PrefixGameTestTemplate(false)
public class BlastRoarTiming {
    @GameTest(template = "empty", batch = "blast_timing", timeoutTicks = 120)
    public static void benchmark(GameTestHelper helper) {
        if (!Boolean.getBoolean("soundhorn.benchmark")) {
            helper.succeed();
            return;
        }
        var level = helper.getLevel();
        var player = HornGameTests.player(helper);
        var center = helper.absolutePos(new BlockPos(2, 144, 2));
        var pos = new BlockPos.MutableBlockPos();
        var stone = Blocks.STONE.defaultBlockState();
        Vec3 target = Vec3.atCenterOf(center);
        player.teleportTo(level, target.x, center.getY() + 35, target.z, 0, 90);
        player.setNoGravity(true);
        helper.runAfterDelay(24, () -> {
            int written = 0;
            for (int sample = 0; sample < 4; sample++) {
                for (int x = -63; x <= 63; x++) {
                    for (int z = -63; z <= 63; z++) {
                        if (x * x + z * z >= 63 * 63 || !level.hasChunk((center.getX() + x) >> 4, (center.getZ() + z) >> 4)) continue;
                        int depth = (int) Math.ceil(54 * Math.sqrt(1 - (x * x + z * z) / (64. * 64)));
                        for (int y = -depth; y <= 0; y++) {
                            if (level.setBlock(pos.setWithOffset(center, x, y, z), stone, Block.UPDATE_KNOWN_SHAPE)) written++;
                        }
                    }
                }
                int blocks = written;
                written = 0;
                long start = System.nanoTime();
                BlastRoar.fire(player, new Vec3(0, -1, 0), 1);
                com.mojang.logging.LogUtils.getLogger().info("BLAST_BENCH {} blocks={} fireMs={}", sample, blocks,
                        (System.nanoTime() - start) / 1_000_000.0);
                helper.assertTrue(level.isEmptyBlock(center) && level.isEmptyBlock(center.below(53)), "Full crater must be visible on return");
            }
            level.getServer().getPlayerList().remove(player);
            helper.succeed();
        });
    }
}
