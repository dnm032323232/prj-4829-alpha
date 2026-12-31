package com.povrax.aicompanion.navigation.aquatic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
/** Bounded deterministic A* over water voxels and supported shoreline exits. */
public final class AquaticAStarPathfinder {
    public static final int MAX_VISITED_NODES = 4000, HORIZON_RADIUS = 16, VERTICAL_RADIUS = 32, MAX_FOLLOW_RANGE = 128;
    public static final int MAGMA_OXYGEN_RADIUS = 12, MAGMA_MAX_VISITED_NODES = 1500, MAGMA_CANDIDATE_LIMIT = 3;
    private static final List<BlockPos> EMPTY = List.of();
    private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private final AquaticContext.Access access;
    public AquaticAStarPathfinder(AquaticContext context) { this(Objects.requireNonNull(context, "context").access()); }
    public AquaticAStarPathfinder(AquaticContext.Access access) { this.access = Objects.requireNonNull(access, "access"); }
    public List<BlockPos> findPath(BlockPos start, BlockPos goal) { return findPath(start, goal, false); }
    public List<BlockPos> findPath(BlockPos start, BlockPos goal, boolean sprint) { return findPath(access, start, goal, sprint); }
    public static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal) { return findPath(access, start, goal, false); }
    /** Returns every graph node; exterior goals are clamped to the local horizon. */
    public static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal, boolean sprint) { return findPath(access, start, goal, sprint, MAX_VISITED_NODES); }
    public static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal, boolean sprint, int maxVisitedNodes) { return findPath(access, start, goal, sprint, maxVisitedNodes, false); }
    public static List<BlockPos> findSurfacePath(AquaticContext.Access access, BlockPos start, BlockPos goal) { return findPath(access, start, goal, false, MAX_VISITED_NODES, true); }
    private static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal, boolean sprint, int maxVisitedNodes, boolean surfaceAir) {
        Objects.requireNonNull(access, "access");
        BlockPos origin = Objects.requireNonNull(start, "start").immutable();
        BlockPos requested = Objects.requireNonNull(goal, "goal").immutable();
        boolean projected = !withinHorizon(origin, requested);
        BlockPos target = projected ? projectGoal(origin, requested) : requested;
        if (!isRouteNode(access, origin, surfaceAir)) return EMPTY;
        if (origin.equals(target)) return List.of(origin);
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        List<BlockPos> visited = new ArrayList<>();
        PriorityQueue<QueueEntry> open = new PriorityQueue<>(
                Comparator.comparingDouble((QueueEntry entry) -> entry.f).thenComparingLong(QueueEntry::order));
        costs.put(origin, 0.0);
        open.add(new QueueEntry(origin, heuristic(origin, target), 0.0, 0));
        long order = 1;
        int count = 0, limit = Math.max(1, Math.min(MAX_VISITED_NODES, maxVisitedNodes));
        while (!open.isEmpty() && count < limit) {
            QueueEntry current = open.poll();
            if (current.g > costs.getOrDefault(current.pos, Double.POSITIVE_INFINITY)) continue;
            if (!closed.add(current.pos)) continue;
            count++;
            visited.add(current.pos);
            if (current.pos.equals(target)) return reconstruct(parents, origin, target);
            for (Edge edge : neighbors(access, current.pos, sprint, surfaceAir)) {
                BlockPos next = edge.to().immutable();
                if (!withinHorizon(origin, next) || closed.contains(next)) continue;
                double tentative = current.g + edge.cost();
                if (!Double.isFinite(tentative) || tentative >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                costs.put(next, tentative);
                parents.put(next, current.pos);
                open.add(new QueueEntry(next, tentative + heuristic(next, target), tentative, order++));
            }
        }
        BlockPos best = bestSoFar(visited, requested);
        if (best != null) {
            List<BlockPos> partial = reconstruct(parents, origin, best);
            if (!partial.isEmpty()) return partial;
        }
        return List.of(origin);
    }
    public static boolean isNode(AquaticContext.Access access, BlockPos pos) { return waterNode(access, pos) || AquaticContext.isSupportedShoreExit(access, pos); }
    private static boolean isRouteNode(AquaticContext.Access access, BlockPos pos, boolean surfaceAir) { return isNode(access, pos) || surfaceAir && (isSurfaceAirNode(access, pos) || access.waterAt(pos) && isSurfaceAirNode(access, pos.above())); }
    public static boolean isSurfaceAirNode(AquaticContext.Access access, BlockPos pos) { return access.isLoaded(pos) && access.isLoaded(pos.below()) && !access.waterAt(pos) && access.clearAt(pos) && AquaticContext.isOpenWaterSurface(access, pos.below()); }
    private static boolean waterNode(AquaticContext.Access access, BlockPos pos) { return AquaticContext.isSwimmable(access, pos) || isMagmaBubbleStand(access, pos); }
    private static boolean isMagmaBubbleStand(AquaticContext.Access access, BlockPos pos) { return AquaticContext.isDownwardBubble(access, pos) && isMagmaOxygen(access, pos.below()); }
    public static List<Edge> neighbors(AquaticContext.Access access, BlockPos from) { return neighbors(access, from, false); }
    public static List<Edge> neighbors(AquaticContext.Access access, BlockPos from, boolean sprint) { return neighbors(access, from, sprint, false); }
    private static List<Edge> neighbors(AquaticContext.Access access, BlockPos from, boolean sprint, boolean surfaceAir) {
        Map<BlockPos, Edge> unique = new LinkedHashMap<>();
        if (!isRouteNode(access, from, surfaceAir)) return List.of();
        boolean water = waterNode(access, from);
        if (surfaceAir && access.waterAt(from) && isSurfaceAirNode(access, from.above())) put(unique, new Edge(from.above().immutable(), AquaticContext.movementCost(sprint)));
        if (surfaceAir && isSurfaceAirNode(access, from) && access.waterAt(from.below())) put(unique, new Edge(from.below().immutable(), AquaticContext.movementCost(sprint)));
        for (Direction direction : Direction.values()) {
            BlockPos to = from.relative(direction);
            if (water && waterNode(access, to)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + wallPenalty(access, to)));
            } else if (water && AquaticContext.isSupportedShoreExit(access, from, to)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
            } else if (!water && waterNode(access, to)
                    && AquaticContext.isSupportedShoreExit(access, to, from)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
            } else if (!water && dryTransition(access, from, to)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = from.relative(direction);
            if (water) {
                for (BlockPos to : new BlockPos[]{side, side.above()}) {
                    if (AquaticContext.isSupportedShoreExit(access, from, to))
                        put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
                }
            } else {
                BlockPos to = side.below();
                if (waterNode(access, to) && AquaticContext.isSupportedShoreExit(access, to, from))
                    put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
            }
        }
        if (water) for (int[] diagonal : DIAGONALS) {
            BlockPos to = from.offset(diagonal[0], 0, diagonal[1]);
            if (waterNode(access, to) && clearWater(access, from.offset(diagonal[0], 0, 0))
                    && clearWater(access, from.offset(0, 0, diagonal[1])))
                put(unique, new Edge(to.immutable(), Math.sqrt(2.0) * AquaticContext.movementCost(sprint)
                        + wallPenalty(access, to)));
        }
        return new ArrayList<>(unique.values());
    }
    private static boolean dryTransition(AquaticContext.Access access, BlockPos from, BlockPos to) {
        return from.getY() == to.getY() && Math.abs(to.getX() - from.getX()) + Math.abs(to.getZ() - from.getZ()) == 1
                && AquaticContext.isSupportedShoreExit(access, from) && AquaticContext.isSupportedShoreExit(access, to);
    }
    private static void put(Map<BlockPos, Edge> edges, Edge edge) {
        if (edge.cost() <= 0.0 || !Double.isFinite(edge.cost())) return;
        edges.merge(edge.to(), edge, (first, second) -> first.cost() <= second.cost() ? first : second);
    }
    private static boolean clearWater(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos) && access.waterAt(pos) && access.clearAt(pos)
                && !AquaticContext.isDownwardBubble(access, pos) && !AquaticContext.isMagmaHazard(access, pos);
    }
    public static float wallPenalty(AquaticContext.Access access, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos adjacent = pos.relative(direction);
            if (!access.isLoaded(adjacent) || access.solidAt(adjacent)) return AquaticContext.WALL_ADJACENT_PENALTY;
        }
        return 0.0F;
    }
    public static boolean withinHorizon(BlockPos start, BlockPos candidate) {
        return Math.abs(candidate.getX() - start.getX()) <= HORIZON_RADIUS
                && Math.abs(candidate.getZ() - start.getZ()) <= HORIZON_RADIUS
                && Math.abs(candidate.getY() - start.getY()) <= VERTICAL_RADIUS;
    }
    /** Projects an exterior goal onto the start-centered horizon without changing its direction. */
    public static BlockPos projectGoal(BlockPos start, BlockPos goal) {
        if (withinHorizon(start, goal)) return goal.immutable();
        double dx = goal.getX() - start.getX(), dy = goal.getY() - start.getY(), dz = goal.getZ() - start.getZ();
        double scale = 1.0;
        if (Math.abs(dx) > HORIZON_RADIUS) scale = Math.min(scale, HORIZON_RADIUS / Math.abs(dx));
        if (Math.abs(dy) > VERTICAL_RADIUS) scale = Math.min(scale, VERTICAL_RADIUS / Math.abs(dy));
        if (Math.abs(dz) > HORIZON_RADIUS) scale = Math.min(scale, HORIZON_RADIUS / Math.abs(dz));
        return new BlockPos(start.getX() + (int) Math.round(dx * scale), start.getY() + (int) Math.round(dy * scale),
                start.getZ() + (int) Math.round(dz * scale));
    }
    /** Caps a requested follow goal to 128 blocks from the current segment origin. */
    public static BlockPos projectFollowGoal(BlockPos start, BlockPos goal) {
        double dx = goal.getX() - start.getX(), dy = goal.getY() - start.getY(), dz = goal.getZ() - start.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= MAX_FOLLOW_RANGE || distance < 1.0E-9) return goal.immutable();
        double scale = MAX_FOLLOW_RANGE / distance;
        return new BlockPos(start.getX() + (int) (dx * scale), start.getY() + (int) (dy * scale),
                start.getZ() + (int) (dz * scale));
    }
    public static BlockPos bestSoFar(List<BlockPos> nodes, BlockPos goal) {
        if (nodes == null) return null;
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos node : nodes) {
            double distance = heuristic(node, goal);
            if (distance < bestDistance - 1.0E-9) { best = node.immutable(); bestDistance = distance; }
        }
        return best;
    }
    private static double heuristic(BlockPos from, BlockPos to) {
        double dx = from.getX() - to.getX(), dy = from.getY() - to.getY(), dz = from.getZ() - to.getZ();
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }
    private static List<BlockPos> reconstruct(Map<BlockPos, BlockPos> parents, BlockPos start, BlockPos end) {
        List<BlockPos> route = new ArrayList<>();
        BlockPos cursor = end;
        while (cursor != null) {
            route.add(cursor.immutable());
            if (cursor.equals(start)) { Collections.reverse(route); return immutableRoute(route); }
            cursor = parents.get(cursor);
        }
        return EMPTY;
    }
    public static List<BlockPos> immutableRoute(List<BlockPos> nodes) {
        if (nodes == null || nodes.isEmpty()) return EMPTY;
        List<BlockPos> copy = new ArrayList<>(nodes.size());
        for (BlockPos node : nodes) copy.add(node.immutable());
        return List.copyOf(copy);
    }
    public static boolean clearLine(AquaticContext.Access access, Vec3 from, Vec3 to) { return line(access, from, to, true); }
    public static boolean directLine(AquaticContext.Access access, Vec3 from, Vec3 to) { return line(access, from, to, false); }
    private static boolean line(AquaticContext.Access access, Vec3 from, Vec3 to, boolean waterOnly) {
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 8.0));
        Vec3 delta = to.subtract(from);
        for (int i = 0; i <= steps; i++) {
            BlockPos pos = BlockPos.containing(from.add(delta.scale((double) i / steps)));
            if (!access.isLoaded(pos) || !access.clearAt(pos) || !access.noCollision(AquaticContext.swimBox(pos))
                    || AquaticContext.isMagmaHazard(access, pos) || waterOnly && !AquaticContext.isSwimmable(access, pos)) return false;
        }
        return true;
    }
    /** Returns the nearest reachable, visible magma with two clear water blocks above it. */
    public static BlockPos findMagmaOxygen(AquaticContext.Access access, BlockPos eye) { return findMagmaOxygen(access, eye.getCenter()); }
    public static BlockPos findMagmaOxygen(AquaticContext.Access access, Vec3 eye) {
        BlockPos eyeBlock = BlockPos.containing(eye);
        BlockPos start = isNode(access, eyeBlock) ? eyeBlock : eyeBlock.below();
        if (!isNode(access, start)) return null;
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(eyeBlock.offset(-MAGMA_OXYGEN_RADIUS, -MAGMA_OXYGEN_RADIUS, -MAGMA_OXYGEN_RADIUS),
                eyeBlock.offset(MAGMA_OXYGEN_RADIUS, MAGMA_OXYGEN_RADIUS, MAGMA_OXYGEN_RADIUS))) {
            BlockPos stand = pos.above();
            if (eye.distanceToSqr(pos.getCenter()) <= MAGMA_OXYGEN_RADIUS * MAGMA_OXYGEN_RADIUS
                    && AquaticEmergencyPolicy.isMagmaStand(access, stand) && isVisibleMagmaOxygen(access, eye, pos)) candidates.add(pos.immutable());
        }
        candidates.sort(Comparator.comparingDouble((BlockPos pos) -> eye.distanceToSqr(pos.getCenter())));
        for (int i = 0; i < Math.min(MAGMA_CANDIDATE_LIMIT, candidates.size()); i++) {
            BlockPos pos = candidates.get(i), stand = pos.above();
            List<BlockPos> route = findPath(access, start, stand, false, MAGMA_MAX_VISITED_NODES);
            if (!route.isEmpty() && route.get(route.size() - 1).equals(stand)) return pos;
        }
        return null;
    }
    public static boolean isVisibleMagmaOxygen(AquaticContext.Access access, Vec3 eye, BlockPos pos) {
        BlockPos stand = pos.above();
        boolean visible = AquaticContext.isDownwardBubble(access, stand) ? directLine(access, eye, stand.getCenter())
                : clearLine(access, eye, stand.getCenter());
        return isMagmaOxygen(access, pos) && visible;
    }
    public static boolean isMagmaOxygen(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos) && access.stateAt(pos) != null && access.stateAt(pos).is(Blocks.MAGMA_BLOCK)
                && access.isLoaded(pos.above()) && access.isLoaded(pos.above(2))
                && access.waterAt(pos.above()) && access.waterAt(pos.above(2))
                && access.clearAt(pos.above()) && access.clearAt(pos.above(2));
    }
    public record Edge(BlockPos to, double cost) {}
    private record QueueEntry(BlockPos pos, double f, double g, long order) {}
}
