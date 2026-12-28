package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.Vec3;

/** Hitbox-aware hazard checks and conservative direct-route validation. */
public final class HazardEvaluator {

    private static final double DOWNHILL_DROP = 1.5;

    private HazardEvaluator() {
    }

    public static boolean isHazard(BlockState state) {
        return state.is(Blocks.LAVA) || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS);
    }

    public static boolean intersectsHazard(ServerLevel level, AABB box, double margin) {
        for (BlockPos pos : blocks(box.inflate(margin))) {
            if (!level.isLoaded(pos) || isHazard(level.getBlockState(pos))) {
                return true;
            }
        }
        return false;
    }

    /** Returns a horizontal steering vector away from nearby hazards, or ZERO. */
    public static Vec3 avoidance(CompanionPlayer self, double margin) {
        ServerLevel level = self.serverLevel();
        Vec3 away = Vec3.ZERO;
        for (BlockPos pos : blocks(self.getBoundingBox().inflate(margin + 0.5))) {
            if (!level.isLoaded(pos) || !isHazard(level.getBlockState(pos))) {
                continue;
            }
            Vec3 center = pos.getCenter();
            away = away.add(self.getX() - center.x, 0.0, self.getZ() - center.z);
        }
        if (away.horizontalDistanceSqr() < 0.0001) {
            return Vec3.ZERO;
        }
        return new Vec3(away.x, 0.0, away.z).normalize();
    }

    /** Checks collision, hazards and drops greater than three blocks along a straight route. */
    public static boolean isDirectRouteSafe(CompanionPlayer self, ServerPlayer target) {
        ServerLevel level = self.serverLevel();
        Vec3 from = self.position();
        Vec3 to = target.position();
        Vec3 delta = new Vec3(to.x - from.x, to.y - from.y, to.z - from.z);
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 2.0));
        for (int i = 1; i < steps; i++) {
            Vec3 sample = from.add(delta.scale((double) i / steps));
            BlockPos pos = BlockPos.containing(sample);
            AABB box = self.getBoundingBox().move(sample.x - self.getX(), sample.y - self.getY(),
                    sample.z - self.getZ());
            if (!level.isLoaded(pos) || !level.noCollision(self, box)
                    || intersectsHazard(level, box, 0.15)) {
                return false;
            }
            if (!self.isInWater() && !target.isInWater() && hasUnsafeDrop(level, pos)) {
                return false;
            }
        }
        return true;
    }

    /** True only for a grounded, level route with support directly below each sample. */
    public static boolean isFlatRoute(CompanionPlayer self, ServerPlayer target) {
        if (!self.onGround() || self.isInWater() || target.isInWater()
                || Math.abs(target.getY() - self.getY()) > 0.25) {
            return false;
        }
        ServerLevel level = self.serverLevel();
        Vec3 from = self.position();
        Vec3 delta = target.position().subtract(from);
        int steps = Math.max(1, (int) Math.ceil(from.distanceTo(target.position()) * 2.0));
        for (int i = 1; i < steps; i++) {
            BlockPos pos = BlockPos.containing(from.add(delta.scale((double) i / steps)));
            BlockPos below = pos.below();
            if (!level.isLoaded(below)) {
                return false;
            }
            BlockState support = level.getBlockState(below);
            if (isHazard(support) || support.getCollisionShape(level, below).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Detects a lower next node or a steep descent in the next two forward support columns. */
    public static boolean isDownhillSlope(CompanionPlayer self, BlockPos next) {
        if (next.getY() < self.getY() - 0.1) {
            return true;
        }
        BlockPos origin = self.blockPosition();
        int dx = Integer.signum(next.getX() - origin.getX());
        int dz = Integer.signum(next.getZ() - origin.getZ());
        if (dx == 0 && dz == 0) {
            return false;
        }
        ServerLevel level = self.serverLevel();
        double currentY = supportY(level, origin);
        double firstY = supportY(level, origin.offset(dx, 0, dz));
        double secondY = supportY(level, origin.offset(dx * 2, 0, dz * 2));
        return isDownhillSlope(self.getY(), next.getY(), currentY, firstY, secondY);
    }

    static boolean isDownhillSlope(double selfY, int nextY, double currentY, double... aheadYs) {
        if (nextY < selfY - 0.1) {
            return true;
        }
        if (Double.isNaN(currentY)) {
            return false;
        }
        for (double aheadY : aheadYs) {
            if (Double.isNaN(aheadY)) {
                continue;
            }
            if (currentY - aheadY > DOWNHILL_DROP) {
                return true;
            }
        }
        return false;
    }

    /** Checks the forward column and its left/right neighbours for a drop greater than two blocks. */
    public static boolean isNearDropEdge(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        double yaw = Math.toRadians(self.getYRot());
        BlockPos front = self.blockPosition().offset((int) Math.round(-Math.sin(yaw)), 0,
                (int) Math.round(Math.cos(yaw)));
        int sideX = (int) Math.round(Math.cos(yaw));
        int sideZ = (int) Math.round(Math.sin(yaw));
        double currentY = supportY(level, self.blockPosition());
        return isNearDropEdge(currentY, supportY(level, front),
                supportY(level, front.offset(sideX, 0, sideZ)),
                supportY(level, front.offset(-sideX, 0, -sideZ)));
    }

    /** Checks the forward and side columns for water or a drop greater than one block. */
    public static boolean isNearWaterOrDrop(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        double yaw = Math.toRadians(self.getYRot());
        BlockPos origin = self.blockPosition();
        BlockPos front = origin.offset((int) Math.round(-Math.sin(yaw)), 0,
                (int) Math.round(Math.cos(yaw)));
        int sideX = (int) Math.round(Math.cos(yaw));
        int sideZ = (int) Math.round(Math.sin(yaw));
        BlockPos left = front.offset(sideX, 0, sideZ);
        BlockPos right = front.offset(-sideX, 0, -sideZ);
        boolean water = isWater(level, front) || isWater(level, left) || isWater(level, right);
        return isNearWaterOrDrop(supportY(level, origin), water,
                supportY(level, front), supportY(level, left), supportY(level, right));
    }

    private static boolean isWater(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && (level.getFluidState(pos).is(FluidTags.WATER)
                || level.getFluidState(pos.below()).is(FluidTags.WATER));
    }

    static boolean isNearWaterOrDrop(double currentY, boolean water, double... columnYs) {
        if (water || Double.isNaN(currentY)) {
            return true;
        }
        for (double columnY : columnYs) {
            if (Double.isNaN(columnY) || currentY - columnY > 1.0) {
                return true;
            }
        }
        return false;
    }

    /** Pure threshold check; NaN means that a support column is unloaded or unknown. */
    static boolean isNearDropEdge(double currentY, double... columnYs) {
        if (Double.isNaN(currentY)) {
            return true;
        }
        for (double columnY : columnYs) {
            if (Double.isNaN(columnY) || currentY - columnY > 2.0) {
                return true;
            }
        }
        return false;
    }

    private static double supportY(ServerLevel level, BlockPos column) {
        for (int distance = 0; distance <= 4; distance++) {
            BlockPos pos = column.below(distance);
            if (!level.isLoaded(pos)) {
                return Double.NaN;
            }
            BlockState state = level.getBlockState(pos);
            VoxelShape shape = state.getCollisionShape(level, pos);
            if (!shape.isEmpty()) {
                return pos.getY() + shape.max(Direction.Axis.Y);
            }
        }
        return Double.NaN;
    }

    private static Iterable<BlockPos> blocks(AABB box) {
        return BlockPos.betweenClosed(
                BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ));
    }

    private static boolean hasUnsafeDrop(ServerLevel level, BlockPos pos) {
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos below = pos.below(distance);
            if (!level.isLoaded(below)) {
                return true;
            }
            BlockState state = level.getBlockState(below);
            if (isHazard(state)) {
                return true;
            }
            if (!state.getCollisionShape(level, below).isEmpty()) {
                return false;
            }
        }
        return true;
    }
}
