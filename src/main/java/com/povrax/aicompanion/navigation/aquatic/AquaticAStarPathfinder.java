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
    public static final int MAX_VISITED_NODES = 1500, HORIZONTAL_RADIUS = 16, VERTICAL_RADIUS = 24;
    public static final int ESCAPE_RADIUS = 12, ESCAPE_DOWN = 4, ESCAPE_UP = 2, MAGMA_OXYGEN_RADIUS = 12;
    private static final List<BlockPos> EMPTY = List.of();
    private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private final AquaticContext.Access access;
    public AquaticAStarPathfinder(AquaticContext context) {
        this(Objects.requireNonNull(context, "context").access());
    }
    public AquaticAStarPathfinder(AquaticContext.Access access) {
        this.access = Objects.requireNonNull(access, "access");
    }
    public List<BlockPos> findPath(BlockPos start, BlockPos goal) { return findPath(start, goal, false); }
    public List<BlockPos> findPath(BlockPos start, BlockPos goal, boolean sprint) {
        return findPath(access, start, goal, sprint);
    }
    public static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal) {
        return findPath(access, start, goal, false);
    }
    public static List<BlockPos> findDirectPath(AquaticContext.Access access, BlockPos start, BlockPos goal) {
        return clearLine(access, start.getCenter(), goal.getCenter())
                ? List.of(start.immutable(), goal.immutable()) : findPath(access, start, goal);
    }
    public static List<BlockPos> findPath(AquaticContext.Access access, BlockPos start, BlockPos goal,
                                          boolean sprint) {
        Objects.requireNonNull(access, "access");
        BlockPos origin = Objects.requireNonNull(start, "start").immutable();
        BlockPos target = Objects.requireNonNull(goal, "goal").immutable();
        if (origin.equals(target)) return isNode(access, origin) ? List.of(origin) : EMPTY;
        boolean goalInside = withinHorizon(origin, target);
        if (!isNode(access, origin) || goalInside && !isNode(access, target)) return EMPTY;
        Map<BlockPos, Double> costs = new HashMap<>();
        Map<BlockPos, BlockPos> parents = new HashMap<>();
        Set<BlockPos> closed = new HashSet<>();
        List<BlockPos> visited = new ArrayList<>();
        PriorityQueue<QueueEntry> open = new PriorityQueue<>(
                Comparator.comparingDouble((QueueEntry entry) -> entry.f).thenComparingLong(QueueEntry::order));
        costs.put(origin, 0.0);
        open.add(new QueueEntry(origin, heuristic(origin, target), 0.0, 0));
        long order = 1;
        int count = 0;
        while (!open.isEmpty() && count < MAX_VISITED_NODES) {
            QueueEntry current = open.poll();
            if (current.g > costs.getOrDefault(current.pos, Double.POSITIVE_INFINITY)) continue;
            if (!closed.add(current.pos)) continue;
            count++;
            visited.add(current.pos);
            if (current.pos.equals(target)) return reconstruct(parents, origin, target);
            for (Edge edge : neighbors(access, current.pos, sprint)) {
                BlockPos next = edge.to().immutable();
                if (!withinHorizon(origin, next) || closed.contains(next)) continue;
                double tentative = current.g + edge.cost();
                if (!Double.isFinite(tentative)
                        || tentative >= costs.getOrDefault(next, Double.POSITIVE_INFINITY)) continue;
                costs.put(next, tentative);
                parents.put(next, current.pos);
                open.add(new QueueEntry(next, tentative + heuristic(next, target), tentative, order++));
            }
        }
        if (!goalInside) {
            BlockPos best = bestSoFar(visited, target);
            if (best != null && !best.equals(origin)) return reconstruct(parents, origin, best);
        }
        return EMPTY;
    }
    public static boolean isNode(AquaticContext.Access access, BlockPos pos) {
        return AquaticContext.isSwimmable(access, pos) || AquaticContext.isSupportedShoreExit(access, pos);
    }
    public static List<Edge> neighbors(AquaticContext.Access access, BlockPos from) {
        return neighbors(access, from, false);
    }
    public static List<Edge> neighbors(AquaticContext.Access access, BlockPos from, boolean sprint) {
        Map<BlockPos, Edge> unique = new LinkedHashMap<>();
        if (!isNode(access, from)) return List.of();
        boolean water = AquaticContext.isSwimmable(access, from);
        for (Direction direction : Direction.values()) {
            BlockPos to = from.relative(direction);
            if (water && AquaticContext.isSwimmable(access, to)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + wallPenalty(access, to)));
            } else if (water && AquaticContext.isSupportedShoreExit(access, from, to)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint)
                        + AquaticContext.SHORE_EXIT_COST));
            } else if (!water && AquaticContext.isSwimmable(access, to)
                    && AquaticContext.isSupportedShoreExit(access, to, from)) {
                put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint)
                        + AquaticContext.SHORE_EXIT_COST));
            }
        }
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos side = from.relative(direction);
            if (water) {
                for (BlockPos to : new BlockPos[]{side, side.above()}) {
                    if (AquaticContext.isSupportedShoreExit(access, from, to)) put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
                }
            } else {
                BlockPos to = side.below();
                if (AquaticContext.isSwimmable(access, to) && AquaticContext.isSupportedShoreExit(access, to, from)) put(unique, new Edge(to.immutable(), AquaticContext.movementCost(sprint) + AquaticContext.SHORE_EXIT_COST));
            }
        }
        if (water) {
            for (int[] diagonal : DIAGONALS) {
                BlockPos to = from.offset(diagonal[0], 0, diagonal[1]);
                if (AquaticContext.isSwimmable(access, to) && clearWater(access, from.offset(diagonal[0], 0, 0))
                        && clearWater(access, from.offset(0, 0, diagonal[1]))) {
                    put(unique, new Edge(to.immutable(), Math.sqrt(2.0) * AquaticContext.movementCost(sprint)
                            + wallPenalty(access, to)));
                }
            }
        }
        return new ArrayList<>(unique.values());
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
        return Math.abs(candidate.getX() - start.getX()) <= HORIZONTAL_RADIUS
                && Math.abs(candidate.getZ() - start.getZ()) <= HORIZONTAL_RADIUS
                && Math.abs(candidate.getY() - start.getY()) <= VERTICAL_RADIUS;
    }
    public static BlockPos bestSoFar(List<BlockPos> nodes, BlockPos goal) {
        if (nodes == null) return null;
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos node : nodes) {
            double distance = heuristic(node, goal);
            if (distance < bestDistance - 1.0E-9) {
                best = node.immutable();
                bestDistance = distance;
            }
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
            if (cursor.equals(start)) {
                Collections.reverse(route);
                return immutableRoute(route);
            }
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
    public static boolean clearLine(AquaticContext.Access access, Vec3 from, Vec3 to) {
        return line(access, from, to, true);
    }
    public static boolean directLine(AquaticContext.Access access, Vec3 from, Vec3 to) {
        return line(access, from, to, false);
    }
    private static boolean line(AquaticContext.Access access, Vec3 from, Vec3 to, boolean waterOnly) {
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 8.0));
        Vec3 delta = to.subtract(from);
        for (int i = 0; i <= steps; i++) {
            BlockPos pos = BlockPos.containing(from.add(delta.scale((double) i / steps)));
            if (!access.isLoaded(pos) || !access.clearAt(pos)
                    || !access.noCollision(AquaticContext.swimBox(pos))
                    || AquaticContext.isMagmaHazard(access, pos)) return false;
            if (waterOnly && !AquaticContext.isSwimmable(access, pos)) return false;
        }
        return true;
    }
    /** Returns the nearest reachable open surface in the bounded air-escape band. */
    public static BlockPos findAirEscape(AquaticContext.Access access, BlockPos eye) {
        BlockPos start = isNode(access, eye) ? eye : eye.below();
        if (!isNode(access, start)) return null;
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(eye.offset(-ESCAPE_RADIUS, -ESCAPE_DOWN, -ESCAPE_RADIUS),
                eye.offset(ESCAPE_RADIUS, ESCAPE_UP, ESCAPE_RADIUS))) {
            if (AquaticContext.isOpenWaterSurface(access, pos)) candidates.add(pos.immutable());
        }
        candidates.sort(Comparator.comparingDouble((BlockPos pos) -> eye.getCenter().distanceToSqr(pos.getCenter())));
        for (BlockPos candidate : candidates) {
            List<BlockPos> route = findPath(access, start, candidate);
            if (!route.isEmpty() && route.get(route.size() - 1).equals(candidate)) return candidate;
        }
        return null;
    }
    /** Returns the nearest reachable magma with two clear water blocks above it. */
    public static BlockPos findMagmaOxygen(AquaticContext.Access access, BlockPos eye) {
        BlockPos start = isNode(access, eye) ? eye : eye.below();
        if (!isNode(access, start)) return null;
        List<BlockPos> candidates = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(eye.offset(-MAGMA_OXYGEN_RADIUS, -MAGMA_OXYGEN_RADIUS, -MAGMA_OXYGEN_RADIUS),
                eye.offset(MAGMA_OXYGEN_RADIUS, MAGMA_OXYGEN_RADIUS, MAGMA_OXYGEN_RADIUS))) {
            if (eye.getCenter().distanceToSqr(pos.getCenter()) <= MAGMA_OXYGEN_RADIUS * MAGMA_OXYGEN_RADIUS
                    && isMagmaOxygen(access, pos) && isNode(access, pos.above())) candidates.add(pos.immutable());
        }
        candidates.sort(Comparator.comparingDouble((BlockPos pos) -> eye.getCenter().distanceToSqr(pos.getCenter())));
        for (BlockPos pos : candidates) {
            BlockPos stand = pos.above();
            List<BlockPos> route = findPath(access, start, stand);
            if (!route.isEmpty() && route.get(route.size() - 1).equals(stand)) return pos;
        }
        return null;
    }
    public static boolean isMagmaOxygen(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos) && access.stateAt(pos) != null && access.stateAt(pos).is(Blocks.MAGMA_BLOCK)
                && access.isLoaded(pos.above()) && access.isLoaded(pos.above(2))
                && access.waterAt(pos.above()) && access.waterAt(pos.above(2))
                && access.clearAt(pos.above()) && access.clearAt(pos.above(2));
    }
    public record Edge(BlockPos to, double cost) {
    }
    private record QueueEntry(BlockPos pos, double f, double g, long order) {
    }
}
