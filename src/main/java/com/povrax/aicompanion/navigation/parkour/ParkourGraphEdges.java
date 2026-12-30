package com.povrax.aicompanion.navigation.parkour;

import com.povrax.aicompanion.navigation.FollowPathEvaluator;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;

/** Adds validated long dry edges while leaving ordinary walk/stair edges preferred. */
public final class ParkourGraphEdges {
    private static final int[][] CARDINAL = {
            {2, 0}, {-2, 0}, {0, 2}, {0, -2},
            {3, 0}, {-3, 0}, {0, 3}, {0, -3},
            {4, 0}, {-4, 0}, {0, 4}, {0, -4},
            {5, 0}, {-5, 0}, {0, 5}, {0, -5}
    };
    private static final int[][] DIAGONAL = {
            {1, 1}, {1, -1}, {-1, 1}, {-1, -1},
            {2, 1}, {2, -1}, {-2, 1}, {-2, -1},
            {1, 2}, {1, -2}, {-1, 2}, {-1, -2},
            {2, 2}, {2, -2}, {-2, 2}, {-2, -2},
            {3, 2}, {3, -2}, {-3, 2}, {-3, -2},
            {2, 3}, {2, -3}, {-2, 3}, {-2, -3}
    };

    private ParkourGraphEdges() {
    }

    public static boolean canEvaluate(boolean grounded, boolean floatAllowed) {
        return grounded && !floatAllowed;
    }

    public static int addNeighbors(FollowPathEvaluator evaluator, Node[] neighbors, int count, Node current) {
        if (!canEvaluate(evaluator.isGrounded(), evaluator.isFloatAllowed())) return count;
        BlockPos from = current.asBlockPos();
        count = addOffsets(evaluator, neighbors, count, current, from, CARDINAL);
        return addOffsets(evaluator, neighbors, count, current, from, DIAGONAL);
    }

    private static int addOffsets(FollowPathEvaluator evaluator, Node[] neighbors, int count,
                                  Node current, BlockPos from, int[][] offsets) {
        for (int[] offset : offsets) {
            for (int dy = -3; dy <= 1; dy++) {
                BlockPos to = from.offset(offset[0], dy, offset[1]);
                if (!hasDestinationAir(evaluator.level(), to)) continue;
                if (!evaluator.tryConsumeParkourEvaluation()) return count;
                ParkourEdge edge = findEdge(evaluator.level(), from, to, true, false);
                if (edge != null) count = add(evaluator, neighbors, count, current, edge);
            }
        }
        return count;
    }

    /** Cheap destination gate used before charging the pathfinding evaluation budget. */
    public static boolean hasDestinationAir(CollisionGetter level, BlockPos to) {
        BlockPos support = ParkourSafetyCheck.supportPos(level, to);
        return hasDestinationAir(level, to, support, ParkourSafetyCheck.isSafeWater(level, to));
    }

    private static boolean hasDestinationAir(CollisionGetter level, BlockPos to, BlockPos support, boolean safeWater) {
        return ParkourSafetyCheck.clearAt(level, to) && ParkourSafetyCheck.clearAt(level, to.above())
                && (support != null && support.equals(to.below()) || safeWater);
    }

    /** Returns null for unsupported geometry or unsafe terrain. */
    public static ParkourEdge findEdge(CollisionGetter level, BlockPos from, BlockPos to,
                                       boolean grounded, boolean floatAllowed) {
        if (!canEvaluate(grounded, floatAllowed) || from.equals(to)) return null;
        int dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
        boolean diagonal = ParkourJumpPolicy.isDiagonal(dx, dz);
        int distance = Math.max(Math.abs(dx), Math.abs(dz));
        if (!diagonal && (dx != 0 && dz != 0 || distance < 2 || distance > 5)) return null;
        int gap = diagonal ? ParkourJumpPolicy.diagonalGap(dx, dz) : distance - 1;
        BlockPos fromSupport = ParkourSafetyCheck.supportPos(level, from);
        BlockPos toSupport = ParkourSafetyCheck.supportPos(level, to);
        boolean safeWater = ParkourSafetyCheck.isSafeWater(level, to);
        if (fromSupport == null || !fromSupport.equals(from.below())
                || !ParkourSafetyCheck.clearAt(level, from) || !ParkourSafetyCheck.clearAt(level, from.above())
                || !hasDestinationAir(level, to, toSupport, safeWater)) return null;
        double takeOffTopY = ParkourSafetyCheck.topY(level, fromSupport);
        double landingTopY = toSupport != null && toSupport.equals(to.below())
                ? ParkourSafetyCheck.topY(level, toSupport) : ParkourSafetyCheck.waterTopY(level, to);
        if (!safeWater && (toSupport == null || !toSupport.equals(to.below()))) return null;
        double dy = to.getY() - from.getY();
        if (!Double.isFinite(landingTopY) || !ParkourSafetyCheck.effectiveRiseAllowed(takeOffTopY, landingTopY)) return null;
        BlockState takeOffState = level.getBlockState(fromSupport);
        if (ParkourSafetyCheck.isTakeOffRestricted(takeOffState)
                || ParkourSafetyCheck.isTakeOffRestricted(level.getBlockState(from))
                || ParkourSafetyCheck.isTakeOffRestricted(level.getBlockState(from.below()))
                || level.getFluidState(from).is(FluidTags.WATER)
                || level.getFluidState(from.below()).is(FluidTags.WATER)) return null;
        if (ParkourSafetyCheck.hazardNear(level, to) || !ParkourSafetyCheck.isDropAllowed(
                takeOffTopY, landingTopY, safeWater)) return null;
        if (ParkourSafetyCheck.isSlippery(takeOffState)
                && !ParkourSafetyCheck.hasLandingDepth(level, to, dx, dz, landingTopY)) return null;
        if (dy >= 0 && !ParkourSafetyCheck.hasHeadroom(level, from, to, dy)) return null;
        boolean shoulders = ParkourSafetyCheck.hasShoulderClearance(level, from, dx, dz, diagonal && dy == 1.0);
        if (!shoulders) return null;
        boolean wide = ParkourSafetyCheck.isWideLanding(level, to);
        SprintJumpSimulator.Collision collision = ParkourWorld.collision(level);
        int runway = SprintJumpSimulator.runwayTicks(collision, from, to, takeOffTopY);
        boolean narrow = SprintJumpSimulator.narrowLanding(collision, from, to, landingTopY);
        boolean backstep = SprintJumpSimulator.backstepAvailable(collision, from, to, takeOffTopY)
                && ParkourJumpPolicy.allowsBackstep(diagonal, runway, narrow);
        ParkourJumpPolicy.Rule structural = diagonal
                ? ParkourJumpPolicy.evaluateDiagonal(dx, dz, dy, shoulders, true)
                : ParkourJumpPolicy.evaluate(gap, dy, false, shoulders, runway, backstep, wide, true);
        if (!structural.allowed()) return null;
        SprintJumpSimulator.SimulationResult simulation = SprintJumpSimulator.simulate(
                collision, from, to, takeOffTopY, landingTopY, structural);
        if (!simulation.safe()) return null;
        ParkourJumpPolicy.Rule rule = diagonal
                ? ParkourJumpPolicy.evaluateDiagonal(dx, dz, dy, shoulders, simulation.safe())
                : ParkourJumpPolicy.evaluate(gap, dy, false, shoulders, runway, backstep, wide, simulation.safe());
        if (!rule.allowed() || !ParkourJumpPolicy.allowsRunUp(rule, simulation.runUpTicks())) return null;
        return new ParkourEdge(from, to, gap, dy, diagonal, takeOffTopY, landingTopY, rule, simulation);
    }

    private static int add(FollowPathEvaluator evaluator, Node[] neighbors, int count,
                           Node current, ParkourEdge edge) {
        Node candidate = evaluator.nodeAt(edge.to());
        if (candidate == null || candidate.closed || candidate.equals(current)) return count;
        PathType type = evaluator.pathTypeAt(edge.to());
        float base = evaluator.pathMalus(type);
        if (base < 0.0F) return count;
        for (int index = 0; index < count; index++) {
            if (neighbors[index] != null && neighbors[index].equals(candidate)) return count;
        }
        candidate.type = type;
        candidate.costMalus = Math.max(candidate.costMalus, Math.max(base, edge.malus()));
        if (count >= neighbors.length) return count;
        neighbors[count++] = candidate;
        return count;
    }
}
