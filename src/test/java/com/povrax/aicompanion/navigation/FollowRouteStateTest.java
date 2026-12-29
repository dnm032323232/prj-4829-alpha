package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowRouteStateTest {
    @Test
    public void passedNodeRequiresANextNodeOppositeDirectionAndCloseDistance() {
        Vec3 passed = new Vec3(-0.5, 0.0, 0.0);
        Vec3 ahead = new Vec3(0.5, 0.0, 0.0);
        assertTrue(FollowRouteState.shouldAdvancePassedNode(0, 2, passed, ahead));
        assertFalse(FollowRouteState.shouldAdvancePassedNode(1, 2, passed, ahead));
        assertFalse(FollowRouteState.shouldAdvancePassedNode(0, 2, passed, passed));
        assertFalse(FollowRouteState.shouldAdvancePassedNode(0, 2,
                new Vec3(-1.8, 0.0, 0.0), ahead));
        assertFalse(FollowRouteState.shouldAdvancePassedNode(0, 2,
                new Vec3(0.0, -1.8, 0.0), new Vec3(0.0, 1.0, 0.0)));
    }

    @Test
    public void verticalNodeProgressUsesFullThreeDimensionalDistance() {
        assertTrue(Math.abs(FollowRouteState.nodeDistance(new Vec3(0.0, 1.0, 0.0)) - 1.0) < 0.0001);
        assertTrue(Math.abs(FollowRouteState.nodeDistance(new Vec3(0.5, 0.0, 0.0)) - 0.5) < 0.0001);
        assertFalse(FollowRouteState.shouldAdvanceNode(0, 2, new Vec3(0.0, 1.0, 0.0),
                Vec3.ZERO, -1.0, 0.75));
        assertTrue(FollowRouteState.shouldAdvanceNode(0, 2, new Vec3(0.0, 0.5, 0.0),
                Vec3.ZERO, -1.0, 0.75));
    }

    @Test
    public void underwaterApproachUsesFullThreeDimensionalDistance() {
        Vec3 diagonal = new Vec3(0.74, 0.1, 0.1);
        assertTrue(FollowRouteState.shouldAdvanceNode(0, 1, diagonal, Vec3.ZERO, -1.0, 0.75));
        assertFalse(FollowRouteState.shouldAdvanceNode(0, 1, diagonal, Vec3.ZERO,
                -1.0, 0.75, true));
    }

    @Test
    public void underwaterApproachAndTangentThresholdsDoNotChangeLandPolicy() {
        assertEquals(0.35, FollowRouteState.UNDERWATER_NODE_APPROACH_DISTANCE, 0.0);
        assertEquals(0.85, FollowRouteState.UNDERWATER_PASSED_NODE_DISTANCE, 0.0);
        assertEquals(0.28, FollowRouteState.UNDERWATER_CENTERED_APPROACH_DISTANCE, 0.0);
        assertEquals(1.8, FollowRouteState.PASSED_NODE_DISTANCE, 0.0);
        assertTrue(FollowRouteState.shouldAdvanceNode(0, 1, new Vec3(0.34, 0.0, 0.0),
                Vec3.ZERO, -1.0, 0.35, true));
        assertFalse(FollowRouteState.shouldAdvanceNode(0, 1, new Vec3(0.36, 0.0, 0.0),
                Vec3.ZERO, -1.0, 0.35, true));

        Vec3 passed = new Vec3(-0.8, 0.0, 0.0);
        Vec3 ahead = new Vec3(1.0, 0.0, 0.0);
        assertTrue(FollowRouteState.shouldAdvanceNode(0, 2, passed, ahead, -1.0, 0.35, true));
        assertFalse(FollowRouteState.shouldAdvanceNode(0, 2, new Vec3(-0.86, 0.0, 0.0),
                ahead, -1.0, 0.35, true));
        assertTrue(FollowRouteState.shouldAdvancePassedNode(0, 2, new Vec3(-1.7, 0.0, 0.0), ahead));
        assertFalse(FollowRouteState.shouldAdvancePassedNode(0, 2, new Vec3(-1.9, 0.0, 0.0), ahead));
    }

    @Test
    public void sprintHeightGuardChecksBothFollowingNodes() {
        List<BlockPos> flat = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0),
                new BlockPos(2, 64, 0), new BlockPos(3, 64, 0));
        assertFalse(FollowRouteState.hasHeightChangeInNextTwoNodes(flat, 0, 64.0));
        List<BlockPos> firstAhead = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 65, 0),
                new BlockPos(2, 64, 0));
        assertTrue(FollowRouteState.hasHeightChangeInNextTwoNodes(firstAhead, 0, 64.0));
        List<BlockPos> secondAhead = List.of(new BlockPos(0, 64, 0), new BlockPos(1, 64, 0),
                new BlockPos(2, 65, 0));
        assertTrue(FollowRouteState.hasHeightChangeInNextTwoNodes(secondAhead, 0, 64.0));
        assertFalse(FollowRouteState.hasHeightChangeInNextTwoNodes(secondAhead, 1, 65.0));
    }

    @Test
    public void forwardRecoveryRequestsProgressAfterTenStationaryTicks() {
        FollowRouteState state = new FollowRouteState();
        Vec3 position = new Vec3(0.0, 64.0, 0.0);
        for (int tick = 0; tick <= FollowRouteState.STUCK_THRESHOLD_TICKS; tick++) {
            state.updateStuck(position);
        }
        assertTrue(state.isRecovering());
        for (int tick = 1; tick < FollowRouteState.RECOVERY_STUCK_THRESHOLD_TICKS; tick++) {
            assertFalse(state.updateForwardRecoveryStuck(position));
        }
        assertTrue(state.updateForwardRecoveryStuck(position));
        assertFalse(state.isRecovering());
    }

    @Test
    public void recoveryMovementRestartsTheTenTickWindow() {
        FollowRouteState state = new FollowRouteState();
        Vec3 position = new Vec3(0.0, 64.0, 0.0);
        for (int tick = 0; tick <= FollowRouteState.STUCK_THRESHOLD_TICKS; tick++) {
            state.updateStuck(position);
        }
        for (int tick = 1; tick < 5; tick++) {
            assertFalse(state.updateForwardRecoveryStuck(position));
        }
        assertFalse(state.updateForwardRecoveryStuck(position.add(0.3, 0.0, 0.0)));
        for (int tick = 1; tick < FollowRouteState.RECOVERY_STUCK_THRESHOLD_TICKS; tick++) {
            assertFalse(state.updateForwardRecoveryStuck(position.add(0.3, 0.0, 0.0)));
        }
        assertTrue(state.updateForwardRecoveryStuck(position.add(0.3, 0.0, 0.0)));
    }
}
