package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/** Theta* search with any-angle line-of-sight parent relaxation over a voxel snapshot. */
public final class ThetaStarSearch {
    public static final double MIN_IMPROVEMENT = 0.01;
    static final double[] COEFFICIENTS = {1.5, 2.0, 2.5, 3.0, 4.0, 5.0, 10.0};
    public static final int MAX_EXPANSIONS = 3_000;
    public static final int SEARCH_RADIUS = 48;
    private static final double EPSILON = 1.0E-6;
    static final double LOS_CORNER_RADIUS = 0.48;
    private final KinodynamicMovementGraph graph;

    public ThetaStarSearch() {
        this(new KinodynamicMovementGraph());
    }

    ThetaStarSearch(KinodynamicMovementGraph graph) {
        this.graph = graph;
    }

    public Result search(VoxelWorldCache cache, BlockPos start, BlockPos goal) {
        if (!graph.isStandable(cache, start) || !graph.isStandable(cache, goal)
                || !withinSearchRadius(start, goal)) {
            return new Result(List.of(), start);
        }
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        open.add(new Node(start, heuristic(start, goal), 0.0));
        costs.put(start, 0.0);

        // Each coefficient has its own best candidate; no candidate is overwritten by another.
        BlockPos[] bestSoFar = new BlockPos[COEFFICIENTS.length];
        double[] bestScore = new double[COEFFICIENTS.length];
        Arrays.fill(bestScore, Double.POSITIVE_INFINITY);
        updateBestSoFar(start, 0.0, goal, bestSoFar, bestScore);

        int expanded = 0;
        while (!open.isEmpty() && expanded < MAX_EXPANSIONS) {
            Node current = open.poll();
            if (closed.contains(current.pos())
                    || current.g() > costs.getOrDefault(current.pos(), Double.MAX_VALUE) + EPSILON) {
                continue;
            }
            closed.add(current.pos());
            if (current.pos().equals(goal)) {
                return new Result(smooth(cache, reconstruct(parents, start, goal)), goal);
            }
            updateBestSoFar(current.pos(), current.g(), goal, bestSoFar, bestScore);
            expanded++;
            for (KinodynamicMovementGraph.Move move : graph.neighbours(cache, current.pos())) {
                BlockPos next = move.to();
                if (closed.contains(next) || !withinSearchRadius(start, next)) {
                    continue;
                }
                BlockPos losParent = parents.getOrDefault(current.pos(), current.pos());
                BlockPos parent = current.pos();
                double tentative = current.g() + move.cost();
                if (hasLineOfSight(cache, losParent, next)) {
                    parent = losParent;
                    tentative = costs.get(losParent) + distance(losParent, next);
                }
                if (tentative >= costs.getOrDefault(next, Double.MAX_VALUE) - EPSILON) {
                    continue;
                }
                costs.put(next, tentative);
                parents.put(next, parent);
                open.add(new Node(next, tentative + heuristic(next, goal), tentative));
            }
        }

        BlockPos bestResult = start;
        double bestHeuristic = heuristic(start, goal);
        for (BlockPos candidate : bestSoFar) {
            if (candidate == null) {
                continue;
            }
            double candidateHeuristic = heuristic(candidate, goal);
            if (candidateHeuristic < bestHeuristic - MIN_IMPROVEMENT) {
                bestResult = candidate;
                bestHeuristic = candidateHeuristic;
            }
        }
        List<BlockPos> partial = bestResult.equals(start) ? List.of()
                : smooth(cache, reconstruct(parents, start, bestResult));
        return new Result(partial, bestResult);
    }

    private static void updateBestSoFar(BlockPos pos, double g, BlockPos goal,
                                        BlockPos[] bestSoFar, double[] bestScore) {
        double h = heuristic(pos, goal);
        for (int i = 0; i < COEFFICIENTS.length; i++) {
            double score = score(h, g, i);
            if (score < bestScore[i] - MIN_IMPROVEMENT) {
                bestScore[i] = score;
                bestSoFar[i] = pos;
            }
        }
    }

    /** The coefficient changes the g weight, not the heuristic itself. */
    static double score(double h, double g, int coefficientIndex) {
        return h + g / COEFFICIENTS[coefficientIndex];
    }

    /** Samples the two-block-high body volume; no world or entity is captured. */
    public boolean hasLineOfSight(VoxelWorldCache cache, BlockPos from, BlockPos to) {
        double distance = distance(from, to);
        int steps = Math.max(1, (int) Math.ceil(distance * 4.0));
        boolean flat = from.getY() == to.getY();
        for (int i = 0; i <= steps; i++) {
            double t = i / (double) steps;
            double x = from.getX() + (to.getX() - from.getX()) * t;
            double y = from.getY() + (to.getY() - from.getY()) * t;
            double z = from.getZ() + (to.getZ() - from.getZ()) * t;
            BlockPos pos = BlockPos.containing(x, y, z);
            if (!graph.isBodyClear(cache, pos) || (flat && !graph.isStandable(cache, pos))) {
                return false;
            }
            for (int xOffset = -1; xOffset <= 1; xOffset += 2) {
                for (int zOffset = -1; zOffset <= 1; zOffset += 2) {
                    BlockPos cornerPos = BlockPos.containing(x + xOffset * LOS_CORNER_RADIUS, y,
                            z + zOffset * LOS_CORNER_RADIUS);
                    if (!graph.isBodyClear(cache, cornerPos)
                            || (flat && !graph.isStandable(cache, cornerPos))) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> parents,
                                               BlockPos start, BlockPos goal) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos current = goal;
        while (!current.equals(start)) {
            path.add(current);
            current = parents.get(current);
            if (current == null || path.size() > MAX_EXPANSIONS) {
                return List.of();
            }
        }
        path.add(start);
        Collections.reverse(path);
        return path;
    }

    private List<BlockPos> smooth(VoxelWorldCache cache, List<BlockPos> path) {
        if (path.size() <= 2) {
            return List.copyOf(path);
        }
        List<BlockPos> result = new ArrayList<>();
        result.add(path.get(0));
        int anchor = 0;
        while (anchor < path.size() - 1) {
            int next = anchor + 1;
            for (int candidate = path.size() - 1; candidate > anchor + 1; candidate--) {
                if (hasLineOfSight(cache, path.get(anchor), path.get(candidate))) {
                    next = candidate;
                    break;
                }
            }
            result.add(path.get(next));
            anchor = next;
        }
        return List.copyOf(result);
    }

    static boolean withinSearchRadius(BlockPos start, BlockPos pos) {
        double dx = pos.getX() - (double) start.getX();
        double dz = pos.getZ() - (double) start.getZ();
        return dx * dx + dz * dz <= (double) SEARCH_RADIUS * SEARCH_RADIUS;
    }

    private static double heuristic(BlockPos from, BlockPos to) {
        return distance(from, to);
    }

    private static double distance(BlockPos from, BlockPos to) {
        double dx = to.getX() - from.getX();
        double dy = to.getY() - from.getY();
        double dz = to.getZ() - from.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    public record Result(List<BlockPos> path, BlockPos bestSoFar) {
    }

    private record Node(BlockPos pos, double f, double g) {
    }
}
