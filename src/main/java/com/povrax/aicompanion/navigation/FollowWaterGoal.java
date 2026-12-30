package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;

import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

/** Resolves real underwater goals and stable top-water goals for surface swimmers. */
final class FollowWaterGoal {
    static final int FLYING_SURFACE_RADIUS = 12;
    private FollowWaterGoal() {
    }

    static BlockPos resolve(ServerLevel level, ServerPlayer target) {
        BlockPos pos = target.blockPosition();
        boolean dryTarget = FollowShoreExitPolicy.isTargetOnDryLand(level, target);
        if (target.getAbilities().flying && dryTarget) return flyingGoal(level, target, pos);
        return selectGoal(FollowShoreExitPolicy.isTargetUnderwater(level, target),
                FollowShoreExitPolicy.isTargetInWater(level, target), pos, () -> surfaceGoal(level, target));
    }

    static BlockPos flyingGoal(ServerLevel level, ServerPlayer target, BlockPos pos) {
        BlockPos ground = VanillaPathfinder.resolveGroundGoal(level, target);
        return selectFlyingGoal(pos, WaterSurfaceFinder.find(level, pos, FLYING_SURFACE_RADIUS), ground);
    }

    static BlockPos selectFlyingGoal(BlockPos target, List<BlockPos> surfaces, BlockPos ground) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos surface : surfaces) {
            if (surface.getY() > target.getY()) continue;
            double distance = target.getCenter().distanceToSqr(surface.getCenter());
            if (distance < best) { best = distance; nearest = surface.immutable(); }
        }
        if (nearest != null) return nearest;
        return ground != null && ground.getY() < target.getY() ? ground : null;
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
        if (!shouldLock(FollowShoreExitPolicy.isTargetInWater(level, target), currentWater, belowWater)) return null;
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
