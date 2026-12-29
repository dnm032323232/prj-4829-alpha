package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.BlockGetter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;

/** Finds real top-water surfaces: water below and two clear air blocks above. */
final class WaterSurfaceFinder {
    static final int SCAN_DOWN = 6;
    static final int SCAN_UP = 18;
    private static ServerLevel cachedLevel;
    private static BlockPos cachedColumn;
    private static int cachedRadius = -1;
    private static long cachedTick = Long.MIN_VALUE;
    private static List<BlockPos> cached = List.of();

    private WaterSurfaceFinder() {
    }

    static boolean isOpenSurface(BlockPos water, Predicate<BlockPos> waterAt, Predicate<BlockPos> clearAt) {
        return waterAt.test(water) && waterAt.test(water.below())
                && !waterAt.test(water.above()) && !waterAt.test(water.above(2))
                && clearAt.test(water.above()) && clearAt.test(water.above(2));
    }

    static boolean isOpenSurface(BlockGetter level, BlockPos water) {
        return isOpenSurface(water, pos -> isWater(level, pos), pos -> clear(level, pos));
    }

    static boolean isOpenSurface(ServerLevel level, BlockPos water) {
        return level.isLoaded(water) && level.isLoaded(water.below())
                && level.isLoaded(water.above()) && level.isLoaded(water.above(2))
                && isOpenSurface(water, pos -> isWater(level, pos), pos -> clear(level, pos));
    }

    static boolean isClearColumn(BlockPos start, int surfaceY, Predicate<BlockPos> validNode) {
        if (surfaceY < start.getY()) return false;
        for (int y = start.getY(); y <= surfaceY; y++) {
            if (!validNode.test(new BlockPos(start.getX(), y, start.getZ()))) return false;
        }
        return true;
    }

    /** Search the bounded vertical band in the approved horizontal radius, nearest first. */
    static List<BlockPos> find(ServerLevel level, BlockPos eye, int radius) {
        long tick = level.getServer() == null ? 0 : level.getServer().getTickCount();
        BlockPos column = new BlockPos(eye.getX(), eye.getY(), eye.getZ());
        if (cachedLevel != level || !column.equals(cachedColumn) || cachedRadius != radius
                || tick < cachedTick || tick - cachedTick >= FollowWaterRouteProgress.REFRESH_TICKS) {
            cached = scan(level, eye, radius);
            cachedLevel = level;
            cachedColumn = column;
            cachedRadius = radius;
            cachedTick = tick;
        }
        return cached;
    }

    static int[] scanBand(int minBuildHeight, int maxBuildHeight, int eyeY) {
        return new int[]{Math.max(minBuildHeight, eyeY - SCAN_DOWN),
                Math.min(maxBuildHeight - 1, eyeY + SCAN_UP)};
    }

    private static List<BlockPos> scan(ServerLevel level, BlockPos eye, int radius) {
        List<BlockPos> surfaces = new ArrayList<>();
        int[] band = scanBand(level.getMinBuildHeight(), level.getMaxBuildHeight(), eye.getY());
        int minY = band[0];
        int maxY = band[1];
        for (int x = eye.getX() - radius; x <= eye.getX() + radius; x++) {
            for (int z = eye.getZ() - radius; z <= eye.getZ() + radius; z++) {
                for (int y = minY; y <= maxY; y++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (isOpenSurface(level, pos)) surfaces.add(pos);
                }
            }
        }
        surfaces.sort(Comparator.comparingDouble((BlockPos pos) ->
                eye.getCenter().distanceToSqr(pos.getCenter())));
        return List.copyOf(surfaces);
    }

    private static boolean isWater(BlockGetter level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean clear(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
