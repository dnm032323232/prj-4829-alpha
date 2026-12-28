package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.List;
/** Routes a failed high-target path through the nearest climbable base and exits at its platform. */
final class FollowLadderController {
    static final double HIGHER_TARGET_DISTANCE = 1.5;
    private static final double APPROACH_REACH = 0.65;
    private static final double PLATFORM_REACH = 0.35;
    private static final int APPROACH_REFRESH_TICKS = 15;
    private final VanillaPathfinder pathfinder = new VanillaPathfinder();
    private final FollowDoorController doorController = new FollowDoorController();
    private final FollowLadderProgress progress = new FollowLadderProgress();
    private BlockPos ladderPos;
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
        if (platformPos != null) return tickExit(self);
        if (climbing) return tickClimb(self, target);
        if (ladderPos != null) return tickApproach(self, target);
        BlockPos attached = attachedLadder(self);
        if (attached != null && isHigherTarget(self.getY(), groundGoal.getY())) {
            ladderPos = attached; climbing = true; progress.reset();
            return tickClimb(self, target);
        }
        if (!isHigherTarget(self.getY(), groundGoal.getY())) return false;
        pathfinder.calculate(self, groundGoal);
        if (pathfinder.isRouteReachable()) return false;
        BlockPos base = findNearestBase(self, board.followRange);
        if (base == null) return false;
        ladderPos = base; resetApproach(); progress.reset();
        return tickApproach(self, target);
    }
    private boolean tickApproach(CompanionPlayer self, ServerPlayer target) {
        BlockPos attached = attachedLadder(self);
        if (attached != null) {
            ladderPos = attached;
            climbing = true;
            progress.reset();
            return tickClimb(self, target);
        }
        updateApproach(self);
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
                && tick - approachTick < APPROACH_REFRESH_TICKS) {
            return;
        }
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
        BlockPos attached = attachedLadder(self);
        if (attached != null) ladderPos = attached;
        doorController.tickTrapdoorAt(self, ladderPos.above());
        doorController.tickTrapdoorAt(self, ladderPos.above(2));
        if (!isClimbable(self.serverLevel(), ladderPos.above())) {
            BlockPos platform = findPlatform(self, target);
            if (platform == null) {
                reset();
                return false;
            }
            platformPos = platform;
            climbing = false;
            progress.reset();
            return tickExit(self);
        }
        FollowModule.climb(self, ladderPos);
        return true;
    }
    private boolean tickExit(CompanionPlayer self) {
        Vec3 delta = platformPos.getBottomCenter().subtract(self.position());
        boolean opened = doorController.tick(self, platformPos, delta);
        if (!opened) {
            doorController.tick(self, platformPos.below(), delta);
        }
        FollowModule.move(self, delta, true);
        if (delta.horizontalDistance() <= PLATFORM_REACH && self.onGround()
                && Math.abs(self.getY() - platformPos.getY()) <= 0.65) {
            restart = true;
            ladderPos = null;
            platformPos = null;
            climbing = false;
            resetApproach();
            pathfinder.cancel();
            return false;
        }
        return true;
    }
    private BlockPos findPlatform(CompanionPlayer self, ServerPlayer target) {
        BlockPos top = ladderPos.above();
        Direction preferred = preferredDirection(self, target);
        BlockPos candidate = top.relative(preferred);
        if (isPlatform(self, candidate)) {
            return candidate;
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            candidate = top.relative(direction);
            if (direction != preferred && isPlatform(self, candidate)) {
                return candidate;
            }
        }
        return isPlatform(self, top) ? top : null;
    }
    private Direction preferredDirection(CompanionPlayer self, ServerPlayer target) {
        BlockState state = self.serverLevel().getBlockState(ladderPos);
        if (state.getBlock() instanceof LadderBlock) {
            return state.getValue(LadderBlock.FACING);
        }
        Vec3 delta = target.position().subtract(self.position());
        if (Math.abs(delta.x) >= Math.abs(delta.z)) {
            return delta.x >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return delta.z >= 0.0 ? Direction.SOUTH : Direction.NORTH;
    }
    private static boolean isPlatform(CompanionPlayer self, BlockPos pos) {
        ServerLevel level = self.serverLevel();
        BlockPos below = pos.below();
        if (!level.isLoaded(pos) || !level.isLoaded(below)) {
            return false;
        }
        BlockState support = level.getBlockState(below);
        if (support.is(BlockTags.CLIMBABLE) || support.getCollisionShape(level, below).isEmpty()) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        Vec3 center = pos.getBottomCenter();
        AABB box = self.getBoundingBox().move(center.x - self.getX(), center.y - self.getY(), center.z - self.getZ());
        boolean openableTrapdoor = isOpenableTrapdoor(state) || isOpenableTrapdoor(support);
        return openableTrapdoor || level.noCollision(self, box);
    }
    private static boolean isOpenableTrapdoor(BlockState state) {
        return state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN)
                && !state.is(Blocks.IRON_TRAPDOOR);
    }
    private static BlockPos findNearestBase(CompanionPlayer self, double followRange) {
        ServerLevel level = self.serverLevel();
        int radius = (int) Math.ceil(Math.max(0.0, followRange));
        BlockPos origin = self.blockPosition();
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        double rangeSqr = followRange * followRange;
        for (BlockPos pos : BlockPos.betweenClosed(origin.offset(-radius, -radius, -radius),
                origin.offset(radius, radius, radius))) {
            if (!isClimbable(level, pos) || isClimbable(level, pos.below())) {
                continue;
            }
            double distance = self.position().distanceToSqr(pos.getCenter());
            if (distance <= rangeSqr && (nearest == null || distance < best)) {
                nearest = pos.immutable();
                best = distance;
            }
        }
        return nearest;
    }
    private static BlockPos attachedLadder(CompanionPlayer self) {
        if (!self.onClimbable()) {
            return null;
        }
        return self.getLastClimbablePos().orElse(self.blockPosition()).immutable();
    }
    private static boolean isClimbable(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).is(BlockTags.CLIMBABLE);
    }
    static boolean isHigherTarget(double selfY, double targetY) {
        return targetY > selfY + HIGHER_TARGET_DISTANCE;
    }
    boolean isActive() { return ladderPos != null || platformPos != null || climbing; }
    boolean consumeRestart() { boolean value = restart; restart = false; return value; }
    private void resetApproach() {
        route = List.of(); nodeIndex = 0; previousNodeDistance = -1.0; approachAnchor = null; approachTick = Long.MIN_VALUE;
    }
    private boolean cancelOnTimeout(CompanionPlayer self) {
        long tick = self.serverLevel().getServer().getTickCount();
        if (!progress.timedOut(self.position(), tick)) {
            return false;
        }
        reset();
        return true;
    }
    void reset() {
        progress.reset();
        pathfinder.cancel();
        ladderPos = null;
        platformPos = null;
        climbing = false;
        restart = false;
        resetApproach();
    }
}
