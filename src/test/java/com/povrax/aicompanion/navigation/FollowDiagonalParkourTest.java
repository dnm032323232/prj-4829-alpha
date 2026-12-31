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
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class FollowDiagonalParkourTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void multiBlockDiagonalsCoverSignedOffsetsAndMalus() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int ax = 1; ax <= 2; ax++) for (int az = 1; az <= 2; az++) {
            if (ax == 1 && az == 1) continue;
            for (int sx = -1; sx <= 1; sx += 2) for (int sz = -1; sz <= 1; sz += 2)
                for (int dy = 0; dy <= 1; dy++) {
                    BlockPos landing = from.offset(ax * sx, 0, az * sz);
                    BlockPos target = dy == 0 ? landing : landing.above();
                    FakeAccess world = new FakeAccess();
                    if (dy == 0) world.solid(landing.below()); else world.solid(landing);
                    Node node = diagonal(world, from, target);
                    assertNotNull(node);
                    assertEquals(dy == 0 ? 1.5F : 2.0F, node.costMalus, 0.0F);
                }
        }
    }

    @Test
    public void unitDiagonalsAreRejectedEvenWithCornerGap() {
        BlockPos from = new BlockPos(0, 64, 0);
        for (int dy = 0; dy <= 1; dy++) {
            BlockPos landing = from.offset(1, 0, 1);
            BlockPos target = dy == 0 ? landing : landing.above();
            FakeAccess gap = new FakeAccess();
            if (dy == 0) gap.solid(landing.below()); else gap.solid(landing);
            assertNull(diagonal(gap, from, target));

            FakeAccess ordinary = new FakeAccess();
            if (dy == 0) ordinary.solid(landing.below(), from.east().below(), from.offset(0, -1, 1));
            else ordinary.solid(landing, from.east(), from.offset(0, 0, 1));
            assertNull(diagonal(ordinary, from, target));
        }
    }

    @Test
    public void diagonalColumnsAndAdjacentHazardsRejectEdges() {
        BlockPos from = new BlockPos(0, 64, 0), landing = from.offset(2, 0, 1);
        assertNull(diagonal(new FakeAccess().solid(landing.below()).blocked(from.above(2)), from, landing));
        assertNull(diagonal(new FakeAccess().solid(landing.below()).blocked(from.east().above(1)), from, landing));
        assertNull(diagonal(new FakeAccess().solid(landing.below()).blocked(landing.above(2)), from, landing));
        BlockPos rising = landing.above();
        assertNull(diagonal(new FakeAccess().solid(landing).blocked(from.above(3)), from, rising));
        for (BlockState hazard : List.of(Blocks.LAVA.defaultBlockState(), Blocks.FIRE.defaultBlockState(),
                Blocks.MAGMA_BLOCK.defaultBlockState(), Blocks.CACTUS.defaultBlockState())) {
            FakeAccess world = new FakeAccess().solid(landing.below()).state(from.east(), hazard);
            assertNull(diagonal(world, from, landing));
        }
    }

    @Test
    public void diagonalJumpUsesEarlierNormalizedForwardProgress() {
        BlockPos previous = new BlockPos(0, 64, 0);
        Vec3 center = previous.getBottomCenter();
        Vec3 direction = new Vec3(2, 0, 1).normalize();
        assertFalse(FollowParkour.isDiagonalStep(1, 1));
        assertTrue(FollowParkour.isDiagonalStep(2, 1));
        assertTrue(FollowParkour.isDiagonalStep(1, 2));
        assertTrue(FollowParkour.isDiagonalStep(2, 2));
        assertFalse(FollowParkour.isDiagonalStep(1, 0));
        assertFalse(FollowParkour.isDiagonalStep(3, 3));
        assertFalse(FollowParkour.isDiagonalStep(3, 1));
        assertEquals(0.25, FollowParkour.diagonalForwardProgress(center.add(direction.scale(0.25)),
                previous, 2, 1), 0.000001);
        assertTrue(FollowParkour.diagonalJumpReady(center.add(direction.scale(0.25)), previous, 2, 1, true));
        assertFalse(FollowParkour.diagonalJumpReady(center.add(direction.scale(0.249)), previous, 2, 1, true));
        assertFalse(FollowParkour.diagonalJumpReady(center.add(direction.scale(0.25)), previous, 2, 1, false));
    }

    private static Node diagonal(FakeAccess world, BlockPos from, BlockPos target) {
        Node[] neighbors = new Node[128];
        int count = FollowParkour.addNeighbors(world, neighbors, 0, world.nodeAt(from), true, false);
        for (int index = 0; index < count; index++) {
            if (target.equals(neighbors[index].asBlockPos())) return neighbors[index];
        }
        return null;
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
