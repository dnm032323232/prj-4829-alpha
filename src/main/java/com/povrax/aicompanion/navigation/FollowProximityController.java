package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.aquatic.AquaticContext;
import com.povrax.aicompanion.navigation.aquatic.AquaticPoseAndTravel;
import net.minecraft.world.phys.Vec3;

/** Owns close-range hold state and its movement inputs. */
public final class FollowProximityController {
    public static final double MAX_HEIGHT_DIFFERENCE = 0.35;
    private static final double VELOCITY_DAMPING = 0.2;
    private static final double WATER_EXIT_HYSTERESIS = 0.7;
    private boolean holding;
    private boolean wasInWater;

    /** Update the hold state and write inputs only while the companion is holding position. */
    public boolean tick(CompanionPlayer self, Vec3 targetPos, double followDistance) {
        if (!shouldHold(self, targetPos, followDistance)) return false;
        boolean water = AquaticContext.isAquatic(self);
        if (water) {
            AquaticPoseAndTravel.hold(self, self.isUnderWater());
        } else {
            FollowModule.clearInputs(self);
            Vec3 velocity = self.getDeltaMovement();
            self.setDeltaMovement(new Vec3(velocity.x * VELOCITY_DAMPING, velocity.y,
                    velocity.z * VELOCITY_DAMPING));
        }
        faceTarget(self, targetPos);
        if (water) AquaticPoseAndTravel.capIfNotSprinting(self);
        return true;
    }

    /** State-only entry point used by the aquatic bridge before its single motion writer runs. */
    public boolean shouldHold(CompanionPlayer self, Vec3 targetPos, double followDistance) {
        if (self.getBlackboard().aiShoreExitActive) return false;
        if (self.isFallFlying()) { reset(); return false; }
        boolean water = AquaticContext.isAquatic(self);
        if (water != wasInWater) { holding = false; wasInWater = water; }
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        if (water) holding = nextWaterHold(holding, distance3D(self.position(), targetPos), followDistance);
        else holding = nextHold(holding, horizontal, targetPos.y - self.getY(), followDistance);
        return holding;
    }

    public void faceTarget(CompanionPlayer self, Vec3 targetPos) {
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        FollowRotation.faceTargetSoft(self, targetPos.x - self.getX(), targetPos.y - self.getY(),
                targetPos.z - self.getZ(), horizontal);
    }

    public void reset() { holding = false; wasInWater = false; }

    static boolean nextHold(boolean current, double horizontal, double dy, double followDistance) {
        double enterDistance = Math.max(1.2, followDistance);
        double exitDistance = enterDistance + WATER_EXIT_HYSTERESIS;
        if (current) return horizontal <= exitDistance && Math.abs(dy) <= MAX_HEIGHT_DIFFERENCE;
        return horizontal <= enterDistance && Math.abs(dy) <= MAX_HEIGHT_DIFFERENCE;
    }

    /** Water uses full 3D distance, with the same exit hysteresis but no horizontal/height split. */
    static boolean nextWaterHold(boolean current, double distance, double followDistance) {
        return current ? distance <= followDistance + WATER_EXIT_HYSTERESIS : distance <= followDistance;
    }

    static double distance3D(Vec3 self, Vec3 target) { return self.distanceTo(target); }
    static boolean shouldSurfaceHoldResetAndJump(boolean underwater) { return !underwater; }
    static Vec3 waterVelocity(Vec3 velocity, boolean underwater) {
        return new Vec3(velocity.x * VELOCITY_DAMPING, underwater ? 0.0 : velocity.y,
                velocity.z * VELOCITY_DAMPING);
    }
}
