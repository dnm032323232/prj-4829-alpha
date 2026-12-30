package com.povrax.aicompanion.navigation.parkour;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class ParkourSafetyCheckTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void effectiveRiseDropAndWaterExceptionBoundaries() {
        assertTrue(ParkourSafetyCheck.effectiveRiseAllowed(64.0, 65.25));
        assertFalse(ParkourSafetyCheck.effectiveRiseAllowed(64.0, 65.250001));
        assertFalse(ParkourSafetyCheck.effectiveRiseAllowed(64.5, 66.0));
        assertTrue(ParkourSafetyCheck.isDropAllowed(64.0, 61.0, false));
        assertFalse(ParkourSafetyCheck.isDropAllowed(64.0, 60.999, false));
        assertTrue(ParkourSafetyCheck.isDropAllowed(64.0, 60.0, true));
        assertFalse(ParkourSafetyCheck.isDropAllowed(Double.NaN, 64.0, true));
    }

    @Test
    public void restrictedTakeoffSlipperyAndHazardBlocks() {
        for (BlockState state : List.of(Blocks.HONEY_BLOCK.defaultBlockState(), Blocks.COBWEB.defaultBlockState(),
                Blocks.SOUL_SAND.defaultBlockState(), Blocks.POWDER_SNOW.defaultBlockState())) {
            assertTrue(ParkourSafetyCheck.isTakeOffRestricted(state));
        }
        assertFalse(ParkourSafetyCheck.isTakeOffRestricted(Blocks.STONE.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isSlippery(Blocks.ICE.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isSlippery(Blocks.PACKED_ICE.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isSlippery(Blocks.BLUE_ICE.defaultBlockState()));
        for (BlockState state : List.of(Blocks.LAVA.defaultBlockState(), Blocks.FIRE.defaultBlockState(),
                Blocks.SOUL_FIRE.defaultBlockState(), Blocks.MAGMA_BLOCK.defaultBlockState(),
                Blocks.CACTUS.defaultBlockState(), Blocks.SWEET_BERRY_BUSH.defaultBlockState(),
                Blocks.CAMPFIRE.defaultBlockState(), Blocks.SOUL_CAMPFIRE.defaultBlockState(),
                Blocks.POWDER_SNOW.defaultBlockState(), Blocks.WITHER_ROSE.defaultBlockState())) {
            assertTrue(ParkourSafetyCheck.isHazard(state));
        }
        assertFalse(ParkourSafetyCheck.isHazard(Blocks.STONE.defaultBlockState()));
    }

    @Test
    public void thinObstaclesIncludeClosedTrapdoorsButNotOpenOnes() {
        assertTrue(ParkourSafetyCheck.isMidAirObstacle(Blocks.OAK_FENCE.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isMidAirObstacle(Blocks.IRON_BARS.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isMidAirObstacle(Blocks.CHAIN.defaultBlockState()));
        assertTrue(ParkourSafetyCheck.isMidAirObstacle(Blocks.END_ROD.defaultBlockState()));
        BlockState closed = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, false);
        BlockState open = closed.setValue(TrapDoorBlock.OPEN, true);
        assertTrue(ParkourSafetyCheck.isMidAirObstacle(closed));
        assertFalse(ParkourSafetyCheck.isMidAirObstacle(open));
        assertFalse(ParkourSafetyCheck.isMidAirObstacle(Blocks.STONE.defaultBlockState()));
    }

    @Test
    public void collisionShapeHeightsAndSupportAreMeasuredExactly() {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos full = new BlockPos(0, 63, 0), slab = new BlockPos(1, 63, 0);
        states.put(full, Blocks.STONE.defaultBlockState());
        states.put(slab, Blocks.OAK_SLAB.defaultBlockState());
        CollisionGetter level = level(states);
        assertEquals(64.0, ParkourSafetyCheck.topY(level, full), 0.0001);
        assertEquals(63.5, ParkourSafetyCheck.topY(level, slab), 0.0001);
        assertEquals(full, ParkourSafetyCheck.supportPos(level, full.above()));
        assertTrue(Double.isNaN(ParkourSafetyCheck.topY(level, full.above())));
    }

    @Test
    public void headroomAdjacentHazardsAndSafeWaterDepth() {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos from = new BlockPos(0, 64, 0), to = new BlockPos(2, 64, 0);
        states.put(from.above(2), Blocks.STONE.defaultBlockState());
        CollisionGetter level = level(states);
        assertFalse(ParkourSafetyCheck.hasHeadroom(level, from, to, 0));
        assertTrue(ParkourSafetyCheck.hasHeadroom(level, from, to, -1));
        states.clear();
        states.put(to.east(), Blocks.LAVA.defaultBlockState());
        assertTrue(ParkourSafetyCheck.hazardNear(level, to));
        states.clear();
        states.put(to.below(), Blocks.WATER.defaultBlockState());
        states.put(to.below(2), Blocks.WATER.defaultBlockState());
        assertTrue(ParkourSafetyCheck.isSafeWater(level, to));
        states.remove(to.below(2));
        assertFalse(ParkourSafetyCheck.isSafeWater(level, to));
        states.put(to.below(2), Blocks.MAGMA_BLOCK.defaultBlockState());
        assertFalse(ParkourSafetyCheck.isSafeWater(level, to));
    }

    @Test
    public void diagonalShouldersUseFullStepsInSignedDirections() {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos from = new BlockPos(0, 64, 0);
        CollisionGetter level = level(states);
        states.put(from.offset(3, 0, 0), Blocks.STONE.defaultBlockState());
        assertTrue(ParkourSafetyCheck.hasShoulderClearance(level, from, 3, 2));
        states.put(from.east(), Blocks.STONE.defaultBlockState());
        assertFalse(ParkourSafetyCheck.hasShoulderClearance(level, from, 3, 2));
        states.clear();
        states.put(from.south().above(), Blocks.STONE.defaultBlockState());
        assertFalse(ParkourSafetyCheck.hasShoulderClearance(level, from, -3, 2));
        states.clear();
        states.put(from.north(), Blocks.STONE.defaultBlockState());
        assertFalse(ParkourSafetyCheck.hasShoulderClearance(level, from, 2, -3));
        states.clear();
        assertTrue(ParkourSafetyCheck.hasShoulderClearance(level, from, -2, -1));
    }

    @Test
    public void diagonalAscentCanRequireUpperShoulderClearance() {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos from = new BlockPos(0, 64, 0);
        CollisionGetter level = level(states);
        states.put(from.east().above(2), Blocks.STONE.defaultBlockState());
        assertTrue(ParkourSafetyCheck.hasShoulderClearance(level, from, 2, 2));
        assertFalse(ParkourSafetyCheck.hasShoulderClearance(level, from, 2, 2, true));
        states.clear();
        states.put(from.north().above(2), Blocks.STONE.defaultBlockState());
        assertFalse(ParkourSafetyCheck.hasShoulderClearance(level, from, 2, -1, true));
        states.clear();
        assertTrue(ParkourSafetyCheck.hasShoulderClearance(level, from, -2, -1, true));
    }

    @Test
    public void intermediateColumnsAreComplete() {
        BlockPos from = new BlockPos(0, 64, 0);
        assertEquals(List.of(new BlockPos(1, 64, 0)),
                ParkourSafetyCheck.intermediateColumns(from, new BlockPos(2, 64, 0)));
        assertEquals(List.of(new BlockPos(1, 64, 1), new BlockPos(2, 64, 1)),
                ParkourSafetyCheck.intermediateColumns(from, new BlockPos(3, 64, 2)));
    }

    private static CollisionGetter level(Map<BlockPos, BlockState> states) {
        return (CollisionGetter) Proxy.newProxyInstance(ParkourSafetyCheckTest.class.getClassLoader(),
                new Class<?>[]{CollisionGetter.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) {
                        return states.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    }
                    if (method.getName().equals("getFluidState")) {
                        BlockState state = states.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                        return state.getFluidState();
                    }
                    if (method.getName().equals("noCollision")) return true;
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == int.class) return 0;
                    if (method.getReturnType() == long.class) return 0L;
                    if (method.getReturnType() == double.class) return 0.0;
                    return null;
                });
    }
}
