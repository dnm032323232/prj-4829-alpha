package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/** Budgeted full-follow-range A* over immutable server-thread snapshots. */
public final class LocalAStarPathfinder {

    private static final int MAX_NODES = 2_000;
    private static final int HORIZONTAL_RADIUS = 14;
    private static final int VERTICAL_RADIUS = 5;
    private static final int MAX_SNAPSHOT_BLOCKS = 25_000;
    private static final int REQUEST_COOLDOWN_TICKS = 20;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "aicompanion-pathfinder");
        thread.setDaemon(true);
        return thread;
    });

    private final AtomicReference<PathResult> completed = new AtomicReference<>();
    private volatile boolean pending;
    private long requestSerial;
    private long lastRequestTick = -REQUEST_COOLDOWN_TICKS;
    private BlockPos lastStart;
    private BlockPos lastGoal;
    private List<BlockPos> currentPath = List.of();

    /** Called only on the server thread; returns the latest completed path. */
    public List<BlockPos> update(ServerLevel level, BlockPos start, BlockPos goal) {
        pollCompleted();
        if (level.getServer() == null) {
            return currentPath;
        }
        long now = level.getServer().getTickCount();
        boolean goalChanged = lastGoal == null || !lastGoal.equals(goal);
        boolean moved = lastStart == null || distanceSqr(lastStart, start) > 4.0;
        boolean cooldownElapsed = now - lastRequestTick >= REQUEST_COOLDOWN_TICKS;
        if (!pending && (goalChanged || moved || (currentPath.isEmpty() && cooldownElapsed))) {
            AStarMovementCosts.Snapshot snapshot = capture(level, start);
            BlockPos segmentGoal = snapshot == null ? null
                    : AStarMovementCosts.clampedGoal(snapshot, start, goal);
            lastRequestTick = now;
            if (segmentGoal != null) {
                long id = ++requestSerial;
                lastStart = start.immutable();
                lastGoal = goal.immutable();
                pending = true;
                try {
                    EXECUTOR.execute(() -> complete(id, snapshot, start.immutable(), segmentGoal.immutable()));
                } catch (RuntimeException rejected) {
                    pending = false;
                }
            }
        }
        return currentPath;
    }

    public void cancel() {
        requestSerial++;
        pending = false;
        currentPath = List.of();
        completed.set(null);
        lastStart = null;
        lastGoal = null;
    }

    private void pollCompleted() {
        PathResult result = completed.getAndSet(null);
        if (result != null && result.id() == requestSerial) {
            currentPath = result.path();
            pending = false;
        }
    }

    private void complete(long id, AStarMovementCosts.Snapshot snapshot, BlockPos start, BlockPos goal) {
        List<BlockPos> result;
        try {
            result = search(snapshot, start, goal);
        } catch (RuntimeException failure) {
            result = List.of();
        }
        final List<BlockPos> path = result;
        completed.updateAndGet(existing -> existing == null || existing.id() < id
                ? new PathResult(id, path) : existing);
    }

    /** Captures world data on the calling server thread; no Level is captured for async work. */
    private static AStarMovementCosts.Snapshot capture(ServerLevel level, BlockPos start) {
        int minX = start.getX() - HORIZONTAL_RADIUS;
        int maxX = start.getX() + HORIZONTAL_RADIUS;
        int minZ = start.getZ() - HORIZONTAL_RADIUS;
        int maxZ = start.getZ() + HORIZONTAL_RADIUS;
        int minY = start.getY() - VERTICAL_RADIUS;
        int maxY = start.getY() + VERTICAL_RADIUS;
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > MAX_SNAPSHOT_BLOCKS) {
            return null;
        }
        Set<BlockPos> loaded = new HashSet<>();
        Set<BlockPos> solid = new HashSet<>();
        Set<BlockPos> hazards = new HashSet<>();
        Set<BlockPos> water = new HashSet<>();
        Set<BlockPos> climbable = new HashSet<>();
        Set<BlockPos> magma = new HashSet<>();
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    loaded.add(pos);
                    BlockState state = level.getBlockState(pos);
                    if (HazardEvaluator.isHazard(state)) {
                        hazards.add(pos);
                    }
                    if (state.is(Blocks.WATER)) {
                        water.add(pos);
                    }
                    if (state.is(Blocks.LADDER) || state.is(Blocks.VINE)) {
                        climbable.add(pos);
                    }
                    if (state.is(Blocks.MAGMA_BLOCK)) {
                        magma.add(pos);
                    }
                    if (!state.getCollisionShape(level, pos).isEmpty()) {
                        solid.add(pos);
                    }
                }
            }
        }
        return new AStarMovementCosts.Snapshot(Set.copyOf(loaded), Set.copyOf(solid),
                Set.copyOf(hazards), Set.copyOf(water), Set.copyOf(climbable), Set.copyOf(magma));
    }

    private static List<BlockPos> search(AStarMovementCosts.Snapshot snapshot, BlockPos start, BlockPos goal) {
        if (!snapshot.loaded().contains(start) || !snapshot.loaded().contains(goal)) {
            return List.of();
        }
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        Node best = new Node(start, AStarMovementCosts.heuristic(start, goal), 0.0);
        open.add(best);
        costs.put(start, 0.0);
        double bestHeuristic = best.f();
        int expanded = 0;
        while (!open.isEmpty() && expanded < MAX_NODES) {
            Node current = open.poll();
            if (!closed.add(current.pos())) {
                continue;
            }
            if (current.pos().equals(goal)) {
                return reconstruct(parents, start, goal);
            }
            double heuristic = AStarMovementCosts.heuristic(current.pos(), goal);
            if (heuristic < bestHeuristic) {
                best = current;
                bestHeuristic = heuristic;
            }
            expanded++;
            for (BlockPos next : AStarMovementCosts.neighbours(snapshot, current.pos())) {
                if (closed.contains(next)) {
                    continue;
                }
                double newCost = current.g() + AStarMovementCosts.cost(snapshot, current.pos(), next);
                if (newCost >= costs.getOrDefault(next, Double.MAX_VALUE)) {
                    continue;
                }
                costs.put(next, newCost);
                parents.put(next, current.pos());
                open.add(new Node(next, newCost + AStarMovementCosts.heuristic(next, goal), newCost));
            }
        }
        return best.pos().equals(start) ? List.of() : reconstruct(parents, start, best.pos());
    }

    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> parents, BlockPos start, BlockPos goal) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos current = goal;
        while (!current.equals(start)) {
            path.add(current);
            current = parents.get(current);
            if (current == null || path.size() > MAX_NODES) {
                return List.of();
            }
        }
        path.add(start);
        Collections.reverse(path);
        return List.copyOf(path);
    }

    private static double distanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private record Node(BlockPos pos, double f, double g) {
    }

    private record PathResult(long id, List<BlockPos> path) {
    }
}
