package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Pure steering decisions plus the world collision checks used by FollowModule. */
final class FollowSteering {
    static final int LOOK_AHEAD_NODES = 3;
    static final double SAME_PLANE_TOLERANCE = 0.1;
    static final double SHARP_TURN_DEGREES = 25.0;
    static final double TURN_DAMPING = 0.65;

    private FollowSteering() {
    }

    /** Select the farthest clean same-plane node in the look-ahead window. */
    static BlockPos selectTarget(CompanionPlayer self, List<BlockPos> route, int nodeIndex) {
        if (self.getBlackboard().aiParkourActive) return route.get(nodeIndex);
        return selectTarget(route, nodeIndex, self.getY(), target -> clearLine(self, target));
    }

    /** Predicate-based overload keeps target selection independently unit-testable. */
    static BlockPos selectTarget(List<BlockPos> route, int nodeIndex, double selfY,
                                 Predicate<Vec3> clearLine) {
        BlockPos selected = route.get(nodeIndex);
        int last = Math.min(route.size() - 1, nodeIndex + LOOK_AHEAD_NODES);
        for (int i = nodeIndex + 1; i <= last; i++) {
            BlockPos node = route.get(i);
            if (Math.abs(node.getY() - selfY) > SAME_PLANE_TOLERANCE
                    || !clearLine.test(node.getBottomCenter())) {
                continue;
            }
            selected = node;
        }
        return selected;
    }

    /** Sample the entity box along the direct segment, including the destination. */
    static boolean clearLine(CompanionPlayer self, Vec3 target) {
        ServerLevel level = self.serverLevel();
        Vec3 from = self.position();
        Vec3 delta = target.subtract(from);
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(target) * 4.0));
        for (int i = 1; i <= steps; i++) {
            Vec3 sample = from.add(delta.scale((double) i / steps));
            AABB box = self.getBoundingBox().move(sample.x - self.getX(), sample.y - self.getY(),
                    sample.z - self.getZ());
            if (!level.isLoaded(BlockPos.containing(sample)) || !level.noCollision(self, box)) {
                return false;
            }
        }
        return true;
    }

    static float yaw(Vec3 direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    static boolean isSharpTurn(double desiredYaw, double currentYaw) {
        double difference = Math.abs(desiredYaw - currentYaw) % 360.0;
        return Math.min(difference, 360.0 - difference) > SHARP_TURN_DEGREES;
    }

    static Vec3 dampHorizontal(Vec3 velocity) {
        return new Vec3(velocity.x * TURN_DAMPING, velocity.y, velocity.z * TURN_DAMPING);
    }

    /** Keep separation steering with the other pure follow steering decisions. */
    static Vec3 separated(CompanionPlayer self, Vec3 direction) {
        if (direction.horizontalDistanceSqr() < 1.0E-6) {
            return direction;
        }
        List<Vec3> neighbours = new ArrayList<>();
        for (CompanionPlayer other : CompanionManager.INSTANCE.all()) {
            if (other != self && other.isAlive() && !other.isRemoved()
                    && other.serverLevel() == self.serverLevel()) {
                neighbours.add(other.position());
            }
        }
        Vec3 separation = BoidsSeparation.separation(self.position(), neighbours);
        Vec3 combined = direction.add(separation.scale(0.35));
        return separation == Vec3.ZERO || combined.horizontalDistanceSqr() < 1.0E-6
                ? direction : combined.normalize();
    }
}
