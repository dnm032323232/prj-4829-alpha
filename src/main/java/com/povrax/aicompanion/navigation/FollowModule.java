package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Passive follow. Faces the target, then walks forward — so no world-to-local strafe conversion
 * is needed (only the facing yaw must be correct). Movement is applied through the player's
 * input fields ({@code zza}/{@code xxa}); the level's {@code travel()} then resolves collisions,
 * wall-slide and physics — never {@code setPos}.
 *
 * <p>Vanilla's horizontal view vector is {@code (-sin(yaw), cos(yaw))}; therefore the yaw
 * facing {@code (dx, dz)} is {@code atan2(-dx, dz)}.
 */
public class FollowModule implements CompanionModule {

    /** Max turn per tick (degrees). Constitution caps the smoothed turn at ±45°. */
    private static final float TURN_LIMIT = 45f;
    /** Sprint only when at least this far from the target. */
    private static final double SPRINT_BEYOND = 4.0;

    @Override
    public int priority() {
        return 10; // movement runs before any future combat module
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        ServerPlayer target = board.followTarget;
        if (!board.isFollowing() || !target.isAlive() || target.isRemoved()
                || target.hasDisconnected() || target.serverLevel() != self.serverLevel()) {
            self.zza = 0f;
            self.xxa = 0f;
            self.setSprinting(false);
            return;
        }

        Vec3 tp = target.position();
        Vec3 pp = self.position();
        double dx = tp.x - pp.x;
        double dy = tp.y - pp.y;
        double dz = tp.z - pp.z;
        double horiz = Math.sqrt(dx * dx + dz * dz);

        // Out of follow range: hold position.
        if (horiz > board.followRange) {
            self.zza = 0f;
            self.xxa = 0f;
            self.setSprinting(false);
            return;
        }

        // Breadcrumb hook (Milestone 2 raycast shortcut will consume this).
        board.lastKnownTargetPos = tp;

        // Face the target (smoothed), then walk forward when not already inside followDistance.
        faceTarget(self, dx, dy, dz, horiz);

        if (horiz > board.followDistance + 0.05) {
            self.zza = 1f;             // walk forward (toward where we are facing)
            self.xxa = 0f;
            self.setSprinting(horiz > SPRINT_BEYOND);
        } else {
            self.zza = 0f;             // never closer than followDistance (no overlap)
            self.xxa = 0f;
            self.setSprinting(false);
        }
    }

    private void faceTarget(CompanionPlayer self, double dx, double dy, double dz, double horiz) {
        // Match Entity.calculateViewVector: forward = (-sin(yaw), cos(yaw)).
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        // Pitch: looking down is positive (+) per the constitution.
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horiz, 1e-6)));

        float curYaw = self.getYRot();
        float curPitch = self.getXRot();

        float yawStep = clampDeg(wrapDeg(desiredYaw - curYaw), TURN_LIMIT);
        float pitchStep = clampDeg(desiredPitch - curPitch, TURN_LIMIT);

        self.setYRot(wrapDeg(curYaw + yawStep));
        self.setXRot(clampDeg(curPitch + pitchStep, 90f));
    }

    private static float wrapDeg(float a) {
        while (a > 180f) a -= 360f;
        while (a < -180f) a += 360f;
        return a;
    }

    private static float clampDeg(float v, float maxAbs) {
        return Math.max(-maxAbs, Math.min(maxAbs, v));
    }
}
