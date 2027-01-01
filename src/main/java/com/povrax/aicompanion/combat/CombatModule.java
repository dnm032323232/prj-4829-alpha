package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionModule;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.FollowModule;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Priority-8 combat controller; navigation classes remain read-only dependencies. */
public final class CombatModule implements CompanionModule {
    private final CombatDefenseAndWeapon defense = new CombatDefenseAndWeapon();
    private final CombatMovementPlanner planner = new CombatMovementPlanner();

    @Override
    public int priority() {
        return 8;
    }

    @Override
    public void tick(CompanionBlackboard board, CompanionPlayer self) {
        if (!board.alive || board.isKnockbackActive()) return;
        if (board.sitting) {
            FollowModule.clearInputs(self);
            return;
        }
        LivingEntity target = selectTarget(board, self);
        if (target == null) {
            if (board.busyWithCombat) {
                board.busyWithCombat = false;
                FollowModule.clearInputs(self);
            }
            return;
        }
        board.busyWithCombat = true;
        LivingEntity attacker = nearestAttacker(self, target);
        defense.tick(self, attacker == null ? target : attacker);
        List<LivingEntity> threats = threats(self, target);
        double distance = self.distanceTo(target);
        double desired = Math.max(0.5, CombatDefenseAndWeapon.inspect(self).reach() - 0.15);
        if (CombatMovementPlanner.lowHealth(self.getHealth()) || threats.size() > 1 || distance < desired * 0.75) {
            Vec3 escape = planner.chooseEscape(self, threats);
            if (!escape.equals(Vec3.ZERO)) {
                move(self, escape);
                return;
            }
            FollowModule.clearInputs(self);
            return;
        }
        if (CombatDefenseAndWeapon.canAttack(self, target)) {
            // Vanilla Player.attack applies the critical hit when criticalOpening is true.
            self.attack(target);
            return;
        }
        if (distance > desired) approach(self, target);
        else FollowModule.clearInputs(self);
    }

    private static LivingEntity selectTarget(CompanionBlackboard board, CompanionPlayer self) {
        LivingEntity forced = board.forcedAttackTarget;
        if (forced != null) {
            if (forced.isAlive() && !forced.isRemoved() && forced.level() == self.level()) return forced;
            board.stopCombat();
            return null;
        }
        if (board.state == CompanionBlackboard.Attitude.ENEMY) return nearestHostile(self, 16);
        if (board.state == CompanionBlackboard.Attitude.NEUTRAL) {
            LivingEntity attacker = self.getLastHurtByMob();
            if (attacker instanceof Monster && attacker.isAlive() && attacker.distanceTo(self) <= 16) return attacker;
        }
        return null;
    }

    private static LivingEntity nearestAttacker(CompanionPlayer self, LivingEntity target) {
        LivingEntity nearest = nearestHostile(self, 4);
        if (nearest == null && target != null && self.distanceTo(target) <= 4) return target;
        return nearest;
    }

    private static Monster nearestHostile(CompanionPlayer self, double radius) {
        Monster nearest = null;
        double best = radius * radius;
        for (Monster mob : hostileMobs(self, radius)) {
            double distance = mob.distanceToSqr(self);
            if (distance < best) {
                nearest = mob;
                best = distance;
            }
        }
        return nearest;
    }

    private static List<Monster> hostileMobs(CompanionPlayer self, double radius) {
        double radiusSquared = radius * radius;
        return self.level().getEntitiesOfClass(Monster.class, self.getBoundingBox().inflate(radius),
                mob -> mob.isAlive() && mob.distanceToSqr(self) <= radiusSquared);
    }

    private static List<LivingEntity> threats(CompanionPlayer self, LivingEntity target) {
        List<LivingEntity> result = new ArrayList<>(hostileMobs(self, CombatMovementPlanner.SCAN_RADIUS));
        if (target != null && target.isAlive()) result.add(target);
        return result;
    }

    private static void approach(CompanionPlayer self, LivingEntity target) {
        Vec3 direction = target.position().subtract(self.position());
        FollowModule.face(self, direction);
        FollowModule.walk(self, self.onGround(), true);
    }

    private static void move(CompanionPlayer self, Vec3 direction) {
        FollowModule.face(self, direction);
        FollowModule.walk(self, self.onGround(), true);
    }
}
