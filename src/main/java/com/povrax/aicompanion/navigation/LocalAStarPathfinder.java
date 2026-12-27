package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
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

/** Budgeted local A* over immutable server-thread snapshots. */
public final class LocalAStarPathfinder {

    private static final int MAX_NODES = 1_200;
    private static final int MAX_SNAPSHOT_BLOCKS = 22_000;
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
            Snapshot snapshot = capture(level, start, goal);
            if (snapshot != null) {
                long id = ++requestSerial;
                lastStart = start.immutable();
                lastGoal = goal.immutable();
                lastRequestTick = now;
                pending = true;
                try {
                    EXECUTOR.execute(() -> complete(id, snapshot, start.immutable(), goal.immutable()));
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

    private void complete(long id, Snapshot snapshot, BlockPos start, BlockPos goal) {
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
    private static Snapshot capture(ServerLevel level, BlockPos start, BlockPos goal) {
        int radius = 4;
        int minX = Math.min(start.getX(), goal.getX()) - radius;
        int maxX = Math.max(start.getX(), goal.getX()) + radius;
        int minZ = Math.min(start.getZ(), goal.getZ()) - radius;
        int maxZ = Math.max(start.getZ(), goal.getZ()) + radius;
        int minY = Math.min(start.getY(), goal.getY()) - 4;
        int maxY = Math.max(start.getY(), goal.getY()) + 4;
        if (maxY - minY > 12) {
            int center = (start.getY() + goal.getY()) / 2;
            minY = center - 6;
            maxY = center + 6;
        }
        long volume = (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
        if (volume > MAX_SNAPSHOT_BLOCKS) {
            return null;
        }
        Set<BlockPos> loaded = new HashSet<>();
        Set<BlockPos> solid = new HashSet<>();
        Set<BlockPos> hazards = new HashSet<>();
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
                    if (!state.getCollisionShape(level, pos).isEmpty()) {
                        solid.add(pos);
                    }
                }
            }
        }
        return new Snapshot(Set.copyOf(loaded), Set.copyOf(solid), Set.copyOf(hazards));
    }

    private static List<BlockPos> search(Snapshot snapshot, BlockPos start, BlockPos goal) {
        if (!snapshot.loaded().contains(start) || !snapshot.loaded().contains(goal)) {
            return List.of();
        }
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::f));
        Map<BlockPos, Integer> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        open.add(new Node(start, heuristic(start, goal), 0));
        costs.put(start, 0);
        int expanded = 0;
        while (!open.isEmpty() && expanded < MAX_NODES) {
            Node current = open.poll();
            if (!closed.add(current.pos())) {
                continue;
            }
            if (current.pos().equals(goal)) {
                return reconstruct(parents, start, goal);
            }
            expanded++;
            for (BlockPos next : neighbours(current.pos())) {
                if (closed.contains(next) || !isStandable(snapshot, next)) {
                    continue;
                }
                int dy = next.getY() - current.pos().getY();
                int stepCost = 1 + Math.abs(dy) * 2 + Math.max(0, -dy);
                int newCost = current.g() + stepCost;
                if (newCost >= costs.getOrDefault(next, Integer.MAX_VALUE)) {
                    continue;
                }
                costs.put(next, newCost);
                parents.put(next, current.pos());
                open.add(new Node(next, newCost + heuristic(next, goal), newCost));
            }
        }
        return List.of();
    }

    private static List<BlockPos> neighbours(BlockPos pos) {
        List<BlockPos> result = new ArrayList<>(12);
        int[][] directions = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] direction : directions) {
            BlockPos base = pos.offset(direction[0], 0, direction[1]);
            result.add(base.above());
            result.add(base);
            result.add(base.below());
        }
        return result;
    }

    private static boolean isStandable(Snapshot snapshot, BlockPos pos) {
        return isOpen(snapshot, pos) && isOpen(snapshot, pos.above()) && hasSupport(snapshot, pos);
    }

    private static boolean isOpen(Snapshot snapshot, BlockPos pos) {
        return snapshot.loaded().contains(pos) && !snapshot.solid().contains(pos)
                && !snapshot.hazards().contains(pos);
    }

    private static boolean hasSupport(Snapshot snapshot, BlockPos pos) {
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos below = pos.below(distance);
            if (snapshot.hazards().contains(below) || !snapshot.loaded().contains(below)) {
                return false;
            }
            if (snapshot.solid().contains(below)) {
                return true;
            }
        }
        return false;
    }

    private static int heuristic(BlockPos pos, BlockPos goal) {
        return Math.abs(pos.getX() - goal.getX()) + Math.abs(pos.getZ() - goal.getZ())
                + Math.abs(pos.getY() - goal.getY()) * 2;
    }

    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> parents, BlockPos start, BlockPos goal) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos current = goal;
        while (!current.equals(start)) {
            path.add(current);
            current = parents.get(current);
            if (current == null || path.size() > 256) {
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

    private record Snapshot(Set<BlockPos> loaded, Set<BlockPos> solid, Set<BlockPos> hazards) {
    }

    private record Node(BlockPos pos, int f, int g) {
    }

    private record PathResult(long id, List<BlockPos> path) {
    }
}
