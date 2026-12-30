package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import java.util.List;
import java.util.function.Predicate;
/** Owns water route snapshots, real swimming pose and the emergency-air delegate. */
final class FollowWaterController {
    static final double DIVE_VERTICAL_SCALE = 0.12, DIVE_VERTICAL_LIMIT = 0.22;
    static final double SURFACE_NUDGE_SPEED = 0.06, SURFACE_EYE_DEPTH = 0.4, SURFACE_SWIM_MARGIN = 2.5;
    static final double UNDERWATER_WALK_DISTANCE = 3.0, DIRECT_SURFACE_DISTANCE = 6.0, DEEP_DIVE_DEPTH = 1.35;
    static final double SURFACE_STAND_DISTANCE = 3.8, SURFACE_SWIM_DISTANCE = 5.5;
    static final int SURFACE_POSE_LOCK_TICKS = 20;
    private final FollowAirController airController = new FollowAirController(); private final FollowWaterRoute route = new FollowWaterRoute(); private boolean shoreExitActive;
    boolean tickAir(CompanionBlackboard board, CompanionPlayer self) { boolean active = airController.tick(board, self); if (active) reset(); return active; }
    void tickShoreExitLock(CompanionPlayer self) { CompanionBlackboard board = self.getBlackboard(); board.aiShoreExitLockTicks = nextShoreExitLock(board.aiShoreExitLockTicks, self.isInWater()); shoreExitActive = shouldKeepShoreExitActive(board.aiShoreExitLockTicks, self.isInWater()); }
    static int nextShoreExitLock(int lockTicks, boolean inWater) { return !inWater ? 0 : lockTicks > 0 ? lockTicks - 1 : 0; }
    static boolean shouldKeepShoreExitActive(int lockTicks, boolean inWater) { return inWater && lockTicks > 0; }
    void tick(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        try {
        if (FollowWaterRoute.shouldClearOnLand(self.isInWater())) {
            shoreExitActive = false; reset();
            resetSwimming(self);
            FollowWaterInput.resetSurfacePose(self);
            return;
        }
        if (board.aiShoreExitLockTicks > 0) { shoreExitActive = true; FollowWaterInput.lockedShoreExitInput(self, targetPos); return; }
        boolean deepTarget = syncPose(self, target, targetPos);
        boolean flyingTarget = target.getAbilities().flying && !target.isInWater();
        boolean targetDryGrounded = !target.isInWater() && target.onGround();
        boolean waterExit = targetDryGrounded && FollowTraversal.canWaterExit(self, target);
        double distance = self.position().distanceTo(targetPos);
        double horizontalDistance = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        boolean targetFar = shouldSwim(distance, board.followDistance);
        BlockPos waterGoal = resolveWaterGoal(self.serverLevel(), target);
        if (board.aiShoreExitLockTicks <= 0 && route.shouldRefresh(self, target)) route.reset();
        Vec3 direction, aStarDirection = Vec3.ZERO;
        boolean moving;
        if (waterExit) { direction = FollowTraversal.waterTurnDirection(self, targetPos, true); moving = true; } else {
            direction = route.direction(self, target, waterGoal);
            aStarDirection = direction;
            if (shouldDirectSurfaceSteer(self, target, waterGoal, horizontalDistance, targetPos)) {
                direction = new Vec3(targetPos.x - self.getX(), 0.0, targetPos.z - self.getZ());
            }
            moving = direction.lengthSqr() > 1.0E-6;
            if (!moving && !flyingTarget && (targetFar || target.isInWater())) {
                moving = targetFar || distance > board.followDistance + 0.05;
                if (moving) direction = FollowTraversal.waterTurnDirection(self, targetPos, false);
            }
        }
        Vec3 movementTarget = flyingTarget && waterGoal != null ? waterGoal.getCenter() : targetPos;
        boolean directTarget = !waterExit && (!flyingTarget || waterGoal != null)
                && route.needsDirectTarget(moving, distance, board.followDistance);
        BlockPos next = route.next(); if (FollowWaterCentering.isRisingNext(self.blockPosition(), next)) self.getBlackboard().aiAscentTarget = FollowWaterRoute.isUnderwater(self.serverLevel(), next) ? next : null;
        Predicate<BlockPos> water = pos -> self.serverLevel().getFluidState(pos).is(FluidTags.WATER);
        Predicate<BlockPos> solid = pos -> !self.serverLevel().getBlockState(pos).is(BlockTags.CLIMBABLE) && !self.serverLevel().getBlockState(pos).getCollisionShape(self.serverLevel(), pos).isEmpty();
        boolean groundTowardTarget = targetDryGrounded && !waterExit
                && hasGroundTowardTarget(self.blockPosition(), self.position(), targetPos, solid);
        boolean groundedShoreExit = shouldGroundedShoreExit(targetDryGrounded, waterExit, horizontalDistance, route.isEmpty(), next, groundTowardTarget);
        boolean shoreExit = !self.isInWater()
                || target.isInWater() && shouldShoreExit(true, false, next, self.getY(), water, solid)
                || groundedShoreExit;
        if (shoreExit && (targetDryGrounded || !directTarget)) {
            self.getBlackboard().aiAscentTarget = null; route.reset(); FollowWaterInput.shoreExitInput(self, !shoreExitActive || board.aiShoreExitLockTicks <= 0);
            if (board.aiShoreExitLockTicks > 0) FollowWaterInput.lockedShoreExitInput(self, targetPos);
            shoreExitActive = true; return;
        }
        if (!shouldKeepShoreExitActive(board.aiShoreExitLockTicks, self.isInWater())) shoreExitActive = false;
        if (deepTarget || directTarget) {
            deepDiveInput(self, route.movementDirection(self.position(), movementTarget, aStarDirection, next, deepTarget, directTarget), shouldSprintSwim(distance, board.followDistance));
            if (directTarget) setSwimmingState(self, true); else syncUnderwaterPose(self, target);
            applyCentering(self, next, directTarget, shoreExit);
            return;
        }
        Vec3 surfaceDirection = new Vec3(direction.x, 0.0, direction.z);
        if (!shouldLockSurfaceSwimming(self)) {
            if (FollowWaterInput.surfaceSwimRequested(self)) {
                FollowWaterInput.surfaceSwimInput(self, surfaceDirection, shoreExit,
                        shouldSurfaceSprint(deepTarget, directTarget, horizontalDistance));
            } else {
                FollowWaterInput.surfaceWalkInput(self, surfaceDirection, shoreExit);
            }
        } else {
            FollowWaterInput.lockedSurfaceWalkInput(self, surfaceDirection);
        }
        applyCentering(self, next, directTarget, shoreExit);
        } finally { FollowMagmaProtection.protectWater(self); }
    }
    static boolean shouldSwim(double distance, double followDistance) { return distance > followDistance; }
    static BlockPos resolveWaterGoal(ServerLevel level, ServerPlayer target) { return FollowWaterGoal.resolve(level, target); }
    static boolean shouldDirectSurfaceSteer(boolean surfaceTarget, double horizontalDistance, boolean clearLine) { return surfaceTarget && horizontalDistance <= DIRECT_SURFACE_DISTANCE && clearLine; }
    private static boolean shouldDirectSurfaceSteer(CompanionPlayer self, ServerPlayer target, BlockPos waterGoal,
                                                     double horizontalDistance, Vec3 targetPos) {
        boolean surfaceTarget = waterGoal != null && !target.isUnderWater() && !target.getAbilities().flying;
        boolean clearLine = surfaceTarget && horizontalDistance <= DIRECT_SURFACE_DISTANCE
                && FollowSteering.clearLine(self, targetPos);
        return shouldDirectSurfaceSteer(surfaceTarget, horizontalDistance, clearLine);
    }
    /** Synchronizes either the deep-dive pose or the hysteretic surface pose once per tick. */
    boolean syncPose(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        if (!self.isInWater()) { self.getBlackboard().aiShoreExitLockTicks = 0; shoreExitActive = false; return false; }
        if (self.getBlackboard().aiShoreExitLockTicks > 0) return false;
        if (shouldLockSurfaceSwimming(true, target.isInWater(), target.onGround(), target.getAbilities().flying)) { lockSurfaceSwimming(self); return false; }
        double surfaceY = surfaceY(self, target);
        if (shouldDeepDive(surfaceY, target.getY())) {
            FollowWaterInput.resetSurfacePose(self);
            syncUnderwaterPose(self, target);
            return true;
        }
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        FollowWaterInput.updateSurfacePose(self, horizontal);
        return false;
    }
    private static double surfaceY(CompanionPlayer self, ServerPlayer target) {
        ServerLevel level = self.serverLevel();
        BlockPos top = FollowWaterGoal.surfaceGoal(level, target);
        if (top != null) return top.getY() + level.getFluidState(top).getHeight(level, top);
        return target.blockPosition().getY() + target.getFluidHeight(FluidTags.WATER);
    }
    static boolean shouldDeepDive(double surfaceY, double targetY) { return surfaceY - targetY >= DEEP_DIVE_DEPTH; }
    static boolean shouldMirrorUnderwaterPose(boolean companionInWater, boolean playerInWater) { return companionInWater && playerInWater; }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater) { return shouldLockSurfaceSwimming(companionInWater, targetInWater, true, false); }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater,
                                             boolean targetOnGround, boolean targetFlying) { return companionInWater && !targetInWater && (targetOnGround || targetFlying); }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater, boolean targetOnGround, boolean targetFlying, int shoreExitLockTicks) { return shoreExitLockTicks <= 0 && shouldLockSurfaceSwimming(companionInWater, targetInWater, targetOnGround, targetFlying); }
    static boolean shouldLockSurfaceSwimming(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard(); ServerPlayer target = board.followTarget;
        return board.isFollowing() && target != null && target.isAlive() && !target.isRemoved() && !target.hasDisconnected()
                && shouldLockSurfaceSwimming(self.isInWater(), target.isInWater(), target.onGround(), target.getAbilities().flying, board.aiShoreExitLockTicks);
    }
    static void lockSurfaceSwimming(CompanionPlayer self) { CompanionBlackboard board = self.getBlackboard(); if (board.aiShoreExitLockTicks > 0) return; board.aiSwimming = true; board.aiStandingUnderwater = false; self.setSwimming(true); self.setPose(Pose.SWIMMING); }
    static boolean shouldSurfaceSprint(double horizontalDistance) { return horizontalDistance > SURFACE_SWIM_DISTANCE; }
    static boolean shouldSurfaceSprint(boolean deepTarget, boolean directTarget, double horizontalDistance) { return (deepTarget || directTarget) && shouldSurfaceSprint(horizontalDistance); }
    static boolean shouldShoreExit(boolean companionInWater, BlockPos next, double selfY, Predicate<BlockPos> water, Predicate<BlockPos> solid) { return shouldShoreExit(companionInWater, false, next, selfY, water, solid); }
    static boolean shouldShoreExit(boolean companionInWater, boolean waterExit, BlockPos next, double selfY, Predicate<BlockPos> water, Predicate<BlockPos> solid) { return !companionInWater || waterExit || next != null && !water.test(next) && solid.test(next.below()); }
    static boolean shouldGroundedShoreExit(boolean targetDryGrounded, boolean waterExit, double horizontalDistance, boolean routeEmpty, BlockPos next, boolean groundTowardTarget) {
        return targetDryGrounded && (waterExit || horizontalDistance <= FollowTraversal.WATER_EXIT_DIRECT_DISTANCE && (routeEmpty || next == null) && groundTowardTarget);
    }
    static boolean hasGroundTowardTarget(BlockPos origin, Vec3 selfPos, Vec3 targetPos,
                                         Predicate<BlockPos> solid) {
        Vec3 delta = targetPos.subtract(selfPos);
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        for (int[] direction : directions) {
            BlockPos ahead = origin.offset(direction[0], 0, direction[1]);
            Vec3 toAhead = ahead.getCenter().subtract(selfPos);
            if (toAhead.x * delta.x + toAhead.z * delta.z > 0.0
                    && (solid.test(ahead) || solid.test(ahead.below()))) return true;
        }
        return false;
    }
    static void syncUnderwaterPose(CompanionPlayer self, ServerPlayer target) {
        if (self.getBlackboard().aiShoreExitLockTicks > 0) return;
        if (shouldLockSurfaceSwimming(self.isInWater(), target.isInWater(), target.onGround(), target.getAbilities().flying)) { lockSurfaceSwimming(self); return; }
        if (!shouldMirrorUnderwaterPose(self.isInWater(), target.isInWater())) { self.getBlackboard().aiStandingUnderwater = false; return; }
        boolean standing = shouldStandUnderwater(target.hasPose(Pose.SWIMMING),
                self.position().distanceTo(target.position()));
        boolean swimming = !standing;
        self.getBlackboard().aiSwimming = swimming; self.getBlackboard().aiStandingUnderwater = standing;
        self.setSwimming(swimming); self.setPose(underwaterPose(swimming));
        if (!self.hasPose(Pose.SWIMMING)) self.setSprinting(false);
    }
    static boolean shouldStandUnderwater(boolean targetSwimming, double distance) { return !targetSwimming && distance <= UNDERWATER_WALK_DISTANCE; }
    static boolean allowSprint(boolean inWater, boolean swimmingPose, boolean requested) { return requested && (!inWater || swimmingPose); }
    static Pose underwaterPose(boolean targetSwimming) { return targetSwimming ? Pose.SWIMMING : Pose.STANDING; }
    static boolean shouldSprintSwim(double distance, double followDistance) { return distance > followDistance + SURFACE_SWIM_MARGIN; }
    static double divingVerticalSpeed(double dy) { return Math.max(-DIVE_VERTICAL_LIMIT, Math.min(DIVE_VERTICAL_LIMIT, dy * DIVE_VERTICAL_SCALE)); }
    static boolean needsSurfaceNudge(double eyeY, double waterSurfaceY) { return eyeY <= waterSurfaceY - SURFACE_EYE_DEPTH; }
    static double surfaceVerticalSpeed(double eyeY, double waterSurfaceY, double currentVy) { return needsSurfaceNudge(eyeY, waterSurfaceY) ? SURFACE_NUDGE_SPEED : currentVy; }
    static Vec3 routeDirection(List<BlockPos> route, int nodeIndex, Vec3 selfPos) { return routeDirection(route, nodeIndex, selfPos, false); }
    static Vec3 routeDirection(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater) {
        if (nodeIndex >= route.size()) return Vec3.ZERO;
        BlockPos next = route.get(nodeIndex);
        return (underwater ? next.getCenter() : next.getBottomCenter()).subtract(selfPos);
    }
    private static void applyCentering(CompanionPlayer self, BlockPos next, boolean directTarget, boolean shoreExit) {
        FollowWaterCentering.apply(self, next, directTarget, shoreExit);
        if (!shoreExit) self.setDeltaMovement(FollowWaterCentering.ascentCorridorVelocity(self, next, self.getDeltaMovement()));
    }
    private static void deepDiveInput(CompanionPlayer self, Vec3 direction, boolean sprint) {
        if (FollowWaterInput.verticalSprintInput(self, direction)) {
            self.setSprinting(FollowAscentPolicy.sprinting(direction, FollowWaterInput.allowSprint(self, sprint))); return;
        }
        boolean horizontal = direction.horizontalDistanceSqr() > 1.0E-6;
        FollowModule.clearInputs(self);
        FollowAscentPolicy.mark(self, direction);
        FollowRotation.faceNode(self, direction);
        if (horizontal) {
            FollowModule.walk(self, false, sprint);
        }
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(horizontal ? velocity.x : 0.0,
                FollowAscentPolicy.verticalSpeed(direction, divingVerticalSpeed(direction.y)),
                horizontal ? velocity.z : 0.0));
        self.setJumping(false);
        setSwimmingState(self, true);
        self.setSprinting(FollowAscentPolicy.sprinting(direction, FollowWaterInput.allowSprint(self, sprint)));
    }
    static void setSwimmingState(CompanionPlayer self, boolean swimming) {
        if (self.getBlackboard().aiShoreExitLockTicks > 0) return;
        if (shouldLockSurfaceSwimming(self)) { lockSurfaceSwimming(self); return; }
        self.getBlackboard().aiStandingUnderwater = false;
        self.getBlackboard().aiTunnelSwimming = false;
        boolean active = swimming && self.isInWater() && !self.isPassenger() && !self.getAbilities().flying;
        if (!active) {
            resetSwimming(self);
            return;
        }
        self.getBlackboard().aiSwimming = true;
        self.setSwimming(true);
        self.setPose(Pose.SWIMMING);
    }
    static void resetSwimming(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitLockTicks > 0) {
            self.getBlackboard().aiSwimming = false; self.getBlackboard().aiStandingUnderwater = self.isInWater();
            self.getBlackboard().aiTunnelSwimming = false; self.setSwimming(false); self.setPose(Pose.STANDING); return;
        }
        self.getBlackboard().aiSwimming = false;
        self.getBlackboard().aiStandingUnderwater = false;
        self.getBlackboard().aiTunnelSwimming = false;
        if (CompanionSwimmingPose.shouldRetainSwimming(self)) {
            self.setSwimming(true);
            self.setPose(Pose.SWIMMING);
            return;
        }
        self.setSwimming(false);
        if (self.hasPose(Pose.SWIMMING)) self.setPose(Pose.STANDING);
        self.getBlackboard().aiStandingUnderwater = self.isInWater() && !self.hasPose(Pose.SWIMMING);
        if (!self.hasPose(Pose.SWIMMING) && (self.isInWater() || self.isEyeInFluid(FluidTags.WATER))) self.setSprinting(false);
    }
    void reset() { route.reset(); }
}
