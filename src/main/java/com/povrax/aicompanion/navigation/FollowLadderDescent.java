package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Controls approach and downward movement on one ladder without jumping. */
final class FollowLadderDescent {
    static final double DESCENT_SPEED = -0.15;
    private static final double LOWER_TARGET_DISTANCE = 1.5;
    private static final double GROUND_TOLERANCE = 0.65;
    private final FollowLadderProgress progress = new FollowLadderProgress();
    private BlockPos ladderPos;
    private double startY;
    private double safeGroundY;
    private boolean descended;
    private boolean active;

    static boolean isLowerTarget(double selfY, double targetY) {
        return targetY < selfY - LOWER_TARGET_DISTANCE;
    }

    static boolean shouldStart(double selfY, double targetY, boolean routeReachable) {
        return isLowerTarget(selfY, targetY) && !routeReachable;
    }

    static Vec3 controlledVelocity(Vec3 centerDelta) {
        return new Vec3(centerDelta.x * 0.2, DESCENT_SPEED, centerDelta.z * 0.2);
    }

    boolean start(CompanionPlayer self, BlockPos pos, double safeY) {
        if (pos == null) return false;
        ladderPos = pos.immutable();
        startY = self.getY();
        safeGroundY = safeY;
        descended = false;
        active = true;
        progress.reset();
        return true;
    }

    boolean tick(CompanionPlayer self, BlockPos groundGoal, FollowLadderSearch search) {
        if (!active) return false;
        long tick = self.serverLevel().getServer().getTickCount();
        if (progress.timedOut(self.position(), tick)) {
            search.ignore(ladderPos, tick);
            reset();
            return false;
        }
        if (groundGoal != null && groundGoal.getY() < safeGroundY) safeGroundY = groundGoal.getY();
        BlockPos attached = FollowLadderSearch.attachedLadder(self);
        if (attached != null) ladderPos = attached.immutable();
        Vec3 delta = centerDelta(self, ladderPos);
        if (attached != null) {
            self.setDeltaMovement(controlledVelocity(delta));
            self.resetFallDistance();
            FollowModule.descend(self, delta);
        } else {
            FollowModule.move(self, delta, false);
        }
        if (self.getY() < startY - 0.1) descended = true;
        boolean atGround = self.onGround() || attached != null;
        if (descended && atGround && self.getY() <= safeGroundY + GROUND_TOLERANCE) {
            reset();
            FollowModule.clearInputs(self);
            return false;
        }
        if (!descended && attached == null && self.onGround()
                && self.getY() <= safeGroundY + GROUND_TOLERANCE) {
            reset();
            FollowModule.clearInputs(self);
            return false;
        }
        return true;
    }

    boolean isActive() {
        return active;
    }

    void reset() {
        active = false;
        ladderPos = null;
        descended = false;
        progress.reset();
    }

    static BlockPos findNearest(ServerLevel level, Vec3 origin, double followRange,
                                BlockPos excluded, long tick, FollowLadderSearch search) {
        int radius = (int) Math.ceil(Math.max(0.0, followRange));
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        double rangeSqr = followRange * followRange;
        BlockPos center = BlockPos.containing(origin);
        for (BlockPos pos : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {
            if (!FollowLadderSearch.isClimbable(level, pos) || pos.equals(excluded)
                    || search.isIgnored(pos, tick)) continue;
            double distance = origin.distanceToSqr(pos.getCenter());
            if (distance <= rangeSqr && distance < best) {
                nearest = pos.immutable();
                best = distance;
            }
        }
        return nearest;
    }

    static double safeGroundY(ServerLevel level, BlockPos pos) {
        return safeGroundY(pos, level.getMinBuildHeight(), below -> hasCollision(level, below),
                below -> FollowLadderSearch.isClimbable(level, below),
                feet -> level.isLoaded(feet) && (FollowLadderSearch.isClimbable(level, feet)
                        || !hasCollision(level, feet)));
    }

    static double safeGroundY(BlockPos pos, int minY, java.util.function.Predicate<BlockPos> collision,
                              java.util.function.Predicate<BlockPos> climbable,
                              java.util.function.Predicate<BlockPos> passable) {
        for (int y = pos.getY(); y >= minY; y--) {
            BlockPos feet = new BlockPos(pos.getX(), y, pos.getZ());
            if (collision.test(feet.below()) && !climbable.test(feet.below())
                    && passable.test(feet) && passable.test(feet.above())) return y;
        }
        return minY;
    }

    private static Vec3 centerDelta(CompanionPlayer self, BlockPos pos) {
        Vec3 center = new Vec3(pos.getX() + 0.5, self.getY(), pos.getZ() + 0.5);
        return center.subtract(self.position());
    }

    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
}
