package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SwarmFlowFieldTest {

    @Test
    public void flowDirectionApproachesGoalAndStopsAtGoal() {
        VoxelWorldCache cache = flatCache();
        BlockPos goal = new BlockPos(5, 2, 3);
        SwarmFlowField.FlowField field = new SwarmFlowField().build(cache, goal);
        BlockPos from = new BlockPos(1, 2, 3);
        Vec3 direction = field.direction(from);
        assertTrue(direction.x > 0.0);
        assertEquals(0, field.distance(goal));
        assertEquals(Vec3.ZERO, field.direction(goal));
    }

    private static VoxelWorldCache flatCache() {
        int[] states = new int[7 * 5 * 7];
        for (int z = 0; z < 7; z++) {
            for (int y = 0; y < 5; y++) {
                for (int x = 0; x < 7; x++) {
                    int index = x + 7 * (y + 5 * z);
                    states[index] = y == 1 ? VoxelWorldCache.SOLID
                            : y == 2 || y == 3 ? VoxelWorldCache.OPEN : VoxelWorldCache.UNKNOWN;
                }
            }
        }
        return VoxelWorldCache.fromStates(new BlockPos(0, 0, 0), 7, 5, 7, states);
    }
}
