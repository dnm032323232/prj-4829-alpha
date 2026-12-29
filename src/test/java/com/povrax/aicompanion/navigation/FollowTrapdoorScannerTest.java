package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowTrapdoorScannerTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void scanOrderIsFeetAboveAndAboveTwo() {
        BlockPos feet = new BlockPos(0, 64, 0);
        assertEquals(List.of(feet, feet.above(), feet.above(2)), FollowTrapdoorScanner.candidates(feet));
    }

    @Test
    public void onlyClosedWoodenTrapdoorsAreEligible() {
        assertTrue(FollowTrapdoorScanner.isClosedWoodenTrapdoor(Blocks.OAK_TRAPDOOR.defaultBlockState()));
        assertTrue(FollowTrapdoorScanner.isClosedWoodenTrapdoor(Blocks.OAK_TRAPDOOR.defaultBlockState()
                .setValue(TrapDoorBlock.HALF, Half.TOP)));
        assertFalse(FollowTrapdoorScanner.isClosedWoodenTrapdoor(
                Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true)));
        assertFalse(FollowTrapdoorScanner.isClosedWoodenTrapdoor(Blocks.IRON_TRAPDOOR.defaultBlockState()));
        assertFalse(FollowTrapdoorScanner.isClosedWoodenTrapdoor(Blocks.STONE.defaultBlockState()));
    }

    @Test
    public void ownColumnRangeIncludesTwoPointFiveBlocks() {
        Vec3 feetPos = new Vec3(0.5, 64.0, 0.5);
        BlockPos aboveTwo = new BlockPos(0, 66, 0);
        assertEquals(2.5, Math.sqrt(feetPos.distanceToSqr(aboveTwo.getCenter())), 0.000001);
        assertTrue(FollowTrapdoorScanner.inRange(feetPos, aboveTwo));
        assertFalse(FollowTrapdoorScanner.inRange(feetPos, aboveTwo.above()));
    }

    @Test
    public void headCollisionDoesNotRejectFeetOrAboveTwoTrapdoors() {
        AABB player = new AABB(0, 64, 0, 1, 65.9, 1);
        BlockPos feet = new BlockPos(0, 64, 0);
        assertFalse(FollowTrapdoorScanner.headCollides(player, 65.62, feet));
        assertTrue(FollowTrapdoorScanner.headCollides(player, 65.62, feet.above()));
        assertFalse(FollowTrapdoorScanner.headCollides(player, 65.62, feet.above(2)));
    }
}
