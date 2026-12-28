package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Holds the take-off yaw and applies reverse throttle until the player lands or enters water. */
public final class AirControlController {
    private static final float AIR_THROTTLE = -1.0F;
    private boolean locked;
    private float lockedYaw;

    public void lock(Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            locked = false;
            return;
        }
        locked = true;
        lockedYaw = yaw(direction);
    }

    public boolean isLocked() {
        return locked;
    }

    /** Returns true while the active controller owns air inputs. */
    public boolean tick(CompanionPlayer self) {
        if (!shouldHold(locked, self.onGround(), self.isInWater())) {
            cancel();
            return false;
        }
        self.setYRot(lockedYaw);
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.zza = AIR_THROTTLE;
        self.setSprinting(false);
        return true;
    }

    public void cancel() {
        locked = false;
    }

    static boolean shouldHold(boolean locked, boolean onGround, boolean inWater) {
        return locked && !onGround && !inWater;
    }

    static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }
}
