package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Emergency low-air surfacing; target following remains suspended until air recovers. */
final class FollowAirController {
    static final int AIR_SURFACE_TRIGGER = 90;
    static final int AIR_RESUME = 240;
    private static final double VERTICAL_SPEED = 0.15;
    private static final int ESCAPE_RADIUS = 12;

    boolean tick(CompanionBlackboard board, CompanionPlayer self) {
        int air = self.getAirSupply();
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
        surface(self);
        return true;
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

    private void surface(CompanionPlayer self) {
        FollowModule.clearInputs(self);
        if (isAtSurface(self)) {
            FollowWaterInput.surfaceAirInput(self, surfaceBreathingInput());
            return;
        }
        if (shouldAscend(self)) {
            self.setXRot(-90.0F);
            self.setDeltaMovement(new Vec3(0.0, VERTICAL_SPEED, 0.0));
            FollowWaterController.setSwimmingState(self, true);
        } else {
            if (self.isEyeInFluid(FluidTags.WATER) && hasBlockedEyeAbove(self)) {
                BlockPos escape = findHorizontalEscape(self);
                if (escape != null && swimHorizontally(self, escape)) return;
            }
            self.setDeltaMovement(Vec3.ZERO);
            FollowWaterController.resetSwimming(self);
        }
    }

    private boolean hasBlockedEyeAbove(CompanionPlayer self) {
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        return !clear(self.serverLevel(), eye.above());
    }

    private BlockPos findHorizontalEscape(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        return nearestEscape(self.position(), BlockPos.betweenClosed(eye.offset(-ESCAPE_RADIUS, 0, -ESCAPE_RADIUS),
                        eye.offset(ESCAPE_RADIUS, 0, ESCAPE_RADIUS)),
                pos -> isEscapeCandidate(isWater(level, pos), clear(level, pos), clear(level, pos.above())));
    }

    static BlockPos nearestEscape(Vec3 origin, Iterable<BlockPos> candidates, Predicate<BlockPos> valid) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos pos : candidates) {
            if (!valid.test(pos)) continue;
            double distance = origin.distanceToSqr(pos.getCenter());
            if (distance < best) { best = distance; nearest = pos.immutable(); }
        }
        return nearest;
    }

    private boolean swimHorizontally(CompanionPlayer self, BlockPos target) {
        Vec3 direction = horizontalDirection(self.position(), target);
        if (direction.horizontalDistanceSqr() <= 1.0E-6) return false;
        FollowModule.clearInputs(self);
        FollowModule.face(self, direction);
        FollowModule.walk(self, false, false);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, 0.0, velocity.z));
        FollowWaterController.setSwimmingState(self, true);
        return true;
    }

    static boolean isEscapeCandidate(boolean water, boolean clear, boolean clearAbove) {
        return water && clear && clearAbove;
    }

    static Vec3 horizontalDirection(Vec3 selfPos, BlockPos target) {
        Vec3 center = target.getCenter();
        return new Vec3(center.x - selfPos.x, 0.0, center.z - selfPos.z);
    }

    static SurfaceBreathingInput surfaceBreathingInput() {
        return new SurfaceBreathingInput(0.0F, false, true, Pose.STANDING);
    }

    static boolean shouldFollowSurfaceTarget(CompanionPlayer self, ServerPlayer target) {
        if (target == null) return false;
        double surfaceY = target.isInWater()
                ? target.blockPosition().getY() + target.getFluidHeight(FluidTags.WATER) : 0.0;
        return shouldFollowSurfaceTarget(target.isInWater(), target.isUnderWater(), target.getEyeY(), surfaceY,
                self.position().distanceTo(target.position()), self.getBlackboard().followDistance);
    }

    static boolean shouldFollowSurfaceTarget(boolean targetInWater, boolean targetUnderwater, double eyeY,
                                              double surfaceY, double distance, double followDistance) {
        return targetInWater && (!targetUnderwater || eyeY >= surfaceY - FollowWaterController.SURFACE_EYE_DEPTH)
                && distance > followDistance;
    }

    private boolean isAtSurface(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        BlockPos feet = self.blockPosition();
        return self.isInWater() && (!self.isEyeInFluid(FluidTags.WATER)
                || isOpenSurface(level, feet) || isOpenSurface(level, feet.below()));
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
