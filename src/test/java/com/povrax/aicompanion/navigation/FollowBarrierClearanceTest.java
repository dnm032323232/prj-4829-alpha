package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowBarrierClearanceTest {
    @Test
    public void doorAndGateRequireClearRearFeetAndHead() {
        BlockPos door = new BlockPos(0, 64, 0);
        BlockPos rear = door.north();
        assertTrue(FollowBarrierClearance.rearClearance(door, Direction.SOUTH, false, pos -> true));
        assertFalse(FollowBarrierClearance.rearClearance(door, Direction.SOUTH, false,
                pos -> !pos.equals(rear)));
        assertFalse(FollowBarrierClearance.rearClearance(door, Direction.SOUTH, false,
                pos -> !pos.equals(rear.above())));
        assertFalse(FollowBarrierClearance.rearClearance(door, Direction.SOUTH, false,
                pos -> !Set.of(rear, rear.above()).contains(pos)));
    }

    @Test
    public void bottomTrapdoorIgnoresIntersectionInsideTwoPointFiveBlocks() {
        BlockPos trapdoor = new BlockPos(0, 64, 0);
        Vec3 center = trapdoor.getCenter();
        AABB intersecting = new AABB(trapdoor).inflate(0.2);
        assertTrue(FollowBarrierClearance.bottomTrapdoorInRange(center, intersecting, trapdoor));
        assertTrue(FollowBarrierClearance.bottomTrapdoorInRange(center.add(0.0, -0.5, 0.0),
                intersecting, trapdoor));
        assertTrue(FollowBarrierClearance.bottomTrapdoorInRange(center.add(2.5, 0.0, 0.0),
                intersecting, trapdoor));
        assertFalse(FollowBarrierClearance.bottomTrapdoorInRange(center.add(2.5001, 0.0, 0.0),
                intersecting, trapdoor));
    }

    @Test
    public void trapdoorAboveAcceptsClimbablePassability() {
        BlockPos trapdoor = new BlockPos(0, 64, 0);
        BlockPos ladderAbove = trapdoor.above();
        assertTrue(FollowBarrierClearance.rearClearance(trapdoor, Direction.SOUTH, true,
                pos -> pos.equals(ladderAbove)));
        assertFalse(FollowBarrierClearance.rearClearance(trapdoor, Direction.SOUTH, true, pos -> false));
    }

    @Test
    public void trapdoorRequiresOnlyTheSpaceAboveIt() {
        BlockPos trapdoor = new BlockPos(0, 64, 0);
        BlockPos rear = trapdoor.north();
        assertTrue(FollowBarrierClearance.rearClearance(trapdoor, Direction.SOUTH, true,
                pos -> !pos.equals(rear) && !pos.equals(rear.above())));
        assertFalse(FollowBarrierClearance.rearClearance(trapdoor, Direction.SOUTH, true,
                pos -> !pos.equals(trapdoor.above())));
    }
}
