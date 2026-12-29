package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

/** Softly pulls an underwater swimmer toward the active node center without changing land steering. */
final class FollowWaterCentering {
    static final double CENTER_PULL = 0.25;

    private FollowWaterCentering() {
    }

    static void apply(CompanionPlayer self, BlockPos next, boolean directTarget, boolean waterExit) {
        if (next == null || directTarget || waterExit) return;
        ServerLevel level = self.serverLevel();
        boolean underwater = FollowWaterRoute.isUnderwater(level, next);
        Predicate<BlockPos> solid = pos -> hasCollision(level, pos);
        boolean narrow = isNarrowPassage(self.blockPosition(), solid) || isNarrowPassage(next, solid);
        if (!shouldCenter(self.position(), next, underwater, narrow)) return;
        Vec3 centerDelta = next.getCenter().subtract(self.position());
        self.setDeltaMovement(centeredVelocity(self.getDeltaMovement(), centerDelta));
    }

    static boolean shouldCenter(Vec3 selfPos, BlockPos next, boolean underwater, boolean narrow) {
        return next != null && underwater && (narrow
                || selfPos.distanceTo(next.getCenter()) > FollowRouteState.UNDERWATER_CENTERED_APPROACH_DISTANCE);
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

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos)
                && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
