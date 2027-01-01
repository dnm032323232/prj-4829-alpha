package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class TerrainVoxelSnapshotTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void captureIsImmutableAndSupportsPathfinding() {
        BlockPos start = new BlockPos(0, 64, 0);
        TerrainContextTest.FakeAccess access = flat(start);
        TerrainVoxelSnapshot snapshot = TerrainVoxelSnapshot.capture(access, start, 100);
        assertEquals(64 * 32 * 64, snapshot.volume());
        assertEquals(start.offset(-32, -16, -32), snapshot.origin());
        assertEquals(100, snapshot.capturedTick());
        assertTrue(snapshot.contains(start));
        assertFalse(snapshot.contains(start.offset(32, 0, 0)));
        assertTrue(snapshot.isWalkable(start.below()));
        assertTrue(TerrainContext.canWalkOn(snapshot.access(), start.below()));
        assertTrue(TerrainContext.canWalkThrough(snapshot.access(), start));
        List<BlockPos> route = TerrainAStarPathfinder.findPath(snapshot.access(), start, start.east().east());
        assertFalse(route.isEmpty());
        access.solid(start);
        assertTrue(TerrainContext.canWalkThrough(snapshot.access(), start));
    }

    @Test
    public void captureRetainsWaterHazardAndSpecialFlags() {
        BlockPos start = new BlockPos(0, 64, 0), water = start.east(), hazard = start.west(), door = start.north();
        TerrainContextTest.FakeAccess access = flat(start)
                .state(water, Blocks.WATER.defaultBlockState())
                .state(hazard, Blocks.LAVA.defaultBlockState())
                .state(door, Blocks.OAK_DOOR.defaultBlockState());
        TerrainVoxelSnapshot snapshot = TerrainVoxelSnapshot.capture(access, start, 101);
        assertTrue(snapshot.isWater(water));
        assertTrue(snapshot.isHazard(hazard));
        assertTrue(snapshot.isSpecial(door));
        assertFalse(TerrainContext.canWalkThrough(snapshot.access(), water));
        assertFalse(TerrainContext.canWalkThrough(snapshot.access(), hazard));
        assertTrue(TerrainRouteBridge.isSpecialBlock(snapshot.stateAt(door)));
    }

    @Test
    public void capturePreservesDoorMetadataForAsyncPlanning() {
        BlockPos start = new BlockPos(0, 64, 0), wooden = start.east(), iron = start.west(), open = start.north();
        BlockState upper = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        BlockState ironState = Blocks.IRON_DOOR.defaultBlockState();
        TerrainContextTest.FakeAccess access = flat(start)
                .state(wooden, Blocks.OAK_DOOR.defaultBlockState()).state(wooden.above(), upper)
                .state(iron, ironState)
                .state(open, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.OPEN, true));
        TerrainVoxelSnapshot snapshot = TerrainVoxelSnapshot.capture(access, start, 104);
        assertEquals(upper, snapshot.stateAt(wooden.above()));
        assertEquals(ironState, snapshot.stateAt(iron));
        assertTrue(TerrainContext.isOpenDoorway(snapshot.stateAt(open)));
        assertFalse(TerrainContext.isTraversableDoorway(snapshot.stateAt(iron)));
        assertTrue(TerrainAStarPathfinder.findPath(snapshot.access(), start, iron).isEmpty());
    }

    @Test
    public void outsideVolumeIsUnloadedAndCollisionSafe() {
        BlockPos start = new BlockPos(0, 64, 0), outside = start.offset(32, 0, 0), unloaded = start.east();
        TerrainContextTest.FakeAccess access = flat(start).notLoaded(unloaded);
        TerrainVoxelSnapshot snapshot = TerrainVoxelSnapshot.capture(access, start, 102);
        assertFalse(snapshot.isLoaded(unloaded));
        assertNull(snapshot.stateAt(unloaded));
        assertFalse(snapshot.isLoaded(outside));
        assertNull(snapshot.stateAt(outside));
        assertTrue(Double.isNaN(snapshot.supportHeight(outside)));
        assertFalse(snapshot.clearAt(outside));
        assertFalse(snapshot.noCollision(new AABB(outside.getX(), outside.getY(), outside.getZ(),
                outside.getX() + 1, outside.getY() + 1, outside.getZ() + 1)));
        assertFalse(snapshot.noCollision(new AABB(unloaded.getX(), unloaded.getY(), unloaded.getZ(),
                unloaded.getX() + 1, unloaded.getY() + 1, unloaded.getZ() + 1)));
        assertFalse(snapshot.noCollision(new AABB(31.5, 64, 0, 32.5, 65, 1)));
        assertFalse(snapshot.noCollision(new AABB(-32.5, 64, 0, -31.5, 65, 1)));
    }

    @Test
    public void expandedVolumeUsesDocumentedInclusiveBounds() {
        BlockPos center = new BlockPos(0, 64, 0);
        TerrainVoxelSnapshot snapshot = TerrainVoxelSnapshot.capture(flat(center), center, 103);
        assertTrue(snapshot.contains(center.offset(-32, -16, -32)));
        assertTrue(snapshot.contains(center.offset(31, 15, 31)));
        assertFalse(snapshot.contains(center.offset(32, 0, 0)));
        assertFalse(snapshot.contains(center.offset(-33, 0, 0)));
        assertFalse(snapshot.contains(center.offset(0, 16, 0)));
        assertFalse(snapshot.contains(center.offset(0, -17, 0)));
    }

    private static TerrainContextTest.FakeAccess flat(BlockPos start) {
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (int x = -4; x <= 4; x++) for (int z = -1; z <= 1; z++) {
            access.solid(new BlockPos(start.getX() + x, start.getY() - 1, start.getZ() + z));
        }
        return access;
    }
}
