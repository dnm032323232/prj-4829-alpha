package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Softly pulls an underwater swimmer toward the active node center without changing land steering. */
final class FollowWaterCentering {
    static final double CENTER_PULL = 0.25;
    static final double ASCENT_CENTER_PULL = 0.35;
    static final double ASCENT_SLIDE_SPEED = 0.28, ASCENT_CEILING_Y_SPEED = 0.0;
    static final double ASCENT_CEILING_LIFT = 0.2, ASCENT_RESUME_Y_SPEED = 0.16;

    private FollowWaterCentering() {
    }

    static void apply(CompanionPlayer self, BlockPos next, boolean directTarget, boolean waterExit) {
        if (next == null || directTarget || waterExit) return;
        ServerLevel level = self.serverLevel();
        boolean underwater = FollowWaterRoute.isUnderwater(level, next);
        BlockPos current = self.blockPosition();
        boolean currentNarrow = isNarrowPassage(self, current);
        boolean narrow = currentNarrow || isNarrowPassage(self, next);
        boolean ceilingBlocked = underwater && hasSolidCeiling(level, next);
        if (!shouldCenter(self.position(), next, underwater, narrow)) return;
        if (self.hasPose(Pose.SWIMMING) && narrow) {
            self.setDeltaMovement(narrowCenterVelocity(self.getDeltaMovement(), self.position(),
                    current, next, currentNarrow, ceilingBlocked));
            return;
        }
        Vec3 centerDelta = swimmerCenter(next, ceilingBlocked).subtract(self.position());
        self.setDeltaMovement(centeredVelocity(self.getDeltaMovement(), centerDelta));
    }

    static Vec3 swimmerCenter(BlockPos pos, boolean ceilingBlocked) {
        double centerY = pos.getY() + (ceilingBlocked ? 0.20 : 0.5);
        return new Vec3(pos.getX() + 0.5, centerY, pos.getZ() + 0.5);
    }

    static boolean hasSolidCeiling(ServerLevel level, BlockPos pos) {
        return hasCollision(level, pos.above());
    }

    static boolean shouldCenterNext(CompanionPlayer self, BlockPos current, BlockPos next) {
        return next != null && shouldCenterNext(self.getBlackboard().aiTunnelSwimming,
                isNarrowPassage(self, current), isNarrowPassage(self, next));
    }

    static boolean shouldCenterNext(boolean tunnelSwimming, boolean currentNarrow, boolean nextNarrow) {
        return tunnelSwimming || currentNarrow || nextNarrow;
    }

    static boolean isNarrowPassage(CompanionPlayer self, BlockPos pos) {
        ServerLevel level = self.serverLevel();
        return isNarrowPassage(pos, candidate -> hasCollision(level, candidate));
    }

    static Vec3 narrowCenterVelocity(Vec3 velocity, Vec3 selfPos, BlockPos current, BlockPos next,
                                     boolean currentNarrow) {
        return narrowCenterVelocity(velocity, selfPos, current, next, currentNarrow, false);
    }

    static Vec3 narrowCenterVelocity(Vec3 velocity, Vec3 selfPos, BlockPos current, BlockPos next,
                                     boolean currentNarrow, boolean ceilingBlocked) {
        if (currentNarrow) {
            Vec3 axisDelta = new Vec3(current.getX() + 0.5 - selfPos.x, 0.0,
                    current.getZ() + 0.5 - selfPos.z);
            velocity = centeredVelocity(velocity, axisDelta);
        }
        return centeredVelocity(velocity, swimmerCenter(next, ceilingBlocked).subtract(selfPos));
    }

    static boolean shouldCenter(Vec3 selfPos, BlockPos next, boolean underwater, boolean narrow) {
        return next != null && underwater && narrow;
    }

    /** A block above or any horizontal side makes the current voxel a narrow swimming passage. */
    static boolean isNarrowPassage(BlockPos pos, Predicate<BlockPos> solid) {
        if (solid.test(pos.above())) return true;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (solid.test(pos.relative(direction))) return true;
        }
        return false;
    }

    /** Interpolate the existing velocity toward the full 3D center delta with a 0.25 pull. */
    static Vec3 centeredVelocity(Vec3 velocity, Vec3 centerDelta) {
        return new Vec3(velocity.x + (centerDelta.x - velocity.x) * CENTER_PULL,
                velocity.y + (centerDelta.y - velocity.y) * CENTER_PULL,
                velocity.z + (centerDelta.z - velocity.z) * CENTER_PULL);
    }

    /** Pull only horizontal velocity toward the current water voxel axis during a strong ascent. */
    static Vec3 ascentCenterVelocity(Vec3 velocity, Vec3 selfPos, BlockPos current, Vec3 direction) {
        if (direction == null || direction.y <= 0.1) return velocity;
        double centerX = current.getX() + 0.5, centerZ = current.getZ() + 0.5;
        return new Vec3(velocity.x + (centerX - selfPos.x - velocity.x) * ASCENT_CENTER_PULL, velocity.y,
                velocity.z + (centerZ - selfPos.z - velocity.z) * ASCENT_CENTER_PULL);
    }

    static boolean shouldAscentSlide(Vec3 velocity, double selfY, BlockPos target) {
        return target != null && velocity.y > 0.0 && target.getY() > selfY;
    }

    static boolean shouldContinueCeilingSlide(Vec3 velocity, double selfY, BlockPos target, boolean upward) {
        return upward && target != null && velocity.y >= 0.0 && target.getY() > selfY;
    }

    static Vec3 ascentCeilingVelocity(Vec3 velocity, Vec3 horizontalDirection, boolean horizontalClear) {
        return ascentCeilingVelocity(velocity, horizontalDirection, horizontalClear, false);
    }

    static Vec3 ascentCeilingVelocity(Vec3 velocity, Vec3 horizontalDirection, boolean horizontalClear, boolean upward) {
        double length = Math.sqrt(horizontalDirection.horizontalDistanceSqr());
        double slideX = velocity.x, slideZ = velocity.z;
        if (length > 1.0E-6) {
            slideX += horizontalDirection.x / length * ASCENT_SLIDE_SPEED;
            slideZ += horizontalDirection.z / length * ASCENT_SLIDE_SPEED;
        }
        double y = horizontalClear ? upward ? Math.max(velocity.y, ASCENT_RESUME_Y_SPEED) : velocity.y
                : Math.min(velocity.y, ASCENT_CEILING_Y_SPEED);
        return new Vec3(slideX, y, slideZ);
    }

    static Vec3 resumeRisingVelocity(Vec3 velocity, boolean upward) {
        return new Vec3(velocity.x, upward ? Math.max(velocity.y, ASCENT_RESUME_Y_SPEED) : velocity.y, velocity.z);
    }

    static Vec3 ascentCeilingVelocity(CompanionPlayer self, BlockPos target, Vec3 velocity, Vec3 direction) {
        boolean upward = direction != null && direction.y > 0.0;
        if (!self.isInWater() || !shouldContinueCeilingSlide(velocity, self.getY(), target, upward)) return velocity;
        ServerLevel level = self.serverLevel();
        AABB box = self.getBoundingBox();
        // Probe the full entity box lifted by exactly 0.2 blocks; no unverified mapping field is used.
        if (level.noCollision(self, box.move(0.0, ASCENT_CEILING_LIFT, 0.0))) {
            return resumeRisingVelocity(velocity, upward);
        }
        Vec3 horizontal = horizontal(target.getCenter().subtract(self.position()), direction, velocity);
        if (horizontal.lengthSqr() <= 1.0E-6) {
            return new Vec3(0.0, Math.min(velocity.y, ASCENT_CEILING_Y_SPEED), 0.0);
        }
        Vec3 slide = horizontal.normalize().scale(ASCENT_SLIDE_SPEED);
        double nextX = velocity.x + slide.x, nextZ = velocity.z + slide.z;
        boolean clear = level.noCollision(self, box.move(nextX, ASCENT_CEILING_LIFT, nextZ));
        return ascentCeilingVelocity(velocity, horizontal, clear, upward);
    }

    private static Vec3 horizontal(Vec3 centerDelta, Vec3 direction, Vec3 velocity) {
        Vec3 horizontal = new Vec3(centerDelta.x, 0.0, centerDelta.z);
        if (horizontal.lengthSqr() > 1.0E-6) return horizontal;
        if (direction != null) {
            horizontal = new Vec3(direction.x, 0.0, direction.z);
            if (horizontal.lengthSqr() > 1.0E-6) return horizontal;
        }
        return new Vec3(velocity.x, 0.0, velocity.z);
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos)
                && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
