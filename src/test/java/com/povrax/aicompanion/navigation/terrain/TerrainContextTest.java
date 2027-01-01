package com.povrax.aicompanion.navigation.terrain;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks; import net.minecraft.world.level.block.DoorBlock; import net.minecraft.world.level.block.TrapDoorBlock; import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import org.junit.BeforeClass;
import org.junit.Test;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
public class TerrainContextTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    @Test public void tickCostsMatchFormulas() {
        assertEquals(20.0 / 4.317, TerrainContext.WALK_ONE_BLOCK_COST, 0.0);
        assertEquals(20.0 / 5.612, TerrainContext.SPRINT_ONE_BLOCK_COST, 0.0);
        assertEquals(3.1634, TerrainContext.JUMP_ONE_BLOCK_COST, 0.00001);
        assertEquals(4097, TerrainContext.FALL_N_BLOCKS_COST.length);
        assertEquals(0.0, TerrainContext.FALL_N_BLOCKS_COST[0], 0.0);
        assertTrue(TerrainContext.FALL_N_BLOCKS_COST[1] > 0.0);
    }
    @Test public void supportAndPassageAreConservative() {
        BlockPos ground = new BlockPos(0, 63, 0);
        BlockPos feet = ground.above();
        FakeAccess access = new FakeAccess().solid(ground);
        assertTrue(TerrainContext.canWalkOn(access, ground));
        assertFalse(TerrainContext.canWalkOn(access, feet));
        assertTrue(TerrainContext.canWalkThrough(access, feet));
        assertTrue(TerrainContext.fullyPassable(access, feet));
        access.solid(feet);
        assertFalse(TerrainContext.canWalkThrough(access, feet));
        FakeAccess hazard = new FakeAccess().state(feet, Blocks.LAVA.defaultBlockState());
        assertFalse(TerrainContext.canWalkThrough(hazard, feet));
        assertFalse(TerrainContext.canWalkOn(hazard, feet));
        FakeAccess unloaded = new FakeAccess().notLoaded(feet);
        assertFalse(TerrainContext.canWalkThrough(unloaded, feet));
    }
    @Test public void handOpenableDoorwaysAreRouteNodesButIronDoorwaysAreNot() {
        BlockPos door = new BlockPos(0, 64, 0);
        FakeAccess access = new FakeAccess().solid(door.below(), door).state(door, Blocks.OAK_DOOR.defaultBlockState());
        BlockPos approach = door.west(); access.solid(approach.below());
        assertTrue(TerrainContext.isTraversableDoorway(access.stateAt(door)));
        assertFalse(TerrainContext.isOpenDoorway(access.stateAt(door)));
        assertTrue(TerrainContext.fullyPassable(access, door));
        assertTrue(TerrainContext.bodyClear(access, door));
        FakeAccess doorCollision = new FakeAccess().collisionFree(false).state(door, Blocks.OAK_DOOR.defaultBlockState());
        assertTrue(TerrainContext.bodyClear(doorCollision, door));
        BlockPos headFeet = door.east();
        FakeAccess headCollision = new FakeAccess().collisionFree(false).state(headFeet.above(), Blocks.OAK_DOOR.defaultBlockState());
        assertFalse(TerrainContext.bodyClear(headCollision, headFeet));
        assertTrue(TerrainContext.canStep(access, approach, door));
        assertTrue(TerrainContext.canStep(access, door, approach));
        assertFalse(TerrainContext.canStep(access.blocked(door.above()), approach, door));
        access.state(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.OPEN, true));
        assertTrue(TerrainContext.isOpenDoorway(access.stateAt(door)));
        FakeAccess trapdoor = new FakeAccess().state(door, Blocks.OAK_TRAPDOOR.defaultBlockState());
        FakeAccess gate = new FakeAccess().state(door, Blocks.OAK_FENCE_GATE.defaultBlockState());
        assertTrue(TerrainContext.fullyPassable(trapdoor, door));
        assertTrue(TerrainContext.fullyPassable(gate, door));
        assertFalse(TerrainContext.fullyPassable(new FakeAccess().state(door, Blocks.IRON_DOOR.defaultBlockState()), door));
        assertFalse(TerrainContext.fullyPassable(new FakeAccess().state(door, Blocks.IRON_TRAPDOOR.defaultBlockState()), door));
        for (BlockState wall : List.of(Blocks.STONE.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(),
                Blocks.OAK_PLANKS.defaultBlockState(), Blocks.GLASS.defaultBlockState())) {
            assertFalse(TerrainContext.fullyPassable(new FakeAccess().state(door, wall), door));
        }
    }
    @Test public void stairsAndBottomSlabsArePartialWalkableSupport() {
        BlockPos stair = new BlockPos(0, 64, 0), slab = new BlockPos(1, 64, 0), upper = new BlockPos(2, 64, 0);
        FakeAccess access = new FakeAccess()
                .state(stair, Blocks.OAK_STAIRS.defaultBlockState())
                .state(slab, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM))
                .state(upper, Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        assertTrue(TerrainContext.canWalkOn(access, stair));
        assertTrue(TerrainContext.canWalkOn(access, slab));
        assertFalse(TerrainContext.canWalkOn(access, upper));
        assertFalse(TerrainContext.canWalkOn(access, stair.above()));
    }
    @Test public void plantsArePassableAirButLeavesRemainWalkableSupport() {
        BlockPos plant = new BlockPos(3, 64, 0), leaves = new BlockPos(4, 64, 0);
        FakeAccess access = new FakeAccess().blocked(plant);
        for (BlockState state : List.of(Blocks.SHORT_GRASS.defaultBlockState(), Blocks.TALL_GRASS.defaultBlockState(),
                Blocks.FERN.defaultBlockState(), Blocks.LARGE_FERN.defaultBlockState(),
                Blocks.POPPY.defaultBlockState(), Blocks.DANDELION.defaultBlockState())) {
            access.state(plant, state);
            assertTrue(TerrainContext.canWalkThrough(access, plant));
            assertTrue(TerrainContext.fullyPassable(access, plant));
            assertTrue(TerrainContext.bodyClear(access, plant));
        }
        access.state(plant, Blocks.LAVA.defaultBlockState());
        assertFalse(TerrainContext.canWalkThrough(access, plant));
        access.state(plant, Blocks.WATER.defaultBlockState());
        assertFalse(TerrainContext.canWalkThrough(access, plant));
        FakeAccess leafAccess = new FakeAccess().solid(leaves).state(leaves, Blocks.OAK_LEAVES.defaultBlockState());
        assertTrue(TerrainContext.canWalkOn(leafAccess, leaves));
        assertFalse(TerrainContext.canWalkThrough(leafAccess, leaves));
        assertFalse(TerrainContext.fullyPassable(leafAccess, leaves));
    }
    @Test public void bodyClearanceChecksColumnsAndBox() {
        BlockPos feet = new BlockPos(2, 64, 3);
        assertTrue(TerrainContext.bodyClear(new FakeAccess(), feet));
        assertFalse(TerrainContext.bodyClear(new FakeAccess().solid(feet.above()), feet));
        assertFalse(TerrainContext.bodyClear(new FakeAccess().collisionFree(false), feet));
        AABB box = TerrainContext.bodyBox(feet);
        assertEquals(2.2, box.minX, 0.000001);
        assertEquals(2.8, box.maxX, 0.000001);
        assertEquals(65.8, box.maxY, 0.000001);
    }
    @Test public void diagonalStepsRequireBothOrthogonalColumns() {
        BlockPos current = new BlockPos(0, 64, 0), next = current.offset(1, 0, 1);
        FakeAccess open = new FakeAccess().solid(current.below(), next.below());
        assertTrue(TerrainContext.canDiagonalStep(open, current, next)); assertTrue(TerrainContext.canStep(open, current, next));
        FakeAccess glass = new FakeAccess().solid(current.below(), next.below()).state(current.east(), Blocks.GLASS.defaultBlockState());
        assertFalse(TerrainContext.canDiagonalStep(glass, current, next)); assertFalse(TerrainContext.canStep(glass, current, next));
        FakeAccess closedDoor = new FakeAccess().solid(current.below(), next.below()).state(current.east(), Blocks.OAK_DOOR.defaultBlockState());
        assertFalse(TerrainContext.canDiagonalStep(closedDoor, current, next)); assertFalse(TerrainContext.canStep(closedDoor, current, next));
        FakeAccess raisedDoor = new FakeAccess().solid(current.below(), next.below()).state(current.east().above(), Blocks.OAK_DOOR.defaultBlockState());
        assertFalse(TerrainContext.canDiagonalStep(raisedDoor, current, next)); assertFalse(TerrainContext.canStep(raisedDoor, current, next));
        FakeAccess blockedZ = new FakeAccess().solid(current.below(), next.below()).solid(current.offset(0, 0, 1));
        assertFalse(TerrainContext.canStep(blockedZ, current, next));
        BlockPos rising = next.above();
        FakeAccess risingOpen = new FakeAccess().solid(current.below(), rising.below());
        assertTrue(TerrainContext.canDiagonalStep(risingOpen, current, rising));
        assertTrue(TerrainContext.canStep(risingOpen, current, rising));
        FakeAccess risingHead = new FakeAccess().solid(current.below(), rising.below()).solid(current.east().above(2));
        assertFalse(TerrainContext.canDiagonalStep(risingHead, current, rising));
        assertFalse(TerrainContext.canStep(risingHead, current, rising));
        BlockPos signedNext = current.offset(-1, 0, -1);
        FakeAccess signedOpen = new FakeAccess().solid(current.below(), signedNext.below());
        assertTrue(TerrainContext.canDiagonalStep(signedOpen, current, signedNext));
        FakeAccess signedGlass = new FakeAccess().solid(current.below(), signedNext.below()).state(current.north(), Blocks.GLASS.defaultBlockState());
        assertFalse(TerrainContext.canDiagonalStep(signedGlass, current, signedNext));
    }
    @Test public void stairEntryAndExitTransitionsAreWalkable() {
        BlockPos full = new BlockPos(0, 64, 0), stair = full.east(), raised = stair.above();
        FakeAccess entry = new FakeAccess().solid(full.below()).state(stair.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.isStairTransition(entry, full, stair));
        assertTrue(TerrainContext.canStep(entry, full, stair));
        FakeAccess exit = new FakeAccess().state(full.below(), Blocks.OAK_STAIRS.defaultBlockState()).solid(stair.below());
        assertTrue(TerrainContext.isStairTransition(exit, full, stair));
        assertTrue(TerrainContext.canStep(exit, full, stair));
        FakeAccess risingEntry = new FakeAccess().solid(full.below()).state(raised.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.canStep(risingEntry, full, raised));
        FakeAccess risingExit = new FakeAccess().state(full.below(), Blocks.OAK_STAIRS.defaultBlockState()).solid(raised.below());
        assertTrue(TerrainContext.canStep(risingExit, full, raised));
        FakeAccess directEntry = new FakeAccess().solid(full).state(stair, Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.canStep(directEntry, full, stair));
        FakeAccess directExit = new FakeAccess().state(full, Blocks.OAK_STAIRS.defaultBlockState()).solid(stair);
        assertTrue(TerrainContext.canStep(directExit, full, stair));
        assertFalse(TerrainContext.canStep(entry.blocked(stair.above()), full, stair));
    }
    @Test public void stairFlightsUseFeetHeightAndValidateHeadroom() {
        BlockPos start = new BlockPos(0, 64, 0), first = start.east().above(), second = first.east().above();
        FakeAccess access = new FakeAccess().solid(start.below(), first.below(), second.below())
                .state(first.below(), Blocks.OAK_STAIRS.defaultBlockState())
                .state(second.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.canStand(access, start));
        assertTrue(TerrainContext.canStand(access, first));
        assertTrue(TerrainContext.canStep(access, start, first));
        assertTrue(TerrainContext.isStairTransition(access, first, second));
        assertTrue(TerrainContext.canStep(access, first, second));
        assertFalse(TerrainContext.canStep(access.blocked(second.above(2)), first, second));
        BlockPos stairNode = second.below();
        assertTrue(TerrainContext.canStand(access, stairNode));
        assertFalse(TerrainContext.canStand(access.blocked(stairNode.above()), stairNode));
    }
    @Test public void stairPlatformTransitionsCoverFlatRiseAndDescent() {
        BlockPos full = new BlockPos(0, 64, 0), stair = full.east();
        TerrainContextTest.FakeAccess flat = new TerrainContextTest.FakeAccess()
                .solid(full.below(), stair.below()).state(stair, Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.canStep(flat, full, stair)); assertTrue(TerrainContext.canStep(flat, stair, full));
        BlockPos high = full.above(), lowStair = stair;
        TerrainContextTest.FakeAccess descending = new TerrainContextTest.FakeAccess()
                .solid(high.below(), lowStair.below()).state(lowStair, Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainContext.canStep(descending, high, lowStair)); assertTrue(TerrainContext.canStep(descending, lowStair, high));
        assertFalse(TerrainContext.canStep(descending.blocked(lowStair.above(3)), high, lowStair));
    }
    @Test public void avoidanceAndPhysicsHelpersHaveBoundaries() {
        BlockPos pos = new BlockPos(0, 64, 0);
        FakeAccess access = new FakeAccess();
        assertEquals(0.0, TerrainContext.avoidanceCost(access, pos), 0.0);
        access.state(pos.east(), Blocks.LAVA.defaultBlockState());
        assertEquals(4.0, TerrainContext.avoidanceCost(access, pos), 0.0);
        access.state(pos, Blocks.LAVA.defaultBlockState());
        assertEquals(TerrainContext.COST_INF, TerrainContext.avoidanceCost(access, pos), 0.0);
        assertEquals(1.1, TerrainContext.landingDamping(2.0), 0.000001);
        assertEquals(0.35, TerrainContext.edgeLip(0.1), 0.0);
        assertEquals(0.4, TerrainContext.edgeLip(0.4), 0.0);
        assertEquals(0.45, TerrainContext.edgeLip(0.9), 0.0);
    }
    static final class FakeAccess implements TerrainContext.Access {
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final Set<BlockPos> solid = new HashSet<>();
        private final Set<BlockPos> blocked = new HashSet<>();
        private final Set<BlockPos> notLoaded = new HashSet<>();
        private boolean collisionFree = true;
        FakeAccess solid(BlockPos... positions) {
            solid.addAll(List.of(positions));
            return this;
        }
        FakeAccess blocked(BlockPos... positions) {
            blocked.addAll(List.of(positions));
            return this;
        }
        FakeAccess notLoaded(BlockPos... positions) {
            notLoaded.addAll(List.of(positions));
            return this;
        }
        FakeAccess state(BlockPos pos, BlockState state) {
            states.put(pos, state);
            return this;
        }
        FakeAccess collisionFree(boolean value) {
            collisionFree = value;
            return this;
        }
        @Override public boolean isLoaded(BlockPos pos) {
            return !notLoaded.contains(pos);
        }
        @Override public BlockState stateAt(BlockPos pos) {
            BlockState state = states.get(pos);
            if (state != null) return state;
            return solid.contains(pos) || blocked.contains(pos)
                    ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        @Override public boolean clearAt(BlockPos pos) {
            return isLoaded(pos) && !solid.contains(pos) && !blocked.contains(pos);
        }
        @Override public double supportHeight(BlockPos pos) {
            if (!isLoaded(pos)) return Double.NaN;
            return TerrainContext.isPartialSupport(stateAt(pos)) ? 0.5 : solid.contains(pos) ? 1.0 : 0.0;
        }
        @Override public boolean noCollision(AABB box) { return collisionFree; }
        @Override public boolean noCollisionExcept(AABB box, BlockPos... ignored) {
            if (collisionFree) return true; for (BlockPos pos : ignored) if (TerrainContext.isTraversableDoorway(stateAt(pos))) return true; return false;
        }
    }
}
