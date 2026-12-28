package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Close-range hold with hysteresis, velocity damping and soft target-facing yaw. */
public final class FollowProximityController {
    public static final double ENTER_DISTANCE = 2.5;
    public static final double EXIT_DISTANCE = 3.2;
    public static final double MAX_HEIGHT_DIFFERENCE = 1.0;
    private static final double VELOCITY_DAMPING = 0.2;
    private boolean holding;

    /** Returns true when this tick must leave all movement inputs stopped. */
    public boolean tick(CompanionPlayer self, Vec3 targetPos) {
        if (self.isInWater() || self.isFallFlying()) {
            holding = false;
            return false;
        }
        double dx = targetPos.x - self.getX();
        double dy = targetPos.y - self.getY();
        double dz = targetPos.z - self.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        holding = nextHold(holding, horizontal, dy);
        if (!holding) {
            return false;
        }
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x * VELOCITY_DAMPING, velocity.y,
                velocity.z * VELOCITY_DAMPING));
        FollowRotation.faceTargetSoft(self, dx, dz);
        return true;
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
