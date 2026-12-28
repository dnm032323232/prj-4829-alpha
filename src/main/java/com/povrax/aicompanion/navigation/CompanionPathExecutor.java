package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.List;
/** Original node-indexed route follower with explicit ground, ascent, descent and parkour states. */
public final class CompanionPathExecutor {
    public static final double NODE_TOLERANCE = 0.65;
    public static final double TARGET_REREQUEST_DISTANCE = 3.5;
    public static final double ROUTE_DEVIATION_DISTANCE = 2.5;
    private static final double SPRINT_DISTANCE = 4.0;
    enum Transition { TRAVERSE, ASCEND, DESCEND, PARKOUR }
    private final PreJumpController preJump = new PreJumpController();
    private List<BlockPos> path = List.of();
    private int pathIndex;
    private BlockPos goal;
    private Vec3 targetPosition;
    private Transition activeTransition;
    private double previousNextDistance = -1.0;
    public boolean hasPath() { return pathIndex < path.size(); }
    public boolean hasRoute() { return !path.isEmpty(); }
    public int pathIndex() { return pathIndex; }
    public List<BlockPos> path() { return path; }
    public BlockPos goal() { return goal; }
    public boolean setPath(CompanionPlayer self, List<BlockPos> newPath, BlockPos newGoal) { return setPath(self, newPath, newGoal, newGoal == null ? null : newGoal.getCenter()); }
    public boolean setPath(CompanionPlayer self, List<BlockPos> newPath, ServerPlayer target) { return target != null && setPath(self, newPath, target.blockPosition(), target.position()); }
    private boolean setPath(CompanionPlayer self, List<BlockPos> newPath, BlockPos newGoal,
                            Vec3 newTargetPosition) {
        if (newPath == null || newPath.isEmpty() || newGoal == null || newTargetPosition == null) { return false; }
        if (newPath.equals(path) && newGoal.equals(goal)) {
            return true;
        }
        if (hasRoute() && !safeToCancel(self)) {
            return false;
        }
        path = List.copyOf(newPath);
        goal = newGoal.immutable();
        targetPosition = newTargetPosition;
        pathIndex = 0; previousNextDistance = -1.0; activeTransition = null;
        if (safeToCancel(self)) {
            preJump.cancel(self.getBlackboard());
        }
        return true;
    }
    /** Request only after the target or the companion crosses the approved route thresholds. */
    public boolean needsNewPath(CompanionPlayer self, ServerPlayer target) {
        if (target == null) { return false; }
        if (finishedRouteNeedsPath(self.position(), target.position(), self.getBlackboard().followDistance, hasPath())) { return true; }
        if (targetPosition == null) { return true; }
        int first = pathIndex == 0 ? 0 : Math.max(0, pathIndex - 1);
        List<BlockPos> remaining = first >= path.size() ? path : path.subList(first, path.size());
        return PathExecutorGeometry.shouldRequestNewRoute(targetPosition, target.position(),
                self.position(), remaining);
    }
    static boolean finishedRouteNeedsPath(Vec3 position, Vec3 target, double followDistance, boolean hasPath) {
        return !hasPath && position.distanceTo(target) > FollowProximityController.EXIT_DISTANCE;
    }
    /** Airborne jumping, climbing and air control always retain the active route. */
    public boolean safeToCancel(CompanionPlayer self) {
        return self.onGround() && !self.isInWater() && !self.isFallFlying() && activeTransition == null && !preJump.isPending() && !self.getBlackboard().airLocked;
    }
    public boolean cancel(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        if ((hasRoute() || activeTransition != null || preJump.isPending() || preJump.isAirLocked(board)) && !safeToCancel(self)) {
            return false;
        }
        path = List.of();
        pathIndex = 0; previousNextDistance = -1.0;
        goal = null;
        targetPosition = null; activeTransition = null;
        if (safeToCancel(self)) {
            preJump.cancel(board);
        }
        return true;
    }
    /** Execute one tick; the returned direction is for debug/fallback consumers only. */
    public Vec3 execute(CompanionPlayer self, ServerPlayer target) {
        if (!hasPath()) { return Vec3.ZERO; }
        CompanionBlackboard board = self.getBlackboard();
        if (preJump.isAirLocked(board)) {
            previousNextDistance = -1.0; preJump.tick(self, null);
            if (preJump.isAirLocked(board)) {
                return Vec3.ZERO;
            }
        }
        advance(self);
        previousNextDistance = !hasPath() || pathIndex == 0 ? -1.0
                : path.get(pathIndex).getBottomCenter().subtract(self.position()).horizontalDistance();
        if (!hasPath()) {
            stop(self);
            return Vec3.ZERO;
        }
        if (pathIndex == 0) {
            return alignStart(self);
        }
        BlockPos current = path.get(pathIndex - 1);
        BlockPos next = path.get(pathIndex);
        Transition transition = PathExecutorGeometry.transitionType(current, next);
        activeTransition = transition == Transition.TRAVERSE ? null : transition;
        return switch (transition) {
            case TRAVERSE -> traverse(self, next, target);
            case ASCEND -> ascend(self, current, next);
            case DESCEND -> descend(self, next);
            case PARKOUR -> parkour(self, next);
        };
    }
    private void advance(CompanionPlayer self) {
        while (hasPath()) {
            if (pathIndex == 0) {
                if (!self.onGround() || !PathExecutorGeometry.nearNode(self.position(), path.get(0))) {
                    return;
                }
                advanceIndex();
                continue;
            }
            BlockPos current = path.get(pathIndex - 1);
            BlockPos next = path.get(pathIndex);
            double distance = next.getBottomCenter().subtract(self.position()).horizontalDistance();
            if (self.onGround() && pathIndex < path.size() - 1
                    && PathExecutorGeometry.transitionType(current, next) == Transition.TRAVERSE
                    && !preJump.isPending() && !preJump.isAirLocked(self.getBlackboard())
                    && isOvershoot(previousNextDistance, distance)) {
                advanceIndex(); return;
            }
            if (!reached(self, current, next, pathIndex == path.size() - 1)) {
                return;
            }
            advanceIndex();
            if (self.onGround() && !self.getBlackboard().airLocked) {
                preJump.cancel(self.getBlackboard());
            }
        }
    }
    private void advanceIndex() { pathIndex++; activeTransition = null; previousNextDistance = -1.0; }
    static boolean isOvershoot(double previous, double current) { return previous >= 0.0 && current < 1.1 && current > previous; }
    private static boolean reached(CompanionPlayer self, BlockPos current, BlockPos next, boolean last) {
        return switch (PathExecutorGeometry.transitionType(current, next)) {
            case TRAVERSE -> self.onGround() && PathExecutorGeometry.nearNode(self.position(), next);
            case ASCEND -> PathExecutorGeometry.nearHorizontal(self.position(), next) && self.getY() >= next.getY()
                    && (!last || self.onGround());
            case DESCEND, PARKOUR -> self.onGround() && PathExecutorGeometry.nearNode(self.position(), next);
        };
    }
    private Vec3 alignStart(CompanionPlayer self) {
        BlockPos next = path.get(Math.min(1, path.size() - 1));
        if (self.onGround()) {
            self.setJumping(false);
            self.setSprinting(false);
            return walk(self, next.getBottomCenter());
        }
        return directionTo(self, next.getBottomCenter());
    }
    private Vec3 traverse(CompanionPlayer self, BlockPos next, ServerPlayer target) {
        if (self.horizontalCollision && pathIndex < path.size()) {
            Vec3 direction = walk(self, next.getBottomCenter());
            PreJumpController.JumpDecision decision = preJump.tick(self, direction);
            self.setSprinting(decision != null ? decision.sprint() : preJump.isPending());
            self.setJumping(decision != null && decision.jump());
            return direction;
        }
        Vec3 direction = walk(self, next.getBottomCenter());
        self.setJumping(false);
        double targetDistance = target == null ? 0.0
                : Math.sqrt(self.position().distanceToSqr(target.position()));
        self.setSprinting(self.onGround() && targetDistance > SPRINT_DISTANCE
                && frontClear(self, direction));
        return direction;
    }
    private Vec3 ascend(CompanionPlayer self, BlockPos current, BlockPos next) {
        if (self.onGround() && !PathExecutorGeometry.nearNode(self.position(), current)) {
            self.setJumping(false);
            self.setSprinting(false);
            return walk(self, current.getBottomCenter());
        }
        Vec3 direction = face(self, next.getBottomCenter());
        self.zza = 1.0F;
        self.xxa = 0.0F;
        self.setSprinting(false);
        self.setJumping(self.getY() < next.getY());
        return direction;
    }
    private Vec3 descend(CompanionPlayer self, BlockPos next) {
        if (self.onGround()) {
            self.setJumping(false);
            self.setSprinting(false);
            return walk(self, next.getBottomCenter());
        }
        // Do not add air acceleration or alter the current delta movement during edge descent.
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setJumping(false);
        return directionTo(self, next.getBottomCenter());
    }
    private Vec3 parkour(CompanionPlayer self, BlockPos next) {
        Vec3 direction = directionTo(self, next.getBottomCenter());
        if (self.onGround()) {
            face(self, next.getBottomCenter());
            self.zza = 1.0F;
            self.xxa = 0.0F;
        }
        PreJumpController.JumpDecision decision = preJump.tick(self, direction);
        if (decision != null) {
            self.setSprinting(decision.sprint());
            self.setJumping(decision.jump());
        } else if (!preJump.isPending() && !preJump.isAirLocked(self.getBlackboard())) {
            self.setJumping(false);
            self.setSprinting(false);
            if (!self.onGround()) {
                self.zza = 0.0F;
                self.xxa = 0.0F;
            }
        }
        return direction;
    }
    private static Vec3 walk(CompanionPlayer self, Vec3 point) {
        Vec3 direction = face(self, point);
        self.zza = 1.0F;
        self.xxa = 0.0F;
        return direction;
    }
    private static Vec3 face(CompanionPlayer self, Vec3 point) {
        Vec3 delta = point.subtract(self.position());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal > 0.1) {
            FollowRotation.faceTarget(self, delta.x, delta.y, delta.z, horizontal);
        }
        return horizontal > 0.1 ? new Vec3(delta.x, 0.0, delta.z).normalize() : Vec3.ZERO;
    }
    private static Vec3 directionTo(CompanionPlayer self, Vec3 point) {
        Vec3 delta = point.subtract(self.position());
        return delta.horizontalDistanceSqr() > 1.0E-6 ? new Vec3(delta.x, 0.0, delta.z).normalize() : Vec3.ZERO;
    }
    private static boolean frontClear(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6 || self.horizontalCollision) { return false; }
        Vec3 flat = new Vec3(direction.x, 0.0, direction.z).normalize();
        return self.serverLevel().noCollision(self,
                self.getBoundingBox().move(flat.x * 0.65, 0.0, flat.z * 0.65));
    }
    private void stop(CompanionPlayer self) {
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
        if (self.onGround() && !self.getBlackboard().airLocked) { preJump.cancel(self.getBlackboard()); }
    }
}
