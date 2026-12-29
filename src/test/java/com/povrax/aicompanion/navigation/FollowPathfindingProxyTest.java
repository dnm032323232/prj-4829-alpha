package com.povrax.aicompanion.navigation;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class FollowPathfindingProxyTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void onlyWaterPathfindingUsesSwimmingPose() {
        assertEquals(Pose.SWIMMING, FollowPathfindingProxy.pose(true));
        assertEquals(Pose.STANDING, FollowPathfindingProxy.pose(false));
    }

    @Test
    public void anyCompanionSwimmingStateSelectsSwimmingProxyOnLandPathfinding() {
        assertFalse(FollowPathfindingProxy.shouldUseSwimmingProxy(false, false, false, false, false));
        assertTrue(FollowPathfindingProxy.shouldUseSwimmingProxy(false, true, false, false, false));
        assertTrue(FollowPathfindingProxy.shouldUseSwimmingProxy(false, false, true, false, false));
        assertTrue(FollowPathfindingProxy.shouldUseSwimmingProxy(false, false, false, true, false));
        assertTrue(FollowPathfindingProxy.shouldUseSwimmingProxy(false, false, false, false, true));
        assertTrue(FollowPathfindingProxy.shouldUseSwimmingProxy(true, false, false, false, false));
    }

    @Test
    public void swimmingProxyHasPointSixBlockDimensionsAndLandKeepsFallback() {
        EntityDimensions standing = EntityDimensions.scalable(0.6F, 1.8F);
        EntityDimensions swimming = FollowPathfindingProxy.dimensionsForPose(Pose.SWIMMING, standing);

        assertEquals(0.6F, swimming.width(), 0.0F);
        assertEquals(0.6F, swimming.height(), 0.0F);
        assertSame(standing, FollowPathfindingProxy.dimensionsForPose(Pose.STANDING, standing));
    }

    @Test
    public void swimmingBoundingBoxHasPointSixBlockWidthHeightAndDepth() {
        EntityDimensions standing = EntityDimensions.scalable(0.6F, 1.8F);
        AABB box = FollowPathfindingProxy.boundingBox(standing, new Vec3(2.0, 64.0, -1.0));

        assertEquals(0.6, box.maxX - box.minX, 0.000001);
        assertEquals(0.6, box.maxY - box.minY, 0.000001);
        assertEquals(0.6, box.maxZ - box.minZ, 0.000001);
    }
}
