package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Water-only voxel nodes and collision-safe edges; no ground evaluator or entity proxy. */
final class WaterVoxelGraph {
    static final float WALL_PENALTY = 1.5F;
    static final double SWIM_BOX_SIZE = 0.6;
    private static final int[][] DIAGONALS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    interface Access {
        boolean isLoaded(BlockPos pos);
        boolean waterAt(BlockPos pos);
        boolean clearAt(BlockPos pos);
        boolean fitsSwimBox(BlockPos pos);
        boolean downwardBubbleAt(BlockPos pos);
        default boolean solidAt(BlockPos pos) {
            return !clearAt(pos);
        }
        /** Strict water-line sampling for tests and water-only route checks. */
        default boolean clearLine(Vec3 from, Vec3 to) {
            int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 8.0));
            Vec3 delta = to.subtract(from);
            for (int i = 0; i <= steps; i++) {
                Vec3 sample = from.add(delta.scale((double) i / steps));
                if (!WaterVoxelGraph.isNode(this, BlockPos.containing(sample))) return false;
            }
            return true;
        }
        /** Direct movement may look through air, but never through a collision box. */
        default boolean directLine(Vec3 from, Vec3 to) {
            return clearLine(from, to);
        }
    }

    record Edge(BlockPos to, float cost) {
    }

    private WaterVoxelGraph() {
    }

    static AABB swimBox(BlockPos pos) {
        return swimBox(pos.getCenter());
    }

    /** A 0.6-block cube centred on the supplied position. */
    static AABB swimBox(Vec3 center) {
        double half = SWIM_BOX_SIZE / 2.0;
        return new AABB(center.x - half, center.y - half, center.z - half,
                center.x + half, center.y + half, center.z + half);
    }

    static boolean isNode(Access access, BlockPos pos) {
        return access.isLoaded(pos) && access.waterAt(pos) && access.clearAt(pos)
                && access.fitsSwimBox(pos) && !access.downwardBubbleAt(pos);
    }

    static List<Edge> neighbors(Access access, BlockPos from) {
        if (!isNode(access, from)) return List.of();
        List<Edge> edges = new ArrayList<>(14);
        for (Direction direction : Direction.values()) {
            BlockPos to = from.relative(direction);
            if (isNode(access, to)) edges.add(new Edge(to.immutable(), 1.0F + wallPenalty(access, to)));
        }
        for (int[] diagonal : DIAGONALS) {
            if (isDiagonalTransition(access, from, diagonal[0], diagonal[1])) {
                BlockPos to = from.offset(diagonal[0], 0, diagonal[1]);
                edges.add(new Edge(to.immutable(), (float) Math.sqrt(2.0) + wallPenalty(access, to)));
            }
        }
        return edges;
    }

    static boolean isDiagonalTransition(Access access, BlockPos from, int dx, int dz) {
        if (Math.abs(dx) != 1 || Math.abs(dz) != 1 || !isNode(access, from)) return false;
        BlockPos to = from.offset(dx, 0, dz);
        return isNode(access, to) && isNode(access, from.offset(dx, 0, 0))
                && isNode(access, from.offset(0, 0, dz));
    }

    static float wallPenalty(Access access, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (access.solidAt(pos.relative(direction))) return WALL_PENALTY;
        }
        return 0.0F;
    }

    /** Production access reads the level directly; the real player is never a pathfinding proxy. */
    static final class ServerAccess implements Access {
        private final ServerLevel level;

        ServerAccess(CompanionPlayer self) {
            this.level = self.serverLevel();
        }

        public boolean isLoaded(BlockPos pos) {
            return level.isLoaded(pos);
        }

        public boolean waterAt(BlockPos pos) {
            return level.getFluidState(pos).is(FluidTags.WATER);
        }

        public boolean clearAt(BlockPos pos) {
            return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
        }

        public boolean fitsSwimBox(BlockPos pos) {
            return level.noCollision(swimBox(pos));
        }

        public boolean downwardBubbleAt(BlockPos pos) {
            BlockState state = level.getBlockState(pos);
            return state.is(Blocks.BUBBLE_COLUMN) && state.getValue(BubbleColumnBlock.DRAG_DOWN);
        }

        public boolean solidAt(BlockPos pos) {
            return !level.isLoaded(pos) || !clearAt(pos);
        }

        @Override
        public boolean clearLine(Vec3 from, Vec3 to) {
            return line(from, to, true);
        }

        @Override
        public boolean directLine(Vec3 from, Vec3 to) {
            return line(from, to, false);
        }

        private boolean line(Vec3 from, Vec3 to, boolean waterOnly) {
            int steps = Math.max(1, (int) Math.ceil(from.distanceTo(to) * 8.0));
            Vec3 delta = to.subtract(from);
            for (int i = 0; i <= steps; i++) {
                Vec3 sample = from.add(delta.scale((double) i / steps));
                BlockPos pos = BlockPos.containing(sample);
                if (!level.isLoaded(pos) || !level.noCollision(swimBox(sample))) return false;
                if (waterOnly && (!waterAt(pos) || !clearAt(pos) || downwardBubbleAt(pos))) return false;
            }
            return true;
        }
    }
}
