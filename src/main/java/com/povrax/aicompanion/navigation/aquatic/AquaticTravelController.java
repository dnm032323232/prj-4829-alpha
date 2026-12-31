package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Applies the aquatic ascent cap around vanilla travel without changing land travel. */
public final class AquaticTravelController {
    private boolean controlled;
    private float nodePitch;

    public void beforeTravel(CompanionPlayer self) {
        try {
            AquaticPoseAndTravel.capIfNotSprinting(self);
            CompanionBlackboard board = self.getBlackboard();
            controlled = !board.aiShoreExitActive && board.aiControlledAscent && !board.aiMagmaLock
                    && self.isInWater() && !board.isKnockbackActive();
            if (!controlled) {
                if (!self.isInWater() || board.isKnockbackActive() || !shouldRetainTarget(board)) {
                    board.aiAscentTarget = null;
                }
                return;
            }
            nodePitch = self.getXRot(); self.setXRot(0.0F); limitRising(self);
        } finally {
            AquaticPoseAndTravel.capIfNotSprinting(self);
        }
    }

    public void afterTravel(CompanionPlayer self) {
        try {
            if (self.getBlackboard().aiShoreExitActive) { controlled = false; return; }
            if (!controlled) return;
            self.setXRot(nodePitch); limitRising(self); controlled = false;
        } finally {
            AquaticPoseAndTravel.capIfNotSprinting(self);
        }
    }

    private static boolean shouldRetainTarget(CompanionBlackboard board) {
        return board.aiAscentTarget != null || board.aiAscentDirection != null && board.aiAscentDirection.y > 0.0
                || board.airSurfacing;
    }

    private static void limitRising(CompanionPlayer self) {
        if (self.getBlackboard().aiMagmaLock) return;
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x, AquaticMotionController.upwardAscentCap(velocity.y), velocity.z));
    }
}
