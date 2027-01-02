package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.component.ItemAttributeModifiers;

import java.util.UUID;

/** Universal weapon timing and shield defense; no item IDs are used. */
public final class CombatDefenseAndWeapon {
    public static final double SHIELD_STRIKE_RANGE = 1.65;
    public static final int SHIELD_COOLDOWN_TICKS = 20;
    private UUID trackedAttacker;
    private boolean trackedReady;
    private int counterTicks;

    public record WeaponStats(double damage, double speed, double reach) {
    }

    /** Entity attributes include equipped modifiers; the item fallback also supports unbound stacks. */
    public static WeaponStats inspect(CompanionPlayer self) {
        ItemStack weapon = self.getMainHandItem();
        double[] modifiers = itemModifiers(weapon);
        double damage = self.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double speed = self.getAttributeValue(Attributes.ATTACK_SPEED);
        double reach = self.getAttributeValue(Attributes.ENTITY_INTERACTION_RANGE);
        if (damage <= 0) damage = 1.0 + modifiers[0];
        if (speed <= 0) speed = 4.0 + modifiers[1];
        if (reach <= 0) reach = 3.0 + modifiers[2];
        return new WeaponStats(damage, speed, Math.max(0.5, reach));
    }

    /** Pure item inspection for custom equipment and focused tests. */
    public static WeaponStats fromItem(ItemStack stack, double baseDamage, double baseSpeed, double baseReach) {
        double[] modifiers = itemModifiers(stack);
        return new WeaponStats(baseDamage + modifiers[0], baseSpeed + modifiers[1], baseReach + modifiers[2]);
    }

    private static double[] itemModifiers(ItemStack stack) {
        double[] values = new double[3];
        ItemAttributeModifiers modifiers = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
        if (modifiers == null) return values;
        modifiers.forEach(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE)) values[0] += modifier.amount();
            if (attribute.is(Attributes.ATTACK_SPEED)) values[1] += modifier.amount();
            if (attribute.is(Attributes.ENTITY_INTERACTION_RANGE)) values[2] += modifier.amount();
        });
        return values;
    }

    public static boolean cooldownReady(float attackStrengthScale) {
        return attackStrengthScale >= 1.0F;
    }

    public static double attackReach(double reach) {
        return Math.max(0.5, reach - 0.15);
    }

    public static boolean inAttackRange(double distance, double reach) {
        return distance <= attackReach(reach);
    }

    public static double attackDistance(CompanionPlayer self, LivingEntity target) {
        return self == null || target == null ? Double.NaN : CombatMovementPlanner.distance3D(self.position(), target.position());
    }

    /** Swimming is allowed; only active food consumption suppresses a melee attack. */
    public static boolean isConsumingFood(CompanionPlayer self) {
        return self != null && self.isUsingItem() && self.getUseItem().get(DataComponents.FOOD) != null;
    }

    public static boolean meleeAllowed(boolean consumingFood) {
        return !consumingFood;
    }

    public static boolean shieldStrikeInRange(double distance, boolean shield, boolean ready) {
        return shield && ready && distance <= SHIELD_STRIKE_RANGE;
    }

    /** Signed shortest angular error to the target's eyes, in degrees. */
    public static float yawDelta(CompanionPlayer self, LivingEntity target) {
        if (self == null || target == null) return Float.NaN;
        double dx = target.getEyePosition().x - self.getEyePosition().x;
        double dz = target.getEyePosition().z - self.getEyePosition().z;
        return yawDelta(self.getYRot(), dx, dz);
    }

    public static float yawDelta(float currentYaw, double dx, double dz) {
        float desired = (float) Math.toDegrees(Math.atan2(-dx, dz));
        return Mth.wrapDegrees(desired - currentYaw);
    }

    /** Attacks are locked until both the 25-degree facing gate and vanilla LOS pass. */
    public static boolean facingAndLineOfSight(CompanionPlayer self, LivingEntity target) {
        return self != null && target != null && target.isAlive() && Math.abs(yawDelta(self, target)) <= 25.0F
                && self.hasLineOfSight(target);
    }

    /** Attack only with a full cooldown, facing/LOS, and the universal reach window. */
    public static boolean canAttack(CompanionPlayer self, LivingEntity target) {
        if (self == null || target == null || target == self || !target.isAlive() || self.isDying()) return false;
        if (!cooldownReady(self.getAttackStrengthScale(0.5F)) || !meleeAllowed(isConsumingFood(self))) return false;
        if (self.isUsingItem() && self.getUseItem().getItem() instanceof ShieldItem) return false;
        return facingAndLineOfSight(self, target) && inAttackRange(attackDistance(self, target), inspect(self).reach());
    }

    public static boolean criticalOpening(CompanionPlayer self) {
        return self != null && self.fallDistance > 0 && !self.onGround();
    }

    public static boolean attackReady(LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive()) return false;
        if (attacker instanceof Player player) return player.getAttackStrengthScale(0.5F) >= 1.0F;
        return attacker.getAttackAnim(0.0F) <= 0.0F;
    }

    public static InteractionHand shieldHand(CompanionPlayer self) {
        if (self.getOffhandItem().getItem() instanceof ShieldItem) return InteractionHand.OFF_HAND;
        if (self.getMainHandItem().getItem() instanceof ShieldItem) return InteractionHand.MAIN_HAND;
        return null;
    }

    public static boolean shouldRaiseShield(CompanionPlayer self, LivingEntity attacker) {
        return attacker != null && attacker.isAlive()
                && shieldStrikeInRange(self.distanceTo(attacker), shieldHand(self) != null, attackReady(attacker));
    }

    /** A ready-to-not-ready transition opens the roughly one-second counter window. */
    public static int nextCounterTicks(boolean wasReady, boolean ready, int current) {
        return wasReady && !ready ? SHIELD_COOLDOWN_TICKS : Math.max(0, current);
    }

    /** Track the attacker transition and raise/lower the shield without interrupting other item use. */
    public void tick(CompanionPlayer self, LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive()) {
            trackedAttacker = null;
            trackedReady = false;
            counterTicks = 0;
            lowerShield(self);
            return;
        }
        boolean ready = attackReady(attacker);
        UUID id = attacker.getUUID();
        if (!id.equals(trackedAttacker)) {
            trackedAttacker = id;
            trackedReady = ready;
            counterTicks = 0;
        } else {
            counterTicks = nextCounterTicks(trackedReady, ready, counterTicks);
            trackedReady = ready;
        }
        if (counterTicks > 0) {
            lowerShield(self);
            counterTicks--;
            return;
        }
        InteractionHand hand = shieldHand(self);
        if (hand != null && shouldRaiseShield(self, attacker)) {
            if (!self.isUsingItem()) self.startUsingItem(hand);
        } else {
            lowerShield(self);
        }
    }

    public boolean counterWindow() {
        return counterTicks > 0;
    }

    private static void lowerShield(CompanionPlayer self) {
        if (self.isUsingItem() && self.getUseItem().getItem() instanceof ShieldItem) self.stopUsingItem();
    }
}
