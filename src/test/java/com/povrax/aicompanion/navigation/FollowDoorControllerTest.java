package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowDoorControllerTest {
    @Test
    public void frontUsesTheDominantRouteDirection() {
        BlockPos self = new BlockPos(0, 64, 0);
        assertEquals(new BlockPos(1, 64, 0),
                FollowDoorController.front(self, new BlockPos(3, 64, 1), Vec3.ZERO));
        assertEquals(new BlockPos(0, 64, -1),
                FollowDoorController.front(self, new BlockPos(-1, 64, -3), Vec3.ZERO));
        assertEquals(new BlockPos(0, 64, 1),
                FollowDoorController.front(self, self, new Vec3(0.0, 0.0, 2.0)));
    }

    @Test
    public void interactionCooldownIsPerBlockAndExpires() {
        BlockPos door = new BlockPos(1, 64, 0);
        assertFalse(FollowDoorController.isRepeatedInteraction(null, door, 0, 0));
        assertTrue(FollowDoorController.isRepeatedInteraction(door, door, 10, 19));
        assertFalse(FollowDoorController.isRepeatedInteraction(door, door, 10, 30));
        assertFalse(FollowDoorController.isRepeatedInteraction(door, door, 10, 9));
        assertFalse(FollowDoorController.isRepeatedInteraction(door, door.above(), 10, 11));
    }
}
