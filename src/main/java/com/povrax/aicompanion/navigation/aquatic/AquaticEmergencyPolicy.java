package com.povrax.aicompanion.navigation.aquatic;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Pure depth and cooperative-magma geometry shared by the aquatic emergency controller. */
public final class AquaticEmergencyPolicy {
    public static final double SURFACE_DISTANCE = 3.0;
    private AquaticEmergencyPolicy() {}
    public record CoopTarget(BlockPos magma, BlockPos stand) {}

    /** Surface refill is permitted when either entity is at most three blocks below it. */
    public static boolean surfaceRefillAllowed(double selfDepth, double targetDepth) {
        return nearSurface(selfDepth) || nearSurface(targetDepth);
    }
    public static boolean surfaceRefillAllowed(ServerPlayer self, ServerPlayer target,
                                                AquaticContext.Access access) {
        return self != null && surfaceRefillAllowed(depth(self, access),
                target == null ? Double.NaN : depth(target, access));
    }
    /** Check a particular candidate surface, rather than a different nearby column. */
    public static boolean surfaceRefillAllowed(ServerPlayer self, ServerPlayer target,
                                                AquaticContext.Access access, BlockPos surface) {
        if (self == null || surface == null) return false;
        return nearSurface(Math.abs(verticalDepth(self, surface)))
                || target != null && nearSurface(Math.abs(verticalDepth(target, surface)));
    }
    public static boolean nearSurface(double depth) {
        return Double.isFinite(depth) && depth >= 0.0 && depth <= SURFACE_DISTANCE;
    }
    /** Depth below the nearest open surface in the entity's own column. */
    public static double depth(ServerPlayer entity, AquaticContext.Access access) {
        BlockPos start = entity.blockPosition();
        for (int y = start.getY(); y < entity.serverLevel().getMaxBuildHeight(); y++) {
            BlockPos pos = new BlockPos(start.getX(), y, start.getZ());
            if (AquaticContext.isOpenWaterSurface(access, pos)) return Math.max(0.0, verticalDepth(entity, pos));
        }
        return Double.NaN;
    }
    private static double verticalDepth(ServerPlayer entity, BlockPos surface) {
        return surface.getY() + 1.0 - entity.getY();
    }
    public static boolean cooperativePose(Pose pose) { return pose == Pose.STANDING || pose == Pose.CROUCHING; }

    /** Finds a standing/crouching underwater target's magma and a clear standing column. */
    public static CoopTarget cooperativeTarget(CompanionPlayer self, ServerPlayer target,
                                                AquaticContext.Access access) {
        if (target == null || !AquaticContext.isTargetUnderwater(self.serverLevel(), target)
                || !cooperativePose(target.getPose())) return null;
        BlockPos feet = target.blockPosition();
        List<BlockPos> magmas = new ArrayList<>();
        addMagma(magmas, access, feet.below());
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            addMagma(magmas, access, feet.relative(direction).below());
            addMagma(magmas, access, feet.relative(direction));
        }
        CoopTarget best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (BlockPos magma : magmas) {
            BlockPos stand = cooperativeStand(access, magma, self.position());
            if (stand == null) continue;
            double distance = self.position().distanceToSqr(stand.getBottomCenter());
            if (distance < bestDistance) { best = new CoopTarget(magma, stand); bestDistance = distance; }
        }
        return best;
    }

    /** Prefers the magma's own upper column, then the nearest clear cardinal column. */
    public static BlockPos cooperativeStand(AquaticContext.Access access, BlockPos magma, Vec3 origin) {
        BlockPos direct = magma.above();
        if (isStand(access, direct)) return direct;
        BlockPos best = null;
        double bestDistance = Double.POSITIVE_INFINITY;
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos candidate = direct.relative(direction);
            if (!isStand(access, candidate)) continue;
            double distance = origin.distanceToSqr(candidate.getBottomCenter());
            if (distance < bestDistance) { best = candidate.immutable(); bestDistance = distance; }
        }
        return best;
    }
    private static boolean isStand(AquaticContext.Access access, BlockPos pos) {
        return access.isLoaded(pos) && access.isLoaded(pos.above()) && access.waterAt(pos)
                && access.clearAt(pos) && access.clearAt(pos.above()) && AquaticAStarPathfinder.isNode(access, pos);
    }
    private static void addMagma(List<BlockPos> magmas, AquaticContext.Access access, BlockPos pos) {
        if (access.isLoaded(pos) && access.stateAt(pos) != null && access.stateAt(pos).is(Blocks.MAGMA_BLOCK)
                && !magmas.contains(pos)) magmas.add(pos.immutable());
    }
}
