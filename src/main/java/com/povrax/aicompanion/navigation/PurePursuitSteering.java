package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Pure Pursuit steering with lateral whiskers and a bounded unstuck recovery state. */
public final class PurePursuitSteering {
    public static final double LOOK_AHEAD_BLOCKS = 1.15;
    public static final double WHISKER_LENGTH = 1.0;
    public static final int STUCK_THRESHOLD_TICKS = 15;
    public static final int RECOVERY_TICKS = 20;

    private Vec3 lastTarget;
    private double lastDistance = Double.MAX_VALUE;
    private int stuckTicks;
    private int recoveryTicks;
    private Vec3 recoveryDirection = Vec3.ZERO;

    @FunctionalInterface
    public interface WhiskerProbe {
        boolean blocked(Vec3 origin, Vec3 direction, double distance);
    }

    /** Return a horizontal unit direction, or ZERO when no path is available. */
    public Vec3 steer(Vec3 position, List<BlockPos> path, WhiskerProbe probe) {
        if (path.isEmpty()) {
            return Vec3.ZERO;
        }
        if (recoveryTicks > 0) {
            recoveryTicks--;
            return recoveryDirection;
        }
        Vec3 target = lookAhead(position, path);
        updateStuck(position, target);
        if (recoveryTicks > 0) {
            recoveryTicks--;
            return recoveryDirection;
        }
        Vec3 desired = flat(target.subtract(position));
        if (desired.horizontalDistanceSqr() < 1.0E-6) {
            return Vec3.ZERO;
        }
        desired = desired.normalize();
        Vec3 left = new Vec3(-desired.z, 0.0, desired.x);
        Vec3 right = left.scale(-1.0);
        boolean centerBlocked = blocked(probe, position, desired);
        boolean leftBlocked = blocked(probe, position, left);
        boolean rightBlocked = blocked(probe, position, right);
        if (!centerBlocked) {
            return desired;
        }
        if (!leftBlocked) {
            return left;
        }
        if (!rightBlocked) {
            return right;
        }
        beginRecovery(left, position, target);
        return recoveryDirection;
    }

    public void reset() {
        lastTarget = null;
        lastDistance = Double.MAX_VALUE;
        stuckTicks = 0;
        recoveryTicks = 0;
        recoveryDirection = Vec3.ZERO;
    }

    public int recoveryTicks() {
        return recoveryTicks;
    }

    public int stuckTicks() {
        return stuckTicks;
    }

    private Vec3 lookAhead(Vec3 position, List<BlockPos> path) {
        int nearest = 0;
        double nearestDistance = Double.MAX_VALUE;
        for (int i = 0; i < path.size(); i++) {
            double distance = position.distanceToSqr(path.get(i).getBottomCenter());
            if (distance < nearestDistance) {
                nearest = i;
                nearestDistance = distance;
            }
        }
        Vec3 anchor = position;
        double remaining = LOOK_AHEAD_BLOCKS;
        for (int i = nearest; i < path.size(); i++) {
            Vec3 point = path.get(i).getBottomCenter();
            double distance = anchor.distanceTo(point);
            if (distance >= remaining && distance > 1.0E-6) {
                return anchor.add(point.subtract(anchor).scale(remaining / distance));
            }
            remaining -= distance;
            anchor = point;
        }
        return path.get(path.size() - 1).getBottomCenter();
    }

    private void updateStuck(Vec3 position, Vec3 target) {
        if (lastTarget == null || lastTarget.distanceTo(target) > 0.5) {
            lastTarget = target;
            lastDistance = position.distanceTo(target);
            stuckTicks = 0;
            return;
        }
        double distance = position.distanceTo(target);
        if (distance + 0.05 < lastDistance) {
            lastDistance = distance;
            stuckTicks = 0;
            return;
        }
        lastDistance = distance;
        stuckTicks++;
        if (stuckTicks >= STUCK_THRESHOLD_TICKS) {
            Vec3 direction = flat(target.subtract(position));
            Vec3 side = direction.horizontalDistanceSqr() < 1.0E-6
                    ? new Vec3(1.0, 0.0, 0.0) : new Vec3(-direction.z, 0.0, direction.x).normalize();
            beginRecovery(side, position, target);
        }
    }

    private void beginRecovery(Vec3 direction, Vec3 position, Vec3 target) {
        recoveryDirection = direction.horizontalDistanceSqr() < 1.0E-6
                ? new Vec3(1.0, 0.0, 0.0) : direction.normalize();
        recoveryTicks = RECOVERY_TICKS;
        stuckTicks = 0;
        lastTarget = target;
        lastDistance = position.distanceTo(target);
    }

    private static boolean blocked(WhiskerProbe probe, Vec3 origin, Vec3 direction) {
        return probe != null && probe.blocked(origin, direction, WHISKER_LENGTH);
    }

    private static Vec3 flat(Vec3 value) {
        return new Vec3(value.x, 0.0, value.z);
    }
}
