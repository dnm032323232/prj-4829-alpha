package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticAStarPathfinderTest {
    @Test
    public void constantsAndHorizonAreBounded() {
        assertEquals(1500, AquaticAStarPathfinder.MAX_VISITED_NODES);
        assertEquals(16, AquaticAStarPathfinder.HORIZONTAL_RADIUS);
        assertEquals(24, AquaticAStarPathfinder.VERTICAL_RADIUS);
        assertEquals(12, AquaticAStarPathfinder.ESCAPE_RADIUS);
        assertEquals(12, AquaticAStarPathfinder.MAGMA_OXYGEN_RADIUS);
        assertEquals(4, AquaticAStarPathfinder.ESCAPE_DOWN);
        assertEquals(2, AquaticAStarPathfinder.ESCAPE_UP);
        BlockPos start = new BlockPos(0, 64, 0);
        assertTrue(AquaticAStarPathfinder.withinHorizon(start, start.offset(16, 24, 16)));
        assertFalse(AquaticAStarPathfinder.withinHorizon(start, start.offset(17, 0, 0)));
        assertFalse(AquaticAStarPathfinder.withinHorizon(start, start.offset(0, 25, 0)));
    }

    @Test
    public void sixAxisWaterRouteDoesNotNeedGroundSupport() {
        BlockPos start = new BlockPos(0, 64, 0), middle = start.above(), goal = middle.east();
        FakeAccess access = new FakeAccess(start, middle, goal);
        assertEquals(List.of(start, middle, goal), AquaticAStarPathfinder.findPath(access, start, goal));
    }

    @Test
    public void diagonalRequiresBothOrthogonalClearWaterSides() {
        BlockPos from = new BlockPos(0, 64, 0), diagonal = from.offset(1, 0, 1);
        FakeAccess access = new FakeAccess(from, diagonal, from.east());
        assertFalse(AquaticAStarPathfinder.neighbors(access, from).stream()
                .anyMatch(edge -> edge.to().equals(diagonal)));
        access.addWater(from.south());
        assertTrue(AquaticAStarPathfinder.neighbors(access, from).stream()
                .anyMatch(edge -> edge.to().equals(diagonal)));
    }

    @Test
    public void sameYAndRaisedShoreExitsShareTheGraph() {
        BlockPos start = new BlockPos(0, 64, 0), same = start.east(), raised = same.above();
        FakeAccess access = new FakeAccess(start);
        access.addShore(same);
        access.addShore(raised);
        assertEquals(List.of(start, same), AquaticAStarPathfinder.findPath(access, start, same));
        assertEquals(List.of(start, raised), AquaticAStarPathfinder.findPath(access, start, raised));
        assertEquals(List.of(raised, start), AquaticAStarPathfinder.findPath(access, raised, start));
    }

    @Test
    public void clearLineAndDirectLineHaveDifferentWaterRequirements() {
        BlockPos start = new BlockPos(0, 64, 0), middle = start.above(), goal = middle.above();
        FakeAccess access = new FakeAccess(start, middle, goal);
        Vec3 from = start.getCenter(), to = goal.getCenter();
        assertTrue(AquaticAStarPathfinder.clearLine(access, from, to));
        access.water.remove(middle);
        assertFalse(AquaticAStarPathfinder.clearLine(access, from, to));
        assertTrue(AquaticAStarPathfinder.directLine(access, from, to));
    }

    @Test
    public void bestSoFarReturnsPartialProgressForDistantGoal() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east(), goal = start.offset(20, 0, 0);
        FakeAccess access = new FakeAccess(start, next);
        List<BlockPos> route = AquaticAStarPathfinder.findPath(access, start, goal);
        assertEquals(List.of(start, next), route);
    }

    @Test
    public void invalidGoalAndAirEscapeAreHandled() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.east();
        FakeAccess access = new FakeAccess(start);
        assertTrue(AquaticAStarPathfinder.findPath(access, start, goal).isEmpty());
        BlockPos surface = start.above();
        access.addWater(surface);
        access.clear.add(surface.above());
        access.clear.add(surface.above(2));
        assertEquals(surface, AquaticAStarPathfinder.findAirEscape(access, start));
        assertEquals(surface, AquaticAStarPathfinder.findAirEscape(access, surface));
    }

    @Test
    public void magmaOxygenRequiresMagmaAndTwoClearWaterBlocks() {
        BlockPos eye = new BlockPos(0, 64, 0), magma = eye.east();
        FakeAccess access = new FakeAccess(eye);
        access.addMagma(magma);
        assertTrue(AquaticAStarPathfinder.isMagmaOxygen(access, magma));
        access.water.remove(magma.above(2));
        assertFalse(AquaticAStarPathfinder.isMagmaOxygen(access, magma));
    }

    @Test
    public void magmaOxygenRequiresAReachableWaterColumn() {
        BlockPos start = new BlockPos(0, 64, 0), middle = start.above();
        BlockPos magma = start.east();
        FakeAccess access = new FakeAccess(start, middle);
        access.addMagma(magma);
        assertEquals(magma, AquaticAStarPathfinder.findMagmaOxygen(access, start));
        FakeAccess blocked = new FakeAccess(start);
        blocked.addMagma(magma);
        assertNull(AquaticAStarPathfinder.findMagmaOxygen(blocked, start));
    }

    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), clear = new HashSet<>(), fitted = new HashSet<>();
        private final Set<BlockPos> solid = new HashSet<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();

        private FakeAccess(BlockPos... nodes) {
            for (BlockPos pos : nodes) addWater(pos);
        }

        private void addWater(BlockPos pos) {
            water.add(pos);
            clear.add(pos);
            fitted.add(pos);
        }

        private void addMagma(BlockPos pos) {
            states.put(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
            solid.add(pos); clear.remove(pos); fitted.remove(pos);
            addWater(pos.above()); addWater(pos.above(2));
        }

        private void addShore(BlockPos pos) {
            clear.add(pos);
            clear.add(pos.above());
            solid.add(pos.below());
        }

        @Override public BlockState stateAt(BlockPos pos) { return states.get(pos); }
        @Override public boolean isLoaded(BlockPos pos) { return true; }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public boolean fitsSwimBox(BlockPos pos) { return fitted.contains(pos); }
        @Override public boolean solidAt(BlockPos pos) { return solid.contains(pos); }
    }
}
