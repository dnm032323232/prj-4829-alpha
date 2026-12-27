package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Passive follow with vanilla physics, local hazard avoidance and budgeted path steering. */
public class FollowModule implements CompanionModule {

    private static final float TURN_LIMIT = 45f;
    private static final double SPRINT_BEYOND = 4.0;
    private final PreJumpController preJump = new PreJumpController();
    private final LocalAStarPathfinder pathfinder = new LocalAStarPathfinder();
    private boolean pathActive;

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        // Do not write inputs, sprint or delta movement while vanilla knockback physics runs.
        if (board.isKnockbackActive()) {
            return;
        }
        ServerPlayer target = board.followTarget;
        if (!board.isFollowing() || !target.isAlive() || target.isRemoved()
                || target.hasDisconnected() || target.serverLevel() != self.serverLevel()) {
            cancelPath();
            stopInputs(self);
            return;
        }
        Vec3 targetPos = target.position();
        Vec3 selfPos = self.position();
        double dx = targetPos.x - selfPos.x;
        double dz = targetPos.z - selfPos.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        if (horizontalDistance > board.followRange) {
            cancelPath();
            stopInputs(self);
            return;
        }
        board.lastKnownTargetPos = targetPos;
        boolean directSafe = HazardEvaluator.isDirectRouteSafe(self, target);
        boolean flatRoute = HazardEvaluator.isFlatRoute(self, target);
        Vec3 moveTarget = targetPos;
        if (directSafe) {
            cancelPath();
        } else {
            pathActive = true;
            List<BlockPos> path = pathfinder.update(self.serverLevel(), self.blockPosition(), target.blockPosition());
            BlockPos waypoint = nextWaypoint(path, self);
            if (waypoint != null) {
                moveTarget = waypoint.getBottomCenter();
            } else {
                Vec3 avoidance = HazardEvaluator.avoidance(self, 0.35);
                if (avoidance.horizontalDistanceSqr() < 0.0001) {
                    stopInputs(self);
                    return;
                }
                moveTarget = self.position().add(avoidance);
            }
        }
        double moveDx = moveTarget.x - selfPos.x;
        double moveDy = moveTarget.y - selfPos.y;
        double moveDz = moveTarget.z - selfPos.z;
        double moveHorizontal = Math.sqrt(moveDx * moveDx + moveDz * moveDz);
        faceTarget(self, moveDx, moveDy, moveDz, moveHorizontal);
        if (horizontalDistance > board.followDistance + 0.05 && moveHorizontal > 0.1) {
            self.zza = 1.0F;
            self.xxa = 0.0F;
            preJump.tick(self, new Vec3(moveDx, 0.0, moveDz));
            // Only resume here; CompanionPlayer owns collision/hit cancellation.
            if (shouldSprint(horizontalDistance, directSafe, self.horizontalCollision, flatRoute)) {
                self.setSprinting(true);
            }
        } else {
            stopInputs(self);
        }
    }

    static boolean shouldSprint(double horizontalDistance, boolean directSafe,
                                boolean horizontalCollision, boolean flatRoute) {
        return flatRoute && directSafe && !horizontalCollision && horizontalDistance > SPRINT_BEYOND;
    }

    private void cancelPath() {
        if (pathActive) {
            pathfinder.cancel();
            pathActive = false;
        }
    }

    private static void stopInputs(CompanionPlayer self) {
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setSprinting(false);
    }

    private static BlockPos nextWaypoint(List<BlockPos> path, CompanionPlayer self) {
        if (path.isEmpty()) {
            return null;
        }
        for (BlockPos pos : path) {
            if (pos.getBottomCenter().distanceToSqr(self.position()) > 0.64) {
                return pos;
            }
        }
        return path.get(path.size() - 1);
    }

    private static void faceTarget(CompanionPlayer self, double dx, double dy, double dz, double horizontal) {
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(dy, Math.max(horizontal, 1.0E-6)));
        float yawStep = clampDeg(wrapDeg(desiredYaw - self.getYRot()), TURN_LIMIT);
        float pitchStep = clampDeg(desiredPitch - self.getXRot(), TURN_LIMIT);
        self.setYRot(wrapDeg(self.getYRot() + yawStep));
        self.setXRot(clampDeg(self.getXRot() + pitchStep, 90.0F));
    }

    private static float wrapDeg(float value) {
        while (value > 180.0F) value -= 360.0F;
        while (value < -180.0F) value += 360.0F;
        return value;
    }

    private static float clampDeg(float value, float maxAbsolute) {
        return Math.max(-maxAbsolute, Math.min(maxAbsolute, value));
    }
}
