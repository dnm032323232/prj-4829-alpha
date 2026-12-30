package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowWaterHorizontalGraphTest {
    @Test
    public void clearWaterDestinationDoesNotNeedHeadClearance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos to = from.east();
        TestAccess access = new TestAccess(Set.of(from, to), Set.of(to));
        Node[] neighbors = new Node[8];

        int count = FollowWaterGraph.addNeighbors(neighbors, 0, access.nodeAt(from), access);

        assertEquals(1, count);
        assertTrue(contains(neighbors, count, to));
        assertFalse(access.clearAt(to.above()));
    }

    @Test
    public void shoreTransitionStillRequiresHeadClearance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos shore = from.east();
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, Set.of(from, shore)::contains,
                Set.of(shore)::contains, pos -> pos.equals(shore.below())));
    }

    @Test
    public void diagonalWaterEdgesRequireWaterAndClearanceOnBothSides() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos diagonal = from.offset(1, 0, 1);
        BlockPos xSide = from.east();
        BlockPos zSide = from.south();
        Set<BlockPos> water = Set.of(from, diagonal, xSide, zSide);
        Set<BlockPos> clear = Set.of(from, diagonal, xSide, zSide);
        assertTrue(FollowWaterGraph.isDiagonalWaterTransition(from, diagonal, water::contains, clear::contains));
        assertFalse(FollowWaterGraph.isDiagonalWaterTransition(from, diagonal,
                Set.of(from, diagonal, zSide)::contains, clear::contains));
        assertFalse(FollowWaterGraph.isDiagonalWaterTransition(from, diagonal, water::contains,
                Set.of(from, diagonal, xSide)::contains));
    }

    @Test
    public void unsafeDiagonalNeighborIsRemovedWithoutBlockingOrthogonalRoute() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos diagonal = from.offset(1, 0, 1);
        BlockPos xSide = from.east();
        BlockPos zSide = from.south();
        TestAccess access = new TestAccess(Set.of(from, diagonal, xSide, zSide),
                Set.of(from, diagonal, xSide));
        Node[] neighbors = new Node[8];
        neighbors[0] = access.nodeAt(diagonal);

        int count = FollowWaterGraph.addNeighbors(neighbors, 1, access.nodeAt(from), access);

        assertFalse(contains(neighbors, count, diagonal));
        assertTrue(contains(neighbors, count, xSide));
    }

    private static boolean contains(Node[] neighbors, int count, BlockPos pos) {
        for (int index = 0; index < count; index++) {
            if (neighbors[index].asBlockPos().equals(pos)) return true;
        }
        return false;
    }

    private static final class TestAccess implements FollowWaterGraph.Access {
        private final Set<BlockPos> water;
        private final Set<BlockPos> clear;
        private final Map<BlockPos, Node> nodes = new HashMap<>();

        private TestAccess(Set<BlockPos> water, Set<BlockPos> clear) {
            this.water = water;
            this.clear = clear;
        }

        @Override public boolean isFloatAllowed() { return true; }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public Node nodeAt(BlockPos pos) {
            return nodes.computeIfAbsent(pos, key -> new Node(key.getX(), key.getY(), key.getZ()));
        }
        @Override public PathType pathTypeAt(BlockPos pos) { return PathType.WATER; }
        @Override public float pathMalus(PathType type) { return 8.0F; }
    }
}
