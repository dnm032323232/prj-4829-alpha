package com.povrax.aicompanion.inventory;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.ItemStack;

/** Vanilla food, regeneration, eating, and inventory consolidation for one companion. */
public final class CompanionSurvivalModule implements CompanionModule {
    private static final int MAIN_SLOTS = 36;
    private static final int OFF_HAND = 40;
    private static final int EAT_COOLDOWN = 20;
    private float lastHealth = Float.NaN;
    private int eatingTicks;
    private int eatCooldown;
    private int pendingSlot = -1;
    private boolean sittingBeforeEating;

    @Override
    public int priority() {
        return 5;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        tickFood(self);
        consolidate(self.getInventory());
        float health = self.getHealth();
        boolean hurt = !Float.isNaN(lastHealth) && health < lastHealth;
        lastHealth = health;
        if (eatingTicks > 0) {
            pause(board, self);
            return;
        }
        if (eatCooldown > 0) eatCooldown--;
        if (eatCooldown == 0 && (hurt || self.getFoodData().getFoodLevel() <= 16)) beginEating(board, self);
    }

    private static void tickFood(CompanionPlayer self) {
        // The no-socket listener already calls ServerPlayer.doTick(), including vanilla food/regeneration.
        // Only drive the fallback when no listener is attached; this avoids a second food tick.
        if (self.connection == null) {
            FoodData foodData = self.getFoodData();
            foodData.tick(self);
        }
    }

    private void beginEating(CompanionBlackboard board, CompanionPlayer self) {
        pendingSlot = bestFood(self.getInventory(), self.getFoodData());
        if (pendingSlot < 0) return;
        sittingBeforeEating = board.sitting;
        eatingTicks = Math.max(10, self.getInventory().getItem(pendingSlot).getUseDuration(self));
        board.sitting = true;
        FollowModule.clearInputs(self);
    }

    private void pause(CompanionBlackboard board, CompanionPlayer self) {
        board.sitting = true;
        FollowModule.clearInputs(self);
        if (--eatingTicks != 0) return;
        if (pendingSlot >= 0) consume(self, pendingSlot);
        pendingSlot = -1;
        eatCooldown = EAT_COOLDOWN;
        board.sitting = sittingBeforeEating;
        lastHealth = self.getHealth();
    }

    /** Select the most nutritious edible stack, using saturation as the tie breaker. */
    public static int bestFood(Inventory inventory, FoodData foodData) {
        int best = -1, bestNutrition = -1;
        float bestSaturation = -1.0F;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            if (i >= MAIN_SLOTS && i != OFF_HAND) continue;
            ItemStack stack = inventory.getItem(i);
            FoodProperties food = stack.get(DataComponents.FOOD);
            if (food == null || !food.canAlwaysEat() && foodData.getFoodLevel() >= 20) continue;
            if (food.nutrition() > bestNutrition || food.nutrition() == bestNutrition
                    && food.saturation() > bestSaturation) {
                best = i;
                bestNutrition = food.nutrition();
                bestSaturation = food.saturation();
            }
        }
        return best;
    }

    /** Finish through vanilla so food values, effects, sounds, and container remainders stay native. */
    public static boolean consume(CompanionPlayer self, int slot) {
        Inventory inventory = self.getInventory();
        if (slot < 0 || slot >= inventory.getContainerSize()) return false;
        ItemStack stack = inventory.getItem(slot);
        if (stack.get(DataComponents.FOOD) == null) return false;
        ItemStack result = stack.finishUsingItem(self.level(), self);
        inventory.setItem(slot, result);
        inventory.setChanged();
        return true;
    }

    /** Compact and merge only the 36 main slots; armor and off-hand are never consolidated. */
    public static void consolidate(Inventory inventory) {
        boolean changed = false;
        for (int i = 0; i < MAIN_SLOTS; i++) {
            ItemStack source = inventory.getItem(i);
            if (source.isEmpty()) continue;
            for (int j = 0; j < i && !source.isEmpty(); j++) {
                ItemStack destination = inventory.getItem(j);
                if (destination.isEmpty()) {
                    inventory.setItem(j, source);
                    inventory.setItem(i, ItemStack.EMPTY);
                    source = ItemStack.EMPTY;
                    changed = true;
                    break;
                }
                if (!ItemStack.isSameItemSameComponents(destination, source)) continue;
                int amount = Math.min(source.getCount(), destination.getMaxStackSize() - destination.getCount());
                if (amount > 0) {
                    destination.grow(amount);
                    source.shrink(amount);
                    changed = true;
                }
                inventory.setItem(j, destination);
                if (source.isEmpty()) {
                    inventory.setItem(i, ItemStack.EMPTY);
                    break;
                }
            }
            if (!source.isEmpty()) inventory.setItem(i, source);
        }
        if (changed) inventory.setChanged();
    }
}
