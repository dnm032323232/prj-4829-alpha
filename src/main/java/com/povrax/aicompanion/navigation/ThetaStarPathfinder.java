package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/** Asynchronous Theta* requests over immutable snapshots with bounded segment goals. */
public final class ThetaStarPathfinder {
    public static final int MIN_SEGMENT_BLOCKS = 14;
    public static final int MAX_SEGMENT_BLOCKS = 16;
    private static final int REQUEST_COOLDOWN_TICKS = 20;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(2, runnable -> {
        Thread thread = new Thread(runnable, "aicompanion-theta-star");
        thread.setDaemon(true);
        return thread;
    });

    private final ThetaStarSearch search = new ThetaStarSearch();
    private final KinodynamicMovementGraph graph = new KinodynamicMovementGraph();
    private final AtomicReference<PathResult> completed = new AtomicReference<>();
    private volatile boolean pending;
    private volatile BlockPos bestSoFar;
    private long requestSerial;
    private long lastRequestTick = -REQUEST_COOLDOWN_TICKS;
    private BlockPos lastStart;
    private BlockPos lastGoal;
    private List<BlockPos> currentPath = List.of();

    /** Called on the server thread; the cache must be an immutable snapshot. */
    public List<BlockPos> update(VoxelWorldCache cache, BlockPos start, BlockPos goal, long tick) {
        pollCompleted();
        if (cache == null) {
            return currentPath;
        }
        boolean goalChanged = lastGoal == null || !lastGoal.equals(goal);
        boolean moved = lastStart == null || distanceSqr(lastStart, start) > 4.0;
        boolean cooldownElapsed = tick - lastRequestTick >= REQUEST_COOLDOWN_TICKS;
        if (!pending && (goalChanged || moved || (currentPath.isEmpty() && cooldownElapsed))) {
            int segmentLength = MIN_SEGMENT_BLOCKS + (int) (requestSerial % 3);
            BlockPos segmentGoal = segmentGoal(cache, start, goal, segmentLength);
            lastRequestTick = tick;
            if (segmentGoal != null) {
                CompanionDebugEvents.log("ThetaStarPathfinder", "request start=" + start + " goal=" + segmentGoal);
                long id = ++requestSerial;
                lastStart = start.immutable();
                lastGoal = goal.immutable();
                pending = true;
                try {
                    EXECUTOR.execute(() -> complete(id, cache, start.immutable(), segmentGoal.immutable()));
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
        bestSoFar = null;
        lastStart = null;
        lastGoal = null;
    }

    public BlockPos bestSoFar() {
        return bestSoFar;
    }

    public boolean isPending() {
        return pending;
    }

    /** Select a standable 14–16 block splice point, or the nearby goal for short routes. */
    public BlockPos segmentGoal(VoxelWorldCache cache, BlockPos start, BlockPos goal, int requestedLength) {
        if (!graph.isStandable(cache, start)) {
            return null;
        }
        double dx = goal.getX() - start.getX();
        double dy = goal.getY() - start.getY();
        double dz = goal.getZ() - start.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal <= MAX_SEGMENT_BLOCKS && Math.abs(dy) <= 4) {
            return graph.isStandable(cache, goal) ? goal : null;
        }
        if (horizontal < 1.0) {
            return null;
        }
        int length = Math.max(MIN_SEGMENT_BLOCKS, Math.min(MAX_SEGMENT_BLOCKS, requestedLength));
        double scale = length / horizontal;
        int desiredY = start.getY() + Math.max(-4, Math.min(4, (int) Math.round(dy * scale)));
        BlockPos desired = new BlockPos(start.getX() + (int) Math.round(dx * scale), desiredY,
                start.getZ() + (int) Math.round(dz * scale));
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int ox = -2; ox <= 2; ox++) {
            for (int oy = -6; oy <= 6; oy++) {
                for (int oz = -2; oz <= 2; oz++) {
                    BlockPos candidate = desired.offset(ox, oy, oz);
                    double segmentDistance = Math.sqrt(distanceSqr(start, candidate));
                    if (segmentDistance < MIN_SEGMENT_BLOCKS || segmentDistance > MAX_SEGMENT_BLOCKS
                            || !graph.isStandable(cache, candidate)) {
                        continue;
                    }
                    double score = distanceSqr(candidate, desired);
                    if (score < bestScore) {
                        best = candidate;
                        bestScore = score;
                    }
                }
            }
        }
        return best;
    }

    private void pollCompleted() {
        PathResult result = completed.getAndSet(null);
        if (result != null && result.id() == requestSerial) {
            currentPath = result.path();
            bestSoFar = result.bestSoFar();
            pending = false;
            CompanionDebugEvents.log("ThetaStarPathfinder", "completed nodes=" + currentPath.size());
        }
    }

    private void complete(long id, VoxelWorldCache cache, BlockPos start, BlockPos goal) {
        ThetaStarSearch.Result result;
        try {
            result = search.search(cache, start, goal);
        } catch (RuntimeException failure) {
            result = new ThetaStarSearch.Result(List.of(), start);
        }
        ThetaStarSearch.Result completedResult = result;
        completed.updateAndGet(existing -> existing == null || existing.id() < id
                ? new PathResult(id, completedResult.path(), completedResult.bestSoFar()) : existing);
    }

    private static double distanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dz * dz;
    }

    private record PathResult(long id, List<BlockPos> path, BlockPos bestSoFar) {
    }
}
