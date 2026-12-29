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

/** Emergency low-air surfacing; target following remains suspended until air recovers. */
final class FollowAirController {
    static final int AIR_SURFACE_TRIGGER = 90;
    static final int AIR_RESUME = 240;
    private static final double VERTICAL_SPEED = 0.15;

    boolean tick(CompanionBlackboard board, CompanionPlayer self) {
        int air = self.getAirSupply();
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

    static boolean shouldWaterBreathingSurface(CompanionPlayer self) {
        if (!self.isEyeInFluid(FluidTags.WATER)) return false;
        MobEffectInstance effect = self.getEffect(MobEffects.WATER_BREATHING);
        if (effect == null) return false;
        int surfaceBlockY = nearestOpenSurfaceY(self.serverLevel(), self.blockPosition());
        if (surfaceBlockY == Integer.MIN_VALUE) return false;
        double surfaceY = surfaceBlockY + 1.0;
        return shouldWaterBreathingSurface(effect.getDuration(), surfaceY - self.getY());
    }

    static boolean shouldWaterBreathingSurface(int remainingDuration, double depth) {
        return remainingDuration <= (int) Math.ceil(depth) * 8 + 60;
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
            SurfaceBreathingInput input = surfaceBreathingInput();
            FollowWaterController.resetSwimming(self);
            self.setXRot(input.pitch());
            self.setSwimming(input.swimming());
            self.setJumping(input.jumping());
            self.setPose(input.pose());
            return;
        }
        if (shouldAscend(self)) {
            self.setXRot(-90.0F);
            self.setDeltaMovement(new Vec3(0.0, VERTICAL_SPEED, 0.0));
            FollowWaterController.setSwimmingState(self, true);
        } else {
            self.setDeltaMovement(Vec3.ZERO);
            FollowWaterController.resetSwimming(self);
        }
    }

    static SurfaceBreathingInput surfaceBreathingInput() {
        return new SurfaceBreathingInput(0.0F, false, true, Pose.STANDING);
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
