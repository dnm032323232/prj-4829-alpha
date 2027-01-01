package com.povrax.aicompanion.navigation.terrain;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class TerrainMoveControlTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void shortGapSprintsInTakeoffWindowAndThroughoutAir() {
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.9));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, 0.9001));
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, true, 10.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(3, 0, false, 10.0));
        assertFalse(TerrainMoveControl.shouldSprintGap(1, 0, true, 0.0));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, Double.NaN));
    }

    @Test
    public void ledgeTakeoffForcesSprintButCannotReviveRejectedDiagonal() {
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 0, false, 10.0, true));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 0, false, 10.0, false));
        assertFalse(TerrainMoveControl.shouldSprintGap(2, 2, false, 0.0, true));
        assertFalse(TerrainMoveControl.shouldSprintGap(3, 1, false, 0.0, true));
    }

    @Test
    public void stepJumpRequiresSolidBlockAndRejectsEntityOnlyCollision() {
        BlockPos current = new BlockPos(0, 64, 0), flatNext = current.east(), stepNext = current.east().above();
        TerrainContextTest.FakeAccess flat = new TerrainContextTest.FakeAccess().solid(current.below(), flatNext.below());
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(flat, current, flatNext));
        TerrainContextTest.FakeAccess step = new TerrainContextTest.FakeAccess().solid(stepNext.below());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(step, current, stepNext));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(step.collisionFree(false), current, stepNext));
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(new TerrainContextTest.FakeAccess().solid(flatNext), current, flatNext));
        assertTrue(TerrainMoveControl.canJump(true, true));
        assertFalse(TerrainMoveControl.canJump(true, false));
        assertFalse(TerrainMoveControl.canJump(false, true));
    }

    @Test
    public void consecutiveStairRisesNeedClearLandingAndTakeoff() {
        BlockPos current = new BlockPos(0, 64, 0), first = current.east().above(), second = first.east().above();
        TerrainContextTest.FakeAccess stairs = stairAccess(current.below(), first.below(), second.below());
        assertTrue(TerrainMoveControl.isConsecutiveStairRise(stairs, current, first));
        assertTrue(TerrainMoveControl.isConsecutiveStairRise(stairs, first, second));
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(stairs, current, first));
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(stairs, first, second));
        TerrainContextTest.FakeAccess blocked = stairAccess(current.below(), first.below(), second.below()).blocked(second.above());
        assertFalse(TerrainMoveControl.isConsecutiveStairRise(blocked, first, second));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(blocked, first, second));
        TerrainContextTest.FakeAccess collision = stairAccess(current.below(), first.below()).collisionFree(false);
        assertFalse(TerrainMoveControl.isConsecutiveStairRise(collision, current, first));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(collision, current, first));
        BlockPos gap = current.east().east().above();
        assertFalse(TerrainMoveControl.isConsecutiveStairRise(stairAccess(current.below(), gap.below()), current, gap));
        BlockPos slabNext = current.east().above();
        TerrainContextTest.FakeAccess slab = new TerrainContextTest.FakeAccess()
                .state(slabNext.below(), Blocks.OAK_SLAB.defaultBlockState());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(slab, current, slabNext));
    }

    @Test
    public void stairEntryAndExitTransitionsUseSafeSteps() {
        BlockPos full = new BlockPos(0, 64, 0), stair = full.east(), raised = stair.above();
        TerrainContextTest.FakeAccess entry = new TerrainContextTest.FakeAccess().solid(full.below()).state(stair.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(entry, full, stair));
        TerrainContextTest.FakeAccess exit = new TerrainContextTest.FakeAccess().state(full.below(), Blocks.OAK_STAIRS.defaultBlockState()).solid(stair.below());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(exit, full, stair));
        TerrainContextTest.FakeAccess risingEntry = new TerrainContextTest.FakeAccess().solid(full.below()).state(raised.below(), Blocks.OAK_STAIRS.defaultBlockState());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(risingEntry, full, raised));
        TerrainContextTest.FakeAccess risingExit = new TerrainContextTest.FakeAccess().state(full.below(), Blocks.OAK_STAIRS.defaultBlockState()).solid(raised.below());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(risingExit, full, raised));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(entry.blocked(stair.above()), full, stair));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(entry.collisionFree(false), full, stair));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(risingEntry.blocked(raised.above()), full, raised));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(risingExit.collisionFree(false), full, raised));
    }

    @Test
    public void diagonalMovementChecksBothCornerColumns() {
        BlockPos current = new BlockPos(0, 64, 0), next = current.offset(1, 1, 1);
        TerrainContextTest.FakeAccess open = new TerrainContextTest.FakeAccess().solid(next.below());
        assertTrue(TerrainMoveControl.hasSolidStepOrCollision(open, current, next));
        TerrainContextTest.FakeAccess glass = new TerrainContextTest.FakeAccess().solid(next.below()).state(current.east(), Blocks.GLASS.defaultBlockState());
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(glass, current, next));
        TerrainContextTest.FakeAccess blockedZ = new TerrainContextTest.FakeAccess().solid(next.below()).solid(current.offset(0, 0, 1));
        assertFalse(TerrainMoveControl.hasSolidStepOrCollision(blockedZ, current, next));
    }

    @Test
    public void verticalBobbingThresholdIsInclusiveAndDoesNotHideRealRises() {
        BlockPos current = new BlockPos(0, 64, 0), level = current.east(), rising = level.above();
        assertTrue(TerrainMoveControl.shouldIgnoreVerticalBobbing(64.0, 64.55));
        assertTrue(TerrainMoveControl.shouldIgnoreVerticalBobbing(64.0, 63.45));
        assertFalse(TerrainMoveControl.shouldIgnoreVerticalBobbing(64.0, 64.5501));
        assertFalse(TerrainMoveControl.shouldIgnoreVerticalBobbing(Double.NaN, 64.0));
        assertTrue(TerrainMoveControl.isVerticalBobbingStep(64.55, current, level));
        assertFalse(TerrainMoveControl.isVerticalBobbingStep(64.5501, current, level));
        assertFalse(TerrainMoveControl.isVerticalBobbingStep(64.55, current, rising));
        assertFalse(TerrainMoveControl.isVerticalBobbingStep(64.0, null, level));
    }

    @Test
    public void crowdedWallSlideUsesForwardStallAndOpenSide() {
        assertTrue(TerrainMoveControl.shouldWallSlide(true, false, true));
        assertFalse(TerrainMoveControl.shouldWallSlide(false, false, true));
        assertFalse(TerrainMoveControl.shouldWallSlide(true, true, true));
        assertFalse(TerrainMoveControl.shouldWallSlide(true, false, false));
        assertEquals(0.85F, TerrainMoveControl.wallSlideX(true, false), 0.0F);
        assertEquals(-0.85F, TerrainMoveControl.wallSlideX(false, true), 0.0F);
        assertEquals(0.0F, TerrainMoveControl.wallSlideX(false, false), 0.0F);
        assertEquals(0.98F, TerrainMoveControl.stairLandingThrottle(true, true), 0.0F);
        assertEquals(1.0F, TerrainMoveControl.stairLandingThrottle(true, false), 0.0F);
        assertEquals(1.0F, TerrainMoveControl.stairLandingThrottle(false, true), 0.0F);
        assertTrue(TerrainMoveControl.isStalled(0.003, 0.039));
        assertTrue(TerrainMoveControl.isStalled(0.01, 0.039));
        assertTrue(TerrainMoveControl.isStalled(0.015, 0.039));
        assertTrue(TerrainMoveControl.isStalled(0.025, 0.039));
        assertTrue(TerrainMoveControl.isStalled(0.01, -0.1));
        assertTrue(TerrainMoveControl.shouldWallSlide(true, false, TerrainMoveControl.isStalled(0.01, 0.039)));
        assertFalse(TerrainMoveControl.shouldWallSlide(true, false, TerrainMoveControl.isStalled(0.01, 0.04)));
        assertFalse(TerrainMoveControl.isStalled(0.0251, 0.039));
        assertFalse(TerrainMoveControl.isStalled(0.01, 0.04));
        assertFalse(TerrainMoveControl.isStalled(Double.NaN, 0.0));
        assertFalse(TerrainMoveControl.isStalled(0.01, Double.NaN));
    }

    @Test
    public void stairPlatformStepsAreNonGapInBothDirections() {
        BlockPos start = new BlockPos(0, 64, 0), first = start.east().above(), second = first.east().above();
        BlockPos platform = second.east(), platformEnd = platform.east(), third = platformEnd.east().above(), goal = third.east().above();
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess()
                .solid(start.below(), platform.below(), platformEnd.below());
        for (BlockPos stair : new BlockPos[]{first.below(), second.below(), third.below(), goal.below()}) {
            access.solid(stair).state(stair, Blocks.OAK_STAIRS.defaultBlockState());
        }
        BlockPos[] route = {start, first, second, platform, platformEnd, third, goal};
        for (int i = 1; i < route.length; i++) {
            BlockPos from = route[i - 1], to = route[i];
            boolean stairEdge = i != 4;
            assertEquals(stairEdge, TerrainMoveControl.isStairStep(access, from, to));
            assertEquals(stairEdge, TerrainMoveControl.isStairStep(access, to, from));
            assertFalse(TerrainRouteBridge.isGapEdge(to.getX() - from.getX(), to.getZ() - from.getZ()));
            assertTrue(TerrainContext.canStep(access, from, to));
            assertTrue(TerrainContext.canStep(access, to, from));
        }
        assertEquals(0.98F, TerrainMoveControl.STAIR_LANDING_THROTTLE, 0.0F);
        access.blocked(goal.above(2));
        assertFalse(TerrainMoveControl.isStairStep(access, third, goal));
        assertFalse(TerrainMoveControl.isStairStep(access, goal, third));
    }

    @Test
    public void stallWindowEmitsOnFifthTickAndHonorsTenTickRateLimit() {
        TerrainMoveControl.StallWindow window = new TerrainMoveControl.StallWindow();
        Vec3 pos = new Vec3(1, 64, 2);
        for (int tick = 100; tick < 104; tick++) assertFalse(window.observe(tick, pos));
        assertTrue(window.observe(104, pos));
        for (int tick = 105; tick < 114; tick++) assertFalse(window.observe(tick, pos));
        assertTrue(window.observe(114, pos));
    }

    @Test
    public void stallWindowUsesStrictDisplacementAndConsecutiveTicks() {
        Vec3 origin = new Vec3(0, 64, 0), near = origin.add(0.049, 0, 0), edge = origin.add(0.05, 0, 0);
        TerrainMoveControl.StallWindow below = new TerrainMoveControl.StallWindow();
        for (int tick = 0; tick < 4; tick++) assertFalse(below.observe(tick, origin));
        assertTrue(below.observe(4, near));
        TerrainMoveControl.StallWindow exact = new TerrainMoveControl.StallWindow();
        for (int tick = 0; tick < 4; tick++) assertFalse(exact.observe(tick, origin));
        assertFalse(exact.observe(4, edge));
        for (int tick = 5; tick < 8; tick++) assertFalse(exact.observe(tick, edge));
        assertTrue(exact.observe(8, edge));
        TerrainMoveControl.StallWindow gap = new TerrainMoveControl.StallWindow();
        assertFalse(gap.observe(0, origin)); assertFalse(gap.observe(1, origin)); assertFalse(gap.observe(3, origin));
        assertFalse(gap.observe(4, origin)); assertFalse(gap.observe(5, origin)); assertFalse(gap.observe(6, origin));
        assertTrue(gap.observe(7, origin));
    }

    @Test
    public void landingDampingRequiresCenterAndMinimumHeight() {
        BlockPos landing = new BlockPos(2, 64, 0);
        Vec3 center = landing.getCenter();
        assertTrue(TerrainMoveControl.shouldDampLanding(center, landing));
        assertTrue(TerrainMoveControl.shouldDampLanding(center.add(0.449, 0.0, 0.0), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center.add(0.451, 0.0, 0.0), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center.add(-0.5, 0.0, 0.0), landing));
        assertTrue(TerrainMoveControl.shouldDampLanding(
                new Vec3(center.x, landing.getY() - 0.15, center.z), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(
                new Vec3(center.x, landing.getY() - 0.1501, center.z), landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(null, landing));
        assertFalse(TerrainMoveControl.shouldDampLanding(center, null));
    }

    @Test
    public void longGapApproachUsesSprintAndFullForwardInput() {
        assertEquals(2, TerrainRouteBridge.gapSize(3, 0));
        assertEquals(3, TerrainRouteBridge.gapSize(4, 0));
        assertTrue(TerrainMoveControl.shouldSprintGap(3, 0, false, 10.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(4, 0, false, 10.0));
        assertTrue(TerrainMoveControl.shouldSprintGap(2, 1, false, 10.0));
        assertEquals(1.0F, TerrainMoveControl.gapForward(3, 0, false), 0.0F);
        assertEquals(1.0F, TerrainMoveControl.gapForward(4, 0, true), 0.0F);
        assertEquals(1.0F, TerrainMoveControl.gapForward(2, 1, false), 0.0F);
        assertEquals(0.75F, TerrainMoveControl.gapForward(2, 0, false), 0.0F);
    }

    @Test
    public void longGapJumpHonorsGroundingHeightAndInclusiveEdgeBoundary() {
        BlockPos previous = new BlockPos(0, 64, 0);
        Vec3 center = previous.getBottomCenter(), edge = center.add(0.5, 0.0, 0.0);
        assertEquals(0.0, TerrainMoveControl.distanceToTakeoffEdge(edge, previous, 3, 0), 0.000001);
        assertEquals(1.25, TerrainMoveControl.distanceToTakeoffEdge(edge.add(-1.25, 0.0, 0.0), previous, 3, 0), 0.000001);
        assertTrue(TerrainMoveControl.shouldGapJump(edge.add(-1.25, 0.0, 0.0), previous, 3, 0, 0, true));
        assertFalse(TerrainMoveControl.shouldGapJump(edge.add(-1.2501, 0.0, 0.0), previous, 3, 0, 0, true));
        assertTrue(TerrainMoveControl.shouldGapJump(edge, previous, 3, 1, 0, true));
        assertTrue(TerrainMoveControl.shouldGapJump(center.add(0.5, 0.0, 0.25), previous, 2, 1, 1, true));
        assertFalse(TerrainMoveControl.shouldGapJump(edge, previous, 3, 0, 0, false));
        assertFalse(TerrainMoveControl.shouldGapJump(edge, previous, 2, 0, 0, true));
        assertFalse(TerrainMoveControl.shouldGapJump(edge, previous, 3, -1, 0, true));
        assertFalse(TerrainMoveControl.shouldGapJump(edge, previous, 3, 2, 0, true));
        assertTrue(Double.isNaN(TerrainMoveControl.distanceToTakeoffEdge(edge.add(0.31, 0.0, 0.0), previous, 3, 0)));
    }

    private static TerrainContextTest.FakeAccess stairAccess(BlockPos... supports) {
        TerrainContextTest.FakeAccess access = new TerrainContextTest.FakeAccess();
        for (BlockPos support : supports) access.state(support, Blocks.OAK_STAIRS.defaultBlockState());
        return access;
    }
}
