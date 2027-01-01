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
        assertEquals(320, AquaticAStarPathfinder.MAX_VISITED_NODES);
        assertEquals(16, AquaticAStarPathfinder.HORIZON_RADIUS);
        assertEquals(32, AquaticAStarPathfinder.VERTICAL_RADIUS);
        assertEquals(128, AquaticAStarPathfinder.MAX_FOLLOW_RANGE);
        assertEquals(12, AquaticAStarPathfinder.MAGMA_OXYGEN_RADIUS);
        assertEquals(320, AquaticAStarPathfinder.MAGMA_MAX_VISITED_NODES);
        assertEquals(3, AquaticAStarPathfinder.MAGMA_CANDIDATE_LIMIT);
        BlockPos start = new BlockPos(0, 64, 0);
        assertTrue(AquaticAStarPathfinder.withinHorizon(start, start.offset(16, 32, 16)));
        assertFalse(AquaticAStarPathfinder.withinHorizon(start, start.offset(17, 0, 0)));
        assertFalse(AquaticAStarPathfinder.withinHorizon(start, start.offset(0, 33, 0)));
    }
    @Test
    public void sixAxisWaterRouteDoesNotNeedGroundSupport() {
        BlockPos start = new BlockPos(0, 64, 0), middle = start.above(), goal = middle.east();
        FakeAccess access = new FakeAccess(start, middle, goal);
        assertEquals(List.of(start, middle, goal), AquaticAStarPathfinder.findPath(access, start, goal));
        assertEquals(List.of(start, middle), AquaticAStarPathfinder.findPath(access, start, goal, false, 1));
    }
    @Test
    public void clearLineDoesNotCollapseTheStepByStepRoute() {
        BlockPos start = new BlockPos(0, 64, 0), middle = start.east(), goal = middle.east();
        FakeAccess access = new FakeAccess(start, middle, goal);
        assertTrue(AquaticAStarPathfinder.clearLine(access, start.getCenter(), goal.getCenter()));
        assertEquals(List.of(start, middle, goal), AquaticAStarPathfinder.findPath(access, start, goal));
    }
    @Test
    public void diagonalRequiresBothOrthogonalAndTheirAboveBlocks() {
        BlockPos from = new BlockPos(0, 64, 0), diagonal = from.offset(1, 0, 1);
        FakeAccess access = new FakeAccess(from, diagonal);
        access.addWater(from.east()); access.clear.add(from.east().above());
        assertFalse(AquaticAStarPathfinder.neighbors(access, from).stream().anyMatch(edge -> edge.to().equals(diagonal)));
        FakeAccess drySide = new FakeAccess(from, diagonal);
        drySide.addWater(from.east()); drySide.clear.add(from.east().above()); drySide.clear.add(from.south()); drySide.clear.add(from.south().above());
        assertFalse(AquaticAStarPathfinder.neighbors(drySide, from).stream().anyMatch(edge -> edge.to().equals(diagonal)));
        access.addWater(from.south());
        assertFalse(AquaticAStarPathfinder.neighbors(access, from).stream().anyMatch(edge -> edge.to().equals(diagonal)));
        access.addWater(from.south().above());
        assertTrue(AquaticAStarPathfinder.neighbors(access, from).stream().anyMatch(edge -> edge.to().equals(diagonal)));
    }
    @Test
    public void blockedDiagonalFallsBackToOrthogonalSteps() {
        BlockPos from = new BlockPos(0, 64, 0), diagonal = from.offset(1, 0, 1);
        FakeAccess access = new FakeAccess(from, diagonal, from.east());
        access.addSolid(from.east().above());
        List<BlockPos> route = AquaticAStarPathfinder.findPath(access, from, diagonal);
        assertEquals(List.of(from, from.east(), diagonal), route);
        assertEquals(from.east(), route.get(1));
        for (int i = 1; i < route.size(); i++) assertEquals(1, Math.abs(route.get(i).getX() - route.get(i - 1).getX())
                + Math.abs(route.get(i).getY() - route.get(i - 1).getY()) + Math.abs(route.get(i).getZ() - route.get(i - 1).getZ()));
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
    public void dryTunnelsJoinWaterAndDryGraph() {
        BlockPos start = new BlockPos(0, 64, 0), tunnel = start.east(), next = tunnel.east();
        FakeAccess access = new FakeAccess(start);
        access.addTunnel(tunnel);
        access.addTunnel(next);
        assertTrue(AquaticContext.isSupportedShoreExit(access, tunnel));
        assertTrue(AquaticContext.isSupportedDryTunnel(access, tunnel));
        assertEquals(List.of(start, tunnel), AquaticAStarPathfinder.findPath(access, start, tunnel));
        assertEquals(List.of(tunnel, next), AquaticAStarPathfinder.findPath(access, tunnel, next));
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
    public void distantGoalIsProjectedAndRouteStaysContinuous() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(40, 0, 0);
        FakeAccess access = new FakeAccess();
        for (int x = 0; x <= 32; x++) access.addWater(start.offset(x, 0, 0));
        BlockPos projected = AquaticAStarPathfinder.projectGoal(start, goal);
        assertEquals(start.offset(16, 0, 0), projected);
        List<BlockPos> route = AquaticAStarPathfinder.findPath(access, start, goal);
        assertEquals(17, route.size());
        assertEquals(projected, route.get(route.size() - 1));
        for (int i = 1; i < route.size(); i++) {
            BlockPos previous = route.get(i - 1), current = route.get(i);
            assertEquals(1, Math.abs(current.getX() - previous.getX()) + Math.abs(current.getY() - previous.getY())
                    + Math.abs(current.getZ() - previous.getZ()));
        }
        BlockPos nextStart = route.get(route.size() - 1);
        List<BlockPos> continuation = AquaticAStarPathfinder.findPath(access, nextStart, goal);
        assertEquals(start.offset(32, 0, 0), continuation.get(continuation.size() - 1));
    }
    @Test
    public void projectionClampsEachAxisAndPreservesDirection() {
        BlockPos start = new BlockPos(0, 64, 0);
        assertEquals(start.offset(16, 21, -16), AquaticAStarPathfinder.projectGoal(start, start.offset(48, 64, -48)));
        assertEquals(start.offset(16, 26, -8), AquaticAStarPathfinder.projectGoal(start, start.offset(40, 64, -20)));
        assertEquals(start.offset(128, 0, 0), AquaticAStarPathfinder.projectFollowGoal(start, start.offset(128, 0, 0)));
        assertEquals(start.offset(128, 0, 0), AquaticAStarPathfinder.projectFollowGoal(start, start.offset(129, 0, 0)));
        BlockPos diagonal = AquaticAStarPathfinder.projectFollowGoal(start, start.offset(129, 129, 129));
        assertTrue(start.getCenter().distanceToSqr(diagonal.getCenter()) <= 128.0 * 128.0);
    }
    @Test
    public void bestSoFarReturnsPartialProgressForDistantGoal() {
        BlockPos start = new BlockPos(0, 64, 0), next = start.east(), goal = start.offset(40, 0, 0);
        FakeAccess access = new FakeAccess(start, next);
        List<BlockPos> route = AquaticAStarPathfinder.findPath(access, start, goal);
        assertEquals(List.of(start, next), route);
    }
    @Test
    public void exhaustedWideLakeAndRiverReturnBestDiscoveredContiguousRoutes() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.offset(40, 0, 0); FakeAccess lake = new FakeAccess(), river = new FakeAccess();
        for (int x = 0; x <= 9; x++) { for (int z = -2; z <= 2; z++) lake.addWater(start.offset(x, 0, z)); for (int z = 0; z <= 1; z++) river.addWater(start.offset(x, 0, z)); }
        List<BlockPos> lakeRoute = AquaticAStarPathfinder.findPath(lake, start, goal, false, 1), riverRoute = AquaticAStarPathfinder.findPath(river, start, goal, false, 1);
        for (List<BlockPos> partial : List.of(lakeRoute, riverRoute)) assertEquals(List.of(start, start.east()), partial);
    }
    @Test
    public void invalidGoalReturnsPartialProgressOnlyForValidStart() {
        BlockPos start = new BlockPos(0, 64, 0), goal = start.east();
        FakeAccess access = new FakeAccess(start);
        assertEquals(List.of(start), AquaticAStarPathfinder.findPath(access, start, goal));
        FakeAccess invalidStart = new FakeAccess();
        assertTrue(AquaticAStarPathfinder.findPath(invalidStart, start, goal).isEmpty());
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
        FakeAccess bubble = new FakeAccess(start, middle);
        bubble.addMagma(magma); bubble.bubbles.add(magma.above());
        assertEquals(magma, AquaticAStarPathfinder.findMagmaOxygen(bubble, start));
        assertFalse(AquaticContext.isSwimmable(bubble, magma.above()));
        FakeAccess blocked = new FakeAccess(start);
        blocked.addMagma(magma);
        assertNull(AquaticAStarPathfinder.findMagmaOxygen(blocked, start));
    }
    @Test
    public void magmaOxygenRequiresEyeLineOfSightEvenWithADetour() {
        BlockPos start = new BlockPos(0, 64, 0), side = start.east(), magma = start.offset(2, 0, 0);
        BlockPos stand = magma.above(), blocker = side.above();
        FakeAccess access = new FakeAccess(start);
        access.addWater(start.above());
        access.addWater(start.above(2));
        access.addWater(start.above(2).east());
        access.addWater(start.above(2).offset(2, 0, 0));
        access.addWater(side);
        access.addMagma(magma);
        access.addSolid(blocker);
        List<BlockPos> detour = AquaticAStarPathfinder.findPath(access, start, stand);
        assertFalse(detour.isEmpty());
        assertEquals(stand, detour.get(detour.size() - 1));
        assertNull(AquaticAStarPathfinder.findMagmaOxygen(access, start));
        access.addWater(blocker);
        access.solid.remove(blocker);
        access.states.remove(blocker);
        assertEquals(magma, AquaticAStarPathfinder.findMagmaOxygen(access, start));
    }
    @Test
    public void surfaceAirPathRequiresOpenSurfaceAndClearAir() {
        BlockPos water = new BlockPos(0, 64, 0), air = water.above();
        FakeAccess access = new FakeAccess(water, water.below());
        access.clear.add(air); access.clear.add(air.above());
        assertTrue(AquaticAStarPathfinder.isSurfaceAirNode(access, air));
        assertEquals(List.of(water, air), AquaticAStarPathfinder.findSurfacePath(access, water, air));
        assertEquals(List.of(air, water), AquaticAStarPathfinder.findSurfacePath(access, air, water));
        assertFalse(AquaticAStarPathfinder.findPath(access, water, air).contains(air));
        access.addSolid(air);
        assertFalse(AquaticAStarPathfinder.isSurfaceAirNode(access, air));
        assertFalse(AquaticAStarPathfinder.findSurfacePath(access, water, air).contains(air));
        FakeAccess invalid = new FakeAccess(water, water.below()); invalid.clear.add(air); invalid.clear.add(air.above()); invalid.water.remove(water);
        assertFalse(AquaticAStarPathfinder.isSurfaceAirNode(invalid, air));
    }
    @Test
    public void magmaRadiusIncludesTheTwelveBlockBoundary() {
        BlockPos eye = new BlockPos(0, 64, 0), magma = eye.offset(12, 0, 0);
        FakeAccess access = new FakeAccess();
        for (int x = 0; x <= 12; x++) { access.addWater(eye.offset(x, 0, 0)); access.addWater(eye.offset(x, 1, 0)); }
        access.addMagma(magma);
        assertEquals(magma, AquaticAStarPathfinder.findMagmaOxygen(access, eye));
    }
    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), clear = new HashSet<>(), fitted = new HashSet<>();
        private final Set<BlockPos> solid = new HashSet<>(), bubbles = new HashSet<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private FakeAccess(BlockPos... nodes) { for (BlockPos pos : nodes) addWater(pos); }
        private void addWater(BlockPos pos) { water.add(pos); clear.add(pos); fitted.add(pos); }
        private void addMagma(BlockPos pos) {
            states.put(pos, Blocks.MAGMA_BLOCK.defaultBlockState()); solid.add(pos); clear.remove(pos); fitted.remove(pos);
            addWater(pos.above()); addWater(pos.above(2));
        }
        private void addShore(BlockPos pos) { clear.add(pos); clear.add(pos.above()); solid.add(pos.below()); }
        private void addTunnel(BlockPos pos) {
            water.remove(pos); water.remove(pos.above()); clear.add(pos); clear.remove(pos.above()); fitted.add(pos); solid.add(pos.below());
        }
        private void addSolid(BlockPos pos) {
            water.remove(pos); clear.remove(pos); fitted.remove(pos); solid.add(pos); states.put(pos, Blocks.STONE.defaultBlockState());
        }
        @Override public BlockState stateAt(BlockPos pos) { return states.get(pos); }
        @Override public boolean isLoaded(BlockPos pos) { return true; }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public boolean fitsSwimBox(BlockPos pos) { return fitted.contains(pos); }
        @Override public boolean solidAt(BlockPos pos) { return solid.contains(pos); }
        @Override public boolean downwardBubbleAt(BlockPos pos) { return bubbles.contains(pos); }
    }
}
