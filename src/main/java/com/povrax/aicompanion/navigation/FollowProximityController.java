package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Close-range hold state with hysteresis; FollowModule owns movement inputs. */
public final class FollowProximityController {
    public static final double MAX_HEIGHT_DIFFERENCE = 1.0;
    private boolean holding;

    /** Update and return the hold state without writing movement inputs. */
    public boolean tick(CompanionPlayer self, Vec3 targetPos, double followDistance) {
        if (self.isInWater() || self.isFallFlying()) {
            holding = false;
            return false;
        }
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        holding = nextHold(holding, horizontal, targetPos.y - self.getY(), followDistance);
        return holding;
    }

    public void reset() {
        holding = false;
    }

    static boolean nextHold(boolean current, double horizontal, double dy) {
        return nextHold(current, horizontal, dy, 2.5);
    }

    static boolean nextHold(boolean current, double horizontal, double dy, double followDistance) {
        double enterDistance = Math.max(1.2, followDistance);
        double exitDistance = enterDistance + 0.7;
        if (current) {
            return horizontal <= exitDistance;
        }
        return horizontal <= enterDistance && Math.abs(dy) <= MAX_HEIGHT_DIFFERENCE;
    }
}
