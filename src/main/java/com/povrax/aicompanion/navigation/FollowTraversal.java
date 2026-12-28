package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

/** Server-side water and elytra decisions used by the follow module. */
public final class FollowTraversal {
    public static final double WATERLINE_DEPTH = 0.15;
    public static final double WATER_TURN_LOOK_AHEAD = 5.0;
    public static final double ELYTRA_DISTANCE = 8.0;

    private FollowTraversal() {
    }

    /** At the waterline, level pitch instead of chasing a bobbing surface target. */
    public static float stabilizeWaterPitch(CompanionPlayer self, float desiredPitch) {
        return waterPitch(desiredPitch, self.getFluidHeight(FluidTags.WATER));
    }

    static float waterPitch(float desiredPitch, double waterDepth) {
        return waterDepth > 0.0 && waterDepth <= WATERLINE_DEPTH ? 0.0F : desiredPitch;
    }

    /** Aim from a speed-scaled look-ahead point so water turns start before overshoot. */
    public static Vec3 waterTurnDirection(CompanionPlayer self, Vec3 targetPos) {
        return waterTurnDirection(self.position(), self.getDeltaMovement(), targetPos);
    }

    static Vec3 waterTurnDirection(Vec3 selfPos, Vec3 velocity, Vec3 targetPos) {
        double horizontalSpeed = Math.sqrt(velocity.horizontalDistanceSqr());
        if (horizontalSpeed <= 1.0E-6) {
            return targetPos.subtract(selfPos);
        }
        Vec3 flatVelocity = new Vec3(velocity.x, 0.0, velocity.z).normalize();
        Vec3 lookAhead = selfPos.add(flatVelocity.scale(horizontalSpeed * WATER_TURN_LOOK_AHEAD));
        return targetPos.subtract(lookAhead);
    }

    /** Starts gliding only for a distant target with a usable chest elytra and open sky. */
    public static boolean tryStartElytra(CompanionPlayer self, ServerPlayer target, double distance) {
        if (self.onGround() || self.isFallFlying() || self.isInWater() || target.isInWater()) {
            return false;
        }
        if (!shouldGlide(distance, openSky(self, target), hasUsableElytra(self))) {
            return false;
        }
        self.startFallFlying();
        return true;
    }

    private static boolean openSky(CompanionPlayer self, ServerPlayer target) {
        return self.serverLevel().canSeeSky(self.blockPosition())
                && self.serverLevel().canSeeSky(target.blockPosition());
    }

    private static boolean hasUsableElytra(CompanionPlayer self) {
        ItemStack stack = self.getItemBySlot(EquipmentSlot.CHEST);
        return stack.is(Items.ELYTRA) && ElytraItem.isFlyEnabled(stack);
    }

    static boolean shouldGlide(double distance, boolean openSky, boolean usableElytra) {
        return distance > ELYTRA_DISTANCE && openSky && usableElytra;
    }
}
