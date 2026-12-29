package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowMagmaControllerTest {
    @Test
    public void magmaTriggerRequiresTargetUnderfootOrEmergencyWithoutReachableSurface() {
        assertEquals(45, FollowMagmaController.LOW_AIR_TRIGGER);
        assertTrue(FollowMagmaController.shouldTrigger(true, true, 300, true, true));
        assertTrue(FollowMagmaController.shouldTrigger(true, false, 45, false, false));
        assertFalse(FollowMagmaController.shouldTrigger(true, false, 46, false, false));
        assertFalse(FollowMagmaController.shouldTrigger(true, false, 45, true, false));
        assertFalse(FollowMagmaController.shouldTrigger(true, false, 45, false, true));
        assertFalse(FollowMagmaController.shouldTrigger(false, true, 0, false));
        assertTrue(FollowMagmaController.shouldRelease(false, 240));
        assertFalse(FollowMagmaController.shouldRelease(false, 239));
        assertFalse(FollowMagmaController.shouldRelease(true, 300));
    }

    @Test
    public void targetDepartureEscapesButInitialLowAirSearchDoesNot() {
        assertTrue(FollowMagmaController.shouldEscape(true, false, 100));
        assertFalse(FollowMagmaController.shouldEscape(false, false, 100));
        assertTrue(FollowMagmaController.shouldEscape(false, false, 240));
        assertFalse(FollowMagmaController.shouldEscape(true, true, 300));
    }

    @Test
    public void targetMustBeUnderwaterAndAboveMagma() {
        assertTrue(FollowMagmaController.isTargetOnMagma(true, true));
        assertFalse(FollowMagmaController.isTargetOnMagma(false, true));
        assertFalse(FollowMagmaController.isTargetOnMagma(true, false));
    }

    @Test
    public void searchUsesNearestCandidateAndInclusiveTwelveBlockRadius() {
        Vec3 origin = new Vec3(0.5, 64.5, 0.5);
        BlockPos near = new BlockPos(1, 64, 0);
        BlockPos far = new BlockPos(4, 64, 0);
        BlockPos selected = FollowMagmaController.selectMagma(origin, null, List.of(far, near),
                pos -> pos.equals(near));
        assertEquals(near, selected);
        assertTrue(FollowMagmaController.withinSearchRadius(12.0 * 12.0));
        assertFalse(FollowMagmaController.withinSearchRadius(12.0 * 12.0 + 0.01));
    }

    @Test
    public void adjacentEmptyMagmaIsPreferredBeforeSameBlockFallback() {
        Vec3 origin = new Vec3(0.5, 64.5, 0.5);
        BlockPos target = new BlockPos(0, 64, 0);
        BlockPos adjacent = target.east();
        List<BlockPos> candidates = List.of(target, adjacent);
        assertEquals(adjacent, FollowMagmaController.selectMagma(origin, target, candidates,
                pos -> pos.equals(adjacent)));
        assertEquals(target, FollowMagmaController.selectMagma(origin, target, candidates, pos -> false));
    }

    @Test
    public void playerBlockIsExcludedFromMagmaSelection() {
        Vec3 origin = new Vec3(0.5, 64.5, 0.5);
        BlockPos player = new BlockPos(1, 64, 0);
        BlockPos other = new BlockPos(2, 64, 0);
        BlockPos selected = FollowMagmaController.selectMagma(origin, null, player, List.of(player, other),
                pos -> true);
        assertEquals(other, selected);
    }

    @Test
    public void magmaSeatingDampsHorizontalVelocityAndKeepsDownwardMotion() {
        Vec3 seated = FollowMagmaController.seatingVelocity(new Vec3(2.0, 1.0, -4.0));
        assertEquals(0.4, seated.x, 0.000001);
        assertEquals(-0.08, seated.y, 0.000001);
        assertEquals(-0.8, seated.z, 0.000001);
        assertEquals(-0.2, FollowMagmaController.seatingVelocity(new Vec3(0.0, -0.2, 0.0)).y, 0.000001);
    }

    @Test
    public void magmaDestinationUsesCrouchingPoseAndShift() {
        FollowMagmaController.MagmaInput input = FollowMagmaController.inputAtDestination();
        assertEquals(Pose.CROUCHING, input.pose());
        assertTrue(input.shift());
    }
}
