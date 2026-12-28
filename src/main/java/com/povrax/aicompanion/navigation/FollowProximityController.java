package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Close-range hold state with hysteresis; FollowModule owns movement inputs. */
public final class FollowProximityController {
    public static final double ENTER_DISTANCE = 2.5;
    public static final double EXIT_DISTANCE = 3.2;
    public static final double MAX_HEIGHT_DIFFERENCE = 1.0;
    private boolean holding;

    /** Update and return the hold state without writing movement inputs. */
    public boolean tick(CompanionPlayer self, Vec3 targetPos) {
        if (self.isInWater() || self.isFallFlying()) {
            holding = false;
            return false;
        }
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        holding = nextHold(holding, horizontal, targetPos.y - self.getY());
        return holding;
    }

    public void reset() {
        holding = false;
    }

    static boolean nextHold(boolean current, double horizontal, double dy) {
        if (current) {
            return horizontal <= EXIT_DISTANCE;
        }
        return horizontal <= ENTER_DISTANCE && Math.abs(dy) <= MAX_HEIGHT_DIFFERENCE;
    }
}
