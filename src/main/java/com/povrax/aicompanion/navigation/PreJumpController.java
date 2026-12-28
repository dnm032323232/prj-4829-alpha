package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionBlackboard;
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
    private static final SprintJumpSimulator SIMULATOR = new SprintJumpSimulator();
    private Transition pendingJump;
    private int pendingRunTicks;
    private final AirControlController airControl = new AirControlController();

    /** Sprint and jump inputs for one selected transition. */
    public record JumpDecision(boolean sprint, boolean jump) {
    }

    private record Transition(BlockPos from, BlockPos to) {
    }

    public JumpDecision tick(CompanionPlayer self, Vec3 desiredDirection) {
        CompanionBlackboard board = self.getBlackboard();
        if (airControl.isLocked(board)) {
            airControl.tick(board, self);
            return null;
        }
        // Vanilla may leave this flag set after a previous jump; never accumulate jumps.
        self.setJumping(false);
        if (!self.onGround() || self.isInWater() || desiredDirection == null) {
            cancel(board);
            return null;
        }
        Vec3 velocity = self.getDeltaMovement();
        double horizontalSpeed = Math.sqrt(velocity.horizontalDistanceSqr());
        double lookAhead = Math.max(MIN_LOOK_AHEAD, horizontalSpeed * LOOK_AHEAD_TICKS);
        Vec3 direction = velocity.horizontalDistanceSqr() > 0.0025 ? velocity : desiredDirection;
        if (direction.horizontalDistanceSqr() < 0.0001) {
            cancel(board);
            return null;
        }
        Vec3 flat = new Vec3(direction.x, 0.0, direction.z).normalize();
        BlockPos current = self.blockPosition();
        ServerLevel level = self.serverLevel();
        int[] cardinal = dominantDirection(flat);

        Transition parkour = findParkourTransition(self, level, current, cardinal);
        if (pendingJump != null) {
            if (parkour == null || !parkour.equals(pendingJump)) {
                cancel(board);
            } else if (pendingRunTicks > 1) {
                pendingRunTicks--;
                self.setSprinting(true);
                return null;
            } else {
                Transition target = pendingJump;
                cancel(board);
                JumpDecision decision = decide(self.position(), target.from(), target.to());
                self.setJumping(decision.jump());
                return lockJump(board, decision, flat);
            }
        }
        if (parkour != null) {
            SprintJumpSimulator.Result simulation = SIMULATOR.simulateJump(
                    new SprintJumpSimulator.State(self.position(), velocity, true), flat,
                    horizontalDistance(parkour.from(), parkour.to()), horizontalSpeed,
                    simulationWorld(self));
            if (!simulation.safe()) {
                return null;
            }
            pendingJump = parkour;
            pendingRunTicks = simulation.runTicks();
            self.setSprinting(true);
            return null;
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
            return lockJump(board, decide(self.position(), current, ahead.above()), flat);
        }
        return null;
    }

    public boolean isPending() {
        return pendingJump != null || pendingRunTicks > 0;
    }

    public boolean isAirLocked(CompanionBlackboard board) {
        return airControl.isLocked(board);
    }

    public void cancel(CompanionBlackboard board) {
        pendingJump = null;
        pendingRunTicks = 0;
        airControl.cancel(board);
    }

    private JumpDecision lockJump(CompanionBlackboard board, JumpDecision decision, Vec3 direction) {
        if (decision.jump()) {
            airControl.lock(board, direction);
        }
        return decision;
    }

    private static SprintJumpSimulator.World simulationWorld(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        return new SprintJumpSimulator.World() {
            @Override
            public boolean blocked(Vec3 feet) {
                double halfWidth = self.getBbWidth() * 0.5;
                AABB box = new AABB(feet.x - halfWidth, feet.y, feet.z - halfWidth,
                        feet.x + halfWidth, feet.y + self.getBbHeight(), feet.z + halfWidth);
                return !level.noCollision(self, box) || HazardEvaluator.intersectsHazard(level, box, 0.0);
            }

            @Override
            public boolean grounded(Vec3 feet) {
                BlockPos below = BlockPos.containing(feet.x, feet.y - 0.001, feet.z);
                if (!level.isLoaded(below)) {
                    return false;
                }
                BlockState state = level.getBlockState(below);
                return !state.isAir() && !HazardEvaluator.isHazard(state)
                        && !state.getCollisionShape(level, below).isEmpty();
            }
        };
    }

    private static double horizontalDistance(BlockPos from, BlockPos to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        return Math.sqrt(dx * dx + dz * dz);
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
