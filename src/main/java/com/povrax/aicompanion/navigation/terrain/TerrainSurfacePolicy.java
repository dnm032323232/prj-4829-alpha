package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EndPortalFrameBlock;
import net.minecraft.world.level.block.EnchantmentTableBlock;
import net.minecraft.world.level.block.SculkSensorBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Collision-shape surface heights and the small set of walkable partial blocks. */
public final class TerrainSurfacePolicy {
    public static final double ENCHANTMENT_TABLE_HEIGHT = 0.75;
    public static final double STONECUTTER_HEIGHT = 0.5625;
    public static final double CAMPFIRE_HEIGHT = 0.4375;
    public static final double SCULK_SENSOR_HEIGHT = 0.5;
    public static final double CHEST_HEIGHT = 0.875;
    public static final double END_PORTAL_FRAME_HEIGHT = 0.8125;
    public static final double BOTTOM_SLAB_HEIGHT = 0.5;

    private TerrainSurfacePolicy() {
    }

    /** A full-cube fallback must not hide the physical top of these vanilla blocks. */
    public static double height(BlockState state, double collisionHeight) {
        if (!Double.isFinite(collisionHeight) || state == null) return collisionHeight;
        double physical = physicalHeight(state);
        return physical > 0.0 && collisionHeight >= 1.0 ? physical : collisionHeight;
    }

    public static double surfaceY(BlockPos pos, BlockState state, double collisionHeight) {
        if (pos == null) return Double.NaN;
        double height = height(state, collisionHeight);
        return Double.isFinite(height) ? pos.getY() + Math.max(0.0, height) : Double.NaN;
    }

    public static double surfaceY(BlockPos pos, VoxelShape shape) {
        if (pos == null || shape == null) return Double.NaN;
        return pos.getY() + (shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y));
    }

    /** These blocks can be support nodes when their collision shape has a positive top. */
    public static boolean isSurfaceBlock(BlockState state) {
        if (state == null) return false;
        return state.getBlock() instanceof EnchantmentTableBlock
                || state.getBlock() instanceof StonecutterBlock
                || state.getBlock() instanceof CampfireBlock
                || state.getBlock() instanceof SculkSensorBlock
                || state.getBlock() instanceof ChestBlock
                || state.getBlock() instanceof EndPortalFrameBlock
                || state.getBlock() instanceof SlabBlock;
    }

    public static boolean isWalkableSurface(BlockState state, double collisionHeight) {
        double height = height(state, collisionHeight);
        return isSurfaceBlock(state) && Double.isFinite(height) && height > 0.0;
    }

    private static double physicalHeight(BlockState state) {
        if (state.getBlock() instanceof EnchantmentTableBlock) return ENCHANTMENT_TABLE_HEIGHT;
        if (state.getBlock() instanceof StonecutterBlock) return STONECUTTER_HEIGHT;
        if (state.getBlock() instanceof CampfireBlock) return CAMPFIRE_HEIGHT;
        if (state.getBlock() instanceof SculkSensorBlock) return SCULK_SENSOR_HEIGHT;
        if (state.getBlock() instanceof ChestBlock) return CHEST_HEIGHT;
        if (state.getBlock() instanceof EndPortalFrameBlock) return END_PORTAL_FRAME_HEIGHT;
        if (state.getBlock() instanceof SlabBlock) {
            SlabType type = state.getValue(SlabBlock.TYPE);
            return type == SlabType.BOTTOM ? BOTTOM_SLAB_HEIGHT : 1.0;
        }
        return 0.0;
    }
}
