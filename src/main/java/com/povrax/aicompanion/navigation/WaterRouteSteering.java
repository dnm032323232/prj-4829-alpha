package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.function.Predicate;

/** Water-only pure-pursuit steering over the active A* route. */
final class WaterRouteSteering {
    static final int LOOK_AHEAD_NODES = 3;

    private WaterRouteSteering() {
    }

    static Vec3 direction(CompanionPlayer self, List<BlockPos> route, int nodeIndex, boolean underwater) {
        if (nodeIndex < 0 || nodeIndex >= route.size()) return Vec3.ZERO;
        BlockPos next = route.get(nodeIndex);
        boolean centerNext = FollowWaterCentering.shouldCenterNext(self, self.blockPosition(), next);
        return direction(route, nodeIndex, self.position(), underwater, centerNext,
                target -> FollowSteering.clearLine(self, target),
                pos -> FollowWaterCentering.hasSolidCeiling(self.serverLevel(), pos));
    }

    static Vec3 direction(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater,
                          Predicate<Vec3> clearLine) {
        return direction(route, nodeIndex, selfPos, underwater, false, clearLine);
    }

    static Vec3 direction(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater,
                          boolean centerNext, Predicate<Vec3> clearLine) {
        return direction(route, nodeIndex, selfPos, underwater, centerNext, clearLine, pos -> false);
    }

    static Vec3 direction(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater,
                          boolean centerNext, Predicate<Vec3> clearLine,
                          Predicate<BlockPos> ceilingBlocked) {
        if (nodeIndex < 0 || nodeIndex >= route.size()) return Vec3.ZERO;
        centerNext = centerNext || shouldCenterAscendingUnderwater(route, nodeIndex, selfPos, underwater);
        if (centerNext) {
            BlockPos selected = route.get(nodeIndex);
            Vec3 center = underwater
                    ? FollowWaterRoute.nodeCenter(selected, true, ceilingBlocked.test(selected))
                    : selected.getCenter();
            return center.subtract(selfPos);
        }
        BlockPos selected = route.get(nodeIndex);
        int last = Math.min(route.size() - 1, nodeIndex + LOOK_AHEAD_NODES);
        for (int i = nodeIndex + 1; i <= last; i++) {
            BlockPos candidate = route.get(i);
            if (clearLine.test(nodeCenter(candidate, underwater, ceilingBlocked))) selected = candidate;
        }
        return nodeCenter(selected, underwater, ceilingBlocked).subtract(selfPos);
    }

    static boolean shouldCenterAscendingUnderwater(List<BlockPos> route, int nodeIndex,
                                                   Vec3 selfPos, boolean underwater) {
        if (!underwater || nodeIndex < 0 || nodeIndex >= route.size()) return false;
        BlockPos active = route.get(nodeIndex);
        if (active.getY() > BlockPos.containing(selfPos).getY()) return true;
        int last = Math.min(route.size() - 1, nodeIndex + LOOK_AHEAD_NODES);
        for (int index = nodeIndex; index <= last; index++) {
            if (route.get(index).getY() > active.getY()) return true;
        }
        return false;
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater) {
        return nodeCenter(pos, underwater, false);
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater, boolean ceilingBlocked) {
        return FollowWaterRoute.nodeCenter(pos, underwater, ceilingBlocked);
    }

    private static Vec3 nodeCenter(BlockPos pos, boolean underwater, Predicate<BlockPos> ceilingBlocked) {
        return nodeCenter(pos, underwater, underwater && ceilingBlocked.test(pos));
    }
}
