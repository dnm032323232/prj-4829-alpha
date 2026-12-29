package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.world.phys.Vec3;

/** Writes water movement inputs without growing the route controller. */
final class FollowWaterInput {
    private static final double VERTICAL_SPEED = 0.15;

    private FollowWaterInput() {
    }

    static void waterInput(CompanionPlayer self, Vec3 direction, boolean waterExit, boolean surface,
                           boolean forceSwim) {
        boolean vertical = direction.horizontalDistanceSqr() <= 1.0E-6 && Math.abs(direction.y) > 0.1;
        boolean moving = vertical || direction.horizontalDistanceSqr() > 1.0E-6;
        if (vertical) {
            FollowModule.clearInputs(self);
            self.setXRot(direction.y > 0.0 ? -90.0F : 90.0F);
            self.setDeltaMovement(new Vec3(0.0, Math.signum(direction.y) * VERTICAL_SPEED, 0.0));
            self.setJumping(direction.y > 0.0);
            FollowWaterController.setSwimmingState(self, true);
            return;
        }
        if (moving) {
            FollowModule.face(self, direction);
        }
        if (moving || forceSwim) {
            if (!waterExit) {
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            }
            FollowModule.walk(self, false, false);
        } else {
            FollowModule.clearInputs(self);
        }
        self.setJumping(surface);
        if (surface || forceSwim) {
            self.zza = 1.0F;
        }
        FollowWaterController.setSwimmingState(self, moving || forceSwim || surface);
    }

    static void shoreExitInput(CompanionPlayer self) {
        FollowModule.clearInputs(self);
        FollowWaterController.resetSwimming(self);
        self.setJumping(true);
        self.zza = 1.0F;
    }
}
