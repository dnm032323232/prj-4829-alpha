package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Breadth-first swarm flow field over an immutable voxel snapshot. */
public final class SwarmFlowField {
    private static final int MAX_FLOW_NODES = 12_000;
    private final KinodynamicMovementGraph graph = new KinodynamicMovementGraph();

    public FlowField build(VoxelWorldCache cache, BlockPos goal) {
        Map<BlockPos, Integer> distances = new HashMap<>();
        if (!graph.isStandable(cache, goal)) {
            return new FlowField(cache, goal, distances);
        }
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        distances.put(goal, 0);
        queue.add(goal);
        while (!queue.isEmpty() && distances.size() < MAX_FLOW_NODES) {
            BlockPos current = queue.remove();
            int nextDistance = distances.get(current) + 1;
            for (KinodynamicMovementGraph.Move move : graph.neighbours(cache, current)) {
                BlockPos next = move.to();
                if (!distances.containsKey(next)) {
                    distances.put(next, nextDistance);
                    queue.add(next);
                }
            }
        }
        return new FlowField(cache, goal, distances);
    }

    /** A immutable distance field; direction only selects a safe outgoing graph edge. */
    public static final class FlowField {
        private final VoxelWorldCache cache;
        private final BlockPos goal;
        private final Map<BlockPos, Integer> distances;
        private final KinodynamicMovementGraph graph = new KinodynamicMovementGraph();

        private FlowField(VoxelWorldCache cache, BlockPos goal, Map<BlockPos, Integer> distances) {
            this.cache = cache;
            this.goal = goal;
            this.distances = Map.copyOf(distances);
        }

        public Vec3 direction(BlockPos from) {
            Integer currentDistance = distances.get(from);
            if (currentDistance == null || currentDistance == 0) {
                return Vec3.ZERO;
            }
            BlockPos best = null;
            int bestDistance = currentDistance;
            double bestCost = Double.MAX_VALUE;
            for (KinodynamicMovementGraph.Move move : graph.neighbours(cache, from)) {
                Integer candidateDistance = distances.get(move.to());
                if (candidateDistance == null || candidateDistance >= bestDistance) {
                    continue;
                }
                if (candidateDistance < bestDistance || move.cost() < bestCost) {
                    best = move.to();
                    bestDistance = candidateDistance;
                    bestCost = move.cost();
                }
            }
            if (best == null) {
                return Vec3.ZERO;
            }
            Vec3 delta = best.getBottomCenter().subtract(from.getBottomCenter());
            return delta.lengthSqr() < 1.0E-8 ? Vec3.ZERO : delta.normalize();
        }

        public int distance(BlockPos pos) {
            return distances.getOrDefault(pos, -1);
        }

        public BlockPos goal() {
            return goal;
        }
    }
}
