package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowTrapdoorPolicyTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void bothWoodenHalvesPassOnlyWhenOpenableAndAboveIsClear() {
        BlockState bottom = Blocks.OAK_TRAPDOOR.defaultBlockState();
        BlockState top = bottom.setValue(TrapDoorBlock.HALF, Half.TOP);
        assertTrue(FollowTrapdoorPolicy.canPass(bottom, true, true));
        assertTrue(FollowTrapdoorPolicy.canPass(top, true, true));
        assertFalse(FollowTrapdoorPolicy.canPass(top, false, true));
        assertFalse(FollowTrapdoorPolicy.canPass(top, true, false));
        assertFalse(FollowTrapdoorPolicy.canPass(Blocks.IRON_TRAPDOOR.defaultBlockState(), true, true));
        assertFalse(FollowTrapdoorPolicy.canPass(top.setValue(TrapDoorBlock.OPEN, true), true, true));
    }

    @Test
    public void topUsesLowerBoundAndHitboxWhileBottomKeepsCloseException() {
        BlockPos pos = new BlockPos(0, 64, 0);
        BlockState bottom = Blocks.OAK_TRAPDOOR.defaultBlockState();
        BlockState top = bottom.setValue(TrapDoorBlock.HALF, Half.TOP);
        AABB intersecting = new AABB(pos).inflate(0.2);
        assertTrue(FollowTrapdoorPolicy.canInteract(pos.getCenter(), intersecting, pos, bottom));
        assertFalse(FollowTrapdoorPolicy.canInteract(pos.getCenter(), intersecting, pos, top));
        Vec3 outside = pos.getCenter().add(1.5, 0.0, 0.0);
        AABB clearBox = new AABB(1.5, 64.0, 0.5, 2.5, 65.8, 1.5);
        assertTrue(FollowTrapdoorPolicy.canInteract(outside, clearBox, pos, top));
    }

    @Test
    public void trapdoorRangeIsTwoPointFiveBlocksInclusive() {
        BlockPos pos = new BlockPos(0, 64, 0);
        BlockState top = Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.HALF, Half.TOP);
        Vec3 atLimit = pos.getCenter().add(2.5, 0.0, 0.0);
        Vec3 beyond = pos.getCenter().add(2.5001, 0.0, 0.0);
        AABB clearBox = new AABB(3.0, 64.0, 0.5, 4.0, 65.8, 1.5);
        assertTrue(FollowTrapdoorPolicy.canInteract(atLimit, clearBox, pos, top));
        assertFalse(FollowTrapdoorPolicy.canInteract(beyond, clearBox, pos, top));
    }
}
