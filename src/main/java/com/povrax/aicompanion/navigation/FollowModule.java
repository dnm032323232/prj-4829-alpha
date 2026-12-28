package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Follow with hybrid Theta-star/flow navigation, Pure Pursuit and swarm separation. */
public class FollowModule implements CompanionModule {
    private static final float TURN_LIMIT = 45f;
    private static final double SPRINT_BEYOND = 4.0;
    private static final boolean SPRINT = true;
    private static final boolean JUMP = true;
    private static final int CACHE_REFRESH_TICKS = 20;
    private final PreJumpController preJump = new PreJumpController();
    private final ThetaStarPathfinder pathfinder = new ThetaStarPathfinder();
    private final PurePursuitSteering steering = new PurePursuitSteering();
    private final SwarmFlowField swarm = new SwarmFlowField();
    private VoxelWorldCache cache;
    private SwarmFlowField.FlowField flow;
    private int cacheCooldown;
    private int flowCooldown;
    private int debugTick;
    private boolean pathActive;
    private boolean directRouteWasSafe = true;
    private List<BlockPos> debugPath = List.of();

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        rebindOwner(board, self);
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
        double distance = selfPos.distanceTo(targetPos);
        if (distance > board.followRange) {
            cancelPath();
            stopInputs(self);
            return;
        }
        double dx = targetPos.x - selfPos.x;
        double dz = targetPos.z - selfPos.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        board.lastKnownTargetPos = targetPos;
        publishDebug(self, target);
        if (FollowTraversal.tryStartElytra(self, target, distance)) {
            cancelPath();
            faceTarget(self, dx, targetPos.y - selfPos.y, dz, horizontalDistance);
            return;
        }
        if (self.isInWater()) {
            cancelPath();
            if (distance > board.followDistance + 0.05) {
                Vec3 waterDirection = FollowTraversal.waterTurnDirection(self, targetPos);
                faceTarget(self, waterDirection.x, waterDirection.y, waterDirection.z, waterDirection.horizontalDistance());
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
                self.zza = 1.0F;
                self.xxa = 0.0F;
                self.setJumping(JUMP);
                self.setSprinting(SPRINT);
            } else {
                stopInputs(self);
            }
            return;
        }
        boolean directSafe = HazardEvaluator.isDirectRouteSafe(self, target);
        boolean flatRoute = HazardEvaluator.isFlatRoute(self, target);
        Vec3 moveTarget = directSafe ? targetPos : selfPos;
        if (directSafe) {
            cancelPath();
        } else {
            if (shouldInvalidateDirectRoute(directRouteWasSafe, directSafe)) {
                cancelPath();
            }
            directRouteWasSafe = false;
            Vec3 direction = hybridDirection(self, target);
            if (direction.horizontalDistanceSqr() > 1.0E-6) {
                pathActive = true;
                moveTarget = selfPos.add(direction);
            } else {
                Vec3 avoidance = HazardEvaluator.avoidance(self, 0.35);
                if (avoidance.horizontalDistanceSqr() >= 0.0001) {
                    moveTarget = selfPos.add(avoidance);
                }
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
            PreJumpController.JumpDecision jumpDecision = preJump.tick(self,
                    new Vec3(moveDx, 0.0, moveDz));
            if (jumpDecision != null) {
                self.setSprinting(jumpDecision.sprint());
            } else if (shouldSprint(horizontalDistance, directSafe, self.horizontalCollision, flatRoute)) {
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

    static boolean shouldInvalidateDirectRoute(boolean wasSafe, boolean isSafe) {
        return wasSafe && !isSafe;
    }
    private Vec3 hybridDirection(CompanionPlayer self, ServerPlayer target) {
        if (cacheCooldown-- <= 0 || cache == null) {
            cache = VoxelWorldCache.capture(self.serverLevel(), self.blockPosition(), 18, 8, 18);
            cacheCooldown = CACHE_REFRESH_TICKS;
            flow = null;
            flowCooldown = 0;
        }
        long tick = self.serverLevel().getServer().getTickCount();
        List<BlockPos> path = pathfinder.update(cache, self.blockPosition(), target.blockPosition(), tick);
        debugPath = path;
        pathActive = true;
        Vec3 direction = steering.steer(self.position(), path, this::whiskerBlocked);
        if (direction.horizontalDistanceSqr() < 1.0E-6 && flowCooldown-- <= 0) {
            flow = swarm.build(cache, target.blockPosition());
            flowCooldown = CACHE_REFRESH_TICKS;
        }
        if (direction.horizontalDistanceSqr() < 1.0E-6 && flow != null) {
            direction = flow.direction(self.blockPosition());
        }
        return addSeparation(self, direction);
    }

    private void publishDebug(CompanionPlayer self, ServerPlayer target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target.position(), debugPath, eye, eye.add(self.getLookAngle().scale(8.0))));
        if (debugTick++ % 20 == 0) {
            CompanionDebugEvents.log("FollowModule", "route=" + debugPath.size()
                    + " pathActive=" + pathActive);
        }
    }

    private boolean whiskerBlocked(Vec3 origin, Vec3 direction, double distance) {
        if (cache == null) {
            return true;
        }
        BlockPos pos = BlockPos.containing(origin.add(direction.scale(distance)));
        return !cache.isOpen(pos) || !cache.isOpen(pos.above());
    }

    private Vec3 addSeparation(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            return direction;
        }
        List<Vec3> neighbours = new ArrayList<>();
        for (CompanionPlayer other : CompanionManager.INSTANCE.all()) {
            if (other != self && other.isAlive() && !other.isRemoved()
                    && other.serverLevel() == self.serverLevel()) {
                neighbours.add(other.position());
            }
        }
        Vec3 separation = BoidsSeparation.separation(self.position(), neighbours);
        if (separation == Vec3.ZERO) {
            return direction;
        }
        Vec3 combined = direction.add(separation.scale(0.35));
        return combined.horizontalDistanceSqr() < 1.0E-6 ? direction : combined.normalize();
    }

    private void cancelPath() {
        if (pathActive) {
            pathfinder.cancel();
            steering.reset();
            pathActive = false;
        }
        preJump.cancel();
        flow = null;
        debugPath = List.of();
        cache = null;
        cacheCooldown = 0;
        flowCooldown = 0;
        directRouteWasSafe = true;
    }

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

    private void stopInputs(CompanionPlayer self) {
        preJump.cancel();
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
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
