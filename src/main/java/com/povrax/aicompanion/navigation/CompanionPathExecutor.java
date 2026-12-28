package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.List;
/** Original node-indexed route follower with explicit ground, ascent, descent and parkour states. */
public final class CompanionPathExecutor {
    public static final double NODE_TOLERANCE = 0.35;
    public static final double TARGET_REREQUEST_DISTANCE = 3.5;
    public static final double ROUTE_DEVIATION_DISTANCE = 2.5;
    private static final double SPRINT_DISTANCE = 4.0;
    private final PreJumpController preJump = new PreJumpController();
    private List<BlockPos> path = List.of();
    private int pathIndex;
    private BlockPos goal;
    enum Transition { TRAVERSE, ASCEND, DESCEND, PARKOUR }
    public boolean hasPath() {
        return pathIndex < path.size();
    }
    public int pathIndex() {
        return pathIndex;
    }
    public List<BlockPos> path() {
        return path;
    }
    public BlockPos goal() {
        return goal;
    }
    /** Accept a new route only when no unsafe active transition would be discarded. */
    public boolean setPath(CompanionPlayer self, List<BlockPos> newPath, BlockPos newGoal) {
        if (newPath == null || newPath.isEmpty() || newGoal == null) {
            return false;
        }
        if (newPath.equals(path) && newGoal.equals(goal)) {
            return true;
        }
        if (hasPath() && !safeToCancel(self)) {
            return false;
        }
        path = List.copyOf(newPath);
        goal = newGoal.immutable();
        pathIndex = Math.min(nearest(self.position(), path) + 1, path.size() - 1);
        preJump.cancel(self.getBlackboard());
        return true;
    }
    public boolean needsNewPath(CompanionPlayer self, ServerPlayer target) {
        if (!hasPath()) {
            return true;
        }
        if (goal == null || distanceSqr(goal, target.blockPosition())
                > TARGET_REREQUEST_DISTANCE * TARGET_REREQUEST_DISTANCE) {
            return true;
        }
        return distanceToRoute(self.position(), path)
                > ROUTE_DEVIATION_DISTANCE * ROUTE_DEVIATION_DISTANCE;
    }
    /** Airborne jumping, climbing and air control always retain the active route. */
    public boolean safeToCancel(CompanionPlayer self) {
        return self.onGround() && !self.isInWater() && !self.isFallFlying()
                && !self.getBlackboard().airLocked;
    }
    public boolean cancel(CompanionPlayer self) {
        if (!safeToCancel(self)) {
            return false;
        }
        path = List.of();
        pathIndex = 0;
        goal = null;
        preJump.cancel(self.getBlackboard());
        return true;
    }
    /** Execute one tick and return the horizontal direction for debug/fallback steering. */
    public Vec3 execute(CompanionPlayer self, ServerPlayer target) {
        if (!hasPath()) {
            return Vec3.ZERO;
        }
        advance(self);
        if (!hasPath()) {
            stop(self);
            return Vec3.ZERO;
        }
        BlockPos current = path.get(Math.max(0, pathIndex - 1));
        BlockPos next = path.get(pathIndex);
        return switch (transitionType(current, next)) {
            case TRAVERSE -> traverse(self, current, next, target);
            case ASCEND -> ascend(self, current, next);
            case DESCEND -> descend(self, current, next);
            case PARKOUR -> parkour(self, next);
        };
    }
    private void advance(CompanionPlayer self) {
        while (hasPath()) {
            BlockPos current = path.get(Math.max(0, pathIndex - 1));
            BlockPos next = path.get(pathIndex);
            if (!near(self.position(), next)
                    || !reached(self, current, next, pathIndex == path.size() - 1)) {
                return;
            }
            if (self.onGround()) {
                preJump.cancel(self.getBlackboard());
            }
            pathIndex++;
        }
    }
    private static boolean reached(CompanionPlayer self, BlockPos current, BlockPos next, boolean last) {
        double dy = self.getY() - next.getY();
        return switch (transitionType(current, next)) {
            case TRAVERSE -> self.onGround() && Math.abs(dy) <= NODE_TOLERANCE;
            case ASCEND -> self.getY() >= next.getY() && (!last || self.onGround());
            case DESCEND, PARKOUR -> self.onGround() && Math.abs(dy) <= NODE_TOLERANCE;
        };
    }
    static Transition transitionType(BlockPos current, BlockPos next) {
        int distance = Math.max(Math.abs(next.getX() - current.getX()),
                Math.abs(next.getZ() - current.getZ()));
        int dy = next.getY() - current.getY();
        if (distance >= 2 && distance <= 3) {
            return Transition.PARKOUR;
        }
        if (distance <= 1 && dy > 0) {
            return Transition.ASCEND;
        }
        if (distance <= 1 && dy < 0) {
            return Transition.DESCEND;
        }
        return Transition.TRAVERSE;
    }
    private Vec3 traverse(CompanionPlayer self, BlockPos current, BlockPos next,
                          ServerPlayer target) {
        Vec3 direction = walk(self, alignmentPoint(self, current, next), true);
        if (self.onGround()) {
            self.setJumping(false);
        }
        double targetDistance = target == null ? 0.0 : self.position().distanceTo(target.position());
        self.setSprinting(targetDistance > SPRINT_DISTANCE && frontClear(self, direction));
        return direction;
    }
    private Vec3 ascend(CompanionPlayer self, BlockPos current, BlockPos next) {
        Vec3 direction = walk(self, alignmentPoint(self, current, next), true);
        self.setSprinting(false);
        self.setJumping(true);
        return direction;
    }
    private Vec3 descend(CompanionPlayer self, BlockPos current, BlockPos next) {
        Vec3 direction = walk(self, alignmentPoint(self, current, next), self.onGround());
        self.setSprinting(false);
        self.setJumping(false);
        return direction;
    }
    private Vec3 parkour(CompanionPlayer self, BlockPos next) {
        Vec3 direction = walk(self, next.getBottomCenter(), self.onGround());
        PreJumpController.JumpDecision decision = preJump.tick(self, direction);
        if (decision != null) {
            self.setSprinting(decision.sprint());
            self.setJumping(decision.jump());
        } else if (!preJump.isPending() && !preJump.isAirLocked(self.getBlackboard())
                && self.onGround()) {
            stop(self);
            return Vec3.ZERO;
        }
        return direction;
    }
    private static Vec3 alignmentPoint(CompanionPlayer self, BlockPos current, BlockPos next) {
        if (!current.equals(next) && self.blockPosition().equals(current) && !near(self.position(), current)) {
            return current.getBottomCenter();
        }
        return next.getBottomCenter();
    }
    private static Vec3 walk(CompanionPlayer self, Vec3 point, boolean forward) {
        Vec3 delta = point.subtract(self.position());
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal > 0.1) {
            FollowRotation.faceTarget(self, delta.x, delta.y, delta.z, horizontal);
        }
        self.zza = forward ? 1.0F : 0.0F;
        self.xxa = 0.0F;
        return horizontal > 0.1 ? flat(delta).normalize() : Vec3.ZERO;
    }
    private static boolean frontClear(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6 || self.horizontalCollision) {
            return false;
        }
        Vec3 flat = flat(direction).normalize();
        return self.serverLevel().noCollision(self,
                self.getBoundingBox().move(flat.x * 0.65, 0.0, flat.z * 0.65));
    }
    private void stop(CompanionPlayer self) {
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
        preJump.cancel(self.getBlackboard());
    }
    private static boolean near(Vec3 position, BlockPos pos) {
        double dx = position.x - (pos.getX() + 0.5);
        double dz = position.z - (pos.getZ() + 0.5);
        return dx * dx + dz * dz <= NODE_TOLERANCE * NODE_TOLERANCE;
    }
    private static int nearest(Vec3 position, List<BlockPos> path) {
        int best = 0;
        double bestDistance = Double.MAX_VALUE;
        for (int i = 0; i < path.size(); i++) {
            double distance = position.distanceToSqr(path.get(i).getBottomCenter());
            if (distance < bestDistance) {
                best = i;
                bestDistance = distance;
            }
        }
        return best;
    }
    private static double distanceToRoute(Vec3 position, List<BlockPos> path) {
        if (path.size() == 1) {
            return position.distanceToSqr(path.get(0).getBottomCenter());
        }
        double best = Double.MAX_VALUE;
        for (int i = 1; i < path.size(); i++) {
            best = Math.min(best, segmentDistanceSqr(position,
                    path.get(i - 1).getBottomCenter(), path.get(i).getBottomCenter()));
        }
        return best;
    }
    private static double segmentDistanceSqr(Vec3 point, Vec3 start, Vec3 end) {
        double dx = end.x - start.x;
        double dz = end.z - start.z;
        double length = dx * dx + dz * dz;
        double t = length < 1.0E-6 ? 0.0
                : ((point.x - start.x) * dx + (point.z - start.z) * dz) / length;
        t = Math.max(0.0, Math.min(1.0, t));
        double x = start.x + t * dx - point.x;
        double z = start.z + t * dz - point.z;
        return x * x + z * z;
    }
    private static double distanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }
    private static Vec3 flat(Vec3 value) {
        return new Vec3(value.x, 0.0, value.z);
    }
}
