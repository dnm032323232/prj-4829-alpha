package com.povrax.aicompanion.navigation;
import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import java.util.function.ToDoubleFunction;
/** Synchronous vanilla pathfinding over a live server region, with immutable route snapshots. */
public final class VanillaPathfinder {
    public static final int REFRESH_INTERVAL_TICKS = 15;
    public static final double TARGET_MOVE_THRESHOLD = 2.5;
    static final double PARTIAL_ROUTE_REFRESH_DISTANCE = 2.0;
    static final int MAX_VISITED_NODES = 4000;
    private static final int REACH_RANGE = 1, GROUND_SEARCH_DEPTH = 32, IMMEDIATE_DEPTH = 1;
    private static final int LOCAL_HORIZONTAL_RADIUS = 8, LOCAL_VERTICAL_RADIUS = 6;
    private static final float VISITED_NODES_MULTIPLIER = 1.0F;
    private final FollowPathEvaluator evaluator = new FollowPathEvaluator();
    private final PathFinder pathFinder;
    private ServerLevel proxyLevel, routeLevel;
    private Mob proxy;
    private List<BlockPos> route = List.of();
    private boolean routeReachable;
    private BlockPos lastGoal;
    private Vec3 lastTargetPosition;
    private long lastRefreshTick = Long.MIN_VALUE;
    public VanillaPathfinder() { this(false); }
    public VanillaPathfinder(boolean canFloat) {
        evaluator.setCanPassDoors(true); evaluator.setCanOpenDoors(false); evaluator.setCanFloat(canFloat);
        pathFinder = new PathFinder(evaluator, MAX_VISITED_NODES);
    }
    /** Recalculate only for a moved target or the periodic refresh, then publish the current route. */
    public List<BlockPos> update(CompanionPlayer self, ServerPlayer target) { return update(self, target, null); }
    public List<BlockPos> update(CompanionPlayer self, ServerPlayer target, BlockPos goal) {
        ServerLevel level = self.serverLevel();
        if (routeLevel != level) {
            routeLevel = level; lastGoal = null; lastTargetPosition = null; lastRefreshTick = Long.MIN_VALUE;
        }
        long tick = level.getServer().getTickCount();
        if (goal == null) goal = resolveGroundGoal(level, target);
        Vec3 targetPosition = target.position();
        if (shouldRefresh(lastTargetPosition, targetPosition, lastRefreshTick, tick, routeReachable, route, self.position())
                || !goal.equals(lastGoal)) {
            route = calculate(self, goal); lastGoal = goal; lastTargetPosition = targetPosition; lastRefreshTick = tick;
            CompanionDebugEvents.log("VanillaPathfinder", "target=" + goal + " nodes=" + route.size());
        }
        publish(self, target); return route;
    }
    /** Resolve airborne or elevated goals to immediate support, then a nearby platform at target height. */
    public static BlockPos resolveGroundGoal(ServerLevel level, ServerPlayer target) {
        BlockPos targetPos = target.blockPosition();
        if (FollowShoreExitPolicy.isTargetInWater(level, target)) return targetPos;
        boolean airborne = !target.onGround();
        return resolveGroundGoal(targetPos, groundColumns(targetPos, target.getBoundingBox()), airborne,
                pos -> level.isLoaded(pos) && hasCollision(level, pos), pos -> supportTop(level, pos),
                pos -> level.isLoaded(pos) && !hasCollision(level, pos));
    }
    private static boolean hasCollision(ServerLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }
    private static double supportTop(ServerLevel level, BlockPos pos) {
        return pos.getY() + level.getBlockState(pos).getCollisionShape(level, pos).max(Direction.Axis.Y);
    }
    static List<BlockPos> groundColumns(BlockPos target, AABB box) {
        List<BlockPos> columns = new ArrayList<>(); columns.add(target);
        addGroundColumn(columns, target.getY(), box.minX, box.minZ); addGroundColumn(columns, target.getY(), box.minX, box.maxZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.minZ); addGroundColumn(columns, target.getY(), box.maxX, box.maxZ);
        return columns;
    }
    private static void addGroundColumn(List<BlockPos> columns, int y, double x, double z) {
        BlockPos pos = BlockPos.containing(x, y, z); if (!columns.contains(pos)) columns.add(pos);
    }
    static BlockPos resolveGroundGoal(BlockPos target, boolean airborne, Function<BlockPos, Boolean> solidGround) {
        return resolveGroundGoal(target, List.of(target), airborne, solidGround);
    }
    static BlockPos resolveGroundGoal(BlockPos target, List<BlockPos> columns, boolean airborne,
                                      Function<BlockPos, Boolean> solidGround) {
        return resolveGroundGoal(target, columns, airborne, solidGround, pos -> pos.getY() + 1.0, pos -> !solidGround.apply(pos));
    }
    static BlockPos resolveGroundGoal(BlockPos target, List<BlockPos> columns, boolean airborne,
                                      Function<BlockPos, Boolean> solidGround, ToDoubleFunction<BlockPos> supportTop,
                                      Function<BlockPos, Boolean> clearBody) {
        boolean elevated = airborne || isAtLeastTwoBlocksAboveFloor(target, columns, solidGround, supportTop, clearBody);
        if (!airborne && !elevated) return target;
        for (int distance = 0; distance <= IMMEDIATE_DEPTH; distance++) for (BlockPos column : columns) {
            BlockPos support = column.below(distance);
            if (validSupport(support, solidGround, supportTop, clearBody)) return support.above();
        }
        BlockPos best = null; double bestScore = Double.POSITIVE_INFINITY;
        BlockPos min = target.offset(-LOCAL_HORIZONTAL_RADIUS, -LOCAL_VERTICAL_RADIUS, -LOCAL_HORIZONTAL_RADIUS);
        BlockPos max = target.offset(LOCAL_HORIZONTAL_RADIUS, LOCAL_VERTICAL_RADIUS, LOCAL_HORIZONTAL_RADIUS);
        for (BlockPos support : BlockPos.betweenClosed(min, max)) {
            if (!validSupport(support, solidGround, supportTop, clearBody)) continue;
            double top = supportTop.applyAsDouble(support);
            if (!airborne && target.getY() - top >= 2.0) continue;
            double dx = support.getX() - target.getX(), dz = support.getZ() - target.getZ();
            double score = Math.abs(top - target.getY()) * 2.5 + Math.hypot(dx, dz);
            if (score < bestScore) { best = support.immutable(); bestScore = score; }
        }
        if (best != null) return best.above();
        if (airborne) for (int distance = 0; distance <= GROUND_SEARCH_DEPTH; distance++) for (BlockPos column : columns) {
            BlockPos support = column.below(distance);
            if (validSupport(support, solidGround, supportTop, clearBody)) return support.above();
        }
        return target;
    }
    private static boolean isAtLeastTwoBlocksAboveFloor(BlockPos target, List<BlockPos> columns,
            Function<BlockPos, Boolean> solidGround, ToDoubleFunction<BlockPos> supportTop,
            Function<BlockPos, Boolean> clearBody) {
        for (BlockPos column : columns) for (int distance = 0; distance <= GROUND_SEARCH_DEPTH; distance++) {
            BlockPos support = column.below(distance);
            if (validSupport(support, solidGround, supportTop, clearBody))
                return target.getY() - supportTop.applyAsDouble(support) >= 2.0;
        }
        return false;
    }
    private static boolean validSupport(BlockPos support, Function<BlockPos, Boolean> solidGround,
                                        ToDoubleFunction<BlockPos> supportTop, Function<BlockPos, Boolean> clearBody) {
        return solidGround.apply(support) && Double.isFinite(supportTop.applyAsDouble(support))
                && clearBody.apply(support.above()) && clearBody.apply(support.above(2));
    }
    /** Calculate one path on the server thread; the proxy is deliberately never added to the level. */
    public List<BlockPos> calculate(CompanionPlayer self, BlockPos goal) {
        ServerLevel level = self.serverLevel(); Mob mob = proxy(self, level); BlockPos start = mob.blockPosition();
        float followRange = (float) self.getBlackboard().followRange, effectiveRange = Math.min(followRange, 40.0F);
        int regionRadius = regionRadius(effectiveRange);
        PathNavigationRegion region = new PathNavigationRegion(level, start.offset(-regionRadius, -regionRadius, -regionRadius),
                start.offset(regionRadius, regionRadius, regionRadius));
        evaluator.setCanOpenDoors(true);
        try {
            List<BlockPos> nodes = findRoute(region, mob, goal, effectiveRange);
            if (shouldUseDoorFallback(nodes)) { evaluator.setCanOpenDoors(false); nodes = findRoute(region, mob, goal, effectiveRange); }
            return nodes;
        } finally { evaluator.setCanOpenDoors(false); }
    }
    private List<BlockPos> findRoute(PathNavigationRegion region, Mob mob, BlockPos goal, float followRange) {
        evaluator.resetParkourEvaluationBudget();
        Path path = pathFinder.findPath(region, mob, Set.of(goal), pathDistance(followRange), REACH_RANGE, VISITED_NODES_MULTIPLIER);
        if (path == null) { routeReachable = false; return List.of(); }
        routeReachable = path.canReach(); List<BlockPos> nodes = new ArrayList<>(path.getNodeCount());
        for (int i = 0; i < path.getNodeCount(); i++) nodes.add(path.getNodePos(i).immutable());
        return immutableRoute(nodes);
    }
    static boolean shouldUseDoorFallback(List<BlockPos> route) { return route.isEmpty(); }
    static int regionRadius(float followRange) { return (int) Math.ceil(Math.min(followRange, 40.0F) + 8); }
    static float pathDistance(float followRange) { return Math.min(followRange, 40.0F) * 1.5F; }
    static float waterMalus(boolean waterPathfinding, float fallback) { return waterPathfinding ? 0.0F : fallback; }
    public boolean isRouteReachable() { return routeReachable; }
    public boolean isFloatAllowed() { return evaluator.isFloatAllowed(); }
    public void cancel() {
        route = List.of(); routeReachable = false; lastGoal = null; lastTargetPosition = null; lastRefreshTick = Long.MIN_VALUE;
        proxy = null; proxyLevel = null; routeLevel = null;
    }
    static boolean shouldRefresh(Vec3 previousTarget, Vec3 target, long previousTick, long tick) {
        if (previousTarget == null) return true;
        if (tick - previousTick >= REFRESH_INTERVAL_TICKS) return true;
        return previousTarget.distanceToSqr(target) > TARGET_MOVE_THRESHOLD * TARGET_MOVE_THRESHOLD;
    }
    static boolean shouldRefresh(Vec3 previousTarget, Vec3 target, long previousTick, long tick,
                                 boolean routeReachable, List<BlockPos> route, Vec3 selfPos) {
        return shouldRefreshPartialRoute(routeReachable, route, selfPos) || shouldRefresh(previousTarget, target, previousTick, tick);
    }
    static boolean shouldRefreshPartialRoute(boolean routeReachable, List<BlockPos> route, Vec3 selfPos) {
        if (routeReachable || route.isEmpty()) return false;
        BlockPos lastNode = route.get(route.size() - 1); double distance = PARTIAL_ROUTE_REFRESH_DISTANCE;
        return selfPos.distanceToSqr(lastNode.getBottomCenter()) <= distance * distance;
    }
    static List<BlockPos> immutableRoute(List<BlockPos> nodes) {
        if (nodes == null || nodes.isEmpty()) return List.of();
        List<BlockPos> copy = new ArrayList<>(nodes.size()); for (BlockPos node : nodes) copy.add(node.immutable());
        return List.copyOf(copy);
    }
    private Mob proxy(CompanionPlayer self, ServerLevel level) {
        boolean swimProxy = FollowPathfindingProxy.shouldUseSwimmingProxy(self, evaluator.isFloatAllowed());
        if (proxyLevel != level || proxy == null || (proxy instanceof FollowPathfindingProxy) != swimProxy) {
            proxyLevel = level; proxy = swimProxy ? new FollowPathfindingProxy(level) : new Zombie(EntityType.ZOMBIE, level);
        }
        evaluator.setParkourGrounded(self.onGround()); proxy.setPos(self.getX(), self.getY(), self.getZ()); proxy.setOnGround(true);
        FollowPathfindingProxy.prepare(proxy, swimProxy);
        if (evaluator.isFloatAllowed()) {
            proxy.setPathfindingMalus(PathType.WATER, waterMalus(true, proxy.getPathfindingMalus(PathType.WATER)));
            proxy.setPathfindingMalus(PathType.WATER_BORDER, waterMalus(true, proxy.getPathfindingMalus(PathType.WATER_BORDER)));
        }
        return proxy;
    }
    private void publish(CompanionPlayer self, ServerPlayer target) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(self.getUUID(), self.getName().getString(), self.position(),
                self.getBoundingBox(), target.position(), route, eye, eye.add(self.getLookAngle().scale(8.0))));
    }
}
