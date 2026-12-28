package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Follow with hybrid Theta-star/flow navigation, Pure Pursuit and swarm separation. */
public class FollowModule implements CompanionModule {
    private static final double SPRINT_BEYOND = 4.0;
    private static final boolean JUMP = true;
    private final PreJumpController preJump = new PreJumpController();
    private final FollowPathController paths = new FollowPathController();
    private final FollowProximityController proximity = new FollowProximityController();
    private boolean directRouteWasSafe = true;

    @Override
    public int priority() {
        return 10;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        rebindOwner(board, self);
        if (board.isKnockbackActive()) {
            proximity.reset();
            if (!paths.isExecuting() || !board.airLocked) {
                preJump.cancel(board);
            }
            return;
        }
        ServerPlayer target = board.followTarget;
        if (!board.isFollowing() || !target.isAlive() || target.isRemoved()
                || target.hasDisconnected() || target.serverLevel() != self.serverLevel()) {
            cancelPath(board, self);
            stopInputs(self);
            return;
        }
        Vec3 targetPos = target.position();
        Vec3 selfPos = self.position();
        double distance = selfPos.distanceTo(targetPos);
        if (distance > board.followRange) {
            cancelPath(board, self);
            stopInputs(self);
            return;
        }
        double dx = targetPos.x - selfPos.x;
        double dz = targetPos.z - selfPos.z;
        double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
        board.lastKnownTargetPos = targetPos;
        if (preJump.isAirLocked(board)) {
            preJump.tick(self, null);
            if (preJump.isAirLocked(board)) {
                return;
            }
        }
        if (FollowTraversal.shouldClimb(self, target)) {
            cancelPath(board, self);
            if (horizontalDistance > 0.1) {
                FollowRotation.faceTarget(self, dx, targetPos.y - selfPos.y, dz, horizontalDistance);
            }
            self.zza = 1.0F;
            self.xxa = 0.0F;
            self.setJumping(JUMP);
            self.setSprinting(false);
            return;
        }
        if (proximity.tick(self, targetPos)) {
            paths.cancel(self);
            stopInputs(self);
            return;
        }
        if (FollowTraversal.tryStartElytra(self, target, distance)) {
            cancelPath(board, self);
            FollowRotation.faceTarget(self, dx, targetPos.y - selfPos.y, dz, horizontalDistance);
            return;
        }
        if (self.isInWater()) {
            cancelPath(board, self);
            boolean waterExit = FollowTraversal.canWaterExit(self, target);
            if (waterExit) {
                FollowRotation.faceTarget(self, dx, targetPos.y - selfPos.y, dz, horizontalDistance);
                self.zza = 1.0F;
                self.xxa = 0.0F;
                self.setJumping(JUMP);
                self.setSprinting(false);
            } else if (distance > board.followDistance + 0.05) {
                Vec3 waterDirection = FollowTraversal.waterTurnDirection(self, targetPos);
                FollowRotation.faceTarget(self, waterDirection.x, waterDirection.y, waterDirection.z,
                        waterDirection.horizontalDistance());
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
                self.zza = 1.0F;
                self.xxa = 0.0F;
                self.setJumping(false);
                self.setSprinting(false);
            } else {
                stopInputs(self);
            }
            if (FollowTraversal.shouldSurface(self, waterExit)) {
                self.zza = 1.0F;
                self.setJumping(true);
            } else {
                self.setJumping(false);
            }
            return;
        }
        boolean directSafe = HazardEvaluator.isDirectRouteSafe(self, target);
        boolean flatRoute = HazardEvaluator.isFlatRoute(self, target);
        Vec3 moveTarget = directSafe ? targetPos : selfPos;
        if (directSafe) {
            cancelPath(board, self);
            if (paths.isExecuting()) {
                paths.update(self, target);
                return;
            }
        } else {
            if (shouldInvalidateDirectRoute(directRouteWasSafe, directSafe)) {
                cancelPath(board, self);
            }
            directRouteWasSafe = false;
            Vec3 direction = hybridDirection(self, target);
            if (paths.isExecuting()) {
                return;
            }
            if (paths.ownsRoute()) {
                stopInputs(self);
                return;
            }
            if (direction.horizontalDistanceSqr() > 1.0E-6) {
                moveTarget = selfPos.add(direction);
            } else {
                Vec3 avoidance = HazardEvaluator.avoidance(self, 0.35);
                if (avoidance.horizontalDistanceSqr() >= 0.0001) {
                    moveTarget = selfPos.add(avoidance);
                }
            }
        }
        if (!paths.hasRoute() && hasBlockedRoute(self, target)) {
            stopInputs(self);
            return;
        }
        double moveDx = moveTarget.x - selfPos.x;
        double moveDy = moveTarget.y - selfPos.y;
        double moveDz = moveTarget.z - selfPos.z;
        double moveHorizontal = Math.sqrt(moveDx * moveDx + moveDz * moveDz);
        if (distance > board.followDistance + 0.05 && moveHorizontal > 0.1) {
            FollowRotation.faceTarget(self, moveDx, moveDy, moveDz, moveHorizontal);
            self.zza = 1.0F;
            self.xxa = 0.0F;
            PreJumpController.JumpDecision jumpDecision = preJump.tick(self,
                    new Vec3(moveDx, 0.0, moveDz));
            if (jumpDecision != null) {
                self.setSprinting(jumpDecision.sprint());
            } else if (shouldSprint(horizontalDistance, directSafe, self.horizontalCollision, flatRoute)) {
                self.setSprinting(true);
            }
            BlockPos nextNode = paths.nextPathNode(self.position());
            if (nextNode != null && nextNode.getY() > self.getBlockY()) {
                self.setJumping(true);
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
        return addSeparation(self, paths.update(self, target));
    }

    private static boolean hasBlockedRoute(CompanionPlayer self, ServerPlayer target) {
        BlockHitResult hit = self.serverLevel().clip(new ClipContext(self.getEyePosition(),
                target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
        return hit.getType() != HitResult.Type.MISS;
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

    private void cancelPath(CompanionBlackboard board, CompanionPlayer self) {
        paths.cancel(self);
        proximity.reset();
        if (!paths.isExecuting()) {
            preJump.cancel(board);
        }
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
        if (paths.isExecuting() && self.getBlackboard().airLocked) {
            return;
        }
        if (!paths.isExecuting()) {
            preJump.cancel(self.getBlackboard());
        }
        self.zza = 0.0F;
        self.xxa = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
    }
}
