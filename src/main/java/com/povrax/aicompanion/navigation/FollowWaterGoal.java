package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;

import java.util.function.Predicate;
import java.util.function.Supplier;

/** Resolves real underwater goals and stable top-water goals for surface swimmers. */
final class FollowWaterGoal {
    private FollowWaterGoal() {
    }

    static BlockPos resolve(ServerLevel level, ServerPlayer target) {
        BlockPos pos = target.blockPosition();
        return selectGoal(target.isUnderWater(), target.isInWater(), pos, () -> surfaceGoal(level, target));
    }

    /** Underwater targets keep their real position; only surface swimmers use a top-water goal. */
    static BlockPos selectGoal(boolean underwater, boolean inWater, BlockPos target,
                               Supplier<BlockPos> topWater) {
        if (underwater) return target;
        return inWater ? topWater.get() : null;
    }

    /** Finds the surface independently so deep-dive depth does not depend on the path goal. */
    static BlockPos surfaceGoal(ServerLevel level, ServerPlayer target) {
        BlockPos pos = target.blockPosition();
        boolean currentWater = isWater(level, pos);
        boolean belowWater = isWater(level, pos.below());
        if (!shouldLock(target.isInWater(), currentWater, belowWater)) return null;
        BlockPos start = currentWater ? pos : pos.below();
        return topWater(start, column -> isWater(level, column), level.getMaxBuildHeight());
    }

    static boolean shouldLock(boolean targetInWater, boolean currentWater, boolean belowWater) {
        return targetInWater || currentWater || belowWater;
    }

    static BlockPos topWater(BlockPos start, Predicate<BlockPos> water, int maxY) {
        if (!water.test(start)) return null;
        BlockPos top = start;
        while (top.getY() + 1 < maxY && water.test(top.above())) top = top.above();
        return top;
    }

    private static boolean isWater(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }
}
