package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Holds the take-off yaw and applies reverse throttle until the player lands or enters water. */
public final class AirControlController {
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
        if (!locked) {
            return false;
        }
        if (self.onGround() || self.isInWater()) {
            cancel();
            return false;
        }
        self.setYRot(lockedYaw);
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.zza = -1.0F;
        self.setSprinting(false);
        return true;
    }

    public void cancel() {
        locked = false;
    }

    static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }
}
