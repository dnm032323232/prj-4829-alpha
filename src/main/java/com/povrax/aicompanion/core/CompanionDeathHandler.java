package com.povrax.aicompanion.core;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

/** Companion-only death drops and the vanilla death smoke event. */
public final class CompanionDeathHandler {
    private CompanionDeathHandler() {
    }

    public static void onDeath(CompanionPlayer player) {
        dropInventory(player);
        dropRemainingEquipment(player);
        player.serverLevel().broadcastEntityEvent(player, (byte) 60);
    }

    private static void dropInventory(CompanionPlayer player) {
        Inventory inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.isEmpty()) continue;
            player.spawnAtLocation(stack.copy());
            inventory.setItem(slot, ItemStack.EMPTY);
        }
        inventory.setChanged();
    }

    /** Covers equipment slots not exposed by a custom inventory implementation. */
    private static void dropRemainingEquipment(CompanionPlayer player) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            ItemStack stack = player.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            player.spawnAtLocation(stack.copy());
            player.setItemSlot(slot, ItemStack.EMPTY);
        }
    }
}
