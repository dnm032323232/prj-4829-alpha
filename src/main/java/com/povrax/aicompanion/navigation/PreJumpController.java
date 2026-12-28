package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Early, collision-checked jumping for steps and bounded parkour transitions. */
public final class PreJumpController {

    private static final double MIN_LOOK_AHEAD = 0.85;
    private static final double LOOK_AHEAD_TICKS = 4.2;

    /** Sprint and jump inputs for one selected transition. */
    public record JumpDecision(boolean sprint, boolean jump) {
    }

    private record Transition(BlockPos from, BlockPos to) {
    }

    public JumpDecision tick(CompanionPlayer self, Vec3 desiredDirection) {
        // Vanilla may leave this flag set after a previous jump; never accumulate jumps.
        self.setJumping(false);
        if (!self.onGround() || self.isInWater() || desiredDirection == null) {
            return null;
        }
        Vec3 velocity = self.getDeltaMovement();
        double horizontalSpeed = Math.sqrt(velocity.horizontalDistanceSqr());
        double lookAhead = Math.max(MIN_LOOK_AHEAD, horizontalSpeed * LOOK_AHEAD_TICKS);
        Vec3 direction = velocity.horizontalDistanceSqr() > 0.0025 ? velocity : desiredDirection;
        if (direction.horizontalDistanceSqr() < 0.0001) {
            return null;
        }
        Vec3 flat = new Vec3(direction.x, 0.0, direction.z).normalize();
        BlockPos current = self.blockPosition();
        ServerLevel level = self.serverLevel();
        int[] cardinal = dominantDirection(flat);

        Transition parkour = findParkourTransition(self, level, current, cardinal);
        if (parkour != null) {
            JumpDecision decision = decide(self.position(), parkour.from(), parkour.to());
            self.setJumping(decision.jump());
            return decision;
        }

        Vec3 aheadPoint = self.position().add(flat.scale(lookAhead));
        BlockPos ahead = BlockPos.containing(aheadPoint.x, self.getY(), aheadPoint.z);
        if (ahead.equals(current)) {
            ahead = current.offset(cardinal[0], 0, cardinal[1]);
        }
        if (!level.isLoaded(ahead)) {
            return null;
        }
        BlockState step = level.getBlockState(ahead);
        if (step.isAir() || step.getCollisionShape(level, ahead).isEmpty() || HazardEvaluator.isHazard(step)
                || !isAir(level, ahead.above()) || !isAir(level, ahead.above(2))) {
            return null;
        }
        AABB landing = self.getBoundingBox().move(ahead.getX() + 0.5 - self.getX(), 1.0,
                ahead.getZ() + 0.5 - self.getZ());
        if (level.noCollision(self, landing) && !HazardEvaluator.intersectsHazard(level, landing, 0.0)) {
            self.setJumping(true);
            return decide(self.position(), current, ahead.above());
        }
        return null;
    }

    /** Converts a selected block transition into the requested input policy. */
    static JumpDecision decide(Vec3 position, BlockPos from, BlockPos to) {
        if (KinodynamicMovementGraph.isParkourAscent(from, to)) {
            // Ascent is immediate: do not spend ticks building sprint speed first.
            return new JumpDecision(false, true);
        }
        if (KinodynamicMovementGraph.isFlatThreeBlockJump(from, to)) {
            double centerDistance = Math.hypot(position.x - (from.getX() + 0.5),
                    position.z - (from.getZ() + 0.5));
            return new JumpDecision(centerDistance >= KinodynamicMovementGraph.FLAT_JUMP_THRESHOLD, true);
        }
        return new JumpDecision(true, true);
    }

    private static Transition findParkourTransition(CompanionPlayer self, ServerLevel level,
                                                     BlockPos from, int[] direction) {
        for (int distance = KinodynamicMovementGraph.MAX_PARKOUR_DISTANCE;
             distance >= KinodynamicMovementGraph.PARKOUR_DISTANCE; distance--) {
            for (int dy = 0; dy <= 1; dy++) {
                BlockPos to = from.offset(direction[0] * distance, dy, direction[1] * distance);
                if (dy == 0 && distance != KinodynamicMovementGraph.MAX_PARKOUR_DISTANCE) {
                    continue;
                }
                if (!transitionNeeded(level, from, to, direction) || !pathClear(level, from, to, direction)
                        || !landingClear(level, to, direction)) {
                    continue;
                }
                AABB landing = self.getBoundingBox().move(to.getX() + 0.5 - self.getX(),
                        to.getY() - self.getY(), to.getZ() + 0.5 - self.getZ());
                if (level.noCollision(self, landing)
                        && !HazardEvaluator.intersectsHazard(level, landing, 0.0)) {
                    return new Transition(from, to);
                }
            }
        }
        return null;
    }

    private static boolean transitionNeeded(ServerLevel level, BlockPos from, BlockPos to,
                                            int[] direction) {
        if (to.getY() > from.getY()) {
            return true;
        }
        int distance = Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ());
        for (int step = 1; step < distance; step++) {
            BlockPos middle = from.offset(direction[0] * step, 0, direction[1] * step);
            if (!hasLevelSupport(level, middle)) {
                return true;
            }
        }
        return false;
    }

    private static boolean pathClear(ServerLevel level, BlockPos from, BlockPos to,
                                     int[] direction) {
        int distance = Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ());
        for (int step = 1; step < distance; step++) {
            BlockPos middle = from.offset(direction[0] * step, 0, direction[1] * step);
            if (!isAir(level, middle) || !isAir(level, middle.above())) {
                return false;
            }
        }
        return true;
    }

    private static boolean landingClear(ServerLevel level, BlockPos destination, int[] direction) {
        BlockPos beyond = destination.offset(direction[0], 0, direction[1]);
        return isAir(level, destination) && isAir(level, destination.above())
                && isAir(level, beyond) && isAir(level, beyond.above())
                && hasLevelSupport(level, destination);
    }

    private static boolean hasLevelSupport(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        if (!level.isLoaded(below)) {
            return false;
        }
        BlockState state = level.getBlockState(below);
        return !state.isAir() && !HazardEvaluator.isHazard(state)
                && !state.getCollisionShape(level, below).isEmpty();
    }

    private static int[] dominantDirection(Vec3 direction) {
        if (Math.abs(direction.x) >= Math.abs(direction.z)) {
            return new int[]{direction.x >= 0.0 ? 1 : -1, 0};
        }
        return new int[]{0, direction.z >= 0.0 ? 1 : -1};
    }

    private static boolean isAir(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir();
    }
}
