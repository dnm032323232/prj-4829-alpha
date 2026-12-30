package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
/** Writes water movement inputs without growing the route controller. */
final class FollowWaterInput {
    private static final double VERTICAL_SPEED = 0.15;
    static final double ASCENT_VERTICAL_LIMIT = FollowAscentPolicy.NATURAL_SWIM_SPEED;
    static final double VERTICAL_SPRINT_THRESHOLD = 0.65;
    static final double SURFACE_BOB_FLUID_HEIGHT = 0.22;
    static final int SHORE_EXIT_LOCK_TICKS = 20;
    private FollowWaterInput() {
    }
    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface,
                           boolean forceSwim) {
        self.getBlackboard().aiAscentDirection = direction;
        boolean vertical = direction.horizontalDistanceSqr() <= 1.0E-6 && Math.abs(direction.y) > 0.1;
        boolean moving = vertical || direction.horizontalDistanceSqr() > 1.0E-6;
        if (vertical) {
            FollowModule.clearInputs(self);
            self.setXRot(direction.y > 0.0 ? -90.0F : 90.0F);
            self.setDeltaMovement(new Vec3(0.0, Math.signum(direction.y) * VERTICAL_SPEED, 0.0));
            self.setJumping(direction.y > 0.0);
            FollowWaterController.setSwimmingState(self, true);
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
        self.setJumping(surface && shouldSurfaceJump(self));
        if (surface || forceSwim) {
            self.zza = 1.0F;
        }
        FollowWaterController.setSwimmingState(self, forceSwim || !surface && moving);
    }
    static void surfaceWalkInput(CompanionPlayer self, Vec3 direction, boolean waterExit) {
        if (FollowWaterController.shouldLockSurfaceSwimming(self)) { lockedSurfaceWalkInput(self, direction); return; }
        waterInput(self, direction, waterExit, true, false);
        if (waterExit) applyExitInputs(self, CompanionSwimmingPose.shouldRetainSwimming(self), false);
        applySurfaceBobbing(self);
    }

    static void lockedSurfaceWalkInput(CompanionPlayer self, Vec3 direction) {
        self.getBlackboard().aiAscentDirection = direction;
        boolean moving = direction.horizontalDistanceSqr() > 1.0E-6;
        if (moving) {
            FollowModule.face(self, direction);
            self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            FollowModule.walk(self, false, false);
        } else {
            FollowModule.clearInputs(self);
        }
        self.setJumping(false);
        FollowWaterController.lockSurfaceSwimming(self);
    }
    /** Applies the selected surface pose without letting a route reset clear its lock. */
    static void updateSurfacePose(CompanionPlayer self, double horizontalDistance) {
        CompanionBlackboard board = self.getBlackboard();
        if (!self.isInWater()) board.aiShoreExitLockTicks = 0;
        if (board.aiShoreExitLockTicks > 0) return;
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
        if (!self.isInWater()) board.aiShoreExitLockTicks = 0;
        board.aiSurfaceSwimming = false;
        board.aiSurfacePoseLockTicks = 0;
        board.aiSurfacePoseInitialized = false;
    }
    private static void applySurfacePose(CompanionPlayer self, boolean swimming) {
        if (swimming) FollowWaterController.setSwimmingState(self, true);
        else FollowWaterController.resetSwimming(self);
    }
    static void surfaceSwimInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean sprint) {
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
    }
    static boolean shouldSurfaceJump(CompanionPlayer self) {
        return shouldSurfaceJump(self.getFluidHeight(FluidTags.WATER));
    }
    static boolean shouldSurfaceJump(double fluidHeight) {
        return fluidHeight >= SURFACE_BOB_FLUID_HEIGHT;
    }
    static void applySurfaceBobbing(CompanionPlayer self) {
        self.setJumping(shouldSurfaceJump(self));
    }
    static boolean allowSprint(CompanionPlayer self, boolean requested) {
        boolean inWaterOrSurface = self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
        return FollowWaterController.allowSprint(inWaterOrSurface, self.hasPose(Pose.SWIMMING), requested);
    }
    static void ascentInput(CompanionPlayer self) {
        FollowModule.clearInputs(self);
        AscentInput input = ascentInputs();
        FollowWaterController.setSwimmingState(self, input.swimming());
        self.setPose(input.pose());
        self.setXRot(input.pitch());
        self.zza = input.forward();
        self.setSprinting(input.sprinting());
        self.setJumping(input.jumping());
        FollowAscentPolicy.mark(self, new Vec3(0.0, 1.0, 0.0));
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, FollowAscentPolicy.NATURAL_SWIM_SPEED, velocity.z));
    }
    static AscentInput ascentInputs() {
        return new AscentInput(Pose.SWIMMING, 0.0F, true, false, false, 0.0F);
    }
    static double ascentVerticalSpeed(double vy) {
        return FollowAscentPolicy.limitRising(vy);
    }
    static void surfaceAirInput(CompanionPlayer self, FollowAirController.SurfaceBreathingInput input) {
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
            self.zza = inputs.forward();
        }
        self.setJumping(inputs.jumping());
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
    static boolean verticalSprintInput(CompanionPlayer self, Vec3 direction) {
        if (!shouldVerticalSprint(direction.y)) return false;
        FollowModule.clearInputs(self);
        VerticalSprintInput input = verticalSprintInputs(direction.y);
        FollowWaterController.setSwimmingState(self, true);
        self.setPose(input.pose());
        if (FollowAscentPolicy.isUpward(direction)) FollowRotation.faceNode(self, direction);
        else if (isVerticalDirection(direction)) self.setXRot(input.pitch());
        else FollowRotation.faceNode(self, direction);
        FollowAscentPolicy.writeVertical(self, direction, input.forward(), input.sprinting(), input.jumping(),
                input.shift(), self.getDeltaMovement().y);
        return true;
    }
    static boolean shouldVerticalSprint(double vertical) {
        return Math.abs(vertical) > VERTICAL_SPRINT_THRESHOLD;
    }
    static boolean isVerticalDirection(Vec3 direction) {
        return direction.horizontalDistanceSqr() <= 1.0E-6;
    }
    static VerticalSprintInput verticalSprintInputs(double vertical) {
        return new VerticalSprintInput(Pose.SWIMMING, vertical > 0.0 ? 0.0F : 90.0F,
                vertical <= 0.0, false, 1.0F, false);
    }
    record VerticalSprintInput(Pose pose, float pitch, boolean sprinting, boolean jumping, float forward,
                               boolean shift) {
    }
    static void shoreExitInput(CompanionPlayer self) { shoreExitInput(self, true); }
    static void shoreExitInput(CompanionPlayer self, boolean startLock) {
        FollowModule.clearInputs(self); CompanionBlackboard board = self.getBlackboard();
        if (startLock) board.aiShoreExitLockTicks = shoreExitLockTicks(self.isInWater());
        if (board.aiShoreExitLockTicks > 0) { lockedShoreExitInput(self, self.position().add(self.getLookAngle())); return; }
        applyExitInputs(self, CompanionSwimmingPose.shouldRetainSwimming(self), true);
    }
    static int shoreExitLockTicks(boolean inWater) { return inWater ? SHORE_EXIT_LOCK_TICKS : 0; }
    static void lockedShoreExitInput(CompanionPlayer self, Vec3 targetPos) {
        FollowModule.clearInputs(self); FollowModule.face(self, targetPos.subtract(self.position()));
        ShoreExitInputs inputs = lockedShoreExitInputs(); CompanionBlackboard board = self.getBlackboard();
        board.aiSwimming = false; board.aiStandingUnderwater = self.isInWater(); board.aiTunnelSwimming = false;
        self.setSwimming(inputs.swimming()); self.setPose(inputs.pose()); self.setJumping(inputs.jumping()); self.zza = inputs.forward();
    }
    static ShoreExitInputs lockedShoreExitInputs() { return new ShoreExitInputs(Pose.STANDING, false, true, 1.0F); }
    private static void applyExitInputs(CompanionPlayer self, boolean retainSwimming, boolean bypassSurfaceLock) {
        if (!bypassSurfaceLock && FollowWaterController.shouldLockSurfaceSwimming(self)) { FollowWaterController.lockSurfaceSwimming(self); self.zza = 1.0F; self.setJumping(true); return; }
        FollowWaterController.resetSwimming(self);
        ShoreExitInputs inputs = shoreExitInputs(retainSwimming);
        self.setSwimming(inputs.swimming());
        self.setPose(inputs.pose());
        self.setJumping(inputs.jumping());
        self.zza = inputs.forward();
    }
    static ShoreExitInputs shoreExitInputs(boolean retainSwimming) {
        return new ShoreExitInputs(CompanionSwimmingPose.poseAfterWaterEnds(retainSwimming), retainSwimming,
                true, 1.0F);
    }
    record ShoreExitInputs(Pose pose, boolean swimming, boolean jumping, float forward) {
    }
}
