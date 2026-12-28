package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;

/** Bounded yaw/pitch rotation shared by follow traversal modes. */
final class FollowRotation {
    private static final float TURN_LIMIT = 45.0F;
    static final float CLOSE_RANGE_YAW_STEP = 18.0F;
    static final float CLOSE_RANGE_PITCH_STEP = 18.0F;

    private FollowRotation() {
    }

    static void faceTarget(CompanionPlayer self, double dx, double dy, double dz, double horizontal) {
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1.0E-6)));
        float yawStep = clampDeg(wrapDeg(desiredYaw - self.getYRot()), TURN_LIMIT);
        float pitchStep = clampDeg(desiredPitch - self.getXRot(), TURN_LIMIT);
        self.setYRot(wrapDeg(self.getYRot() + yawStep));
        self.setXRot(clampDeg(self.getXRot() + pitchStep, 90.0F));
    }

    /** Close-range facing uses bounded yaw and pitch steps. */
    static void faceTargetSoft(CompanionPlayer self, double dx, double dy, double dz, double horizontal) {
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float yawStep = clampDeg(wrapDeg(desiredYaw - self.getYRot()), CLOSE_RANGE_YAW_STEP);
        self.setYRot(wrapDeg(self.getYRot() + yawStep));
        self.setXRot(softPitch(self.getXRot(), dy, horizontal));
    }

    static float softPitch(float currentPitch, double dy, double horizontal) {
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1.0E-6)));
        float pitchStep = clampDeg(desiredPitch - currentPitch, CLOSE_RANGE_PITCH_STEP);
        return clampDeg(currentPitch + pitchStep, TURN_LIMIT);
    }

    private static float wrapDeg(float value) {
        while (value > 180.0F) {
            value -= 360.0F;
        }
        while (value < -180.0F) {
            value += 360.0F;
        }
        return value;
    }

    private static float clampDeg(float value, float maxAbsolute) {
        return Math.max(-maxAbsolute, Math.min(maxAbsolute, value));
    }
}
