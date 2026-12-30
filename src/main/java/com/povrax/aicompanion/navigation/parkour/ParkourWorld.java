package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Adapts a live collision region to the deterministic simulator without client dependencies. */
public final class ParkourWorld {
    private ParkourWorld() {
    }

    public static SprintJumpSimulator.Collision collision(CollisionGetter level) {
        return new SprintJumpSimulator.Collision() {
            @Override public boolean clear(BlockPos pos) {
                return ParkourSafetyCheck.clearAt(level, pos);
            }

            @Override public boolean solid(BlockPos pos) {
                return !ParkourSafetyCheck.clearAt(level, pos);
            }

            @Override public double topY(BlockPos pos) {
                return ParkourSafetyCheck.topY(level, pos);
            }

            @Override public boolean collides(AABB box) {
                return ParkourSafetyCheck.collides(level, box);
            }

            @Override public boolean water(BlockPos pos) {
                return level.getBlockState(pos).is(Blocks.WATER) || level.getFluidState(pos).is(FluidTags.WATER);
            }

            @Override public boolean hazard(BlockPos pos) {
                return ParkourSafetyCheck.isHazard(level.getBlockState(pos));
            }
        };
    }
}
