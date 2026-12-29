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
                target -> FollowSteering.clearLine(self, target));
    }

    static Vec3 direction(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater,
                          Predicate<Vec3> clearLine) {
        return direction(route, nodeIndex, selfPos, underwater, false, clearLine);
    }

    static Vec3 direction(List<BlockPos> route, int nodeIndex, Vec3 selfPos, boolean underwater,
                          boolean centerNext, Predicate<Vec3> clearLine) {
        if (nodeIndex < 0 || nodeIndex >= route.size()) return Vec3.ZERO;
        if (centerNext) return nodeCenter(route.get(nodeIndex), underwater).subtract(selfPos);
        BlockPos selected = route.get(nodeIndex);
        int last = Math.min(route.size() - 1, nodeIndex + LOOK_AHEAD_NODES);
        for (int i = nodeIndex + 1; i <= last; i++) {
            BlockPos candidate = route.get(i);
            if (clearLine.test(nodeCenter(candidate, underwater))) selected = candidate;
        }
        return nodeCenter(selected, underwater).subtract(selfPos);
    }

    static Vec3 nodeCenter(BlockPos pos, boolean underwater) {
        return underwater ? pos.getCenter() : pos.getBottomCenter();
    }
}
