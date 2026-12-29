package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Zombie pathfinding proxy with a swimming-height bounding box only in swim mode. */
final class FollowPathfindingProxy extends Zombie {
    static final float SWIMMING_HEIGHT = 0.6F;

    FollowPathfindingProxy(ServerLevel level) {
        super(EntityType.ZOMBIE, level);
    }

    static boolean shouldUseSwimmingProxy(CompanionPlayer self, boolean waterPathfinding) {
        return shouldUseSwimmingProxy(waterPathfinding, self.isInWater(), self.isSwimming(),
                self.hasPose(Pose.SWIMMING), self.getBlackboard().aiTunnelSwimming);
    }

    static boolean shouldUseSwimmingProxy(boolean waterPathfinding, boolean inWater,
                                          boolean swimming, boolean swimmingPose, boolean tunnelSwimming) {
        return waterPathfinding || inWater || swimming || swimmingPose || tunnelSwimming;
    }

    static Pose pose(boolean waterPathfinding) {
        return waterPathfinding ? Pose.SWIMMING : Pose.STANDING;
    }

    static void prepare(Mob proxy, boolean waterPathfinding) {
        if (waterPathfinding) {
            proxy.setSwimming(true);
            proxy.setPose(pose(true));
        }
        proxy.refreshDimensions();
        if (waterPathfinding) {
            proxy.setBoundingBox(boundingBox(proxy.getDimensions(Pose.STANDING), proxy.position()));
        }
    }

    static AABB boundingBox(EntityDimensions standing, Vec3 position) {
        return dimensionsForPose(Pose.SWIMMING, standing).makeBoundingBox(position);
    }

    static EntityDimensions dimensionsForPose(Pose pose, EntityDimensions fallback) {
        return pose == Pose.SWIMMING
                ? EntityDimensions.scalable(SWIMMING_HEIGHT, SWIMMING_HEIGHT) : fallback;
    }

    @Override
    public EntityDimensions getDefaultDimensions(Pose pose) {
        return dimensionsForPose(pose, super.getDefaultDimensions(pose));
    }
}
