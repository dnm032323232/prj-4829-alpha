package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/** Asynchronous Theta* requests over immutable snapshots with bounded segment goals. */
public final class ThetaStarPathfinder {
    public static final int DIRECT_GOAL_BLOCKS = 40;
    public static final int SEGMENT_BLOCKS = 24;
    public static final int MIN_SEGMENT_BLOCKS = SEGMENT_BLOCKS;
    public static final int MAX_SEGMENT_BLOCKS = SEGMENT_BLOCKS;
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
    private long completedSerial = -1;
    private long lastRequestTick = -REQUEST_COOLDOWN_TICKS;
    private BlockPos lastStart;
    private BlockPos lastGoal;
    private BlockPos requestedSegmentGoal;
    private List<BlockPos> currentPath = List.of();

    /** Called on the server thread; the cache must be an immutable snapshot. */
    public List<BlockPos> update(VoxelWorldCache cache, BlockPos start, BlockPos goal, long tick) {
        return update(cache, start, goal, tick, false);
    }

    /** A forced request is still rate-limited and is used only by the executor's thresholds. */
    public List<BlockPos> update(VoxelWorldCache cache, BlockPos start, BlockPos goal, long tick,
                                 boolean force) {
        if (!force) {
            pollCompleted();
        }
        if (cache == null) {
            return currentPath;
        }
        boolean goalChanged = lastGoal == null || !lastGoal.equals(goal);
        boolean moved = lastStart == null || distanceSqr(lastStart, start) > 4.0;
        boolean cooldownElapsed = tick - lastRequestTick >= REQUEST_COOLDOWN_TICKS;
        boolean requested = force ? cooldownElapsed
                : goalChanged || moved || (currentPath.isEmpty() && cooldownElapsed);
        if (!pending && requested) {
            BlockPos segmentGoal = segmentGoal(cache, start, goal);
            if (segmentGoal != null) {
                lastRequestTick = tick;
                CompanionDebugEvents.log("ThetaStarPathfinder", "request start=" + start + " goal=" + segmentGoal);
                long id = ++requestSerial;
                lastStart = start.immutable();
                lastGoal = goal.immutable();
                requestedSegmentGoal = segmentGoal.immutable();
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

    /** Poll a completed result without opening another route request. */
    public List<BlockPos> poll() {
        pollCompleted();
        return currentPath;
    }

    public List<BlockPos> currentPath() {
        return currentPath;
    }

    public long requestSerial() {
        return requestSerial;
    }

    public long completedSerial() {
        return completedSerial;
    }

    public BlockPos requestedTarget() {
        return lastGoal;
    }

    public BlockPos requestedGoal() {
        return requestedSegmentGoal;
    }

    public void cancel() {
        requestSerial++;
        pending = false;
        currentPath = List.of();
        completed.set(null);
        completedSerial = -1;
        bestSoFar = null;
        lastStart = null;
        lastGoal = null;
        requestedSegmentGoal = null;
    }

    public BlockPos bestSoFar() {
        return bestSoFar;
    }

    public boolean isPending() {
        return pending;
    }

    /** Use the actual standable goal through 40 blocks; use a standable 24-block splice beyond it. */
    public BlockPos segmentGoal(VoxelWorldCache cache, BlockPos start, BlockPos goal) {
        if (!graph.isStandable(cache, start)) {
            return null;
        }
        double fullDistance = Math.sqrt(fullDistanceSqr(start, goal));
        if (fullDistance <= DIRECT_GOAL_BLOCKS) {
            return graph.isStandable(cache, goal) ? goal : null;
        }
        double dx = goal.getX() - start.getX();
        double dz = goal.getZ() - start.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        if (horizontal < 1.0) {
            return null;
        }
        double dy = goal.getY() - start.getY();
        double scale = SEGMENT_BLOCKS / horizontal;
        int desiredY = start.getY() + (int) Math.max(-6, Math.min(6, Math.round(dy * scale)));
        BlockPos desired = new BlockPos(start.getX() + (int) Math.round(dx * scale), desiredY,
                start.getZ() + (int) Math.round(dz * scale));
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;
        for (int ox = -3; ox <= 3; ox++) {
            for (int oy = -6; oy <= 6; oy++) {
                for (int oz = -3; oz <= 3; oz++) {
                    BlockPos candidate = desired.offset(ox, oy, oz);
                    double segmentDistance = Math.sqrt(distanceSqr(start, candidate));
                    if (Math.abs(segmentDistance - SEGMENT_BLOCKS) > 1.0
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

    /** Retained for callers of the earlier helper signature; route requests always use 24 blocks. */
    public BlockPos segmentGoal(VoxelWorldCache cache, BlockPos start, BlockPos goal, int requestedLength) {
        return segmentGoal(cache, start, goal);
    }

    private void pollCompleted() {
        PathResult result = completed.getAndSet(null);
        if (result != null && result.id() == requestSerial) {
            currentPath = result.path();
            bestSoFar = result.bestSoFar();
            completedSerial = result.id();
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

    private static double fullDistanceSqr(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX();
        double dy = a.getY() - b.getY();
        double dz = a.getZ() - b.getZ();
        return dx * dx + dy * dy + dz * dz;
    }

    private record PathResult(long id, List<BlockPos> path, BlockPos bestSoFar) {
    }
}
