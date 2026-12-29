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

/** Emergency low-air surfacing; blocked caves hand control back to player following. */
final class FollowAirController {
    static final int AIR_SURFACE_TRIGGER = 90;
    static final int AIR_RESUME = 240;
    private final FollowWaterRoute escapeRoute = new FollowWaterRoute();

    boolean tick(CompanionBlackboard board, CompanionPlayer self) {
        int air = self.getAirSupply();
        if (board.airFollowSuppressed) {
            boolean checkExit = self.isInWater() && !shouldResumeAfterAirSurface(air);
            boolean ascend = checkExit && shouldAscend(self);
            BlockPos escape = checkExit && !ascend ? findHorizontalEscape(self) : null;
            if (shouldKeepPlayerFollowSuppressed(true, self.isInWater(), air, ascend, escape)) {
                board.airSurfacing = false;
                board.waterBreathingSurfacing = false;
                return false;
            }
            board.airFollowSuppressed = false;
        }
        if (releaseSurfacingLocks(board, hasSufficientWaterBreathing(self))) return false;
        boolean breathingSurface = shouldWaterBreathingSurface(self);
        if (breathingSurface) {
            board.waterBreathingSurfacing = true;
            board.airSurfacing = true;
        } else if (board.waterBreathingSurfacing) {
            board.waterBreathingSurfacing = false;
            board.airSurfacing = false;
            FollowWaterController.resetSwimming(self);
        }
        if (!board.airSurfacing) {
            if (!self.isInWater() || !shouldStartAirSurface(air)) {
                return false;
            }
            board.airSurfacing = true;
        }
        if (shouldResumeAfterAirSurface(air, board.waterBreathingSurfacing)) {
            board.airSurfacing = false;
            FollowWaterController.resetSwimming(self);
            return false;
        }
        return surface(self);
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

    static boolean shouldWaterBreathingSurface(int remainingDuration, double depth) {
        return shouldSurfaceForWaterBreathing(remainingDuration, depth);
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

    static boolean shouldResumeAfterAirSurface(int airSupply) {
        return airSupply >= AIR_RESUME;
    }

    static boolean shouldResumeAfterAirSurface(int airSupply, boolean waterBreathingSurfacing) {
        return !waterBreathingSurfacing && shouldResumeAfterAirSurface(airSupply);
    }

    private boolean surface(CompanionPlayer self) {
        FollowModule.clearInputs(self);
        FollowRotation.faceTargetSoft(self, self.getBlackboard().followTarget);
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
        BlockPos escape = self.isInWater() ? findHorizontalEscape(self) : null;
        if (!self.isInWater()) return false;
        if (shouldFollowPlayerInstead(self.isInWater(), ascend, escape)) {
            return followPlayerInstead(self.getBlackboard());
        }
        if (escape != null && swimHorizontally(self, escape)) return true;
        return followPlayerInstead(self.getBlackboard());
    }

    static boolean shouldFollowPlayerInstead(boolean inWater, boolean ascend, BlockPos escape) {
        return inWater && !ascend && escape == null;
    }

    static boolean shouldKeepPlayerFollowSuppressed(boolean suppressed, boolean inWater, int air,
                                                     boolean ascend, BlockPos escape) {
        return suppressed && inWater && !shouldResumeAfterAirSurface(air) && !ascend && escape == null;
    }

    static boolean followPlayerInstead(CompanionBlackboard board) {
        board.airSurfacing = false;
        board.waterBreathingSurfacing = false;
        board.airFollowSuppressed = true;
        return false;
    }

    private BlockPos findHorizontalEscape(CompanionPlayer self) {
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        BlockPos escape = FollowAirEscape.find(self, eye);
        if (escape == null) escapeRoute.reset();
        return escape;
    }

    static BlockPos nearestEscape(Vec3 origin, Iterable<BlockPos> candidates, Predicate<BlockPos> valid) {
        return FollowAirEscape.nearest(origin, candidates, valid);
    }

    private boolean swimHorizontally(CompanionPlayer self, BlockPos target) {
        if (FollowSteering.clearLine(self, target.getCenter())) return FollowAirEscape.swim(self, target);
        return FollowAirEscape.swim(self, escapeRoute.escapeDirection(self, target));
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
        if (self.isEyeInFluid(FluidTags.WATER)) {
            return canAscend(isWater(level, eye), clear(level, eye.above()), clear(level, eye.above(2)));
        }
        BlockPos feet = self.blockPosition();
        if (!self.isInWater() || isOpenSurface(level, feet) || isOpenSurface(level, feet.below())) {
            return false;
        }
        BlockPos water = isWater(level, feet) ? feet : feet.below();
        return canAscend(isWater(level, water), clear(level, water.above()), clear(level, water.above(2)));
    }

    static boolean canAscend(boolean waterAtEye, boolean clearAbove, boolean clearAboveTwo) {
        return waterAtEye && clearAbove && clearAboveTwo;
    }

    static boolean isOpenSurface(BlockGetter level, BlockPos water) {
        return isOpenSurface(water, pos -> isWater(level, pos), pos -> clear(level, pos));
    }

    static boolean isOpenSurface(BlockPos water, Predicate<BlockPos> waterAt, Predicate<BlockPos> clear) {
        return waterAt.test(water) && !waterAt.test(water.above())
                && clear.test(water.above()) && clear.test(water.above(2));
    }

    private static boolean isWater(BlockGetter level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean clear(BlockGetter level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
