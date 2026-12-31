package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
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

    @Test
    public void tickCostsMatchFormulas() {
        assertEquals(20.0 / 4.317, TerrainContext.WALK_ONE_BLOCK_COST, 0.0);
        assertEquals(20.0 / 5.612, TerrainContext.SPRINT_ONE_BLOCK_COST, 0.0);
        assertEquals(3.1634, TerrainContext.JUMP_ONE_BLOCK_COST, 0.00001);
        assertEquals(4097, TerrainContext.FALL_N_BLOCKS_COST.length);
        assertEquals(0.0, TerrainContext.FALL_N_BLOCKS_COST[0], 0.0);
        assertTrue(TerrainContext.FALL_N_BLOCKS_COST[1] > 0.0);
    }

    @Test
    public void supportAndPassageAreConservative() {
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

    @Test
    public void bodyClearanceChecksColumnsAndBox() {
        BlockPos feet = new BlockPos(2, 64, 3);
        assertTrue(TerrainContext.bodyClear(new FakeAccess(), feet));
        assertFalse(TerrainContext.bodyClear(new FakeAccess().solid(feet.above()), feet));
        assertFalse(TerrainContext.bodyClear(new FakeAccess().collisionFree(false), feet));
        AABB box = TerrainContext.bodyBox(feet);
        assertEquals(2.2, box.minX, 0.000001);
        assertEquals(2.8, box.maxX, 0.000001);
        assertEquals(65.8, box.maxY, 0.000001);
    }

    @Test
    public void avoidanceAndPhysicsHelpersHaveBoundaries() {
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
            return solid.contains(pos) ? 1.0 : 0.0;
        }

        @Override public boolean noCollision(AABB box) {
            return collisionFree;
        }
    }
}
