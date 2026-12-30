package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.PathNavigationRegion;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.level.pathfinder.PathFinder;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Synchronous vanilla pathfinding over a live server region, with immutable route snapshots. */
public final class VanillaPathfinder {
    public static final int REFRESH_INTERVAL_TICKS = 15;
    public static final int HORIZON_RADIUS = 16;
    public static final int MAX_VISITED_NODES = 1500;
    public static final double TARGET_MOVE_THRESHOLD = 2.5;
    static final double PARTIAL_ROUTE_REFRESH_DISTANCE = 3.5;
    static final int MAX_BREADCRUMB_ATTEMPTS = 4;
    private static final int REACH_RANGE = 1;
    private static final int GROUND_SEARCH_DEPTH = 32;
    private static final float VISITED_NODES_MULTIPLIER = 1.0F;
    private final FollowPathEvaluator evaluator = new FollowPathEvaluator();
    private final PathFinder pathFinder;
    private final PlayerBreadcrumbTracker breadcrumbs = new PlayerBreadcrumbTracker();
    private ServerLevel proxyLevel;
    private ServerLevel routeLevel;
    private Mob proxy;
    private List<BlockPos> route = List.of();
    private boolean routeReachable;
    private boolean partialRoute;
    private BlockPos lastGoal;
    private Vec3 lastTargetPosition;
    private long lastRefreshTick = Long.MIN_VALUE;
    public VanillaPathfinder() { this(false); }
    public VanillaPathfinder(boolean canFloat) {
        evaluator.setCanPassDoors(true);
        evaluator.setCanOpenDoors(false);
        evaluator.setCanFloat(canFloat);
        pathFinder = new PathFinder(evaluator, MAX_VISITED_NODES);
    }
    /** Recalculate only for a moved target or the periodic refresh, then publish the current route. */
    public List<BlockPos> update(CompanionPlayer self, ServerPlayer target) { return update(self, target, null); }
    public List<BlockPos> update(CompanionPlayer self, ServerPlayer target, BlockPos goal) {
        track(self, target);
        ServerLevel level = self.serverLevel();
        if (routeLevel != level) {
            routeLevel = level; lastGoal = null; lastTargetPosition = null;
            lastRefreshTick = Long.MIN_VALUE; partialRoute = false;
        }
        long tick = level.getServer().getTickCount();
        boolean followTarget = goal == null;
        if (goal == null) goal = resolveGroundGoal(level, target);
        Vec3 targetPosition = target.position();
        boolean complete = routeReachable && !partialRoute;
        if (shouldRefresh(lastTargetPosition, targetPosition, lastRefreshTick, tick, complete, route, self.position())
                || !goal.equals(lastGoal)) {
            route = calculateFollowRoute(self, target, goal, followTarget);
            lastGoal = goal; lastTargetPosition = targetPosition; lastRefreshTick = tick;
            CompanionDebugEvents.log("VanillaPathfinder", "target=" + goal + " nodes=" + route.size());
        }
        publish(self, target);
        return route;
    }
    /** Tracks supported player positions even while the companion uses the separate water router. */
    void track(CompanionPlayer self, ServerPlayer target) { breadcrumbs.update(self, target); }
    /** Resolve an airborne player to the standing position above the first collidable support below. */
    public static BlockPos resolveGroundGoal(ServerLevel level, ServerPlayer target) {
        BlockPos targetPos = target.blockPosition();
        boolean airborne = !target.onGround() && !FollowShoreExitPolicy.isTargetInWater(level, target);
        return resolveGroundGoal(targetPos, groundColumns(targetPos, target.getBoundingBox()), airborne,
                pos -> level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty());
    }
    static List<BlockPos> groundColumns(BlockPos target, AABB box) {
        List<BlockPos> columns = new ArrayList<>();
        columns.add(target);
        addGroundColumn(columns, target.getY(), box.minX, box.minZ);
        addGroundColumn(columns, target.getY(), box.minX, box.maxZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.minZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.maxZ);
        return columns;
    }
    private static void addGroundColumn(List<BlockPos> columns, int y, double x, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!columns.contains(pos)) columns.add(pos);
    }
    static BlockPos resolveGroundGoal(BlockPos target, boolean airborne, Function<BlockPos, Boolean> solidGround) {
        return resolveGroundGoal(target, List.of(target), airborne, solidGround);
    }
    static BlockPos resolveGroundGoal(BlockPos target, List<BlockPos> columns, boolean airborne,
                                      Function<BlockPos, Boolean> solidGround) {
        if (!airborne) return target;
        for (int distance = 0; distance <= GROUND_SEARCH_DEPTH; distance++) {
            for (BlockPos column : columns) {
                BlockPos candidate = column.below(distance);
                if (solidGround.apply(candidate)) return candidate.above();
            }
        }
        return target;
    }
    /** Calculate one bounded path on the server thread; the proxy is never added to the level. */
    public List<BlockPos> calculate(CompanionPlayer self, BlockPos goal) {
        ServerLevel level = self.serverLevel();
        Mob mob = proxy(self, level);
        BlockPos start = mob.blockPosition();
        float effectiveRange = Math.min((float) self.getBlackboard().followRange, HORIZON_RADIUS);
        int regionRadius = regionRadius(effectiveRange);
        PathNavigationRegion region = new PathNavigationRegion(level,
                start.offset(-regionRadius, -regionRadius, -regionRadius),
                start.offset(regionRadius, regionRadius, regionRadius));
        evaluator.setCanOpenDoors(true);
        try {
            List<BlockPos> nodes = findRoute(region, mob, goal, effectiveRange);
            if (shouldUseDoorFallback(nodes)) {
                evaluator.setCanOpenDoors(false);
                nodes = findRoute(region, mob, goal, effectiveRange);
            }
            return nodes;
        } finally { evaluator.setCanOpenDoors(false); }
    }
    private List<BlockPos> calculateFollowRoute(CompanionPlayer self, ServerPlayer target,
                                                BlockPos goal, boolean followTarget) {
        boolean above = followTarget && target.getY() >= self.getY() + PlayerBreadcrumbTracker.VERTICAL_TRIGGER;
        boolean triedBreadcrumbs = above;
        if (above) {
            List<BlockPos> fallback = breadcrumbRoute(self);
            if (!fallback.isEmpty()) { partialRoute = true; return fallback; }
        }
        BlockPos projected = interimGoal(self.blockPosition(), goal);
        partialRoute = !projected.equals(goal);
        List<BlockPos> nodes = calculate(self, projected);
        boolean segmentReachable = routeReachable;
        boolean complete = segmentReachable && !partialRoute;
        if (followTarget && !triedBreadcrumbs
                && PlayerBreadcrumbTracker.shouldUseBreadcrumbGoal(target.getY(), self.getY(), complete)) {
            List<BlockPos> fallback = breadcrumbRoute(self);
            if (!fallback.isEmpty()) { partialRoute = true; return fallback; }
            routeReachable = segmentReachable;
        }
        return nodes;
    }
    private List<BlockPos> breadcrumbRoute(CompanionPlayer self) {
        List<BlockPos> candidates = breadcrumbs.candidates(self.position(), HORIZON_RADIUS);
        int attempts = Math.min(candidates.size(), MAX_BREADCRUMB_ATTEMPTS);
        for (int index = 0; index < attempts; index++) {
            List<BlockPos> nodes = calculate(self, candidates.get(index));
            if (routeReachable && !nodes.isEmpty()) return nodes;
        }
        return List.of();
    }
    /** Project a distant goal to a 15-block segment, leaving one block inside the horizon. */
    static BlockPos interimGoal(BlockPos start, BlockPos target) {
        double dx = target.getX() - (double) start.getX(), dy = target.getY() - (double) start.getY(),
                dz = target.getZ() - (double) start.getZ();
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= HORIZON_RADIUS) return target;
        double scale = (HORIZON_RADIUS - 1.0) / distance;
        return start.offset((int) Math.round(dx * scale), (int) Math.round(dy * scale), (int) Math.round(dz * scale));
    }
    private List<BlockPos> findRoute(PathNavigationRegion region, Mob mob, BlockPos goal, float followRange) {
        Path path = pathFinder.findPath(region, mob, Set.of(goal), pathDistance(followRange), REACH_RANGE,
                VISITED_NODES_MULTIPLIER);
        if (path == null) { routeReachable = false; return List.of(); }
        routeReachable = path.canReach();
        List<BlockPos> nodes = new ArrayList<>(path.getNodeCount());
        for (int i = 0; i < path.getNodeCount(); i++) nodes.add(path.getNodePos(i).immutable());
        return immutableRoute(nodes);
    }
    static boolean shouldUseDoorFallback(List<BlockPos> route) { return route.isEmpty(); }
    static int regionRadius(float followRange) { return (int) Math.ceil(Math.min(followRange, HORIZON_RADIUS)); }
    static float pathDistance(float followRange) { return Math.min(followRange, HORIZON_RADIUS); }
    static float waterMalus(boolean waterPathfinding, float fallback) { return waterPathfinding ? 0.0F : fallback; }
    public boolean isRouteReachable() { return routeReachable; }
    public void cancel() {
        route = List.of(); routeReachable = false; partialRoute = false; lastGoal = null;
        lastTargetPosition = null; lastRefreshTick = Long.MIN_VALUE; proxy = null;
        proxyLevel = null; routeLevel = null;
    }
    static boolean shouldRefresh(Vec3 previousTarget, Vec3 target, long previousTick, long tick) {
        if (previousTarget == null) return true;
        if (tick - previousTick >= REFRESH_INTERVAL_TICKS) return true;
        return previousTarget.distanceToSqr(target) > TARGET_MOVE_THRESHOLD * TARGET_MOVE_THRESHOLD;
    }
    static boolean shouldRefresh(Vec3 previousTarget, Vec3 target, long previousTick, long tick,
                                 boolean routeReachable, List<BlockPos> route, Vec3 selfPos) {
        return shouldRefreshPartialRoute(routeReachable, route, selfPos)
                || shouldRefresh(previousTarget, target, previousTick, tick);
    }
    static boolean shouldRefreshPartialRoute(boolean routeReachable, List<BlockPos> route, Vec3 selfPos) {
        if (routeReachable || route.isEmpty()) return false;
        BlockPos lastNode = route.get(route.size() - 1);
        double distance = PARTIAL_ROUTE_REFRESH_DISTANCE;
        return selfPos.distanceToSqr(lastNode.getBottomCenter()) <= distance * distance;
    }
    static List<BlockPos> immutableRoute(List<BlockPos> nodes) {
        if (nodes == null || nodes.isEmpty()) return List.of();
        List<BlockPos> copy = new ArrayList<>(nodes.size());
        for (BlockPos node : nodes) copy.add(node.immutable());
        return List.copyOf(copy);
    }
    private Mob proxy(CompanionPlayer self, ServerLevel level) {
        boolean swimProxy = FollowPathfindingProxy.shouldUseSwimmingProxy(self, evaluator.isFloatAllowed());
        if (proxyLevel != level || proxy == null || (proxy instanceof FollowPathfindingProxy) != swimProxy) {
            proxyLevel = level;
            proxy = swimProxy ? new FollowPathfindingProxy(level) : new Zombie(EntityType.ZOMBIE, level);
        }
        proxy.setPos(self.getX(), self.getY(), self.getZ());
        proxy.setOnGround(true);
        FollowPathfindingProxy.prepare(proxy, swimProxy);
        if (evaluator.isFloatAllowed()) {
            proxy.setPathfindingMalus(PathType.WATER, waterMalus(true, proxy.getPathfindingMalus(PathType.WATER)));
            proxy.setPathfindingMalus(PathType.WATER_BORDER,
                    waterMalus(true, proxy.getPathfindingMalus(PathType.WATER_BORDER)));
        }
        return proxy;
    }
    private void publish(CompanionPlayer self, ServerPlayer target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target.position(), route, eye, eye.add(self.getLookAngle().scale(8.0))));
    }
}
