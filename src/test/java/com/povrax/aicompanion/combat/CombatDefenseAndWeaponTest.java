package com.povrax.aicompanion.combat;

import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.BeforeClass;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CombatDefenseAndWeaponTest {
    @BeforeClass
    public static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    public void itemAttributesDriveUniversalWeaponStats() {
        ItemStack custom = new ItemStack(Items.STICK);
        custom.set(DataComponents.ATTRIBUTE_MODIFIERS,
                new ItemStack(Items.DIAMOND_SWORD).get(DataComponents.ATTRIBUTE_MODIFIERS));
        CombatDefenseAndWeapon.WeaponStats stats = CombatDefenseAndWeapon.fromItem(custom, 1.0, 4.0, 3.0);
        assertTrue(stats.damage() > 1.0);
        assertTrue(stats.speed() < 4.0);
    }

    @Test
    public void fullCooldownAndReachMinusPointOneFiveAreEnforced() {
        assertTrue(CombatDefenseAndWeapon.cooldownReady(1.0F));
        assertFalse(CombatDefenseAndWeapon.cooldownReady(0.99F));
        assertEquals(2.85, CombatDefenseAndWeapon.attackReach(3.0), 0.0001);
        assertTrue(CombatDefenseAndWeapon.inAttackRange(2.85, 3.0));
        assertFalse(CombatDefenseAndWeapon.inAttackRange(2.86, 3.0));
    }

    @Test
    public void facingAngleUsesShortestArcAcrossWrapBoundary() {
        double radians = Math.toRadians(10.0);
        float delta = CombatDefenseAndWeapon.yawDelta(350.0F, -Math.sin(radians), Math.cos(radians));
        assertEquals(20.0F, delta, 0.001F);
        assertEquals(0.0F, CombatDefenseAndWeapon.yawDelta(0.0F, 0.0, 1.0), 0.001F);
    }

    @Test
    public void shieldTimingUsesStrikeRangeAndReadyTransition() {
        assertTrue(CombatDefenseAndWeapon.shieldStrikeInRange(1.65, true, true));
        assertFalse(CombatDefenseAndWeapon.shieldStrikeInRange(1.66, true, true));
        assertFalse(CombatDefenseAndWeapon.shieldStrikeInRange(1.65, false, true));
        assertFalse(CombatDefenseAndWeapon.shieldStrikeInRange(1.65, true, false));
        assertEquals(20, CombatDefenseAndWeapon.nextCounterTicks(true, false, 0));
        assertEquals(7, CombatDefenseAndWeapon.nextCounterTicks(true, true, 7));
        assertEquals(0, CombatDefenseAndWeapon.nextCounterTicks(false, false, -3));
    }
}
