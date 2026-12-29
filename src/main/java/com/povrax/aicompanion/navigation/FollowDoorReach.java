package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Distance and hitbox policy for closing route-opened doors without remote interaction. */
final class FollowDoorReach {
    static final double MIN_DISTANCE = 1.2;
    static final double MAX_DISTANCE = 2.8;
    static final double HITBOX_MARGIN = 0.2;

    private FollowDoorReach() {
    }

    static boolean canClose(Vec3 playerPos, AABB playerBox, BlockPos pos, boolean door) {
        double distance = playerPos.distanceToSqr(pos.getCenter());
        return distance >= MIN_DISTANCE * MIN_DISTANCE && distance <= MAX_DISTANCE * MAX_DISTANCE
                && !playerBox.inflate(HITBOX_MARGIN).intersects(FollowBarrierClearance.blockBox(pos, door));
    }

    static boolean beyond(Vec3 playerPos, BlockPos pos) {
        return playerPos.distanceToSqr(pos.getCenter()) > MAX_DISTANCE * MAX_DISTANCE;
    }
}
