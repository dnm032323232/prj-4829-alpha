package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Hitbox-aware hazard checks and conservative direct-route validation. */
public final class HazardEvaluator {

    private static final double DOWNHILL_DROP = 1.5;

    private HazardEvaluator() {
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
        if (self.getBlackboard().aiParkourActive) return false;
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
        if (self.getBlackboard().aiParkourActive) return false;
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
            if (Double.isNaN(columnY) || currentY - columnY > 3.0) {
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

}
