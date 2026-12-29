package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Finds and writes a three-dimensional escape from a blocked underwater cave. */
final class FollowAirEscape {
    static final int ESCAPE_RADIUS = 12;
    static final int ESCAPE_DOWN = 4;
    static final int ESCAPE_UP = 2;

    private FollowAirEscape() {
    }

    static Iterable<BlockPos> candidates(BlockPos eye) {
        return BlockPos.betweenClosed(eye.offset(-ESCAPE_RADIUS, -ESCAPE_DOWN, -ESCAPE_RADIUS),
                eye.offset(ESCAPE_RADIUS, ESCAPE_UP, ESCAPE_RADIUS));
    }

    static BlockPos find(ServerLevel level, Vec3 origin, BlockPos eye) {
        List<BlockPos> valid = new ArrayList<>();
        for (BlockPos pos : candidates(eye)) {
            if (isCandidate(water(level, pos), clear(level, pos), clear(level, pos.above()))) {
                valid.add(pos.immutable());
            }
        }
        return select(origin, valid, pos -> isOpenExit(level, pos));
    }

    static BlockPos select(Vec3 origin, List<BlockPos> valid, Predicate<BlockPos> open) {
        BlockPos nearestOpen = nearest(origin, valid, open);
        return nearestOpen != null ? nearestOpen : nearest(origin, valid, pos -> true);
    }

    private static boolean isOpenExit(ServerLevel level, BlockPos pos) {
        boolean openSurface = FollowAirController.isOpenSurface(level, pos)
                || FollowAirController.isOpenSurface(level, pos.below());
        boolean twoOpenAir = openAir(level, pos.above()) && openAir(level, pos.above(2));
        return hasOpenExit(openSurface, level.canSeeSky(pos), twoOpenAir)
                || FollowAirController.nearestOpenSurfaceY(level, pos) != Integer.MIN_VALUE;
    }

    static boolean hasOpenExit(boolean openSurface, boolean openSky, boolean twoOpenAir) {
        return openSurface || openSky || twoOpenAir;
    }

    static BlockPos nearest(Vec3 origin, Iterable<BlockPos> candidates, Predicate<BlockPos> valid) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos pos : candidates) {
            if (!valid.test(pos)) continue;
            double distance = origin.distanceToSqr(pos.getCenter());
            if (distance < best) {
                best = distance;
                nearest = pos.immutable();
            }
        }
        return nearest;
    }

    static boolean isCandidate(boolean water, boolean clear, boolean clearAbove) {
        return water && clear && clearAbove;
    }

    static EscapeInput input(Vec3 selfPos, BlockPos target) {
        Vec3 direction = target.getCenter().subtract(selfPos);
        return new EscapeInput(Pose.SWIMMING, true, 1.0F, direction,
                FollowWaterController.divingVerticalSpeed(direction.y));
    }

    static boolean swim(CompanionPlayer self, BlockPos target) {
        EscapeInput input = input(self.position(), target);
        if (input.direction.lengthSqr() <= 1.0E-6) return false;
        write(self, input, true);
        return true;
    }

    static void fallback(CompanionPlayer self) {
        if (!self.isInWater() && !self.isEyeInFluid(FluidTags.WATER)) {
            FollowWaterController.resetSwimming(self);
            return;
        }
        write(self, input(self.position(), self.blockPosition().above()), false);
    }

    private static void write(CompanionPlayer self, EscapeInput input, boolean face) {
        FollowModule.clearInputs(self);
        FollowWaterController.setSwimmingState(self, true);
        self.setSwimming(true);
        self.setPose(input.pose());
        self.getBlackboard().aiSwimming = true;
        self.getBlackboard().aiStandingUnderwater = false;
        if (face) FollowModule.face(self, input.direction);
        self.zza = input.forward();
        self.setSprinting(input.sprinting());
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, input.verticalSpeed(), velocity.z));
    }

    private static boolean water(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean openAir(ServerLevel level, BlockPos pos) {
        return !water(level, pos) && clear(level, pos);
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    record EscapeInput(Pose pose, boolean sprinting, float forward, Vec3 direction, double verticalSpeed) {
    }
}
