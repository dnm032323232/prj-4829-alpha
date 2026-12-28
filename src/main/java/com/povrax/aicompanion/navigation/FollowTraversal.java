package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ElytraItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.FluidTags;

/** Server-side water and elytra decisions used by the follow module. */
public final class FollowTraversal {
    public static final double WATERLINE_DEPTH = 0.15;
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
