package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Emergency low-air surfacing; blocked caves retain their target and retry without suppression. */
final class FollowAirController {
    static final int AIR_SURFACE_TRIGGER = 45;
    static final int AIR_RESUME = 300;
    private final FollowWaterRoute escapeRoute = new FollowWaterRoute();
    private long escapeRetryTick = Long.MIN_VALUE;

    boolean tick(CompanionBlackboard board, CompanionPlayer self) {
        if (board.aiShoreExitActive) return false;
        int air = self.getAirSupply();
        int maxAir = self.getMaxAirSupply();
        if (board.airSurfacing) return tickAirSurface(board, self, air, maxAir);
        if (releaseSurfacingLocks(board, hasSufficientWaterBreathing(self))) return false;
        boolean breathingSurface = shouldWaterBreathingSurface(self);
        if (breathingSurface) { board.waterBreathingSurfacing = true; board.airSurfacing = true; }
        else if (board.waterBreathingSurfacing) {
            board.waterBreathingSurfacing = false; board.airSurfacing = false; FollowWaterController.resetSwimming(self);
        }
        if (!board.airSurfacing) {
            if (!self.isInWater() || !shouldStartAirSurface(air)) return false;
            board.airSurfacing = true;
        }
        if (shouldResumeAfterAirSurface(air, maxAir, board.waterBreathingSurfacing)) {
            board.airSurfacing = false;
            FollowWaterController.resetSwimming(self);
            return false;
        }
        return tickAirSurface(board, self, air, maxAir);
    }

    private boolean tickAirSurface(CompanionBlackboard board, CompanionPlayer self, int air, int maxAir) {
        if (!shouldHoldAirSurfacing(board.airSurfacing, air, maxAir)) {
            board.airSurfacing = false; board.waterBreathingSurfacing = false; FollowWaterController.resetSwimming(self); return false;
        }
        surface(self, true); return true;
    }

    static boolean hasSufficientWaterBreathing(CompanionPlayer self) {
        if (!self.isEyeInFluid(FluidTags.WATER) || !self.hasEffect(MobEffects.WATER_BREATHING)) return false;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        if (effect == null) return false;
        int surfaceBlockY = nearestOpenSurfaceY(self.serverLevel(), self.blockPosition());
        if (surfaceBlockY == Integer.MIN_VALUE) return true;
        double depth = surfaceBlockY + 1.0 - self.getY();
        return shouldResumeWaterBreathing(true, effect.getDuration(), depth);
    }

    static boolean shouldWaterBreathingSurface(CompanionPlayer self) {
        if (!self.isEyeInFluid(FluidTags.WATER)) return false;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        if (effect == null) return false;
        int surfaceBlockY = nearestOpenSurfaceY(self.serverLevel(), self.blockPosition());
        if (surfaceBlockY == Integer.MIN_VALUE) return false;
        double surfaceY = surfaceBlockY + 1.0;
        return shouldSurfaceForWaterBreathing(effect.getDuration(), surfaceY - self.getY());
    }

    static boolean shouldWaterBreathingSurface(int remainingDuration, double depth) { return shouldSurfaceForWaterBreathing(remainingDuration, depth); }

    static int requiredTicks(double depth) {
        return (int) Math.ceil(depth) * 8 + 60;
    }

    static boolean shouldSurfaceForWaterBreathing(int remainingDuration, double depth) {
        return remainingDuration <= requiredTicks(depth);
    }

    static boolean shouldResumeWaterBreathing(boolean hasEffect, int remainingDuration, double depth) {
        return hasEffect && remainingDuration > requiredTicks(depth);
    }

    static boolean shouldReleaseSurfacingLock(boolean sufficient, boolean airSurfacing,
                                               boolean waterBreathingSurfacing) {
        return sufficient && (airSurfacing || waterBreathingSurfacing);
    }

    static boolean releaseSurfacingLocks(CompanionBlackboard board, boolean sufficient) {
        if (!shouldReleaseSurfacingLock(sufficient, board.airSurfacing, board.waterBreathingSurfacing)) return false;
        board.airSurfacing = false; board.waterBreathingSurfacing = false;
        return true;
    }

    static int nearestOpenSurfaceY(ServerLevel level, BlockPos start) {
        for (int y = start.getY(); y < level.getMaxBuildHeight(); y++) {
            BlockPos pos = new BlockPos(start.getX(), y, start.getZ());
            if (isOpenSurface(level, pos)) return y;
        }
        return Integer.MIN_VALUE;
    }

    static boolean shouldStartAirSurface(int airSupply) {
        return airSupply <= AIR_SURFACE_TRIGGER;
    }

    static boolean shouldResumeAfterAirSurface(int airSupply, int maxAir) { return airSupply >= maxAir; }

    static boolean shouldHoldAirSurfacing(boolean airSurfacing, int airSupply, int maxAir) { return airSurfacing && airSupply < maxAir; }

    static boolean shouldResumeAfterAirSurface(int airSupply, int maxAir, boolean waterBreathingSurfacing) {
        return !waterBreathingSurfacing && shouldResumeAfterAirSurface(airSupply, maxAir);
    }

    private boolean surface(CompanionPlayer self, boolean holdAirLock) {
        FollowModule.clearInputs(self);
        if (isAtSurface(self)) {
            FollowWaterInput.surfaceAirInput(self, surfaceBreathingInput());
            FollowWaterInput.applySurfaceBobbing(self);
            return true;
        }
        boolean ascend = shouldAscend(self);
        if (ascend) {
            FollowWaterInput.ascentInput(self);
            return true;
        }
        if (!self.isInWater()) {
            if (!holdAirLock) { self.getBlackboard().airSurfacing = false; self.getBlackboard().waterBreathingSurfacing = false; }
            escapeRoute.reset();
            return false;
        }
        BlockPos escape = findHorizontalEscape(self);
        if (escape != null) {
            if (swimHorizontally(self, escape)) return true;
            escapeRetryTick = self.serverLevel().getServer().getTickCount() + FollowWaterRouteProgress.REFRESH_TICKS;
        }
        escapeRoute.reset();
        if (!holdAirLock) return followPlayerInstead(self.getBlackboard());
        return false;
    }

    static boolean followPlayerInstead(CompanionBlackboard board) {
        board.airSurfacing = false;
        board.waterBreathingSurfacing = false;
        return false;
    }

    private BlockPos findHorizontalEscape(CompanionPlayer self) {
        BlockPos previous = escapeRoute.currentEscapeGoal();
        if (previous != null) return previous;
        long tick = self.serverLevel().getServer().getTickCount();
        if (tick < escapeRetryTick) return null;
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        BlockPos found = FollowAirEscape.find(self, eye);
        escapeRetryTick = found == null ? tick + FollowWaterRouteProgress.REFRESH_TICKS : Long.MIN_VALUE;
        return found;
    }

    static BlockPos nearestEscape(Vec3 origin, Iterable<BlockPos> candidates, Predicate<BlockPos> valid) {
        return FollowAirEscape.nearest(origin, candidates, valid);
    }

    private boolean swimHorizontally(CompanionPlayer self, BlockPos target) {
        return FollowAirEscape.swim(self, target, escapeRoute);
    }

    static boolean isEscapeCandidate(boolean water, boolean clear, boolean clearAbove) {
        return FollowAirEscape.isCandidate(water, clear, clearAbove);
    }

    static Vec3 horizontalDirection(Vec3 selfPos, BlockPos target) {
        Vec3 center = target.getCenter();
        return new Vec3(center.x - selfPos.x, 0.0, center.z - selfPos.z);
    }

    static SurfaceBreathingInput surfaceBreathingInput() {
        return new SurfaceBreathingInput(0.0F, false, true, Pose.STANDING);
    }

    static boolean shouldFollowSurfaceTarget(Vec3 selfPos, Vec3 targetPos, double followDistance) {
        double horizontal = Math.hypot(targetPos.x - selfPos.x, targetPos.z - selfPos.z);
        return horizontal > followDistance;
    }

    static float surfaceAirForward(Vec3 selfPos, Vec3 targetPos, double followDistance) {
        return shouldFollowSurfaceTarget(selfPos, targetPos, followDistance) ? 1.0F : 0.0F;
    }

    private boolean isAtSurface(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        BlockPos feet = self.blockPosition();
        return isAtSurface(self.isInWater(), isOpenSurface(level, feet), isOpenSurface(level, feet.below()));
    }

    static boolean isAtSurface(boolean inWater, boolean openSurface, boolean openSurfaceBelow) {
        return inWater && (openSurface || openSurfaceBelow);
    }

    record SurfaceBreathingInput(float pitch, boolean swimming, boolean jumping,
                                 Pose pose) {
    }

    private boolean shouldAscend(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        if (self.isEyeInFluid(FluidTags.WATER)) return canAscend(self, level, eye);
        BlockPos feet = self.blockPosition();
        if (!self.isInWater() || isOpenSurface(level, feet) || isOpenSurface(level, feet.below())) {
            return false;
        }
        BlockPos water = isWater(level, feet) ? feet : feet.below();
        return canAscend(self, level, water);
    }

    private boolean canAscend(CompanionPlayer self, ServerLevel level, BlockPos start) {
        int surfaceY = nearestOpenSurfaceY(level, start);
        if (surfaceY == Integer.MIN_VALUE
                || !canAscend(isWater(level, start), clear(level, start.above()), clear(level, start.above(2)))) {
            return false;
        }
        WaterVoxelGraph.Access access = new WaterVoxelGraph.ServerAccess(self);
        return WaterSurfaceFinder.isClearColumn(start, surfaceY, pos -> WaterVoxelGraph.isNode(access, pos));
    }

    static boolean canAscend(boolean waterAtEye, boolean clearAbove, boolean clearAboveTwo) {
        return waterAtEye && clearAbove && clearAboveTwo;
    }

    static boolean isOpenSurface(BlockGetter level, BlockPos water) {
        return isOpenSurface(water, pos -> isWater(level, pos), pos -> clear(level, pos));
    }

    static boolean isOpenSurface(BlockPos water, Predicate<BlockPos> waterAt, Predicate<BlockPos> clear) {
        return WaterSurfaceFinder.isOpenSurface(water, waterAt, clear);
    }

    private static boolean isWater(BlockGetter level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean clear(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
