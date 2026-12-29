package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/** Finds and writes a three-dimensional escape from a blocked underwater cave. */
final class FollowAirEscape {
    static final int ESCAPE_RADIUS = 12;
    static final int ESCAPE_DOWN = 4;
    static final int ESCAPE_UP = 2;

    private FollowAirEscape() {
    }

    static Iterable<BlockPos> candidates(BlockPos eye) {
        return BlockPos.betweenClosed(eye.offset(-ESCAPE_RADIUS, -ESCAPE_DOWN, -ESCAPE_RADIUS),
                eye.offset(ESCAPE_RADIUS, ESCAPE_UP, ESCAPE_RADIUS));
    }

    static BlockPos find(CompanionPlayer self, BlockPos eye) {
        return find(self, eye, null);
    }

    static BlockPos find(CompanionPlayer self, BlockPos eye, BlockPos excluded) {
        return findExcluding(self, eye, pos -> pos.equals(excluded));
    }

    private static BlockPos findExcluding(CompanionPlayer self, BlockPos eye, Predicate<BlockPos> excluded) {
        ServerLevel level = self.serverLevel();
        Vec3 origin = self.position();
        List<BlockPos> valid = new ArrayList<>();
        for (BlockPos pos : WaterSurfaceFinder.find(level, eye, ESCAPE_RADIUS)) {
            if (origin.distanceToSqr(pos.getCenter()) > 1.0E-6
                    && isCandidate(water(level, pos), clear(level, pos), clear(level, pos.above()))) {
                valid.add(pos.immutable());
            }
        }
        valid.sort(Comparator.comparingDouble((BlockPos pos) -> origin.distanceToSqr(pos.getCenter())));
        WaterAStarPathfinder probe = new WaterAStarPathfinder();
        for (BlockPos pos : valid) {
            if (excluded.test(pos)) continue;
            probe.calculate(self, pos);
            if (probe.isRouteReachable()) return pos;
        }
        return null;
    }

    static BlockPos selectAlternative(Vec3 origin, List<BlockPos> valid, BlockPos excluded,
                                      Predicate<BlockPos> open, Predicate<BlockPos> reachable) {
        return select(origin, valid, pos -> !pos.equals(excluded) && open.test(pos), reachable);
    }

    static BlockPos select(Vec3 origin, List<BlockPos> valid, Predicate<BlockPos> open,
                           Predicate<BlockPos> reachable) {
        BlockPos direct = nearest(origin, valid, pos -> open.test(pos) && reachable.test(pos));
        return direct != null ? direct : nearest(origin, valid, open);
    }

    /** Kept for callers of the old helper; open sky alone is not a surface. */
    static boolean hasOpenExit(boolean openSurface, boolean openSky) {
        return openSurface;
    }

    static BlockPos nearest(Vec3 origin, Iterable<BlockPos> candidates, Predicate<BlockPos> valid) {
        BlockPos nearest = null;
        double best = Double.MAX_VALUE;
        for (BlockPos pos : candidates) {
            if (!valid.test(pos)) continue;
            double distance = origin.distanceToSqr(pos.getCenter());
            if (distance < best) {
                best = distance;
                nearest = pos.immutable();
            }
        }
        return nearest;
    }

    static boolean isCandidate(boolean water, boolean clear, boolean clearAbove) {
        return water && clear && clearAbove;
    }

    static boolean isValidExit(CompanionPlayer self, BlockPos eye, BlockPos pos) {
        ServerLevel level = self.serverLevel();
        if (!isCandidate(water(level, pos), clear(level, pos), clear(level, pos.above()))) return false;
        return WaterSurfaceFinder.isOpenSurface(level, pos);
    }

    static EscapeInput input(Vec3 selfPos, BlockPos target) {
        Vec3 direction = target.getCenter().subtract(selfPos);
        return new EscapeInput(Pose.SWIMMING, FollowAscentPolicy.sprinting(direction, true),
                FollowAscentPolicy.forward(direction, 1.0F), direction,
                FollowAscentPolicy.verticalSpeed(direction, FollowWaterController.divingVerticalSpeed(direction.y)));
    }

    static boolean swim(CompanionPlayer self, BlockPos target) {
        return swim(self, target.getCenter().subtract(self.position()));
    }

    static boolean swim(CompanionPlayer self, BlockPos target, FollowWaterRoute route) {
        BlockPos eye = BlockPos.containing(self.getX(), self.getEyeY(), self.getZ());
        Set<BlockPos> attempted = new HashSet<>();
        while (target != null && attempted.add(target)) {
            boolean stalled = route.escapeStalled(self);
            if (stalled || !isValidExit(self, eye, target)) {
                route.reset();
                target = findExcluding(self, eye, attempted::contains);
                continue;
            }
            route.rememberEscapeGoal(target);
            if (FollowSteering.clearLine(self, target.getCenter())) {
                if (swim(self, target)) return true;
                route.reset();
                target = findExcluding(self, eye, attempted::contains);
                continue;
            }
            Vec3 direction = route.escapeDirection(self, target);
            if (direction.lengthSqr() > 1.0E-6) return swim(self, direction);
            route.reset();
            target = findExcluding(self, eye, attempted::contains);
        }
        return false;
    }

    static boolean swim(CompanionPlayer self, Vec3 direction) {
        EscapeInput input = new EscapeInput(Pose.SWIMMING, FollowAscentPolicy.sprinting(direction, true),
                FollowAscentPolicy.forward(direction, 1.0F), direction,
                FollowAscentPolicy.verticalSpeed(direction, FollowWaterController.divingVerticalSpeed(direction.y)));
        if (input.direction.lengthSqr() <= 1.0E-6) return false;
        write(self, input, true);
        return true;
    }

    private static void write(CompanionPlayer self, EscapeInput input, boolean face) {
        FollowModule.clearInputs(self);
        FollowWaterController.setSwimmingState(self, true);
        self.setSwimming(true);
        self.setPose(input.pose());
        self.getBlackboard().aiSwimming = true;
        self.getBlackboard().aiStandingUnderwater = false;
        if (face) FollowRotation.faceNode(self, input.direction);
        FollowAscentPolicy.writeVertical(self, input.direction, input.forward(), input.sprinting(), false, false,
                input.verticalSpeed());
    }

    private static boolean water(ServerLevel level, BlockPos pos) {
        return level.getFluidState(pos).is(FluidTags.WATER);
    }

    private static boolean clear(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    record EscapeInput(Pose pose, boolean sprinting, float forward, Vec3 direction, double verticalSpeed) {
    }
}
