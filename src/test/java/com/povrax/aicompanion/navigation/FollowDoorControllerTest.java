package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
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

    @Test
    public void routeOpeningRequiresOneToTwoPointTwoBlocksAndAnOutsideHitbox() {
        BlockPos door = new BlockPos(0, 64, 0);
        assertFalse(FollowDoorController.canInteractFrom(new Vec3(0.5, 64.5, 1.0),
                new AABB(0, 64, 1.0, 1, 66, 2.0), door, true));
        assertTrue(FollowDoorController.canInteractFrom(new Vec3(0.5, 64.5, 1.5),
                new AABB(0, 64, 1.5, 1, 66, 2.5), door, true));
        assertTrue(FollowDoorController.canInteractFrom(new Vec3(0.5, 64.5, 2.7),
                new AABB(0, 64, 2.7, 1, 66, 3.7), door, true));
        assertFalse(FollowDoorController.canInteractFrom(new Vec3(0.5, 64.5, 2.71),
                new AABB(0, 64, 2.71, 1, 66, 3.71), door, true));
        assertFalse(FollowDoorController.canInteractFrom(new Vec3(0.5, 64.5, 1.5),
                new AABB(0, 64, 0.5, 1, 66, 1.5), door, true));
    }

    @Test
    public void routeClosingRequiresDistanceAndFullHitboxClearance() {
        BlockPos door = new BlockPos(0, 64, 0);
        assertTrue(FollowDoorController.canCloseFrom(new Vec3(0.5, 64.5, 1.7),
                new AABB(0, 64, 1.7, 1, 66, 2.7), door, true));
        assertFalse(FollowDoorController.canCloseFrom(new Vec3(0.5, 64.5, 1.69),
                new AABB(0, 64, 1.69, 1, 66, 2.69), door, true));
        assertFalse(FollowDoorController.canCloseFrom(new Vec3(0.5, 64.5, 1.7),
                new AABB(0, 64, 1.1, 1, 66, 2.1), door, true));
        BlockPos trapdoor = new BlockPos(0, 64, 0);
        assertTrue(FollowDoorController.canCloseFrom(new Vec3(0.5, 64.5, 1.7),
                new AABB(0, 64, 1.7, 1, 65, 2.7), trapdoor, false));
        assertFalse(FollowDoorController.canCloseFrom(new Vec3(0.5, 64.5, 1.7),
                new AABB(0, 64, 0.5, 1, 65, 1.5), trapdoor, false));
    }

    @Test
    public void routeClosingStopsAtTwoPointEightAndForgetsDistantTrackedBlocks() {
        BlockPos door = new BlockPos(0, 64, 0);
        Vec3 atLimit = new Vec3(0.5, 64.5, 3.3);
        Vec3 beyond = new Vec3(0.5, 64.5, 3.3001);
        assertTrue(FollowDoorController.canCloseFrom(atLimit,
                new AABB(0, 64, 3.3, 1, 66, 4.3), door, true));
        assertFalse(FollowDoorController.canCloseFrom(beyond,
                new AABB(0, 64, 3.3001, 1, 66, 4.3001), door, true));
        assertFalse(FollowDoorReach.beyond(atLimit, door));
        assertTrue(FollowDoorReach.beyond(beyond, door));
    }
}
