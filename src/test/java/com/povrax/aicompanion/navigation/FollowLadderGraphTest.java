package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.pathfinder.Node;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderGraphTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void ladderColumnSupportsBothVerticalDirections() {
        BlockPos base = new BlockPos(0, 64, 0);
        BlockPos above = base.above();
        BlockGetter level = level(Set.of(base, above));
        assertTrue(FollowLadderGraph.isLadderStep(level, base, above));
        assertTrue(FollowLadderGraph.isLadderStep(level, above, base));
        assertFalse(FollowLadderGraph.isLadderStep(level, base.east(), base.east().east()));
    }

    @Test
    public void topAirNodeConnectsToAPlatformAndBack() {
        BlockPos ladder = new BlockPos(0, 64, 0);
        BlockPos top = ladder.above();
        BlockPos platform = top.east();
        BlockGetter level = level(Set.of(ladder));
        assertTrue(FollowLadderGraph.isLadderStep(level, top, platform));
        assertTrue(FollowLadderGraph.isLadderStep(level, platform, top));
        assertFalse(FollowLadderGraph.isLadderStep(level, top, top.east().east()));
    }

    @Test
    public void ordinaryFallMalusIsSixAndIdempotent() {
        BlockGetter level = level(Set.of());
        Node from = new Node(0, 70, 0);
        Node dropped = new Node(0, 68, 0);
        Node oneBlock = new Node(0, 69, 0);
        assertTrue(FollowLadderGraph.isOrdinaryFall(level, from, dropped));
        assertFalse(FollowLadderGraph.isOrdinaryFall(level, from, oneBlock));
        assertEquals(6.0F, FollowLadderGraph.fallMalus(0.0F, 0.0F, 2), 0.0F);
        assertEquals(6.0F, FollowLadderGraph.fallMalus(6.0F, 0.0F, 2), 0.0F);
        assertEquals(2.0F, FollowLadderGraph.fallMalus(2.0F, 0.0F, 1), 0.0F);
        assertEquals(0.5F, FollowLadderGraph.LADDER_MALUS, 0.0F);
    }

    @Test
    public void ladderDropsAreNotChargedAsOrdinaryFalls() {
        BlockPos ladder = new BlockPos(0, 70, 0);
        BlockGetter level = level(Set.of(ladder));
        assertFalse(FollowLadderGraph.isOrdinaryFall(level,
                new Node(0, 70, 0), new Node(0, 68, 0)));
    }

    private static BlockGetter level(Set<BlockPos> ladders) {
        return new BlockGetter() {
            @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
            @Override public BlockState getBlockState(BlockPos pos) {
                return ladders.contains(pos) ? Blocks.LADDER.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }
            @Override public FluidState getFluidState(BlockPos pos) { return Fluids.EMPTY.defaultFluidState(); }
            @Override public int getHeight() { return 256; }
            @Override public int getMinBuildHeight() { return -64; }
        };
    }
}
