package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
/** Owns follow routing and every companion movement input. */
public class FollowModule implements CompanionModule {
    static final double NODE_APPROACH_DISTANCE = 0.75;
    static final double PRE_JUMP_DISTANCE = 1.25;
    static final int STUCK_THRESHOLD_TICKS = 20;
    static final int RECOVERY_DURATION_TICKS = 20;
    private static final double SPRINT_BEYOND = 4.5;
    private static final double STUCK_DISTANCE_SQR = 0.04;
    private static final double VELOCITY_DAMPING = 0.2;
    private final VanillaPathfinder pathfinder = new VanillaPathfinder();
    private final AirControlController airControl = new AirControlController();
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;
    private boolean holding;
    private Vec3 stuckAnchor;
    private int stuckTicks;
    private int recoveryTicks;
    @Override public int priority() { return 10; }
    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        rebindOwner(board, self);
        if (board.isKnockbackActive()) {
            resetRoute();
            airControl.cancel(board);
            clearInputs(self);
            return;
        }
        ServerPlayer target = board.followTarget;
        if (!canFollow(board, self, target)) {
            cancel(self);
            return;
        }
        if (airControl.tick(board, self)) {
            applyAirControl(self, board);
            return;
        }
        Vec3 targetPos = target.position();
        double distance = self.position().distanceTo(targetPos);
        if (distance > board.followRange) {
            cancel(self);
            return;
        }
        board.lastKnownTargetPos = targetPos;
        if (FollowTraversal.shouldClimb(self, target)) {
            resetRoute();
            face(self, targetPos.subtract(self.position()));
            walk(self, true, false);
            return;
        }
        if (updateProximity(self, targetPos)) {
            return;
        }
        if (FollowTraversal.tryStartElytra(self, target, distance)) {
            resetRoute();
            face(self, targetPos.subtract(self.position()));
            clearInputs(self);
            return;
        }
        if (self.isInWater()) {
            tickWater(board, self, target, targetPos);
            return;
        }
        tickRoute(board, self, target);
    }
    private void tickRoute(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target) {
        List<BlockPos> updated = pathfinder.update(self, target);
        if (!updated.equals(route)) {
            route = updated;
            nodeIndex = 0;
            previousNodeDistance = -1.0;
            resetStuck();
        }
        advanceNode(self);
        if (nodeIndex >= route.size()) {
            clearInputs(self);
            resetStuck();
            return;
        }
        BlockPos next = route.get(nodeIndex);
        Vec3 delta = next.getBottomCenter().subtract(self.position());
        double horizontal = Math.hypot(delta.x, delta.z);
        face(self, separated(self, delta));
        boolean jump = shouldJump(self.getY(), next.getY(), horizontal);
        if (recoveryTicks > 0) {
            recover(self, delta, jump);
            return;
        }
        if (horizontal <= 0.1) {
            clearInputs(self);
            resetStuck();
            return;
        }
        if (jump && !board.airLocked) {
            airControl.lock(board, new Vec3(delta.x, 0.0, delta.z));
        }
        double targetHorizontal = Math.hypot(target.getX() - self.getX(), target.getZ() - self.getZ());
        boolean sprint = shouldSprint(targetHorizontal, self.onGround(), self.isInWater(),
                self.horizontalCollision, next.getY() - self.getY());
        walk(self, jump, sprint);
        updateStuck(self);
    }
    private void tickWater(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target,
                           Vec3 targetPos) {
        resetRoute();
        boolean waterExit = FollowTraversal.canWaterExit(self, target);
        boolean moving = waterExit || self.position().distanceTo(targetPos) > board.followDistance + 0.05;
        if (moving) {
            Vec3 direction = waterExit ? targetPos.subtract(self.position())
                    : FollowTraversal.waterTurnDirection(self, targetPos);
            face(self, direction);
            if (!waterExit) {
                self.setXRot(FollowTraversal.stabilizeWaterPitch(self, self.getXRot()));
            }
            walk(self, false, false);
        } else {
            clearInputs(self);
        }
        boolean surface = FollowTraversal.shouldSurface(self, waterExit);
        self.setJumping(surface);
        if (surface) {
            self.zza = 1.0F;
        }
    }
    private boolean updateProximity(CompanionPlayer self, Vec3 targetPos) {
        if (self.isInWater() || self.isFallFlying()) {
            holding = false;
            return false;
        }
        double horizontal = Math.hypot(targetPos.x - self.getX(), targetPos.z - self.getZ());
        holding = FollowProximityController.nextHold(holding, horizontal, targetPos.y - self.getY());
        if (!holding) {
            return false;
        }
        resetRoute();
        clearInputs(self);
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(velocity.x * VELOCITY_DAMPING, velocity.y,
                velocity.z * VELOCITY_DAMPING));
        FollowRotation.faceTargetSoft(self, targetPos.x - self.getX(), targetPos.z - self.getZ());
        return true;
    }
    private void advanceNode(CompanionPlayer self) {
        while (nodeIndex < route.size()) {
            double distance = horizontalDistance(self.position(), route.get(nodeIndex).getBottomCenter());
            if (!shouldAdvance(previousNodeDistance, distance)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }
    private void updateStuck(CompanionPlayer self) {
        Vec3 position = self.position();
        if (stuckAnchor == null || position.distanceToSqr(stuckAnchor) >= STUCK_DISTANCE_SQR) {
            stuckAnchor = position;
            stuckTicks = 0;
            return;
        }
        if (++stuckTicks >= STUCK_THRESHOLD_TICKS) {
            recoveryTicks = RECOVERY_DURATION_TICKS;
            stuckTicks = 0;
        }
    }
    private void recover(CompanionPlayer self, Vec3 delta, boolean jump) {
        face(self, delta);
        self.zza = 1.0F;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setJumping(jump);
        self.setSprinting(false);
        if (--recoveryTicks <= 0) {
            resetRoute();
            resetStuck();
        }
    }
    private void resetRoute() {
        pathfinder.cancel(); route = List.of(); nodeIndex = 0; previousNodeDistance = -1.0; recoveryTicks = 0; resetStuck();
    }
    private void resetStuck() { stuckAnchor = null; stuckTicks = 0; }
    private void cancel(CompanionPlayer self) { resetRoute(); holding = false; airControl.cancel(self.getBlackboard()); clearInputs(self); }
    /** The only input writer shared with lifecycle and knockback code. */
    public static void clearInputs(CompanionPlayer self) {
        self.zza = 0.0F; self.xxa = 0.0F; self.yya = 0.0F; self.setJumping(false); self.setSprinting(false);
    }
    public static void yieldInputs(CompanionPlayer self) { self.zza = 0.0F; self.xxa = 0.0F; }
    public static void afterTravel(CompanionPlayer self, boolean jumping, boolean knockback) { if (self.horizontalCollision && (knockback || !jumping)) self.setSprinting(false); }
    private static void walk(CompanionPlayer self, boolean jump, boolean sprint) {
        self.zza = 1.0F; self.xxa = 0.0F; self.yya = 0.0F; self.setJumping(jump); self.setSprinting(sprint);
    }
    private static void applyAirControl(CompanionPlayer self, CompanionBlackboard board) {
        self.setYRot(board.airLockedYaw); self.zza = 1.0F; self.xxa = 0.0F; self.yya = 0.0F; self.setJumping(false); self.setSprinting(false);
    }
    private static Vec3 separated(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) return direction;
        List<Vec3> neighbours = new ArrayList<>();
        for (CompanionPlayer other : CompanionManager.INSTANCE.all()) {
            if (other != self && other.isAlive() && !other.isRemoved() && other.serverLevel() == self.serverLevel()) neighbours.add(other.position());
        }
        Vec3 separation = BoidsSeparation.separation(self.position(), neighbours);
        Vec3 combined = direction.add(separation.scale(0.35));
        return separation == Vec3.ZERO || combined.horizontalDistanceSqr() < 1.0E-6 ? direction : combined.normalize();
    }
    private static void face(CompanionPlayer self, Vec3 delta) {
        double horizontal = Math.hypot(delta.x, delta.z);
        if (horizontal > 0.1) FollowRotation.faceTarget(self, delta.x, delta.y, delta.z, horizontal);
    }
    private static double horizontalDistance(Vec3 from, Vec3 to) { return Math.hypot(to.x - from.x, to.z - from.z); }
    static boolean shouldAdvance(double previous, double current) {
        if (current <= NODE_APPROACH_DISTANCE && (previous < 0.0 || current <= previous)) {
            return true;
        }
        return previous >= 0.0 && previous <= NODE_APPROACH_DISTANCE && current > previous;
    }
    static boolean shouldJump(double selfY, double nextY, double horizontalDistance) { return nextY > selfY + 0.1 && horizontalDistance <= PRE_JUMP_DISTANCE; }
    static boolean shouldSprint(double horizontalDistance, boolean onGround, boolean inWater,
                                boolean horizontalCollision, double verticalDifference) {
        return horizontalDistance > SPRINT_BEYOND && onGround && !inWater && !horizontalCollision
                && Math.abs(verticalDifference) <= 0.1;
    }
    private static boolean canFollow(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target) {
        return board.isFollowing() && target != null && target.isAlive() && !target.isRemoved() && !target.hasDisconnected()
                && target.serverLevel() == self.serverLevel();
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
}
