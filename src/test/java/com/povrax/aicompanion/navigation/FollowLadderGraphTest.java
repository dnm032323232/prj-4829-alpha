package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderGraphTest {
    @Test
    public void ladderColumnSupportsBothVerticalDirections() {
        BlockPos base = new BlockPos(0, 64, 0);
        BlockPos above = base.above();
        Set<BlockPos> ladders = Set.of(base, above);
        assertTrue(FollowLadderGraph.isLadderStep(base, above, ladders::contains));
        assertTrue(FollowLadderGraph.isLadderStep(above, base, ladders::contains));
        assertFalse(FollowLadderGraph.isLadderStep(base.east(), base.east().east(), ladders::contains));
    }

    @Test
    public void topAirNodeConnectsToAPlatformAndBack() {
        BlockPos ladder = new BlockPos(0, 64, 0);
        BlockPos top = ladder.above();
        BlockPos platform = top.east();
        Set<BlockPos> ladders = Set.of(ladder);
        assertTrue(FollowLadderGraph.isLadderStep(top, platform, ladders::contains));
        assertTrue(FollowLadderGraph.isLadderStep(platform, top, ladders::contains));
        assertFalse(FollowLadderGraph.isLadderStep(top, top.east().east(), ladders::contains));
    }

    @Test
    public void ladderTopSupportRequiresNoTrapdoorAboveClimbableBlock() {
        assertTrue(FollowLadderGraph.isLadderTopSupport(true, false, false));
        assertFalse(FollowLadderGraph.isLadderTopSupport(true, true, true));
        assertTrue(FollowLadderGraph.isLadderTopSupport(false, false, true));
        assertFalse(FollowLadderGraph.isLadderTopSupport(false, false, false));
    }

    @Test
    public void ladderTopExitUsesExactNodeCenter() {
        assertTrue(FollowLadderGraph.isLadderTopExit(true, false, 65.0, 64.0));
        assertFalse(FollowLadderGraph.isLadderTopExit(true, true, 65.0, 64.0));
        assertFalse(FollowLadderGraph.isLadderTopExit(true, false, 63.0, 64.0));
        BlockPos next = new BlockPos(2, 65, 0);
        Vec3 self = new Vec3(0.2, 64.0, 0.2);
        Vec3 centered = FollowLadderGraph.ladderDirection(next, self, true);
        assertEquals(2.3, centered.x, 0.000001);
        assertEquals(0.0, centered.y, 0.000001);
        assertEquals(0.3, centered.z, 0.000001);
        assertEquals(1.0, FollowLadderGraph.ladderDirection(next, self, false).y, 0.000001);
    }

    @Test
    public void ordinaryFallMalusIsSixteenAndIdempotent() {
        Node from = new Node(0, 70, 0);
        Node dropped = new Node(0, 68, 0);
        Node oneBlock = new Node(0, 69, 0);
        assertTrue(FollowLadderGraph.isOrdinaryFall(from, dropped, pos -> false));
        assertFalse(FollowLadderGraph.isOrdinaryFall(from, oneBlock, pos -> false));
        assertEquals(16.0F, FollowLadderGraph.FALL_MALUS, 0.0F);
        assertEquals(16.0F, FollowLadderGraph.fallMalus(0.0F, 0.0F, 2), 0.0F);
        assertEquals(16.0F, FollowLadderGraph.fallMalus(16.0F, 0.0F, 2), 0.0F);
        assertEquals(2.0F, FollowLadderGraph.fallMalus(2.0F, 0.0F, 1), 0.0F);
        assertEquals(0.5F, FollowLadderGraph.LADDER_MALUS, 0.0F);
        assertEquals(0.5F, FollowLadderGraph.ladderMalus(0.0F, 0.0F), 0.0F);
        assertEquals(2.0F, FollowLadderGraph.ladderMalus(2.0F, 1.0F), 0.0F);
    }

    @Test
    public void ladderTopEntranceRequiresAdjacentLadderBelowAndTwoClearBlocks() {
        BlockPos platform = new BlockPos(1, 65, 0);
        BlockPos top = new BlockPos(0, 65, 0);
        BlockPos ladder = top.below();
        Set<BlockPos> ladders = Set.of(ladder);
        Set<BlockPos> clear = Set.of(top, top.above());

        assertTrue(FollowLadderGraph.isLadderTopEntry(platform, top, ladders::contains, clear::contains));
        assertFalse(FollowLadderGraph.isLadderTopEntry(platform, top, ladders::contains,
                pos -> !pos.equals(top.above())));
        assertFalse(FollowLadderGraph.isLadderTopEntry(platform, top.east(), ladders::contains, clear::contains));
        assertFalse(FollowLadderGraph.isLadderTopEntry(platform, top,
                pos -> true, clear::contains));
        assertEquals(0.5F, FollowLadderGraph.LADDER_MALUS, 0.0F);
    }

    @Test
    public void ladderDropsAreNotChargedAsOrdinaryFalls() {
        BlockPos ladder = new BlockPos(0, 70, 0);
        Set<BlockPos> ladders = Set.of(ladder);
        assertFalse(FollowLadderGraph.isOrdinaryFall(
                new Node(0, 70, 0), new Node(0, 68, 0), ladders::contains));
    }
}
