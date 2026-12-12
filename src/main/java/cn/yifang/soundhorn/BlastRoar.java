package cn.yifang.soundhorn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;

import java.util.BitSet;
import java.util.Set;

final class BlastRoar {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final Direction[] FACES = Direction.values();
    private static final Set<Block> BULK_TERRAIN = Set.of(Blocks.STONE, Blocks.DEEPSLATE, Blocks.TUFF,
            Blocks.ANDESITE, Blocks.GRANITE, Blocks.DIORITE, Blocks.CALCITE, Blocks.DIRT, Blocks.COARSE_DIRT,
            Blocks.SANDSTONE, Blocks.RED_SANDSTONE, Blocks.NETHERRACK, Blocks.BLACKSTONE, Blocks.BASALT, Blocks.END_STONE,
            Blocks.COAL_ORE, Blocks.IRON_ORE, Blocks.COPPER_ORE, Blocks.GOLD_ORE, Blocks.LAPIS_ORE,
            Blocks.DIAMOND_ORE, Blocks.EMERALD_ORE, Blocks.DEEPSLATE_COAL_ORE, Blocks.DEEPSLATE_IRON_ORE,
            Blocks.DEEPSLATE_COPPER_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.DEEPSLATE_LAPIS_ORE,
            Blocks.DEEPSLATE_DIAMOND_ORE, Blocks.DEEPSLATE_EMERALD_ORE, Blocks.NETHER_QUARTZ_ORE, Blocks.NETHER_GOLD_ORE);

    private static final class Excavation {
        private final BlockPos min;
        private final BlockPos max;
        private final int width;
        private final int layer;
        private final BitSet removed;
        private final BitSet deferred;
        private final BlockState[] original;

        Excavation(BlockPos min, BlockPos max) {
            this.min = min;
            this.max = max;
            width = max.getX() - min.getX() + 1;
            layer = width * (max.getZ() - min.getZ() + 1);
            int size = layer * (max.getY() - min.getY() + 1);
            removed = new BitSet(size);
            deferred = new BitSet(size);
            original = new BlockState[size];
        }

        private int index(int x, int y, int z) {
            return (y - min.getY()) * layer + (z - min.getZ()) * width + x - min.getX();
        }

        void record(BlockPos pos, BlockState state, boolean defer) {
            int index = index(pos.getX(), pos.getY(), pos.getZ());
            removed.set(index);
            if (defer) {
                deferred.set(index);
                original[index] = state;
            }
        }

        private boolean removed(int x, int y, int z) {
            return x >= min.getX() && x <= max.getX() && y >= min.getY() && y <= max.getY()
                    && z >= min.getZ() && z <= max.getZ() && removed.get(index(x, y, z));
        }

        void notifyBoundary(ServerLevel level) {
            var neighbor = new BlockPos.MutableBlockPos();
            for (int i = deferred.nextSetBit(0); i >= 0; i = deferred.nextSetBit(i + 1)) {
                int row = i % layer;
                int x = min.getX() + row % width;
                int y = min.getY() + i / layer;
                int z = min.getZ() + row / width;
                // Most of a large crater is surrounded by blocks already erased by this shot.
                if (x > min.getX() && x < max.getX() && y > min.getY() && y < max.getY()
                        && z > min.getZ() && z < max.getZ() && removed.get(i - 1) && removed.get(i + 1)
                        && removed.get(i - width) && removed.get(i + width)
                        && removed.get(i - layer) && removed.get(i + layer)) continue;
                BlockPos from = null;
                for (Direction face : FACES) {
                    neighbor.set(x + face.getStepX(), y + face.getStepY(), z + face.getStepZ());
                    if (removed(neighbor.getX(), neighbor.getY(), neighbor.getZ())
                            || level.isOutsideBuildHeight(neighbor)) continue;
                    LevelChunk chunk = level.getChunkSource().getChunkNow(neighbor.getX() >> 4, neighbor.getZ() >> 4);
                    if (chunk == null || chunk.getBlockState(neighbor).isAir()) continue;
                    if (from == null) {
                        from = new BlockPos(x, y, z);
                        level.sendBlockUpdated(from, original[i], AIR, Block.UPDATE_CLIENTS);
                    }
                    BlockPos to = neighbor.immutable();
                    level.neighborChanged(to, original[i].getBlock(), from);
                    level.neighborShapeChanged(face.getOpposite(), AIR, to, from,
                            Block.UPDATE_CLIENTS, Block.UPDATE_LIMIT - 1);
                }
            }
        }
    }

    private record Crater(Vec3 center, Vec3 normal, double radius) {
        boolean opensUpward() { return normal.y > 0; }

        double depth() { return radius * 0.85; }

        AABB bounds() {
            Vec3 inner = center.subtract(normal.scale(depth()));
            Vec3 outer = center.add(normal.scale(opensUpward() ? depth() : radius * 0.30));
            return new AABB(inner, outer).inflate(radius * (1 - Math.abs(normal.x)),
                    radius * (1 - Math.abs(normal.y)), radius * (1 - Math.abs(normal.z)));
        }
    }

    private BlastRoar() {}

    static void fire(ServerPlayer player, Vec3 forward, float volume) {
        fire(player, forward, volume, false);
    }

    static void fire(ServerPlayer player, Vec3 forward, float volume, boolean sculk) {
        ServerLevel level = player.serverLevel();
        Vec3 origin = player.getEyePosition().add(forward.scale(0.5));
        var cylinder = new WaveCylinder(origin, forward.normalize(), HornMath.blastRadius(volume, sculk),
                HornMath.blastLength(volume, sculk) - 0.5);
        AABB bounds = cylinder.bounds();
        float damage = HornMath.damage(HornParts.Module.BLAST_ROAR, 0, volume, sculk);
        var source = HornUse.waveDamage(player);
        int impacts = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, bounds,
                entity -> entity != player.getVehicle() && HornUse.eligible(player, entity))) {
            Vec3 center = target.getBoundingBox().getCenter();
            if (cylinder.contains(center.x, center.y, center.z) && HornUse.hurt(target, source, damage, false)
                    && impacts < 6) {
                HornUse.impact(level, center, forward, HornParts.Module.BLAST_ROAR.color(), volume);
                impacts++;
            }
        }

        Vec3 eye = player.getEyePosition();
        var hit = clipLoaded(level, player, eye, origin.add(forward.scale(cylinder.length())), forward);
        Vec3 normal = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atLowerCornerOf(HornMath.blastCraterFace(forward, hit.getDirection()).getNormal()) : Vec3.ZERO;
        double craterRadius = HornMath.blastCraterRadius(volume, sculk);
        HornNetwork.blastVisual(player, origin, hit.getLocation(), normal, HornMath.blastPower(volume), (float) craterRadius);
        if (hit.getType() == HitResult.Type.BLOCK) {
            Vec3 impact = hit.getLocation();
            level.playSound(null, impact.x, impact.y, impact.z, SoundEvents.GENERIC_EXPLODE, SoundSource.BLOCKS, 10F, 0.65F);
            if (player.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) {
                Vec3 soundAt = player.distanceToSqr(impact) <= 48 * 48 ? impact : player.position();
                level.playSound(null, soundAt.x, soundAt.y, soundAt.z, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 4F, 1F);
                eraseCrater(level, player, new Crater(impact, normal, craterRadius));
            }
        }
    }

    private static BlockHitResult clipLoaded(ServerLevel level, ServerPlayer player, Vec3 from, Vec3 to, Vec3 forward) {
        var context = new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player);
        var miss = BlockHitResult.miss(to, Direction.getNearest(-forward.x, -forward.y, -forward.z),
                BlockPos.containing(to));
        return BlockGetter.traverseBlocks(from, to, context, (clip, pos) -> {
            LevelChunk chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null) return miss;
            var state = chunk.getBlockState(pos);
            if (state.isAir()) return null;
            return level.clipWithInteractionOverride(from, to, pos, clip.getBlockShape(state, level, pos), state);
        }, clip -> miss);
    }

    private static void eraseCrater(ServerLevel level, ServerPlayer player, Crater crater) {
        AABB bounds = crater.bounds();
        int bottom = Math.max(level.getMinBuildHeight(), (int) Math.floor(bounds.minY));
        int top = Math.min(level.getMaxBuildHeight() - 1, (int) Math.floor(bounds.maxY));
        if (bottom > top) return;
        double radiusSquared = crater.radius * crater.radius;
        boolean ground = crater.opensUpward();
        boolean ceiling = crater.normal.y < 0;
        boolean wall = !ground && !ceiling;
        double depth = crater.depth();
        double outerDepth = crater.radius * 0.30;
        double lowerDepth = ceiling ? outerDepth : ground ? depth : crater.radius;
        double upperDepth = ceiling ? depth : crater.radius;
        var pos = new BlockPos.MutableBlockPos();
        var min = BlockPos.containing(bounds.minX, bottom, bounds.minZ);
        var max = BlockPos.containing(bounds.maxX, top, bounds.maxZ);
        var excavation = new Excavation(min, max);
        for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
            for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) continue;
                int firstX = Math.max(min.getX(), cx << 4);
                int lastX = Math.min(max.getX(), (cx << 4) + 15);
                int firstZ = Math.max(min.getZ(), cz << 4);
                int lastZ = Math.min(max.getZ(), (cz << 4) + 15);
                for (int z = firstZ; z <= lastZ; z++) {
                    double dz = z + 0.5 - crater.center.z;
                    for (int x = firstX; x <= lastX; x++) {
                        double dx = x + 0.5 - crater.center.x;
                        double along = dx * crater.normal.x + dz * crater.normal.z;
                        double radial = (dx * dx + dz * dz - along * along) / radiusSquared;
                        if (wall) {
                            double depthFraction = along / (along < 0 ? depth : outerDepth);
                            radial += depthFraction * depthFraction;
                        }
                        if (radial > 1 || (ground && radial == 1)) continue;
                        double width = Math.sqrt(1 - radial);
                        int columnBottom = Math.max(bottom, (int) Math.ceil(crater.center.y - lowerDepth * width - 0.5));
                        int columnTop = Math.min(top, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15));
                        if (!ground) {
                            columnTop = Math.min(columnTop, (int) Math.floor(crater.center.y + upperDepth * width - 0.5));
                        }
                        for (int y = columnTop; y >= columnBottom; y = (y & ~15) - 1) {
                            if (chunk.getSection(chunk.getSectionIndex(y)).hasOnlyAir()) continue;
                            int sectionBottom = Math.max(columnBottom, y & ~15);
                            for (int blockY = y; blockY >= sectionBottom; blockY--) {
                                pos.set(x, blockY, z);
                                eraseBlock(level, chunk, player, pos, excavation);
                            }
                        }
                    }
                }
            }
        }
        excavation.notifyBoundary(level);
    }

    private static void eraseBlock(ServerLevel level, LevelChunk chunk, ServerPlayer player, BlockPos pos, Excavation excavation) {
        var state = chunk.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || !player.mayInteract(level, pos)) return;
        // Honor protection mods while letting the chunk tracker combine block updates.
        var event = new BlockEvent.BreakEvent(level, pos.immutable(), state, player);
        if (MinecraftForge.EVENT_BUS.post(event) || chunk.getBlockState(pos) != state) return;
        if (state.hasBlockEntity()) Clearable.tryClear(level.getBlockEntity(pos));
        // Keep ordinary block mechanics for interactive blocks and refresh the surviving faces of bulk terrain once.
        boolean defer = BULK_TERRAIN.contains(state.getBlock()) && !level.captureBlockSnapshots && !level.isDebug();
        if (defer) {
            BlockPos changed = event.getPos();
            // Use the chunk's normal state, heightmap and light update path. Interior blocks only need syncing.
            if (chunk.setBlockState(changed, AIR, false) != null) {
                if (chunk.getFullStatus().isOrAfter(FullChunkStatus.BLOCK_TICKING)) {
                    level.getChunkSource().blockChanged(changed);
                }
                level.onBlockStateChange(changed, state, AIR);
                excavation.record(changed, state, true);
            }
        } else if (level.setBlock(pos, AIR, Block.UPDATE_ALL)) {
            excavation.record(pos, state, false);
        }
    }
}
