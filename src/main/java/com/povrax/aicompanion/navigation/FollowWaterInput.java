package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
/** Writes water movement inputs without growing the route controller. */
final class FollowWaterInput {
    private static final double VERTICAL_SPEED = 0.15;
    static final float VERTICAL_SPRINT_PITCH = 60.0F;
    static final double VERTICAL_SPRINT_DISTANCE_MARGIN = 2.5;
    static final double DRY_TARGET_RISE_SPEED = 0.08;
    static final double SURFACE_BOB_FLUID_HEIGHT = 0.22;
    private FollowWaterInput() {
    }
    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface,
                           boolean forceSwim) {
        if (self.getBlackboard().aiShoreExitActive) return;
        self.getBlackboard().aiAscentDirection = direction;
        boolean vertical = direction.horizontalDistanceSqr() <= 1.0E-6 && Math.abs(direction.y) > 0.1;
        boolean moving = vertical || direction.horizontalDistanceSqr() > 1.0E-6;
        if (vertical) {
            FollowModule.clearInputs(self);
            self.setXRot(direction.y > 0.0 ? -90.0F : 90.0F);
            self.setDeltaMovement(new Vec3(0.0, Math.signum(direction.y) * VERTICAL_SPEED, 0.0));
            FollowWaterController.setSwimmingState(self, true);
            self.setJumping(allowWaterJump(self, direction.y > 0.0));
            return;
        }
        if (moving) {
            FollowModule.face(self, direction);
        }
        if (moving || forceSwim) {
            if (!waterExit) {
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            }
            FollowModule.walk(self, false, false);
        } else {
            FollowModule.clearInputs(self);
        }
        if (surface || forceSwim) {
            self.zza = FollowWaterMotion.forwardThrottle(self.isSprinting());
        }
        FollowWaterController.setSwimmingState(self, forceSwim || !surface && moving);
        self.setJumping(allowWaterJump(self, surface && shouldSurfaceJump(self)));
    }
    static void surfaceWalkInput(CompanionPlayer self, Vec3 direction, boolean waterExit) {
        if (self.getBlackboard().aiShoreExitActive) return;
        if (FollowWaterController.shouldLockSurfaceSwimming(self)) { lockedSurfaceWalkInput(self, direction); return; }
        waterInput(self, direction, waterExit, true, false);
        applySurfaceBobbing(self);
    }

    static void lockedSurfaceWalkInput(CompanionPlayer self, Vec3 direction) {
        if (self.getBlackboard().aiShoreExitActive) return;
        self.getBlackboard().aiAscentDirection = direction;
        boolean moving = direction.horizontalDistanceSqr() > 1.0E-6;
        if (moving) {
            FollowModule.face(self, direction);
            self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            FollowModule.walk(self, false, false);
        } else {
            FollowModule.clearInputs(self);
        }
        FollowWaterController.lockSurfaceSwimming(self);
        Vec3 velocity = self.getDeltaMovement();
        if (self.hasPose(Pose.SWIMMING) && !self.isUnderWater()) self.setDeltaMovement(new Vec3(velocity.x, FollowWaterController.dryTargetVerticalSpeed(false, velocity.y), velocity.z));
        self.zza = moving ? 1.0F : 0.0F; self.setJumping(false);
    }
    /** Applies the selected surface pose without letting a route reset clear its lock. */
    static void updateSurfacePose(CompanionPlayer self, double horizontalDistance) {
        CompanionBlackboard board = self.getBlackboard();
        if (board.aiShoreExitActive) return;
        if (!board.aiSurfacePoseInitialized) {
            board.aiSurfaceSwimming = self.hasPose(Pose.SWIMMING);
            board.aiSurfacePoseInitialized = true;
        }
        boolean locked = board.aiSurfacePoseLockTicks > 0;
        boolean next = nextSurfacePose(board.aiSurfaceSwimming, horizontalDistance, board.aiSurfacePoseLockTicks);
        boolean changed = !locked && next != board.aiSurfaceSwimming;
        board.aiSurfacePoseLockTicks = nextPoseLock(board.aiSurfacePoseLockTicks, changed);
        if (changed) board.aiSurfaceSwimming = next;
        applySurfacePose(self, board.aiSurfaceSwimming);
    }
    static boolean nextSurfaceSwim(boolean swimming, double horizontalDistance) {
        if (!Double.isFinite(horizontalDistance)) return swimming;
        return swimming ? horizontalDistance > FollowWaterController.SURFACE_STAND_DISTANCE
                : horizontalDistance > FollowWaterController.SURFACE_SWIM_DISTANCE;
    }
    static boolean nextSurfacePose(boolean swimming, double horizontalDistance, int lockTicks) {
        return lockTicks > 0 ? swimming : nextSurfaceSwim(swimming, horizontalDistance);
    }
    static int nextPoseLock(int lockTicks, boolean poseChanged) {
        if (lockTicks > 0) return lockTicks - 1;
        return poseChanged ? FollowWaterController.SURFACE_POSE_LOCK_TICKS : 0;
    }
    static boolean surfaceSwimRequested(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        return board.aiSurfacePoseInitialized ? board.aiSurfaceSwimming : self.hasPose(Pose.SWIMMING);
    }
    static void resetSurfacePose(CompanionPlayer self) {
        CompanionBlackboard board = self.getBlackboard();
        if (board.aiShoreExitActive) return;
        board.aiSurfaceSwimming = false;
        board.aiSurfacePoseLockTicks = 0;
        board.aiSurfacePoseInitialized = false;
    }
    private static void applySurfacePose(CompanionPlayer self, boolean swimming) {
        if (swimming) FollowWaterController.setSwimmingState(self, true);
        else FollowWaterController.resetSwimming(self);
    }
    static void surfaceSwimInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean sprint) {
        if (self.getBlackboard().aiShoreExitActive) return;
        self.getBlackboard().aiAscentDirection = direction;
        boolean moving = direction.horizontalDistanceSqr() > 1.0E-6;
        if (moving) {
            FollowModule.face(self, direction);
            if (!waterExit) self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            FollowModule.walk(self, false, sprint);
        } else {
            FollowModule.clearInputs(self);
        }
        double waterSurface = self.blockPosition().getY() + self.getFluidHeight(FluidTags.WATER);
        Vec3 velocity = self.getDeltaMovement();
        double vertical = FollowWaterController.surfaceVerticalSpeed(self.getEyeY(), waterSurface, velocity.y);
        self.setDeltaMovement(new Vec3(velocity.x, vertical, velocity.z));
        self.setJumping(false);
        FollowWaterController.setSwimmingState(self, true);
        self.setSprinting(allowSprint(self, sprint));
        if (moving) self.zza = FollowWaterMotion.forwardThrottle(self.isSprinting());
    }
    static void dryTargetSurfaceInput(CompanionPlayer self, Vec3 direction) {
        if (self.getBlackboard().aiShoreExitActive) return;
        surfaceSwimInput(self, direction, false, false);
        Vec3 velocity = self.getDeltaMovement();
        double vertical = self.hasPose(Pose.SWIMMING)
                ? FollowWaterController.dryTargetVerticalSpeed(self.isUnderWater(), velocity.y) : velocity.y;
        self.setDeltaMovement(new Vec3(velocity.x, vertical, velocity.z));
        self.zza = direction.horizontalDistanceSqr() > 1.0E-6 ? 1.0F : 0.0F; self.setJumping(false);
    }
    static boolean allowWaterJump(boolean swimming, boolean requested) { return requested && !swimming; }
    static boolean allowWaterJump(CompanionPlayer self, boolean requested) {
        return allowWaterJump(self.hasPose(Pose.SWIMMING), requested);
    }
    static boolean shouldSurfaceJump(CompanionPlayer self) {
        return shouldSurfaceJump(self.getFluidHeight(FluidTags.WATER));
    }
    static boolean shouldSurfaceJump(double fluidHeight) {
        return fluidHeight >= SURFACE_BOB_FLUID_HEIGHT;
    }
    static void applySurfaceBobbing(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitActive) return;
        self.setJumping(allowWaterJump(self, shouldSurfaceJump(self)));
    }
    static boolean allowSprint(CompanionPlayer self, boolean requested) {
        boolean inWaterOrSurface = self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
        return FollowWaterController.allowSprint(inWaterOrSurface, self.hasPose(Pose.SWIMMING), requested);
    }
    static void ascentInput(CompanionPlayer self) {
        if (self.getBlackboard().aiShoreExitActive) return;
        FollowModule.clearInputs(self);
        AscentInput input = ascentInputs();
        FollowWaterController.setSwimmingState(self, input.swimming());
        self.setPose(input.pose());
        self.setXRot(input.pitch());
        self.setSprinting(input.sprinting());
        self.zza = input.forward() == 0.0F ? 0.0F : FollowWaterMotion.forwardThrottle(self.isSprinting());
        self.setJumping(allowWaterJump(self, input.jumping()));
        FollowAscentPolicy.mark(self, new Vec3(0.0, 1.0, 0.0));
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, FollowAscentPolicy.NATURAL_SWIM_SPEED, velocity.z));
    }
    static AscentInput ascentInputs() {
        return new AscentInput(Pose.SWIMMING, 0.0F, true, false, false, 0.0F);
    }
    static void surfaceAirInput(CompanionPlayer self, FollowAirController.SurfaceBreathingInput input) {
        if (self.getBlackboard().aiShoreExitActive) return;
        FollowModule.clearInputs(self);
        FollowWaterController.resetSwimming(self);
        self.setSwimming(input.swimming());
        self.setPose(input.pose());
        self.getBlackboard().aiStandingUnderwater = true;
        ServerPlayer target = self.getBlackboard().followTarget;
        SurfaceAirInput inputs = surfaceAirInputs(target != null, self.position(),
                target == null ? null : target.position(), self.getBlackboard().followDistance,
                self.getFluidHeight(FluidTags.WATER), input);
        self.setSprinting(inputs.sprinting());
        if (target == null) {
            self.setXRot(input.pitch());
        } else {
            Vec3 horizontal = new Vec3(target.getX() - self.getX(), 0.0, target.getZ() - self.getZ());
            FollowModule.face(self, horizontal);
            self.zza = inputs.forward() == 0.0F ? 0.0F : FollowWaterMotion.forwardThrottle(self.isSprinting());
        }
        self.setJumping(allowWaterJump(self, inputs.jumping()));
    }
    static SurfaceAirInput surfaceAirInputs(boolean hasTarget, Vec3 selfPos, Vec3 targetPos, double followDistance,
                                            double fluidHeight, FollowAirController.SurfaceBreathingInput input) {
        float forward = hasTarget && targetPos != null
                ? FollowAirController.surfaceAirForward(selfPos, targetPos, followDistance) : 0.0F;
        return new SurfaceAirInput(forward, input.jumping() && shouldSurfaceJump(fluidHeight), false);
    }
    record SurfaceAirInput(float forward, boolean jumping, boolean sprinting) {
    }
    record AscentInput(Pose pose, float pitch, boolean swimming, boolean sprinting, boolean jumping, float forward) {
    }
    static boolean verticalSprintInput(CompanionPlayer self, Vec3 direction, double pitch, double distance) {
        if (self.getBlackboard().aiShoreExitActive) return true;
        if (!shouldVerticalSprint(pitch, distance, self.getBlackboard().followDistance)) return false;
        FollowModule.clearInputs(self);
        FollowWaterController.setSwimmingState(self, true);
        self.setPose(Pose.SWIMMING);
        FollowRotation.faceNode(self, direction);
        FollowAscentPolicy.writeVertical(self, direction, 1.0F, pitch > 0.0F, false, false,
                self.getDeltaMovement().y);
        return true;
    }
    static boolean shouldVerticalSprint(double pitch, double distance, double followDistance) {
        return Math.abs(pitch) > VERTICAL_SPRINT_PITCH
                && distance > followDistance + VERTICAL_SPRINT_DISTANCE_MARGIN;
    }
    static Vec3 shoreHopVelocity(Vec3 vel) {
        return new Vec3(vel.x, Math.max(vel.y, 0.42), vel.z);
    }

    /** The only shore-exit pose writer; the controller returns immediately after this call. */
    static void lockedShoreExitInput(CompanionPlayer self, Vec3 targetPos) {
        self.xxa = 0.0F; self.yya = 0.0F; self.setSprinting(false); self.setShiftKeyDown(false);
        FollowModule.face(self, targetPos.subtract(self.position()));
        self.setXRot(0.0F);
        CompanionBlackboard board = self.getBlackboard();
        board.aiSwimming = false;
        board.aiStandingUnderwater = true;
        board.aiTunnelSwimming = false;
        self.setSwimming(false);
        self.setPose(Pose.STANDING);
        self.setJumping(allowWaterJump(self, self.horizontalCollision));
        self.zza = 1.0F;
        if (self.horizontalCollision) {
            self.setDeltaMovement(shoreHopVelocity(self.getDeltaMovement()));
        }
    }
}
