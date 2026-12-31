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
    public void flatLandingUsesUniformMalusAndStopsAtLanding() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(landing.below());
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(landing, neighbors[0].asBlockPos());
        assertEquals(1.5F, neighbors[0].costMalus, 0.0F);
    }

    @Test
    public void distanceFourFlatLandingUsesTheSameMalus() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(4, 0, 0);
        FakeAccess world = new FakeAccess().solid(landing.below());
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(landing, neighbors[0].asBlockPos());
        assertEquals(1.5F, neighbors[0].costMalus, 0.0F);
    }

    @Test
    public void ascentAddsUpperNodeWithAscendingMalus() {
        BlockPos from = new BlockPos(0, 64, 0), support = from.offset(2, 0, 0);
        FakeAccess world = new FakeAccess().solid(support);
        Node[] neighbors = new Node[32];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        assertEquals(1, count);
        assertEquals(support.above(), neighbors[0].asBlockPos());
        assertEquals(2.0F, neighbors[0].costMalus, 0.0F);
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
        BlockPos risingThree = prev.offset(3, 1, 0);
        assertTrue(FollowTraversal.edgeJumpSprint(3, prev, flatThree));
        assertTrue(FollowTraversal.edgeJumpSprint(4, prev, flatFour));
        assertFalse(FollowTraversal.edgeJumpSprint(2, prev, prev.offset(2, 0, 0)));
        assertTrue(FollowTraversal.edgeJumpSprint(2, prev, risingTwo));
        Vec3 center = prev.getBottomCenter();
        assertFalse(FollowTraversal.edgeJumpLip(prev, center, prev, flatThree, 3));
        assertFalse(FollowTraversal.edgeJumpLip(prev, center.add(0.049, 0.0, 0.0), prev, risingThree, 3));
        assertTrue(FollowTraversal.edgeJumpLip(prev, center.add(0.05, 0.0, 0.0), prev, risingThree, 3));
        assertFalse(FollowTraversal.edgeJumpLip(prev, center.add(0.31, 0.0, 0.0), prev, flatThree, 3));
        assertTrue(FollowTraversal.edgeJumpLip(prev, center.add(0.32, 0.0, 0.0), prev, flatThree, 3));
        assertFalse(FollowTraversal.edgeJumpLip(prev, center.add(0.31, 0.0, 0.0), prev, prev.offset(2, 0, 0), 2));
        assertTrue(FollowTraversal.edgeJumpLip(prev, center.add(0.32, 0.0, 0.0), prev, prev.offset(2, 0, 0), 2));
        assertTrue(FollowTraversal.edgeJumpLip(prev.east(), center, prev, prev.offset(2, 0, 0), 2));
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
