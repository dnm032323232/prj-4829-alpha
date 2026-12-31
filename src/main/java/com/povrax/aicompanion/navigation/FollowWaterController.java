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
    private final FollowAirController airController = new FollowAirController();
    private final FollowWaterRoute route = new FollowWaterRoute();
    boolean tickAir(CompanionBlackboard board, CompanionPlayer self) { boolean active = airController.tick(board, self); if (active) reset(self); return active; }
    void prepareShoreExit(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) { FollowShoreExitPolicy.prepare(self, target, targetPos); }
    static boolean isCompanionInWater(CompanionPlayer self) { return self.isInWater() || FollowShoreExitPolicy.hasShoreWater(self.blockPosition(), pos -> self.serverLevel().getFluidState(pos).is(FluidTags.WATER)); }
    void tick(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        double distance = self.position().distanceTo(targetPos);
        try {
        double horizontalDistance = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        if (board.aiShoreExitActive) {
            FollowWaterInput.lockedShoreExitInput(self, targetPos);
            return;
        }
        if (FollowWaterRoute.shouldClearOnLand(isCompanionInWater(self))) {
            reset(self);
            resetSwimming(self);
            FollowWaterInput.resetSurfacePose(self);
            return;
        }
        boolean dryTarget = FollowShoreExitPolicy.isTargetOnDryLand(self.serverLevel(), target);
        boolean targetInWater = FollowShoreExitPolicy.isTargetInWater(self.serverLevel(), target);
        boolean targetUnderwater = FollowShoreExitPolicy.isTargetUnderwater(self.serverLevel(), target);
        boolean shallowShore = FollowShoreExitPolicy.isShallowShoreWater(self.serverLevel(), self.blockPosition());
        if (shouldSurfaceDryTarget(isCompanionInWater(self), dryTarget, shallowShore, board.followDistance)) {
            board.aiAscentTarget = null;
            route.reset();
            Vec3 delta = targetPos.subtract(self.position());
            FollowWaterInput.dryTargetSurfaceInput(self, new Vec3(delta.x, 0.0, delta.z));
            return;
        }
        boolean deepTarget = syncPose(self, target, targetPos);
        boolean flyingTarget = target.getAbilities().flying && dryTarget;
        boolean targetDryGrounded = dryTarget && target.onGround();
        boolean waterExit = targetDryGrounded && FollowTraversal.canWaterExit(self, target);
        boolean targetFar = shouldSwim(distance, board.followDistance);
        BlockPos waterGoal = resolveWaterGoal(self.serverLevel(), target);
        if (route.shouldRefresh(self, target)) route.reset();
        Vec3 direction, aStarDirection = Vec3.ZERO;
        boolean moving;
        if (waterExit) { direction = FollowTraversal.waterTurnDirection(self, targetPos, true); moving = true; } else {
            direction = route.direction(self, target, waterGoal);
            aStarDirection = direction;
            if (shouldDirectSurfaceSteer(self, target, waterGoal, horizontalDistance, targetPos)) {
                direction = new Vec3(targetPos.x - self.getX(), 0.0, targetPos.z - self.getZ());
            }
            moving = direction.lengthSqr() > 1.0E-6;
            if (!moving && !flyingTarget && (targetFar || targetInWater)) {
                moving = targetFar || distance > board.followDistance + 0.05;
                if (moving) direction = FollowTraversal.waterTurnDirection(self, targetPos, false);
            }
        }
        Vec3 movementTarget = flyingTarget && waterGoal != null ? waterGoal.getCenter() : targetPos;
        boolean directTarget = !waterExit && (!flyingTarget || waterGoal != null)
                && route.needsDirectTarget(moving, distance, board.followDistance);
        BlockPos next = route.next(); if (FollowWaterCentering.isRisingNext(self.blockPosition(), next)) self.getBlackboard().aiAscentTarget = FollowWaterRoute.isUnderwater(self.serverLevel(), next) ? next : null;
        Predicate<BlockPos> water = pos -> self.serverLevel().getFluidState(pos).is(FluidTags.WATER);
        Predicate<BlockPos> solid = pos -> self.serverLevel().isLoaded(pos) && !self.serverLevel().getBlockState(pos).is(BlockTags.CLIMBABLE) && !self.serverLevel().getBlockState(pos).getCollisionShape(self.serverLevel(), pos).isEmpty();
        boolean shoreExit = shouldShoreExit(isCompanionInWater(self), targetInWater, next, water, solid);
        if (shoreExit && (targetDryGrounded || !directTarget)) {
            board.aiAscentTarget = null; route.reset();
            FollowWaterInput.waterInput(self, direction, true, true, false);
            return;
        }
        if (shouldUseUnderwaterMovement(deepTarget, targetUnderwater, directTarget)) {
            deepDiveInput(self, route.movementDirection(self.position(), movementTarget, aStarDirection, next, deepTarget, directTarget), shouldSprintSwim(distance, board.followDistance), distance);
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
        } finally {
            FollowMagmaProtection.protectWater(self);
            FollowWaterMotion.capIfNotSprinting(self, distance);
        }
    }
    static boolean shouldSwim(double distance, double followDistance) { return distance > followDistance; }
    static boolean shouldSurfaceDryTarget(boolean inWater, boolean dryTarget, boolean shallow, double followDistance) {
        return inWater && dryTarget && !shallow && followDistance >= 2.0;
    }
    static double dryTargetVerticalSpeed(boolean belowSurface, double currentVy) {
        return belowSurface ? Math.max(FollowWaterInput.DRY_TARGET_RISE_SPEED, currentVy)
                : Math.max(-0.02, Math.min(0.02, currentVy));
    }
    static BlockPos resolveWaterGoal(ServerLevel level, ServerPlayer target) { return FollowWaterGoal.resolve(level, target); }
    static boolean shouldDirectSurfaceSteer(boolean surfaceTarget, double horizontalDistance, boolean clearLine) { return surfaceTarget && horizontalDistance <= DIRECT_SURFACE_DISTANCE && clearLine; }
    private static boolean shouldDirectSurfaceSteer(CompanionPlayer self, ServerPlayer target, BlockPos waterGoal,
                                                     double horizontalDistance, Vec3 targetPos) {
        boolean surfaceTarget = waterGoal != null && !FollowShoreExitPolicy.isTargetUnderwater(self.serverLevel(), target) && !target.getAbilities().flying;
        boolean clearLine = surfaceTarget && horizontalDistance <= DIRECT_SURFACE_DISTANCE
                && FollowSteering.clearLine(self, targetPos);
        return shouldDirectSurfaceSteer(surfaceTarget, horizontalDistance, clearLine);
    }
    /** Synchronizes either the deep-dive pose or the hysteretic surface pose once per tick. */
    boolean syncPose(CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        if (self.getBlackboard().aiShoreExitActive) return false;
        if (!isCompanionInWater(self)) return false;
        if (shouldLockSurfaceSwimming(true, FollowShoreExitPolicy.isTargetInWater(self.serverLevel(), target), target.onGround(), target.getAbilities().flying)) { lockSurfaceSwimming(self); return false; }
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
    static boolean shouldUseUnderwaterMovement(boolean deepTarget, boolean targetUnderwater, boolean directTarget) {
        return deepTarget || targetUnderwater || directTarget;
    }
    static boolean shouldDeepDive(double surfaceY, double targetY) { return surfaceY - targetY >= DEEP_DIVE_DEPTH; }
    static boolean shouldMirrorUnderwaterPose(boolean companionInWater, boolean playerInWater) { return companionInWater && playerInWater; }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater) { return shouldLockSurfaceSwimming(companionInWater, targetInWater, true, false); }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater,
                                             boolean targetOnGround, boolean targetFlying) { return companionInWater && !targetInWater && (targetOnGround || targetFlying); }
    static boolean shouldLockSurfaceSwimming(boolean companionInWater, boolean targetInWater,
                                             boolean targetOnGround, boolean targetFlying, boolean shoreExitActive) { return !shoreExitActive && shouldLockSurfaceSwimming(companionInWater, targetInWater, targetOnGround, targetFlying); }
    static boolean shouldLockSurfaceSwimming(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard(); ServerPlayer target = board.followTarget;
        return !board.aiShoreExitActive && board.isFollowing() && target != null && target.isAlive() && !target.isRemoved() && !target.hasDisconnected()
                && shouldLockSurfaceSwimming(isCompanionInWater(self), FollowShoreExitPolicy.isTargetInWater(self.serverLevel(), target), target.onGround(), target.getAbilities().flying, board.aiShoreExitActive);
    }
    static void lockSurfaceSwimming(CompanionPlayer self) { CompanionBlackboard board = self.getBlackboard(); if (board.aiShoreExitActive) return; board.aiSwimming = true; board.aiStandingUnderwater = false; self.setSwimming(true); self.setPose(Pose.SWIMMING); self.setJumping(false); }
    static boolean shouldSurfaceSprint(double horizontalDistance) { return horizontalDistance > SURFACE_SWIM_DISTANCE; }
    static boolean shouldSurfaceSprint(boolean deepTarget, boolean directTarget, double horizontalDistance) { return (deepTarget || directTarget) && shouldSurfaceSprint(horizontalDistance); }
    static boolean shouldShoreExit(boolean companionInWater, boolean targetInWater, BlockPos next,
                                   Predicate<BlockPos> water, Predicate<BlockPos> solid) {
        return !companionInWater || targetInWater && next != null && !water.test(next) && solid.test(next.below());
    }
    static void syncUnderwaterPose(CompanionPlayer self, ServerPlayer target) {
        if (self.getBlackboard().aiShoreExitActive) return;
        if (shouldLockSurfaceSwimming(isCompanionInWater(self), FollowShoreExitPolicy.isTargetInWater(self.serverLevel(), target), target.onGround(), target.getAbilities().flying)) { lockSurfaceSwimming(self); return; }
        if (!shouldMirrorUnderwaterPose(isCompanionInWater(self), FollowShoreExitPolicy.isTargetInWater(self.serverLevel(), target))) { self.getBlackboard().aiStandingUnderwater = false; return; }
        boolean standing = shouldStandUnderwater(target.hasPose(Pose.SWIMMING), self.position().distanceTo(target.position()));
        boolean swimming = !standing;
        self.getBlackboard().aiSwimming = swimming; self.getBlackboard().aiStandingUnderwater = standing;
        self.setSwimming(swimming); self.setPose(underwaterPose(swimming)); if (swimming) self.setJumping(false);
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
        if (self.getBlackboard().aiShoreExitActive) return;
        FollowWaterCentering.apply(self, next, directTarget, shoreExit);
        if (!shoreExit) self.setDeltaMovement(FollowWaterCentering.ascentCorridorVelocity(self, next, self.getDeltaMovement()));
    }
    private static void deepDiveInput(CompanionPlayer self, Vec3 direction, boolean sprint, double distance) {
        if (self.getBlackboard().aiShoreExitActive) return;
        if (FollowWaterInput.verticalSprintInput(self, direction, self.getXRot(), distance)) return;
        boolean horizontal = direction.horizontalDistanceSqr() > 1.0E-6;
        FollowModule.clearInputs(self);
        FollowAscentPolicy.mark(self, direction);
        FollowRotation.faceNode(self, direction);
        if (horizontal) FollowModule.walk(self, false, sprint);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(horizontal ? velocity.x : 0.0,
                FollowAscentPolicy.verticalSpeed(direction, divingVerticalSpeed(direction.y)),
                horizontal ? velocity.z : 0.0));
        self.setJumping(false);
        setSwimmingState(self, true);
        self.setSprinting(FollowAscentPolicy.sprinting(direction, FollowWaterInput.allowSprint(self, sprint)));
        if (horizontal) self.zza = FollowWaterMotion.forwardThrottle(self.isSprinting());
    }
    static void setSwimmingState(CompanionPlayer self, boolean swimming) {
        if (self.getBlackboard().aiShoreExitActive) return;
        if (shouldLockSurfaceSwimming(self)) { lockSurfaceSwimming(self); return; }
        self.getBlackboard().aiStandingUnderwater = false;
        self.getBlackboard().aiTunnelSwimming = false;
        boolean active = swimming && isCompanionInWater(self) && !self.isPassenger() && !self.getAbilities().flying;
        if (!active) { resetSwimming(self); return; }
        self.getBlackboard().aiSwimming = true;
        self.setSwimming(true);
        self.setPose(Pose.SWIMMING); self.setJumping(false);
    }
    static void resetSwimming(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitActive) return;
        if (self.hasPose(Pose.SWIMMING)) self.setJumping(false);
        self.getBlackboard().aiSwimming = false;
        self.getBlackboard().aiStandingUnderwater = false;
        self.getBlackboard().aiTunnelSwimming = false;
        if (CompanionSwimmingPose.shouldRetainSwimming(self)) {
            self.setSwimming(true);
            self.setPose(Pose.SWIMMING); self.setJumping(false);
            return;
        }
        self.setSwimming(false);
        if (self.hasPose(Pose.SWIMMING)) self.setPose(Pose.STANDING);
        self.getBlackboard().aiStandingUnderwater = self.isInWater() && !self.hasPose(Pose.SWIMMING);
        if (!self.hasPose(Pose.SWIMMING) && (self.isInWater() || self.isEyeInFluid(FluidTags.WATER))) self.setSprinting(false);
    }
    void resetRoute() { route.reset(); }
    void reset(CompanionPlayer self) { self.getBlackboard().aiShoreExitActive = false; FollowWaterInput.resetSurfacePose(self); resetRoute(); }
}
