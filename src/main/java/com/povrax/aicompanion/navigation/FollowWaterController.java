package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Owns water route snapshots, real swimming pose and the emergency-air delegate. */
final class FollowWaterController {
    static final double DIVE_VERTICAL_SCALE = 0.12;
    static final double DIVE_VERTICAL_LIMIT = 0.22;
    static final double SURFACE_NUDGE_SPEED = 0.06;
    static final double SURFACE_EYE_DEPTH = 0.4;
    static final double SURFACE_SWIM_MARGIN = 2.5;
    static final double SURFACE_WALK_DISTANCE = 3.5;
    static final double UNDERWATER_WALK_DISTANCE = 3.0;
    private final VanillaPathfinder pathfinder = new VanillaPathfinder(true);
    private final FollowAirController airController = new FollowAirController();
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;

    boolean tickAir(CompanionBlackboard board, CompanionPlayer self) {
        boolean active = airController.tick(board, self);
        if (active) {
            reset();
        }
        return active;
    }

    void tick(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target, Vec3 targetPos) {
        if (!self.isInWater()) {
            reset();
            resetSwimming(self);
            return;
        }
        boolean waterExit = FollowTraversal.canWaterExit(self, target);
        if (waterExit) {
            reset();
        }
        double distance = self.position().distanceTo(targetPos);
        double horizontalDistance = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        boolean targetFar = shouldSwim(distance, board.followDistance);
        Vec3 direction;
        boolean moving;
        if (waterExit) {
            direction = FollowTraversal.waterTurnDirection(self, targetPos, true);
            moving = true;
        } else {
            direction = routeDirection(self, target);
            moving = direction.lengthSqr() > 1.0E-6;
            if (!moving && (targetFar || target.isInWater())) {
                moving = targetFar || distance > board.followDistance + 0.05;
                if (moving) {
                    direction = FollowTraversal.waterTurnDirection(self, targetPos, false);
                }
            }
        }
        BlockPos next = nodeIndex < route.size() ? route.get(nodeIndex) : null;
        Predicate<BlockPos> water = pos -> self.serverLevel().getFluidState(pos).is(FluidTags.WATER);
        if (shouldShoreExit(waterExit, next, self.getY(), water)) {
            FollowWaterInput.shoreExitInput(self);
            return;
        }
        if (shouldDeepDive(target.isUnderWater(), next, self.getY(), water)) {
            Vec3 diveDirection = direction.lengthSqr() > 1.0E-6 ? direction : targetPos.subtract(self.position());
            deepDiveInput(self, diveDirection,
                    shouldSprintSwim(distance, board.followDistance));
            syncUnderwaterPose(self, target);
            return;
        }
        if (!target.isUnderWater()) {
            if (shouldSurfaceSwim(horizontalDistance)) {
                surfaceSwimInput(self, direction, waterExit);
            } else {
                FollowWaterInput.surfaceWalkInput(self, direction, waterExit);
            }
            return;
        }
    }

    static boolean shouldSwim(double distance, double followDistance) {
        return distance > followDistance;
    }

    static boolean shouldDeepDive(boolean targetUnderwater, BlockPos next, double selfY,
                                  Predicate<BlockPos> water) {
        return targetUnderwater || next != null && water.test(next) && next.getY() < selfY - 0.2;
    }

    static boolean shouldShoreExit(boolean waterExit, BlockPos next, double selfY,
                                   Predicate<BlockPos> water) {
        return waterExit || next != null && (!water.test(next) || next.getY() > selfY + 0.1);
    }

    static boolean shouldSurfaceSwim(double horizontalDistance) {
        return horizontalDistance > SURFACE_WALK_DISTANCE;
    }

    static void syncUnderwaterPose(CompanionPlayer self, ServerPlayer target) {
        if (!target.isUnderWater()) return;
        boolean standing = shouldStandUnderwater(target.hasPose(Pose.SWIMMING),
                self.position().distanceTo(target.position()));
        boolean swimming = !standing;
        self.getBlackboard().aiSwimming = swimming; self.getBlackboard().aiStandingUnderwater = standing;
        self.setSwimming(swimming); self.setPose(underwaterPose(swimming));
        if (!self.hasPose(Pose.SWIMMING)) self.setSprinting(false);
    }

    static boolean shouldStandUnderwater(boolean targetSwimming, double distance) {
        return !targetSwimming && distance <= UNDERWATER_WALK_DISTANCE;
    }

    static boolean allowSprint(boolean inWater, boolean swimmingPose, boolean requested) {
        return requested && (!inWater || swimmingPose);
    }

    static Pose underwaterPose(boolean targetSwimming) {
        return targetSwimming ? Pose.SWIMMING : Pose.STANDING;
    }

    static boolean shouldSprintSwim(double distance, double followDistance) {
        return distance > followDistance + SURFACE_SWIM_MARGIN;
    }

    static double divingVerticalSpeed(double dy) {
        return Math.max(-DIVE_VERTICAL_LIMIT, Math.min(DIVE_VERTICAL_LIMIT, dy * DIVE_VERTICAL_SCALE));
    }

    static boolean needsSurfaceNudge(double eyeY, double waterSurfaceY) {
        return eyeY <= waterSurfaceY - SURFACE_EYE_DEPTH;
    }

    static double surfaceVerticalSpeed(double eyeY, double waterSurfaceY, double currentVy) {
        return needsSurfaceNudge(eyeY, waterSurfaceY) ? SURFACE_NUDGE_SPEED : currentVy;
    }

    private Vec3 routeDirection(CompanionPlayer self, ServerPlayer target) {
        List<BlockPos> updated = pathfinder.update(self, target);
        if (!updated.equals(route)) {
            route = updated;
            nodeIndex = 0;
            previousNodeDistance = -1.0;
        }
        advanceNode(self);
        return routeDirection(route, nodeIndex, self.position());
    }

    static Vec3 routeDirection(List<BlockPos> route, int nodeIndex, Vec3 selfPos) {
        if (nodeIndex >= route.size()) {
            return Vec3.ZERO;
        }
        return route.get(nodeIndex).getBottomCenter().subtract(selfPos);
    }

    private void advanceNode(CompanionPlayer self) {
        while (nodeIndex < route.size()) {
            Vec3 toCurrent = route.get(nodeIndex).getBottomCenter().subtract(self.position());
            Vec3 toNext = nodeIndex + 1 < route.size()
                    ? route.get(nodeIndex + 1).getBottomCenter().subtract(self.position()) : Vec3.ZERO;
            double distance = FollowRouteState.nodeDistance(toCurrent);
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, FollowModule.NODE_APPROACH_DISTANCE)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }

    private static void deepDiveInput(CompanionPlayer self, Vec3 direction, boolean sprint) {
        boolean horizontal = direction.horizontalDistanceSqr() > 1.0E-6;
        FollowModule.clearInputs(self);
        if (horizontal) {
            FollowModule.face(self, direction);
            FollowModule.walk(self, false, sprint);
        } else {
            self.setXRot(direction.y > 0.0 ? -90.0F : 90.0F);
        }
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(horizontal ? velocity.x : 0.0,
                divingVerticalSpeed(direction.y), horizontal ? velocity.z : 0.0));
        self.setJumping(false);
        setSwimmingState(self, true);
        self.setSprinting(FollowWaterInput.allowSprint(self, sprint));
    }

    private static void surfaceSwimInput(CompanionPlayer self, Vec3 direction, boolean waterExit) {
        boolean moving = direction.horizontalDistanceSqr() > 1.0E-6;
        if (moving) {
            FollowModule.face(self, direction);
            if (!waterExit) {
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            }
            FollowModule.walk(self, false, false);
        } else {
            FollowModule.clearInputs(self);
        }
        double waterSurface = self.blockPosition().getY() + self.getFluidHeight(FluidTags.WATER);
        Vec3 velocity = self.getDeltaMovement();
        double vertical = surfaceVerticalSpeed(self.getEyeY(), waterSurface, velocity.y);
        self.setDeltaMovement(new Vec3(velocity.x, vertical, velocity.z));
        self.setJumping(false);
        setSwimmingState(self, true);
    }

    static void setSwimmingState(CompanionPlayer self, boolean swimming) {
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

    void reset() {
        pathfinder.cancel();
        route = List.of();
        nodeIndex = 0;
        previousNodeDistance = -1.0;
    }
}
