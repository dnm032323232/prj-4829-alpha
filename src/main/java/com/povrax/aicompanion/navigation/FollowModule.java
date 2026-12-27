package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;

/** Passive follow with vanilla physics, local hazard avoidance and budgeted path steering. */
public class FollowModule implements CompanionModule {

    private static final float TURN_LIMIT = 45f;
    private static final double SPRINT_BEYOND = 4.0;
    private static final int STUCK_TICKS = 15;
    private static final int REPATH_COOLDOWN_TICKS = 20;
    private final PreJumpController preJump = new PreJumpController();
    private final LocalAStarPathfinder pathfinder = new LocalAStarPathfinder();
    private boolean pathActive;
    private BlockPos trackedWaypoint;
    private double lastWaypointDistance = Double.MAX_VALUE;
    private int stuckTicks;
    private int repathCooldown;

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        rebindOwner(board, self);
        // Do not write inputs, sprint or delta movement while vanilla knockback physics runs.
        if (board.isKnockbackActive()) {
            return;
        }
        if (repathCooldown > 0) {
            repathCooldown--;
        }
        ServerPlayer target = board.followTarget;
        if (!board.isFollowing() || !target.isAlive() || target.isRemoved()
                || target.hasDisconnected() || target.serverLevel() != self.serverLevel()) {
            cancelPath();
            repathCooldown = 0;
            stopInputs(self);
            return;
        }
        Vec3 targetPos = target.position();
        Vec3 selfPos = self.position();
        double distance = selfPos.distanceTo(targetPos);
        if (distance > board.followRange) {
            cancelPath();
            repathCooldown = 0;
            stopInputs(self);
            return;
        }
        double dx = targetPos.x - selfPos.x;
        double dz = targetPos.z - selfPos.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        board.lastKnownTargetPos = targetPos;
        if (self.isInWater()) {
            cancelPath();
            if (distance > board.followDistance + 0.05) {
                if (horizontalDistance > 0.1) {
                    faceTarget(self, dx, targetPos.y - selfPos.y, dz, horizontalDistance);
                    self.zza = 1.0F;
                } else {
                    self.zza = 0.0F;
                }
                self.xxa = 0.0F;
                self.setJumping(true);
                self.setSprinting(false);
            } else {
                stopInputs(self);
            }
            return;
        }
        boolean directSafe = HazardEvaluator.isDirectRouteSafe(self, target);
        boolean flatRoute = HazardEvaluator.isFlatRoute(self, target);
        boolean recovering = repathCooldown > 0;
        boolean directTarget = true;
        Vec3 moveTarget = targetPos;
        if (directSafe && !recovering) {
            cancelPath();
        } else if (!recovering) {
            pathActive = true;
            List<BlockPos> path = pathfinder.update(self.serverLevel(), self.blockPosition(), target.blockPosition());
            BlockPos waypoint = nextWaypoint(path, self);
            if (waypoint != null) {
                if (updateStuck(waypoint, self)) {
                    recovering = true;
                } else {
                    moveTarget = waypoint.getBottomCenter();
                    directTarget = false;
                }
            }
            if (directTarget) {
                Vec3 avoidance = HazardEvaluator.avoidance(self, 0.35);
                if (avoidance.horizontalDistanceSqr() >= 0.0001) {
                    moveTarget = self.position().add(avoidance);
                    directTarget = false;
                }
            }
        } else {
            Vec3 avoidance = HazardEvaluator.avoidance(self, 0.35);
            if (avoidance.horizontalDistanceSqr() >= 0.0001) {
                moveTarget = self.position().add(avoidance);
            }
        }
        double moveDx = moveTarget.x - selfPos.x;
        double moveDy = moveTarget.y - selfPos.y;
        double moveDz = moveTarget.z - selfPos.z;
        double moveHorizontal = Math.sqrt(moveDx * moveDx + moveDz * moveDz);
        if (distance > board.followDistance + 0.05 && moveHorizontal > 0.1) {
            faceTarget(self, moveDx, moveDy, moveDz, moveHorizontal);
            self.zza = 1.0F;
            self.xxa = 0.0F;
            preJump.tick(self, new Vec3(moveDx, 0.0, moveDz));
            // Only resume here; CompanionPlayer owns collision/hit cancellation.
            if (shouldSprint(horizontalDistance, directSafe, self.horizontalCollision, flatRoute)) {
                self.setSprinting(true);
            }
        } else {
            // In particular, do not rotate in place when a waypoint cannot be reached.
            stopInputs(self);
        }
    }

    static boolean shouldSprint(double horizontalDistance, boolean directSafe,
                                boolean horizontalCollision, boolean flatRoute) {
        return flatRoute && directSafe && !horizontalCollision && horizontalDistance > SPRINT_BEYOND;
    }

    /** Keep the follow binding tied to the owner, including after logout/login. */
    private static void rebindOwner(CompanionBlackboard board, CompanionPlayer self) {
        UUID ownerUuid = self.getOwner();
        if (ownerUuid == null || self.getServer() == null) {
            return;
        }
        ServerPlayer owner = self.getServer().getPlayerList().getPlayer(ownerUuid);
        if (owner != null) {
            board.followTarget = owner;
        } else if (board.followTarget != null && !ownerUuid.equals(board.followTarget.getUUID())) {
            board.followTarget = null;
        }
    }

    /** Returns true when fifteen ticks without approach require a fresh route. */
    private boolean updateStuck(BlockPos waypoint, CompanionPlayer self) {
        double distance = self.position().distanceTo(waypoint.getBottomCenter());
        if (!waypoint.equals(trackedWaypoint)) {
            trackedWaypoint = waypoint;
            lastWaypointDistance = distance;
            stuckTicks = 0;
            return false;
        }
        if (distance + 0.05 < lastWaypointDistance) {
            lastWaypointDistance = distance;
            stuckTicks = 0;
        } else {
            stuckTicks++;
        }
        if (stuckTicks < STUCK_TICKS) {
            return false;
        }
        cancelPath();
        repathCooldown = REPATH_COOLDOWN_TICKS;
        return true;
    }

    private void cancelPath() {
        if (pathActive) {
            pathfinder.cancel();
            pathActive = false;
        }
        trackedWaypoint = null;
        lastWaypointDistance = Double.MAX_VALUE;
        stuckTicks = 0;
    }

    private static void stopInputs(CompanionPlayer self) {
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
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
