package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowParkourTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void flatLandingUsesDistanceMalusAndStopsAtLanding() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(landing.below());
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(landing, neighbors[0].asBlockPos());
        assertEquals(3.5F, neighbors[0].costMalus, 0.0F);
    }

    @Test
    public void distanceFourFlatLandingCostsFourPointFive() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(4, 0, 0);
        FakeAccess world = new FakeAccess().solid(landing.below());
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(landing, neighbors[0].asBlockPos());
        assertEquals(4.5F, neighbors[0].costMalus, 0.0F);
    }

    @Test
    public void ascentAddsUpperNodeWithHardMalus() {
        BlockPos from = new BlockPos(0, 64, 0), support = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(support);
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(support.above(), neighbors[0].asBlockPos());
        assertEquals(4.5F, neighbors[0].costMalus, 0.0F);
    }

    @Test
    public void adjacentSupportHazardAndHeadroomRejectEdges() {
        BlockPos from = new BlockPos(0, 64, 0), adjacent = from.east();
        assertEquals(0, count(new FakeAccess().solid(adjacent.below()), from));
        assertEquals(0, count(new FakeAccess().state(adjacent.below(), Blocks.MAGMA_BLOCK.defaultBlockState()), from));
        assertEquals(0, count(new FakeAccess().blocked(from.above(2)), from));
        assertEquals(0, count(new FakeAccess().blocked(adjacent.above()), from));
        assertEquals(0, count(new FakeAccess().blocked(adjacent.above(2)), from));
    }

    @Test
    public void hazardousAscentLandingIsRejected() {
        BlockPos from = new BlockPos(0, 64, 0), support = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(support)
                .state(support, Blocks.MAGMA_BLOCK.defaultBlockState());
        assertEquals(0, count(world, from));
    }

    @Test
    public void missingDestinationSkyClearsTheWholeScan() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(4, 0, 0);
        FakeAccess world = new FakeAccess().blocked(from.offset(2, 3, 0)).solid(landing.below());
        assertEquals(0, count(world, from));
    }

    @Test
    public void groundedNonFloatingGateIsRequired() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(landing.below());
        assertEquals(0, FollowParkour.addNeighbors(world, new Node[32], 0, world.nodeAt(from), false, false));
        assertEquals(0, FollowParkour.addNeighbors(world, new Node[32], 0, world.nodeAt(from), true, true));
        assertEquals(1, count(world, from));
    }

    @Test
    public void sprintAndTakeoffLipBoundariesAreExplicit() {
        BlockPos prev = new BlockPos(0, 64, 0), flatThree = prev.offset(3, 0, 0);
        BlockPos flatFour = prev.offset(4, 0, 0), risingTwo = prev.offset(2, 1, 0);
        assertFalse(FollowTraversal.edgeJumpSprint(3, prev, flatThree));
        assertTrue(FollowTraversal.edgeJumpSprint(4, prev, flatFour));
        assertTrue(FollowTraversal.edgeJumpSprint(2, prev, risingTwo));
        Vec3 center = prev.getBottomCenter();
        assertFalse(FollowTraversal.edgeJumpLip(prev, center, prev, flatThree, 3));
        assertFalse(FollowTraversal.edgeJumpLip(prev, center.add(0.69, 0.0, 0.0), prev, flatThree, 3));
        assertTrue(FollowTraversal.edgeJumpLip(prev, center.add(0.70, 0.0, 0.0), prev, flatThree, 3));
        assertTrue(FollowTraversal.edgeJumpLip(prev, center.add(0.45, 0.0, 0.0), prev, prev.offset(2, 0, 0), 2));
        assertTrue(FollowTraversal.edgeJumpLip(prev.east(), center, prev, prev.offset(2, 0, 0), 2));
    }

    @Test
    public void diagonalGraphCoversEverySignedOffsetAndMalus() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int ax = 1; ax <= 2; ax++) for (int az = 1; az <= 2; az++)
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos support = from.offset(ax * sx, 0, az * sz);
                    FakeAccess world = new FakeAccess();
                    if (dy == 0) world.solid(support.below()); else world.solid(support);
                    Node[] neighbors = new Node[128];
                    int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
                    assertEquals(1, count);
                    assertEquals(from.offset(ax * sx, dy, az * sz), neighbors[0].asBlockPos());
                    assertEquals(dy == 0 ? 4.5F : 5.5F, neighbors[0].costMalus, 0.0F);
                }
    }

    @Test
    public void diagonalShouldersRequireClearColumnsThroughAscendingHeadroom() {
        BlockPos from = new BlockPos(0, 64, 0), support = from.offset(2, 0, 1);
        for (int y = 0; y <= 3; y++) {
            assertEquals(0, count(new FakeAccess().solid(support).blocked(from.east().above(y)), from));
            assertEquals(0, count(new FakeAccess().solid(support).blocked(from.south().above(y)), from));
        }
    }

    @Test
    public void diagonalRejectsAdjacentHazardsMissingSupportAndBlockedHeadroom() {
        BlockPos from = new BlockPos(0, 64, 0), support = from.offset(2, 0, 1), target = support.above();
        for (BlockState hazard : List.of(Blocks.LAVA.defaultBlockState(), Blocks.FIRE.defaultBlockState(),
                Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.CACTUS.defaultBlockState())) {
            assertEquals(0, count(new FakeAccess().solid(support).state(from.east(), hazard), from));
        }
        assertEquals(0, count(new FakeAccess(), from));
        assertEquals(0, count(new FakeAccess().solid(support).blocked(target.above(2)), from));
        assertEquals(0, count(new FakeAccess().solid(support).blocked(from.above(2)), from));
        assertEquals(0, count(new FakeAccess().solid(support).blocked(from.above(3)), from));
    }

    @Test
    public void diagonalMovementUsesNormalizedLipAndSprintThresholds() {
        assertTrue(FollowParkour.isDiagonalStep(1, 1));
        assertTrue(FollowParkour.isDiagonalStep(2, 2));
        assertFalse(FollowParkour.isDiagonalStep(1, 0));
        assertFalse(FollowParkour.diagonalSprint(1, 1, 0));
        assertTrue(FollowParkour.diagonalSprint(2, 1, 0));
        assertTrue(FollowParkour.diagonalSprint(1, 1, 1));
        BlockPos prev = new BlockPos(0, 64, 0);
        Vec3 direction = new Vec3(1, 0, 1).normalize();
        assertTrue(FollowParkour.diagonalLip(prev.getBottomCenter().add(direction.scale(0.35)), prev, 1, 1));
        assertFalse(FollowParkour.diagonalLip(prev.getBottomCenter().add(direction.scale(0.34)), prev, 1, 1));
    }

    private static int count(FakeAccess world, BlockPos from) {
        return FollowParkour.addNeighbors(world, new Node[32], 0, world.nodeAt(from), true, false);
    }

    private static final class FakeAccess implements FollowParkour.Access {
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final Map<BlockPos, Node> nodes = new HashMap<>();
        private final java.util.Set<BlockPos> solid = new java.util.HashSet<>();
        private final java.util.Set<BlockPos> blocked = new java.util.HashSet<>();

        FakeAccess solid(BlockPos... positions) {
            solid.addAll(List.of(positions));
            return this;
        }

        FakeAccess blocked(BlockPos... positions) {
            blocked.addAll(List.of(positions));
            return this;
        }

        FakeAccess state(BlockPos pos, BlockState state) {
            states.put(pos, state);
            return this;
        }

        @Override public BlockState stateAt(BlockPos pos) {
            BlockState state = states.get(pos);
            if (state != null) return state;
            return solid.contains(pos) || blocked.contains(pos) ? Blocks.STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        @Override public boolean clearAt(BlockPos pos) {
            return !solid.contains(pos) && !blocked.contains(pos);
        }

        @Override public boolean solidAt(BlockPos pos) {
            return solid.contains(pos);
        }

        @Override public Node nodeAt(BlockPos pos) {
            return nodes.computeIfAbsent(pos, key -> new Node(key.getX(), key.getY(), key.getZ()));
        }

        @Override public PathType pathTypeAt(BlockPos pos) {
            return PathType.WALKABLE;
        }

        @Override public float pathMalus(PathType type) {
            return 0.0F;
        }
    }
}
