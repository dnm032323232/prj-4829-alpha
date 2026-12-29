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

public class FollowWaterGraphTest {
    @Test
    public void swimGraphAddsUpwardAndDownwardWaterNodes() {
        BlockPos base = new BlockPos(0, 64, 0);
        BlockPos above = base.above();
        BlockPos below = base.below();
        TestEvaluator evaluator = new TestEvaluator(true, Set.of(base, above, below),
                Set.of(base, above, above.above(), below, below.above()));
        Node[] neighbors = new Node[32];

        int count = FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(base), evaluator);

        assertEquals(2, count);
        assertTrue(contains(neighbors, count, above));
        assertTrue(contains(neighbors, count, below));
    }

    @Test
    public void verticalEdgesRequireWaterAtBothEndsAndClearDestination() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos above = from.above();
        Set<BlockPos> water = Set.of(from, above);
        Set<BlockPos> clear = Set.of(above, above.above());
        assertTrue(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, from.east().above(), water::contains, clear::contains));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, pos -> false, clear::contains));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, water::contains,
                pos -> !pos.equals(above.above())));
    }

    @Test
    public void landGraphDoesNotAddWaterVerticalNodes() {
        BlockPos base = new BlockPos(0, 64, 0);
        TestEvaluator evaluator = new TestEvaluator(false, Set.of(base, base.above(), base.below()),
                Set.of(base, base.above(), base.above(2), base.below()));
        Node[] neighbors = new Node[32];

        assertEquals(0, FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(base), evaluator));
    }

    @Test
    public void blockedDestinationIsNotAdded() {
        BlockPos base = new BlockPos(0, 64, 0);
        BlockPos above = base.above();
        TestEvaluator evaluator = new TestEvaluator(true, Set.of(base, above),
                Set.of(base, above, above.above()));
        evaluator.nodeAt(above).closed = true;
        Node[] neighbors = new Node[32];

        assertEquals(0, FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(base), evaluator));
    }

    private static boolean contains(Node[] neighbors, int count, BlockPos pos) {
        for (int index = 0; index < count; index++) {
            if (neighbors[index].asBlockPos().equals(pos)) {
                return true;
            }
        }
        return false;
    }

    private static final class TestEvaluator implements FollowWaterGraph.Access {
        private final boolean canFloat;
        private final Set<BlockPos> water;
        private final Set<BlockPos> clear;
        private final Map<BlockPos, Node> nodes = new HashMap<>();

        private TestEvaluator(boolean canFloat, Set<BlockPos> water, Set<BlockPos> clear) {
            this.canFloat = canFloat;
            this.water = water;
            this.clear = clear;
        }

        @Override
        public boolean canFloat() {
            return canFloat;
        }

        @Override
        public boolean waterAt(BlockPos pos) {
            return water.contains(pos);
        }

        @Override
        public boolean clearAt(BlockPos pos) {
            return clear.contains(pos);
        }

        @Override
        public Node nodeAt(BlockPos pos) {
            return nodes.computeIfAbsent(pos, key -> new Node(key.getX(), key.getY(), key.getZ()));
        }

        @Override
        public PathType pathTypeAt(BlockPos pos) {
            return PathType.WATER;
        }

        @Override
        public float pathMalus(PathType type) {
            return 8.0F;
        }
    }
}
