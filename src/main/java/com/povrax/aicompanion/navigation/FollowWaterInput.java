package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.core.CompanionSwimmingPose;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

/** Writes water movement inputs without growing the route controller. */
final class FollowWaterInput {
    private static final double VERTICAL_SPEED = 0.15;
    static final double SURFACE_BOB_FLUID_HEIGHT = 0.35;

    private FollowWaterInput() {
    }

    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface,
                           boolean forceSwim) {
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
        waterInput(self, direction, waterExit, true, false);
        applyExitInputs(self, CompanionSwimmingPose.shouldRetainSwimming(self));
        applySurfaceBobbing(self);
    }

    static boolean shouldSurfaceJump(CompanionPlayer self) {
        return shouldSurfaceJump(self.getFluidHeight(FluidTags.WATER), self.isEyeInFluid(FluidTags.WATER));
    }

    static boolean shouldSurfaceJump(double fluidHeight, boolean eyeInWater) {
        return fluidHeight >= SURFACE_BOB_FLUID_HEIGHT || eyeInWater;
    }

    static void applySurfaceBobbing(CompanionPlayer self) {
        self.setJumping(shouldSurfaceJump(self));
    }

    static boolean allowSprint(CompanionPlayer self, boolean requested) {
        boolean inWaterOrSurface = self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
        return FollowWaterController.allowSprint(inWaterOrSurface, self.hasPose(Pose.SWIMMING), requested);
    }

    static void surfaceAirInput(CompanionPlayer self, FollowAirController.SurfaceBreathingInput input) {
        FollowWaterController.resetSwimming(self);
        self.setSwimming(input.swimming());
        self.setPose(input.pose());
        self.setSprinting(false);
        self.getBlackboard().aiStandingUnderwater = true;
        self.setJumping(input.jumping());
        ServerPlayer target = self.getBlackboard().followTarget;
        if (target == null) {
            self.setXRot(input.pitch());
            return;
        }
        if (FollowAirController.shouldFollowSurfaceTarget(self, target)) {
            FollowModule.walk(self, true, false);
        }
    }

    static void shoreExitInput(CompanionPlayer self) {
        FollowModule.clearInputs(self);
        applyExitInputs(self, CompanionSwimmingPose.shouldRetainSwimming(self));
    }

    private static void applyExitInputs(CompanionPlayer self, boolean retainSwimming) {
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
