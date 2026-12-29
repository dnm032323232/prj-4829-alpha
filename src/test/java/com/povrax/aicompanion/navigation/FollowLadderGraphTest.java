package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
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
    public void ordinaryFallMalusIsSixAndIdempotent() {
        Node from = new Node(0, 70, 0);
        Node dropped = new Node(0, 68, 0);
        Node oneBlock = new Node(0, 69, 0);
        assertTrue(FollowLadderGraph.isOrdinaryFall(from, dropped, pos -> false));
        assertFalse(FollowLadderGraph.isOrdinaryFall(from, oneBlock, pos -> false));
        assertEquals(6.0F, FollowLadderGraph.fallMalus(0.0F, 0.0F, 2), 0.0F);
        assertEquals(6.0F, FollowLadderGraph.fallMalus(6.0F, 0.0F, 2), 0.0F);
        assertEquals(2.0F, FollowLadderGraph.fallMalus(2.0F, 0.0F, 1), 0.0F);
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
