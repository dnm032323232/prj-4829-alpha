package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowDoorControllerTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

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
    public void woodenDoorTrapdoorAndFenceGateUseHandInteraction() {
        assertTrue(FollowDoorController.isClosedOpenable(Blocks.OAK_DOOR.defaultBlockState()));
        assertTrue(FollowDoorController.isClosedOpenable(Blocks.OAK_TRAPDOOR.defaultBlockState()));
        assertTrue(FollowDoorController.isClosedOpenable(Blocks.OAK_FENCE_GATE.defaultBlockState()));
        assertFalse(FollowDoorController.isClosedOpenable(Blocks.IRON_DOOR.defaultBlockState()));
        assertFalse(FollowDoorController.isClosedOpenable(Blocks.IRON_TRAPDOOR.defaultBlockState()));
    }

    @Test
    public void interactionRangeAndHorizontalHitFaceAreBounded() {
        BlockPos block = new BlockPos(0, 64, 0);
        Vec3 center = block.getCenter();
        assertTrue(FollowDoorController.withinRange(center.add(2.2, 0.0, 0.0), block,
                FollowDoorController.INTERACTION_DISTANCE));
        assertFalse(FollowDoorController.withinRange(center.add(2.21, 0.0, 0.0), block,
                FollowDoorController.INTERACTION_DISTANCE));
        assertEquals(Direction.EAST, FollowDoorController.horizontalFace(center, center.add(1.0, 0.0, 0.0)));
        assertEquals(Direction.NORTH, FollowDoorController.horizontalFace(center, center.add(0.0, 0.0, -1.0)));
    }

    @Test
    public void passageGuardSuppressesJumpAndSprintThroughThreeBlocks() {
        BlockPos block = new BlockPos(0, 64, 0);
        Vec3 center = block.getCenter();
        assertTrue(FollowNarrowPassage.suppressesMovement(center.add(3.0, 0.0, 0.0), block));
        assertFalse(FollowNarrowPassage.suppressesMovement(center.add(3.01, 0.0, 0.0), block));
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
