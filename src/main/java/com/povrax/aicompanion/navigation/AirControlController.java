package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Holds the take-off yaw in shared state and applies reverse throttle until landing or water. */
public final class AirControlController {
    private static final float AIR_THROTTLE = -1.0F;

    public void lock(CompanionBlackboard board, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            cancel(board);
            return;
        }
        board.airLocked = true;
        board.airLockedYaw = yaw(direction);
    }

    public boolean isLocked(CompanionBlackboard board) {
        return board.airLocked;
    }

    /** Returns true while the active controller owns air inputs. */
    public boolean tick(CompanionBlackboard board, CompanionPlayer self) {
        if (!shouldHold(board.airLocked, self.onGround(), self.isInWater())) {
            cancel(board);
            return false;
        }
        self.setYRot(board.airLockedYaw);
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.zza = AIR_THROTTLE;
        self.setSprinting(false);
        return true;
    }

    public void cancel(CompanionBlackboard board) {
        board.airLocked = false;
        board.airLockedYaw = 0.0F;
    }

    static boolean shouldHold(boolean locked, boolean onGround, boolean inWater) {
        return locked && !onGround && !inWater;
    }

    static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }
}
