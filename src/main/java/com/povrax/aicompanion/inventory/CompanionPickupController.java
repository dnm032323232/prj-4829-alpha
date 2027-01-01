package com.povrax.aicompanion.inventory;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Idle-only dropped-item pursuit with explicit near/far movement thresholds. */
public final class CompanionPickupController {
    public static final double SPRINT_DISTANCE = 4.0;
    public static final double TOUCH_DISTANCE = 1.5;

    private CompanionPickupController() {
    }

    public static void tick(CompanionBlackboard board, CompanionPlayer self) {
        if (!idle(board, self)) return;
        ItemEntity drop = nearestDrop(self);
        if (drop == null || !idle(board, self)) return;
        double distance = self.distanceTo(drop);
        lookAt(self, drop);
        if (distance <= TOUCH_DISTANCE) {
            FollowModule.clearInputs(self);
            if (drop.isAlive()) drop.playerTouch(self);
            return;
        }
        FollowModule.walk(self, false, sprintForDistance(distance), throttleForDistance(distance));
    }

    public static float throttleForDistance(double distance) {
        return distance > SPRINT_DISTANCE ? 1.0F : 0.65F;
    }

    public static boolean sprintForDistance(double distance) {
        return distance > SPRINT_DISTANCE;
    }

    public static boolean idleFlags(boolean combat, boolean sitting, boolean airSurfacing, boolean hostile) {
        return !combat && !sitting && !airSurfacing && !hostile;
    }

    private static boolean idle(CompanionBlackboard board, CompanionPlayer self) {
        return !board.standingHold && !board.isKnockbackActive()
                && idleFlags(board.busyWithCombat || board.combatTarget != null, board.sitting,
                board.airSurfacing, hostileNearby(self, 8));
    }

    private static ItemEntity nearestDrop(CompanionPlayer self) {
        List<ItemEntity> drops = self.level().getEntitiesOfClass(ItemEntity.class,
                self.getBoundingBox().inflate(6), item -> item.isAlive() && !item.getItem().isEmpty()
                        && item.distanceToSqr(self) <= 36);
        ItemEntity nearest = null;
        double best = Double.MAX_VALUE;
        for (ItemEntity drop : drops) {
            double distance = drop.distanceToSqr(self);
            if (distance < best) {
                nearest = drop;
                best = distance;
            }
        }
        return nearest;
    }

    private static boolean hostileNearby(CompanionPlayer self, double radius) {
        double radiusSquared = radius * radius;
        return !self.level().getEntitiesOfClass(Mob.class, self.getBoundingBox().inflate(radius),
                mob -> mob instanceof Monster && mob.isAlive() && mob.distanceToSqr(self) <= radiusSquared).isEmpty();
    }

    private static void lookAt(CompanionPlayer self, ItemEntity drop) {
        Vec3 delta = drop.position().add(0.0, 0.25, 0.0).subtract(self.getEyePosition());
        double horizontal = Math.max(1.0E-6, Math.hypot(delta.x, delta.z));
        float desiredYaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float yaw = self.getYRot() + Mth.clamp(Mth.wrapDegrees(desiredYaw - self.getYRot()), -18.0F, 18.0F);
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.yHeadRot = yaw;
        float desiredPitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        self.setXRot(self.getXRot() + Mth.clamp(desiredPitch - self.getXRot(), -12.0F, 12.0F));
    }
}
