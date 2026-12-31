package com.povrax.aicompanion.navigation.terrain;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.FollowModule;
import com.povrax.aicompanion.navigation.VanillaPathfinder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Connects bounded terrain routes to the existing land follow controller. */
public final class TerrainRouteBridge {
    private static final int REFRESH_TICKS = 15;
    private static final double TARGET_MOVE_THRESHOLD = 2.5;
    private static final double LANDING_DISTANCE = 0.65;
    private final VanillaPathfinder fallback = new VanillaPathfinder();
    private TerrainContext.Access access;
    private CompanionPlayer owner;
    private ServerLevel level;
    private List<BlockPos> route = List.of();
    private BlockPos lastGoal;
    private Vec3 lastTargetPosition;
    private long lastRefreshTick = Long.MIN_VALUE;
    private boolean fallbackMode;
    public List<BlockPos> update(CompanionPlayer self, ServerPlayer target) { CompanionDebugEvents.heartbeat("TERRAIN_ROUTE", "update");
        if (target == null) {
            cancel();
            return route;
        }
        ServerLevel currentLevel = self.serverLevel();
        TerrainContext.Access currentAccess = access(self);
        BlockPos goal = resolveGoal(self, target, currentAccess);
        Vec3 targetPosition = target.position();
        long tick = currentLevel.getServer().getTickCount();
        boolean refresh = lastTargetPosition == null || !goal.equals(lastGoal)
                || targetPosition.distanceToSqr(lastTargetPosition) > TARGET_MOVE_THRESHOLD * TARGET_MOVE_THRESHOLD
                || tick - lastRefreshTick >= REFRESH_TICKS;
        if (refresh) {
            List<BlockPos> candidate = TerrainAStarPathfinder.findPath(currentAccess, self.blockPosition(), goal);
            fallbackMode = target.isInWater() || candidate.isEmpty() || requiresFallback(currentLevel, candidate);
            if (!fallbackMode) route = candidate;
            lastGoal = goal.immutable();
            lastTargetPosition = targetPosition;
            lastRefreshTick = tick;
        }
        if (fallbackMode) {
            route = fallback.update(self, target, goal);
        } else {
            publish(self, target, route);
        }
        CompanionDebugEvents.transition("terrain-route", fallbackMode ? "fallback" : "astar", "goal=" + goal + " nodes=" + route.size()); return route;
    }
    private TerrainContext.Access access(CompanionPlayer self) {
        if (owner != self || level != self.serverLevel()) {
            owner = self;
            level = self.serverLevel();
            access = new TerrainContext(self).access();
            route = List.of();
            lastGoal = null;
            lastTargetPosition = null;
            lastRefreshTick = Long.MIN_VALUE;
            fallbackMode = false;
        }
        return access;
    }
    private BlockPos resolveGoal(CompanionPlayer self, ServerPlayer target, TerrainContext.Access access) {
        BlockPos requested = target.blockPosition();
        if (target.isInWater()) return requested;
        BlockPos resolved = resolveGoal(access, requested, groundColumns(requested, target.getBoundingBox()));
        return resolved.equals(requested) ? VanillaPathfinder.resolveGroundGoal(self.serverLevel(), target) : resolved;
    }

    public void cancel() {
        fallback.cancel();
        route = List.of();
        lastGoal = null;
        lastTargetPosition = null;
        lastRefreshTick = Long.MIN_VALUE;
        fallbackMode = false;
        owner = null;
        level = null;
        access = null;
    }

    public boolean isFallback() {
        return fallbackMode;
    }

    private void publish(CompanionPlayer self, ServerPlayer target, List<BlockPos> route) {
        Vec3 eye = self.getEyePosition();
        CompanionDebugEvents.emitFrame(new CompanionDebugEvents.Frame(
                self.getUUID(), self.getName().getString(), self.position(), self.getBoundingBox(),
                target.position(), route, eye, eye.add(self.getLookAngle().scale(8.0))));
    }

    /** Center and four horizontal hitbox corners are independent support columns. */
    public static List<BlockPos> groundColumns(BlockPos target, AABB box) {
        List<BlockPos> columns = new ArrayList<>();
        columns.add(target.immutable());
        addGroundColumn(columns, target.getY(), box.minX, box.minZ);
        addGroundColumn(columns, target.getY(), box.minX, box.maxZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.minZ);
        addGroundColumn(columns, target.getY(), box.maxX, box.maxZ);
        return List.copyOf(columns);
    }

    private static void addGroundColumn(List<BlockPos> columns, int y, double x, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        if (!columns.contains(pos)) columns.add(pos);
    }

    /** Resolve only the requested immediate support depths, zero and one. */
    public static BlockPos resolveGoal(TerrainContext.Access access, BlockPos target, List<BlockPos> columns) {
        for (int depth = 0; depth <= 1; depth++) {
            for (BlockPos column : columns) {
                BlockPos support = column.below(depth), feet = support.above();
                if (TerrainContext.canWalkOn(access, support) && TerrainContext.canWalkThrough(access, feet)
                        && TerrainContext.canWalkThrough(access, feet.above())) return feet.immutable();
            }
        }
        return target.immutable();
    }

    public static boolean requiresFallback(ServerLevel level, List<BlockPos> route) {
        return requiresFallback(route, pos -> level.isLoaded(pos) && isSpecialBlock(level.getBlockState(pos)));
    }

    public static boolean requiresFallback(List<BlockPos> route, Predicate<BlockPos> special) {
        if (route == null) return true;
        for (BlockPos node : route) {
            if (special.test(node) || special.test(node.above()) || special.test(node.below())) return true;
        }
        return false;
    }

    public static boolean isSpecialBlock(BlockState state) {
        return state != null && (state.getBlock() instanceof DoorBlock || state.getBlock() instanceof TrapDoorBlock
                || state.getBlock() instanceof FenceGateBlock || state.getBlock() instanceof LadderBlock
                || state.is(BlockTags.CLIMBABLE));
    }

    public static boolean isGapEdge(int dx, int dz) {
        int dist = Math.abs(dx) + Math.abs(dz);
        return dist >= 2 && !(Math.abs(dx) == 1 && Math.abs(dz) == 1);
    }

    /** Distance two crosses one gap block; distance four crosses three. */
    public static int gapSize(int dx, int dz) {
        return isGapEdge(dx, dz) ? Math.min(3, Math.max(1, Math.abs(dx) + Math.abs(dz) - 1)) : 0;
    }

    private static boolean fullSpeedGap(int dx, int dz) {
        int dist = Math.abs(dx) + Math.abs(dz), x = Math.abs(dx), z = Math.abs(dz);
        return dist == 3 || dist == 4 && (dx == 0 || dz == 0) || x == 2 && z == 2;
    }
    public static double takeOffLip(int dx, int dz) {
        int dist = Math.abs(dx) + Math.abs(dz);
        if (dist == 2 && (dx == 0 || dz == 0)) return 0.32;
        if (fullSpeedGap(dx, dz)) return dist == 4 && (dx == 0 || dz == 0) ? 0.42 : 0.35;
        return TerrainContext.edgeLip(gapSize(dx, dz) == 3 ? 0.45 : 0.35);
    }
    public static boolean edgeSprint(int dx, int dz) {
        return gapSize(dx, dz) >= 2;
    }

    public static boolean shouldTakeOff(Vec3 position, BlockPos previous, int dx, int dz) {
        return position.subtract(previous.getBottomCenter()).horizontalDistance() + 1.0E-9 >= takeOffLip(dx, dz);
    }

    /** Ordinary rising steps stay on FollowModule's guarded step-up path. */
    public static boolean isStepUp(int dx, int dy, int dz) {
        return dy == 1 && !isGapEdge(dx, dz);
    }

    public static boolean shouldSuppressGapInput(BlockPos current, BlockPos prev, int dx, int dy, int dz) {
        return isGapEdge(dx, dz) && dy >= 0 && !current.equals(prev) && !isStepUp(dx, dy, dz);
    }

    public static Vec3 dampedLandingVelocity(Vec3 velocity) {
        double speed = velocity.horizontalDistance();
        double scale = speed > 1.0E-6 ? TerrainContext.landingDamping(speed) / speed : 0.0;
        return new Vec3(velocity.x * scale, velocity.y, velocity.z * scale);
    }
    public boolean isActiveGapEdge(List<BlockPos> route, int index) {
        if (fallbackMode || route == null || index <= 0 || index >= route.size()) return false;
        BlockPos prev = route.get(index - 1), next = route.get(index);
        int dx = next.getX() - prev.getX(), dy = next.getY() - prev.getY();
        int dz = next.getZ() - prev.getZ();
        return dy >= 0 && isGapEdge(dx, dz) && !isStepUp(dx, dy, dz);
    }
    public static float gapThrottle(int dx, int dz, boolean takeOff) {
        int dist = Math.abs(dx) + Math.abs(dz);
        if (dist == 2) return takeOff ? 0.85F : (dx == 0 || dz == 0) ? 0.75F : 0.65F;
        return 1.0F;
    }
    public static double landingDistance(int dx, int dz) {
        int dist = Math.abs(dx) + Math.abs(dz);
        return dist == 2 || fullSpeedGap(dx, dz) ? LANDING_DISTANCE : 0.75;
    }
    /** Handles terrain gap edges; ordinary ascents retain the guarded follow path. */
    public boolean tickEdge(CompanionPlayer self, List<BlockPos> route, int index) {
        if (fallbackMode || self.isInWater() || route == null || index < 0 || index >= route.size()) return false;
        BlockPos prev = index > 0 ? route.get(index - 1) : self.blockPosition();
        BlockPos next = route.get(index);
        int dx = next.getX() - prev.getX(), dy = next.getY() - prev.getY();
        int dz = next.getZ() - prev.getZ(); CompanionDebugEvents.heartbeat("TERRAIN_GAP", "index=" + index + " delta=" + dx + "," + dy + "," + dz);
        if (dy < 0 || !isGapEdge(dx, dz) || isStepUp(dx, dy, dz)) return false;
        if (self.onGround() && self.blockPosition().equals(next)) return false;
        boolean sprint = edgeSprint(dx, dz);
        float approach = gapThrottle(dx, dz, false), takeoff = gapThrottle(dx, dz, true);
        Vec3 delta = next.getBottomCenter().subtract(self.position());
        FollowModule.face(self, delta);
        boolean grounded = self.onGround();
        if (!grounded && delta.horizontalDistance() <= landingDistance(dx, dz)) return dampLanding(self);
        if (!self.blockPosition().equals(prev)
                && shouldSuppressGapInput(self.blockPosition(), prev, dx, dy, dz)) {
            FollowModule.walk(self, false, sprint, !grounded ? takeoff : approach);
            return true;
        }
        if (!grounded) {
            FollowModule.walk(self, false, sprint, takeoff);
            return true;
        }
        boolean jump = shouldTakeOff(self.position(), prev, dx, dz);
        FollowModule.walk(self, jump, sprint, jump ? takeoff : approach);
        return true;
    }

    private boolean dampLanding(CompanionPlayer self) {
        Vec3 before = self.getDeltaMovement(); self.setDeltaMovement(dampedLandingVelocity(before)); CompanionDebugEvents.trace("GAP_DAMPING", "before=" + before + " after=" + self.getDeltaMovement());
        self.zza = 0.25F;
        self.xxa = 0.0F;
        self.yya = 0.0F;
        self.setJumping(false);
        self.setSprinting(false);
        return true;
    }
}
