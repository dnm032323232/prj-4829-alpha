package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class WaterVoxelGraphTest {
    @Test
    public void nodesRequireWaterClearanceHitboxAndNoDragDown() {
        BlockPos pos = new BlockPos(0, 64, 0);
        FakeAccess access = fake(pos);
        assertTrue(WaterVoxelGraph.isNode(access, pos));
        access.water.remove(pos);
        assertFalse(WaterVoxelGraph.isNode(access, pos));
        access.water.add(pos);
        access.clear.remove(pos);
        assertFalse(WaterVoxelGraph.isNode(access, pos));
        access.clear.add(pos);
        access.fitted.remove(pos);
        assertFalse(WaterVoxelGraph.isNode(access, pos));
        access.fitted.add(pos);
        access.bubbles.add(pos);
        assertFalse(WaterVoxelGraph.isNode(access, pos));
    }

    @Test
    public void invalidOriginDoesNotExpandEdges() {
        BlockPos pos = new BlockPos(0, 64, 0);
        assertTrue(WaterVoxelGraph.neighbors(fake(), pos).isEmpty());
    }

    @Test
    public void swimBoxIsSixTenthsCubeInsideVoxel() {
        AABB box = WaterVoxelGraph.swimBox(new BlockPos(2, 64, -3));
        assertEquals(0.6, box.maxX - box.minX, 0.000001);
        assertEquals(0.6, box.maxY - box.minY, 0.000001);
        assertEquals(0.6, box.maxZ - box.minZ, 0.000001);
        assertEquals(2.2, box.minX, 0.000001);
        assertEquals(2.8, box.maxX, 0.000001);
        assertEquals(64.2, box.minY, 0.000001);
        assertEquals(64.8, box.maxY, 0.000001);
    }

    @Test
    public void neighborsIncludeSixDirectionsAndOnlySafeHorizontalDiagonals() {
        BlockPos from = new BlockPos(0, 64, 0);
        List<BlockPos> nodes = new ArrayList<>();
        nodes.add(from);
        for (Direction direction : Direction.values()) nodes.add(from.relative(direction));
        nodes.add(from.offset(1, 0, 1));
        FakeAccess access = fake(nodes.toArray(new BlockPos[0]));
        List<WaterVoxelGraph.Edge> edges = WaterVoxelGraph.neighbors(access, from);
        assertEquals(7, edges.size());
        assertTrue(edges.stream().anyMatch(edge -> edge.to().equals(from.offset(1, 0, 1))));
        assertFalse(WaterVoxelGraph.isDiagonalTransition(access, from, 1, -1));
    }

    @Test
    public void diagonalRequiresBothOrthogonalSideNodes() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos diagonal = from.offset(1, 0, 1);
        FakeAccess access = fake(from, diagonal, from.east());
        assertFalse(WaterVoxelGraph.isDiagonalTransition(access, from, 1, 1));
        access.add(from.south());
        assertTrue(WaterVoxelGraph.isDiagonalTransition(access, from, 1, 1));
    }

    @Test
    public void wallAdjacentDestinationAddsOnePointFiveCost() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos to = from.east();
        FakeAccess access = fake(from, to);
        access.solid.add(to.east());
        WaterVoxelGraph.Edge edge = WaterVoxelGraph.neighbors(access, from).stream()
                .filter(candidate -> candidate.to().equals(to)).findFirst().orElseThrow();
        assertEquals(2.5F, edge.cost(), 0.0001F);
    }

    @Test
    public void dragDownColumnIsExcludedFromGraph() {
        BlockPos from = new BlockPos(0, 64, 0);
        BlockPos above = from.above();
        FakeAccess access = fake(from, above, from.below());
        access.bubbles.add(above);
        assertFalse(WaterVoxelGraph.isNode(access, above));
        assertFalse(WaterVoxelGraph.neighbors(access, from).stream()
                .anyMatch(edge -> edge.to().equals(above)));
    }

    private static FakeAccess fake(BlockPos... nodes) {
        return new FakeAccess(Set.of(nodes));
    }

    private static final class FakeAccess implements WaterVoxelGraph.Access {
        private final Set<BlockPos> water = new HashSet<>();
        private final Set<BlockPos> clear = new HashSet<>();
        private final Set<BlockPos> fitted = new HashSet<>();
        private final Set<BlockPos> bubbles = new HashSet<>();
        private final Set<BlockPos> solid = new HashSet<>();

        private FakeAccess(Set<BlockPos> nodes) {
            water.addAll(nodes);
            clear.addAll(nodes);
            fitted.addAll(nodes);
        }

        private void add(BlockPos pos) {
            water.add(pos);
            clear.add(pos);
            fitted.add(pos);
        }

        public boolean isLoaded(BlockPos pos) {
            return true;
        }

        public boolean waterAt(BlockPos pos) {
            return water.contains(pos);
        }

        public boolean clearAt(BlockPos pos) {
            return clear.contains(pos);
        }

        public boolean fitsSwimBox(BlockPos pos) {
            return fitted.contains(pos);
        }

        public boolean downwardBubbleAt(BlockPos pos) {
            return bubbles.contains(pos);
        }

        public boolean solidAt(BlockPos pos) {
            return solid.contains(pos);
        }
    }
}
