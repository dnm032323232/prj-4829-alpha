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
    public void openSurfaceAddsAirExitButSealedCeilingDoesNot() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos air = from.above();
        Set<BlockPos> water = Set.of(from);
        Set<BlockPos> clear = Set.of(air, air.above());
        assertFalse(FollowWaterGraph.isShoreTransition(from, air, water::contains, clear::contains, pos -> true));
        TestEvaluator open = new TestEvaluator(true, water, clear);
        Node[] neighbors = new Node[32];
        neighbors[0] = open.nodeAt(air);
        int count = FollowWaterGraph.addNeighbors(neighbors, 1, open.nodeAt(from), open);
        assertEquals(1, count);
        assertTrue(contains(neighbors, count, air));
        assertTrue(open.openSurfaceAt(from));
        TestEvaluator sealed = new TestEvaluator(true, water, Set.of(air));
        Node[] sealedNeighbors = new Node[32];
        sealedNeighbors[0] = sealed.nodeAt(air);
        int sealedCount = FollowWaterGraph.addNeighbors(sealedNeighbors, 1, sealed.nodeAt(from), sealed);
        assertEquals(0, sealedCount);
        assertFalse(contains(sealedNeighbors, sealedCount, air));
        assertFalse(sealed.openSurfaceAt(from));
    }
    @Test
    public void swimGraphAddsUpwardAndDownwardWaterNodes() {
        BlockPos base = new BlockPos(0, 64, 0);
        BlockPos above = base.above();
        BlockPos below = base.below();
        TestEvaluator evaluator = new TestEvaluator(true, Set.of(base, above, below),
                Set.of(base, above, above.above(), below));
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
        assertTrue(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains,
                pos -> false));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, from.east().above(), water::contains, clear::contains,
                pos -> false));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, pos -> false, clear::contains, pos -> false));
        assertTrue(FollowWaterGraph.isVerticalTransition(from, above, water::contains,
                pos -> !pos.equals(above.above()), pos -> false));
    }
    @Test
    public void upwardWaterEdgesRejectDownwardBubbleAtEitherEndpoint() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos above = from.above();
        BlockPos below = from.below();
        Set<BlockPos> water = Set.of(from, above, below);
        Set<BlockPos> clear = Set.of(from, above, above.above(), below);
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains,
                pos -> pos.equals(from)));
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains,
                pos -> pos.equals(above)));
        assertTrue(FollowWaterGraph.isVerticalTransition(above, from, water::contains, clear::contains,
                pos -> pos.equals(above)));
        TestEvaluator evaluator = new TestEvaluator(true, water, clear);
        evaluator.downwardBubbles = Set.of(from);
        Node[] neighbors = new Node[32];
        neighbors[0] = evaluator.nodeAt(above);
        int count = FollowWaterGraph.addNeighbors(neighbors, 1, evaluator.nodeAt(from), evaluator);
        assertEquals(1, count);
        assertTrue(contains(neighbors, count, below));
        assertFalse(contains(neighbors, count, above));
    }
    @Test
    public void upwardWaterEdgesRequireFullSwimBoxClearance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos above = from.above();
        Set<BlockPos> water = Set.of(from, above);
        Set<BlockPos> clear = Set.of(from, above, above.above());
        TestEvaluator evaluator = new TestEvaluator(true, water, clear);
        assertTrue(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains,
                pos -> false, evaluator::fitsSwimBox));
        evaluator.fitted = Set.of(from);
        assertFalse(FollowWaterGraph.isVerticalTransition(from, above, water::contains, clear::contains,
                pos -> false, evaluator::fitsSwimBox));
        Node[] neighbors = new Node[32];
        neighbors[0] = evaluator.nodeAt(above);
        assertEquals(0, FollowWaterGraph.addNeighbors(neighbors, 1, evaluator.nodeAt(from), evaluator));
    }
    @Test
    public void shoreEdgeUsesHorizontalNeighborAboveWithSupportAndTwoClearBlocks() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos shore = from.east().above();
        TestEvaluator evaluator = new TestEvaluator(true, Set.of(from),
                Set.of(shore, shore.above()), Set.of(shore.below()));
        Node[] neighbors = new Node[32];
        int count = FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(from), evaluator);
        assertEquals(1, count);
        assertTrue(contains(neighbors, count, shore));
        assertTrue(FollowWaterGraph.isShoreTransition(from, shore, Set.of(from)::contains,
                Set.of(shore, shore.above())::contains, Set.of(shore.below())::contains));
    }
    @Test
    public void shoreEdgeAlsoAcceptsSameYNeighborWithSupportAndClearance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos shore = from.east();
        Set<BlockPos> water = Set.of(from);
        Set<BlockPos> clear = Set.of(shore, shore.above());
        Set<BlockPos> solid = Set.of(shore.below());
        assertTrue(FollowWaterGraph.isShoreTransition(from, shore, water::contains,
                clear::contains, solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, pos -> true,
                clear::contains, solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, water::contains,
                pos -> !pos.equals(shore.above()), solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, water::contains,
                clear::contains, pos -> false));
        assertFalse(FollowWaterGraph.isShoreTransition(from, from.east().below(), water::contains,
                pos -> true, pos -> true));
        TestEvaluator evaluator = new TestEvaluator(true, water, clear, solid);
        Node[] neighbors = new Node[32];
        int count = FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(from), evaluator);
        assertEquals(1, count);
        assertTrue(contains(neighbors, count, shore));
    }
    @Test
    public void shoreEdgeRejectsWaterTargetMissingSupportOrHeadClearance() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos shore = from.east().above();
        Set<BlockPos> water = Set.of(from);
        Set<BlockPos> clear = Set.of(shore, shore.above());
        Set<BlockPos> solid = Set.of(shore.below());
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, pos -> true, clear::contains, solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, water::contains, clear::contains, pos -> false));
        assertFalse(FollowWaterGraph.isShoreTransition(from, shore, water::contains,
                pos -> !pos.equals(shore.above()), solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(from, from.east().east().above(),
                water::contains, clear::contains, solid::contains));
        assertFalse(FollowWaterGraph.isShoreTransition(shore, shore.east().above(),
                water::contains, clear::contains, solid::contains));
    }
    @Test
    public void closedShoreDestinationIsNotAdded() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos shore = from.east().above();
        TestEvaluator evaluator = new TestEvaluator(true, Set.of(from),
                Set.of(shore, shore.above()), Set.of(shore.below()));
        evaluator.nodeAt(shore).closed = true;
        Node[] neighbors = new Node[32];
        assertEquals(0, FollowWaterGraph.addNeighbors(neighbors, 0, evaluator.nodeAt(from), evaluator));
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
        private final Set<BlockPos> solid;
        private Set<BlockPos> fitted;
        private Set<BlockPos> downwardBubbles = Set.of();
        private final Map<BlockPos, Node> nodes = new HashMap<>();
        private TestEvaluator(boolean canFloat, Set<BlockPos> water, Set<BlockPos> clear) {
            this(canFloat, water, clear, Set.of());
        }
        private TestEvaluator(boolean canFloat, Set<BlockPos> water, Set<BlockPos> clear,
                              Set<BlockPos> solid) {
            this.canFloat = canFloat;
            this.water = water;
            this.clear = clear;
            this.solid = solid;
            this.fitted = clear;
        }
        @Override
        public boolean isFloatAllowed() {
            return canFloat;
        }
        @Override
        public boolean waterAt(BlockPos pos) {
            return water.contains(pos);
        }
        @Override
        public boolean downwardBubbleAt(BlockPos pos) {
            return downwardBubbles.contains(pos);
        }
        @Override
        public boolean clearAt(BlockPos pos) {
            return clear.contains(pos);
        }
        @Override
        public boolean fitsSwimBox(BlockPos pos) {
            return fitted.contains(pos);
        }
        @Override
        public boolean solidAt(BlockPos pos) {
            return solid.contains(pos);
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
