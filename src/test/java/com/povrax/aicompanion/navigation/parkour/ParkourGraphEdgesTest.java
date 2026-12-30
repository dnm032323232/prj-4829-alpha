package com.povrax.aicompanion.navigation.parkour;

import com.povrax.aicompanion.navigation.FollowPathEvaluator;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.BeforeClass;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.*;

public class ParkourGraphEdgesTest {
    private static final BlockPos FROM = new BlockPos(0, 64, 0);

    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void groundedFloatGateAndCardinalGapFamilies() {
        Map<BlockPos, BlockState> flat = platforms(2, 0);
        BlockPos to = new BlockPos(2, 64, 0);
        assertNotNull(find(flat, FROM, to, true, false));
        assertNull(find(flat, FROM, to, false, false));
        assertNull(find(flat, FROM, to, true, true));
        Map<BlockPos, BlockState> up = platforms(2, 1);
        runway(up, 1, 1, 0);
        assertNotNull(find(up, FROM, new BlockPos(2, 65, 0), true, false));
        Map<BlockPos, BlockState> two = platforms(3, 0);
        runway(two, 1, 1, 0);
        assertNotNull(find(two, FROM, new BlockPos(3, 64, 0), true, false));
        Map<BlockPos, BlockState> three = platforms(4, 0);
        runway(three, 3, 1, 0);
        assertNotNull(find(three, FROM, new BlockPos(4, 64, 0), true, false));
        Map<BlockPos, BlockState> four = platforms(5, -1);
        runway(four, 3, 1, 0);
        BlockPos fourTo = new BlockPos(5, 63, 0);
        four.put(fourTo.east().below(), Blocks.STONE.defaultBlockState());
        assertNotNull(find(four, FROM, fourTo, true, false));
    }

    @Test
    public void effectiveRiseRestrictedTakeoffHazardAndHeadroomRejectEdges() {
        Map<BlockPos, BlockState> slabRise = new HashMap<>();
        BlockPos slabTo = new BlockPos(2, 65, 0);
        slabRise.put(FROM.below(), Blocks.OAK_SLAB.defaultBlockState());
        slabRise.put(slabTo.below(), Blocks.STONE.defaultBlockState());
        assertNull(find(slabRise, FROM, slabTo, true, false));
        Map<BlockPos, BlockState> honey = platforms(2, 0);
        honey.put(FROM.below(), Blocks.HONEY_BLOCK.defaultBlockState());
        assertNull(find(honey, FROM, new BlockPos(2, 64, 0), true, false));
        Map<BlockPos, BlockState> hazard = platforms(2, 0);
        BlockPos to = new BlockPos(2, 64, 0);
        hazard.put(to.east(), Blocks.LAVA.defaultBlockState());
        assertNull(find(hazard, FROM, to, true, false));
        Map<BlockPos, BlockState> ceiling = platforms(2, 0);
        ceiling.put(FROM.above(2), Blocks.STONE.defaultBlockState());
        assertNull(find(ceiling, FROM, to, true, false));
    }

    @Test
    public void parkourEvaluationBudgetIsBoundedAndResettable() {
        FollowPathEvaluator evaluator = new FollowPathEvaluator();
        for (int i = 0; i < FollowPathEvaluator.PARKOUR_EVALUATION_LIMIT; i++) {
            assertTrue(evaluator.tryConsumeParkourEvaluation());
        }
        assertFalse(evaluator.tryConsumeParkourEvaluation());
        evaluator.resetParkourEvaluationBudget();
        assertTrue(evaluator.tryConsumeParkourEvaluation());
    }

    @Test
    public void shortAndSkewDiagonalFamiliesAreIntegrated() {
        for (int[] offset : new int[][]{{1, 1}, {2, 1}, {1, 2}}) {
            Map<BlockPos, BlockState> states = diagonalPlatforms(offset[0], offset[1], 0);
            BlockPos to = new BlockPos(offset[0], 64, offset[1]);
            assertNotNull("missing diagonal " + offset[0] + "," + offset[1],
                    find(states, FROM, to, true, false));
        }
    }

    @Test
    public void diagonalSimulationAndBothShoulderColumnsAreRequired() {
        Map<BlockPos, BlockState> shortDiagonal = diagonalPlatforms(2, 2, 0);
        BlockPos shortTo = new BlockPos(2, 64, 2);
        assertNotNull(find(shortDiagonal, FROM, shortTo, true, false));
        Map<BlockPos, BlockState> longDiagonal = diagonalPlatforms(3, 2, 0);
        runway(longDiagonal, 1, 1, 1);
        assertNotNull(find(longDiagonal, FROM, new BlockPos(3, 64, 2), true, false));
        shortDiagonal.put(FROM.offset(1, 0, 0), Blocks.STONE.defaultBlockState());
        assertNull(find(shortDiagonal, FROM, shortTo, true, false));
        Map<BlockPos, BlockState> blockedZ = diagonalPlatforms(2, 2, 0);
        blockedZ.put(FROM.offset(0, 0, 1), Blocks.STONE.defaultBlockState());
        assertNull(find(blockedZ, FROM, shortTo, true, false));
    }

    @Test
    public void diagonalAscentUsesUpperShoulderClearance() {
        Map<BlockPos, BlockState> states = diagonalPlatforms(1, 1, 1);
        BlockPos to = new BlockPos(1, 65, 1);
        assertNotNull(find(states, FROM, to, true, false));
        states.put(FROM.east().above(2), Blocks.STONE.defaultBlockState());
        assertNull(find(states, FROM, to, true, false));
    }

    @Test
    public void destinationPreflightRejectsUnsupportedAndObstructedAir() {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos to = new BlockPos(2, 64, 0);
        CollisionGetter level = level(states);
        assertFalse(ParkourGraphEdges.hasDestinationAir(level, to));
        states.put(to.below(), Blocks.STONE.defaultBlockState());
        assertTrue(ParkourGraphEdges.hasDestinationAir(level, to));
        states.put(to.above(), Blocks.STONE.defaultBlockState());
        assertFalse(ParkourGraphEdges.hasDestinationAir(level, to));
    }

    @Test
    public void diagonalPillarDoesNotRequestBackstep() {
        Map<BlockPos, BlockState> states = diagonalPlatforms(2, 1, 1);
        states.put(new BlockPos(-1, 63, -1), Blocks.STONE.defaultBlockState());
        ParkourEdge edge = find(states, FROM, new BlockPos(2, 65, 1), true, false);
        assertNotNull(edge);
        assertFalse(edge.needsBackstep());
    }

    private static ParkourEdge find(Map<BlockPos, BlockState> states, BlockPos from, BlockPos to,
                                    boolean grounded, boolean floatAllowed) {
        return ParkourGraphEdges.findEdge(level(states), from, to, grounded, floatAllowed);
    }

    private static Map<BlockPos, BlockState> platforms(int distance, int dy) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos to = new BlockPos(distance, 64 + dy, 0);
        states.put(FROM.below(), Blocks.STONE.defaultBlockState());
        states.put(to.below(), Blocks.STONE.defaultBlockState());
        return states;
    }

    private static Map<BlockPos, BlockState> diagonalPlatforms(int dx, int dz, int dy) {
        Map<BlockPos, BlockState> states = new HashMap<>();
        BlockPos to = new BlockPos(dx, 64 + dy, dz);
        states.put(FROM.below(), Blocks.STONE.defaultBlockState());
        states.put(to.below(), Blocks.STONE.defaultBlockState());
        return states;
    }

    private static void runway(Map<BlockPos, BlockState> states, int count, int dx, int dz) {
        for (int i = 1; i <= count; i++) {
            states.put(FROM.offset(-dx * i, 0, -dz * i).below(), Blocks.STONE.defaultBlockState());
        }
    }

    private static CollisionGetter level(Map<BlockPos, BlockState> states) {
        return (CollisionGetter) Proxy.newProxyInstance(ParkourGraphEdgesTest.class.getClassLoader(),
                new Class<?>[]{CollisionGetter.class}, (proxy, method, args) -> {
                    if (method.getName().equals("getBlockState")) {
                        return states.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
                    }
                    if (method.getName().equals("getFluidState")) {
                        return states.getOrDefault(args[0], Blocks.AIR.defaultBlockState()).getFluidState();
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
