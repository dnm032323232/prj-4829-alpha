package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Routes a failed high-target path through climbable bases and exits at a platform. */
final class FollowLadderController {
    static final double HIGHER_TARGET_DISTANCE = 1.5;
    private static final double APPROACH_REACH = 0.65;
    private static final double PLATFORM_REACH = 0.35;
    private static final int APPROACH_REFRESH_TICKS = 15;
    private final VanillaPathfinder pathfinder = new VanillaPathfinder();
    private final FollowDoorController doorController = new FollowDoorController();
    private final FollowLadderProgress progress = new FollowLadderProgress();
    private final FollowLadderSearch ladderSearch = new FollowLadderSearch();
    private final FollowLadderDescent descent = new FollowLadderDescent();
    private BlockPos ladderPos;
    private BlockPos previousLadderPos;
    private BlockPos platformPos;
    private boolean climbing;
    private boolean restart;
    private List<BlockPos> route = List.of();
    private int nodeIndex;
    private double previousNodeDistance = -1.0;
    private Vec3 approachAnchor;
    private long approachTick = Long.MIN_VALUE;

    /** Returns true while this controller owns the companion movement inputs. */
    boolean tick(CompanionBlackboard board, CompanionPlayer self, ServerPlayer target) {
        if (self.isInWater()) { reset(); return false; }
        if ((platformPos != null || climbing || ladderPos != null) && cancelOnTimeout(self)) return false;
        BlockPos groundGoal = VanillaPathfinder.resolveGroundGoal(self.serverLevel(), target);
        publishDebug(self, target);
        if (descent.isActive()) return descent.tick(self, groundGoal, ladderSearch);
        if (platformPos != null) return tickExit(self);
        if (climbing) return tickClimb(self, target);
        if (ladderPos != null) return tickApproach(self, target);
        boolean higher = isHigherTarget(self.getY(), groundGoal.getY());
        boolean lower = FollowLadderDescent.isLowerTarget(self.getY(), groundGoal.getY());
        if (lower) {
            pathfinder.calculate(self, groundGoal);
            if (pathfinder.isRouteReachable()) return false;
        }
        BlockPos attached = FollowLadderSearch.attachedLadder(self);
        if (attached != null && ladderSearch.canAttach(self, attached, previousLadderPos) && (higher || lower)) {
            if (lower) {
                return descent.start(self, attached, groundGoal.getY())
                        && descent.tick(self, groundGoal, ladderSearch);
            }
            ladderPos = attached;
            previousLadderPos = null;
            climbing = true;
            progress.reset();
            route = pathfinder.calculate(self, groundGoal);
            publishDebug(self, target);
            return tickClimb(self, target);
        }
        if (!higher && !lower) return false;
        if (!lower) {
            pathfinder.calculate(self, groundGoal);
            if (pathfinder.isRouteReachable()) return false;
        }
        long tick = self.serverLevel().getServer().getTickCount();
        BlockPos base = lower ? FollowLadderDescent.findNearest(self.serverLevel(), self.position(),
                board.followRange, attached, tick, ladderSearch) : ladderSearch.findNearestBase(
                self.serverLevel(), self.blockPosition(), self.position(), board.followRange, null, tick);
        if (base == null) return false;
        if (lower) {
            return descent.start(self, base, groundGoal.getY()) && descent.tick(self, groundGoal, ladderSearch);
        }
        ladderPos = base;
        previousLadderPos = null;
        resetApproach();
        progress.reset();
        return tickApproach(self, target);
    }

    private boolean tickApproach(CompanionPlayer self, ServerPlayer target) {
        BlockPos attached = FollowLadderSearch.attachedLadder(self);
        if (attached != null && ladderSearch.canAttach(self, attached, previousLadderPos)) {
            ladderPos = attached;
            previousLadderPos = null;
            climbing = true;
            progress.reset();
            return tickClimb(self, target);
        }
        updateApproach(self);
        publishDebug(self, target);
        advanceNode(self);
        if (nodeIndex >= route.size()) {
            Vec3 delta = ladderPos.getBottomCenter().subtract(self.position());
            if (!FollowSteering.clearLine(self, ladderPos.getBottomCenter())) {
                reset();
                return false;
            }
            FollowModule.move(self, delta, true);
            if (delta.horizontalDistance() <= APPROACH_REACH) {
                climbing = true;
                progress.reset();
                return tickClimb(self, target);
            }
            return true;
        }
        BlockPos next = route.get(nodeIndex);
        Vec3 delta = next.getBottomCenter().subtract(self.position());
        doorController.tick(self, next, delta);
        FollowModule.move(self, delta, FollowModule.shouldJump(self.getY(), next.getY(), delta.horizontalDistance()));
        return true;
    }

    private void updateApproach(CompanionPlayer self) {
        long tick = self.serverLevel().getServer().getTickCount();
        if (approachAnchor != null && self.position().distanceToSqr(approachAnchor) <= 4.0
                && tick - approachTick < APPROACH_REFRESH_TICKS) return;
        route = pathfinder.calculate(self, ladderPos);
        approachAnchor = self.position();
        approachTick = tick;
        nodeIndex = 0;
        previousNodeDistance = -1.0;
    }

    private void advanceNode(CompanionPlayer self) {
        while (nodeIndex < route.size()) {
            Vec3 toCurrent = route.get(nodeIndex).getBottomCenter().subtract(self.position());
            Vec3 toNext = nodeIndex + 1 < route.size()
                    ? route.get(nodeIndex + 1).getBottomCenter().subtract(self.position()) : Vec3.ZERO;
            double distance = toCurrent.horizontalDistance();
            if (!FollowRouteState.shouldAdvanceNode(nodeIndex, route.size(), toCurrent, toNext,
                    previousNodeDistance, FollowModule.NODE_APPROACH_DISTANCE)) {
                previousNodeDistance = distance;
                return;
            }
            nodeIndex++;
            previousNodeDistance = -1.0;
        }
    }

    private boolean tickClimb(CompanionPlayer self, ServerPlayer target) {
        BlockPos attached = FollowLadderSearch.attachedLadder(self);
        if (attached != null && ladderSearch.canAttach(self, attached, previousLadderPos)) ladderPos = attached;
        doorController.tickTrapdoorAt(self, ladderPos.above());
        doorController.tickTrapdoorAt(self, ladderPos.above(2));
        doorController.tickTrapdoorAt(self, ladderPos.above(3));
        if (!FollowLadderSearch.isClimbable(self.serverLevel(), ladderPos.above())) {
            BlockPos platform = ladderSearch.findPlatform(self, target, ladderPos);
            if (platform != null) {
                platformPos = platform;
                climbing = false;
                progress.reset();
                return tickExit(self);
            }
            long tick = self.serverLevel().getServer().getTickCount();
            BlockPos nextBase = ladderSearch.findNextBase(self.serverLevel(), ladderPos, self.position(), tick);
            if (nextBase != null) {
                previousLadderPos = ladderPos;
                ladderPos = nextBase;
                climbing = false;
                platformPos = null;
                progress.reset();
                resetApproach();
                return tickApproach(self, target);
            }
            BlockPos failed = ladderPos;
            ignoreLadder(self);
            ladderPos = null; previousLadderPos = null; platformPos = null;
            climbing = false; progress.reset();
            BlockPos groundGoal = VanillaPathfinder.resolveGroundGoal(self.serverLevel(), target);
            return descent.start(self, failed, FollowLadderDescent.safeGroundY(self.serverLevel(), failed))
                    && descent.tick(self, groundGoal, ladderSearch);
        }
        FollowModule.climb(self, ladderPos);
        return true;
    }

    private boolean tickExit(CompanionPlayer self) {
        Vec3 delta = platformPos.getBottomCenter().subtract(self.position());
        boolean opened = doorController.tick(self, platformPos, delta);
        if (!opened) doorController.tick(self, platformPos.below(), delta);
        FollowModule.move(self, delta, true);
        self.zza = 1.0F;
        self.setJumping(true);
        if (delta.horizontalDistance() <= PLATFORM_REACH && self.onGround()
                && Math.abs(self.getY() - platformPos.getY()) <= 0.65) {
            restart = true;
            ladderPos = null; previousLadderPos = null; platformPos = null;
            climbing = false; resetApproach();
            pathfinder.cancel();
            return false;
        }
        return true;
    }

    static boolean isHigherTarget(double selfY, double targetY) {
        return targetY > selfY + HIGHER_TARGET_DISTANCE;
    }

    boolean isActive() {
        return ladderPos != null || platformPos != null || climbing || descent.isActive();
    }

    boolean consumeRestart() {
        boolean value = restart;
        restart = false;
        return value;
    }

    private void resetApproach() {
        route = List.of(); nodeIndex = 0; previousNodeDistance = -1.0;
        approachAnchor = null; approachTick = Long.MIN_VALUE;
    }

    private boolean cancelOnTimeout(CompanionPlayer self) {
        long tick = self.serverLevel().getServer().getTickCount();
        if (!progress.timedOut(self.position(), tick)) return false;
        ignoreLadder(self);
        reset();
        return true;
    }

    private void ignoreLadder(CompanionPlayer self) {
        if (ladderPos != null) {
            ladderSearch.ignore(ladderPos, self.serverLevel().getServer().getTickCount());
        }
    }

    private void publishDebug(CompanionPlayer self, ServerPlayer target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target.position(), route, eye, eye.add(self.getLookAngle().scale(8.0))));
    }

    void reset() {
        progress.reset();
        descent.reset();
        pathfinder.cancel();
        ladderPos = null; previousLadderPos = null; platformPos = null;
        climbing = false; restart = false;
        resetApproach();
    }
}
