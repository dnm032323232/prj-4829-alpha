package com.povrax.aicompanion.navigation.parkour;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.AirControlController;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;
import java.util.List;
/** Executes one validated route edge without letting periodic path refreshes interrupt it. */
public final class ParkourController {
    public static final int TIMEOUT_TICKS = 25;
    public static final int RUN_UP_PHASE_LIMIT = 12;
    public static final double BACKSTEP_DISTANCE = 0.6;
    public static final double NARROW_RADIUS = 0.35;
    public static final double CENTERING_RADIUS = 1.0;
    public static final double LANDING_DAMPING = 0.20;
    private static final double LANDING_RADIUS = 0.75;
    private final AirControlController airControl = new AirControlController();
    private ParkourEdge edge;
    private int phase;
    private boolean runUpPrepared;
    private int airTicks;
    private int timeoutTicks;
    private boolean backstepPending;
    private boolean jumpSent;
    private int rearmDelay;
    public boolean tick(CompanionBlackboard board, CompanionPlayer self, List<BlockPos> route, int nodeIndex) {
        return tick(board, self, route, nodeIndex, false);
    }
    /** Returns true while this controller owns the companion inputs for the tick. */
    public boolean tick(CompanionBlackboard board, CompanionPlayer self, List<BlockPos> route,
                        int nodeIndex, boolean floatAllowed) {
        if (rearmDelay > 0) {
            rearmDelay--;
            return false;
        }
        if (!board.aiParkourActive && edge != null) {
            cancel(board);
            return false;
        }
        if (edge == null) {
            edge = findCandidate(self, route, nodeIndex, floatAllowed);
            if (edge == null) {
                if (board.aiParkourActive) cancel(board);
                return false;
            }
            board.aiParkourActive = true;
            phase = 1;
            runUpPrepared = false;
            backstepPending = edge.needsBackstep();
            airTicks = 0;
            timeoutTicks = 0;
            jumpSent = false;
        }
        if (!board.aiParkourActive) {
            clearState(board);
            return false;
        }
        if (board.isKnockbackActive() || inWater(self)) {
            cancel(board);
            FollowModule.clearInputs(self);
            return true;
        }
        if (++timeoutTicks > TIMEOUT_TICKS) {
            abort(board, self);
            return true;
        }
        if (phase >= 2 && self.onGround() && airTicks > 0) {
            if (nearLanding(self.position(), edge.landingCenter(), edge.landingTopY(),
                    edge.diagonal() || edge.narrowLanding())) {
                land(board, self);
                return true;
            }
            if (airTicks > 1) {
                abort(board, self);
                return true;
            }
        }
        if (phase == 1 || phase == 3) tickRunUp(board, self);
        else tickAir(board, self);
        return true;
    }
    /** Water entry always releases parkour ownership before the normal water controller runs. */
    public boolean tickWater(CompanionBlackboard board, CompanionPlayer self) {
        if ((!board.aiParkourActive && edge == null) || !inWater(self)) return false;
        cancel(board);
        FollowModule.clearInputs(self);
        return true;
    }
    public void cancel(CompanionBlackboard board) {
        airControl.cancel(board);
        rearmDelay = 0;
        clearState(board);
    }
    public boolean isActive() {
        return edge != null;
    }
    private ParkourEdge findCandidate(CompanionPlayer self, List<BlockPos> route, int nodeIndex,
                                      boolean floatAllowed) {
        if (route == null || route.isEmpty()) return null;
        int index = Math.max(0, Math.min(nodeIndex, route.size() - 1));
        BlockPos next = route.get(index);
        BlockPos previous = index > 0 ? route.get(index - 1) : self.blockPosition();
        ParkourEdge result = edge(self, previous, next, floatAllowed);
        if (result != null) return result;
        if (index + 1 < route.size()) {
            result = edge(self, next, route.get(index + 1), floatAllowed);
            if (result != null) return result;
        }
        return edge(self, self.blockPosition(), next, floatAllowed);
    }
    private ParkourEdge edge(CompanionPlayer self, BlockPos from, BlockPos to, boolean floatAllowed) {
        if (from == null || to == null || !ParkourJumpPolicy.isParkourDistance(from, to)) return null;
        ParkourEdge result = ParkourGraphEdges.findEdge(self.serverLevel(), from, to, self.onGround(), floatAllowed);
        return result != null && (result.gap() >= 1 || result.diagonal()) ? result : null;
    }
    private void tickRunUp(CompanionBlackboard board, CompanionPlayer self) {
        face(self, edge.landingCenter());
        if (phase == 1 && backstepPending) {
            if (!backstep(self)) { abort(board, self); return; }
            backstepPending = false; return;
        }
        Vec3 center = edge.from().getBottomCenter(), direction = edge.direction();
        if (phase == 1 && edge.runUpTicks() == 0) {
            if (!ParkourMovementGeometry.near(self.position(), center, ParkourMovementGeometry.POSITION_TOLERANCE)) {
                moveToward(self, center, false); return;
            }
            runUpPrepared = true;
        }
        if (phase == 1 && edge.runUpTicks() > 0 && !runUpPrepared
                && (edge.runUpTicks() < 2 || timeoutTicks < RUN_UP_PHASE_LIMIT)) {
            Vec3 target = ParkourMovementGeometry.rearRunway(center, direction, edge.runUpTicks());
            if (!ParkourMovementGeometry.near(self.position(), target, ParkourMovementGeometry.POSITION_TOLERANCE)) {
                moveToward(self, target, false); return;
            }
            runUpPrepared = true;
        }
        if (edge.runUpTicks() == 0 && runUpPrepared
                || ParkourMovementGeometry.atTakeOffEdge(self.position(), center, direction)) {
            phase = 2; airTicks = 0; jumpSent = false;
            airControl.lock(board, edge.landingCenter().subtract(self.position()));
            tickAir(board, self);
            return;
        }
        if (phase == 1 && (runUpPrepared || edge.runUpTicks() >= 2 && timeoutTicks >= RUN_UP_PHASE_LIMIT)) phase = 3;
        moveToward(self, ParkourMovementGeometry.frontEdge(center, direction), true);
    }
    private void moveToward(CompanionPlayer self, Vec3 target, boolean sprint) {
        Vec3 delta = target.subtract(self.position()), direction = edge.direction();
        double forward = delta.x * direction.x + delta.z * direction.z;
        inputs(self, forward < -0.05 ? -1.0F : 1.0F, sprint, false);
    }
    private void tickAir(CompanionBlackboard board, CompanionPlayer self) {
        boolean first = airTicks++ == 0;
        if (!airControl.isLocked(board)) airControl.lock(board, edge.landingCenter().subtract(self.position()));
        face(self, edge.landingCenter());
        Vec3 landingDelta = edge.landingCenter().subtract(self.position());
        self.setDeltaMovement(ParkourMovementGeometry.dampLateral(self.getDeltaMovement(), landingDelta,
                ParkourMovementGeometry.LATERAL_DAMPING));
        double distance = landingDelta.horizontalDistance();
        boolean centered = shouldCenter(edge.diagonal(), edge.narrowLanding(), distance);
        inputs(self, centered || shouldBrake(edge.narrowLanding(), distance) ? 0.0F : 1.0F,
                !centered, first && !jumpSent);
        jumpSent = true;
    }
    private boolean backstep(CompanionPlayer self) {
        Vec3 target = backstepTarget(self.position(), edge.direction());
        BlockPos pos = BlockPos.containing(target.x, self.getY(), target.z);
        if (!ParkourSafetyCheck.clearAt(self.serverLevel(), pos)
                || !ParkourSafetyCheck.clearAt(self.serverLevel(), pos.above())
                || ParkourSafetyCheck.clearAt(self.serverLevel(), pos.below())) return false;
        double top = ParkourSafetyCheck.topY(self.serverLevel(), pos.below());
        if (!Double.isFinite(top) || Math.abs(top - edge.takeOffTopY()) > 0.75) return false;
        Vec3 velocity = self.getDeltaMovement();
        self.setDeltaMovement(new Vec3(-edge.direction().x * 0.20, velocity.y, -edge.direction().z * 0.20));
        inputs(self, -1.0F, false, false);
        return true;
    }
    private void land(CompanionBlackboard board, CompanionPlayer self) {
        if (edge.diagonal() || edge.narrowLanding()) {
            self.setDeltaMovement(dampHorizontal(self.getDeltaMovement(), LANDING_DAMPING));
        }
        airControl.cancel(board);
        inputs(self, 0.0F, false, false);
        clearState(board);
        rearmDelay = 2;
    }
    private void abort(CompanionBlackboard board, CompanionPlayer self) {
        cancel(board);
        rearmDelay = 1;
        FollowModule.clearInputs(self);
    }
    private void clearState(CompanionBlackboard board) {
        edge = null;
        phase = 0;
        runUpPrepared = false;
        airTicks = 0;
        timeoutTicks = 0;
        backstepPending = false;
        jumpSent = false;
        board.aiParkourActive = false;
    }
    private static void face(CompanionPlayer self, Vec3 center) {
        Vec3 delta = center.subtract(self.position());
        if (delta.horizontalDistanceSqr() <= 1.0E-6) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.yHeadRot = yaw;
        self.setXRot(0.0F);
    }
    private static void inputs(CompanionPlayer self, float forward, boolean sprint, boolean jump) {
        self.zza = forward;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setSprinting(sprint);
        self.setJumping(jump);
    }
    private static boolean inWater(CompanionPlayer self) {
        return self.isInWater() || self.isEyeInFluid(FluidTags.WATER);
    }
    public static boolean shouldBrake(boolean narrowLanding, double horizontalDistance) {
        return narrowLanding && horizontalDistance <= NARROW_RADIUS;
    }
    public static boolean shouldCenter(boolean diagonal, boolean narrowLanding, double horizontalDistance) {
        return (diagonal || narrowLanding) && horizontalDistance <= CENTERING_RADIUS;
    }
    public static boolean nearLanding(Vec3 position, Vec3 center, double landingTopY) {
        return nearLanding(position, center, landingTopY, false);
    }
    public static boolean nearLanding(Vec3 position, Vec3 center, double landingTopY, boolean diagonalOrNarrow) {
        double radius = diagonalOrNarrow ? CENTERING_RADIUS : LANDING_RADIUS;
        return position.subtract(center).horizontalDistance() <= radius
                && Math.abs(position.y - landingTopY) <= 0.65;
    }
    public static boolean atTakeOffEdge(Vec3 position, Vec3 edge, Vec3 fromCenter, boolean collision) {
        Vec3 delta = edge.subtract(fromCenter);
        return ParkourMovementGeometry.atTakeOffEdge(position, fromCenter, new Vec3(delta.x, 0.0, delta.z));
    }
    public static Vec3 backstepTarget(Vec3 position, Vec3 direction) {
        return position.subtract(direction.scale(BACKSTEP_DISTANCE));
    }
    public static Vec3 dampHorizontal(Vec3 velocity, double factor) {
        return new Vec3(velocity.x * factor, velocity.y, velocity.z * factor);
    }
}
