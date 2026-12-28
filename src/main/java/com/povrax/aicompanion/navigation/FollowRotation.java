package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;

/** Bounded yaw/pitch rotation shared by follow traversal modes. */
final class FollowRotation {
    private static final float TURN_LIMIT = 45.0F;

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
