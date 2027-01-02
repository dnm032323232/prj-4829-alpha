package com.povrax.aicompanion.combat;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.navigation.FollowModule;
import com.povrax.aicompanion.navigation.terrain.TerrainContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Entity tactics delegated from CombatModule; attacks remain in the module's single attack path. */
public final class CombatTacticsController {
    private final CombatPvpPolicy.Strafe strafe = new CombatPvpPolicy.Strafe();
    private final CombatMovementPlanner planner = new CombatMovementPlanner();
    private int openingSwing, baitTicks, baitDuration, baitCycle;

    public boolean tick(CompanionPlayer self, LivingEntity target) {
        if (self == null || target == null || !target.isAlive() || self.isUsingItem()) return false;
        if (cover(self, target)) return true;
        if (target instanceof Player) return pvp(self, target);
        if (target instanceof Creeper creeper) return creeper(self, creeper);
        if (isBowDraw(target)) return ranged(self, target);
        if (target instanceof Ravager) return heavy(self, target);
        if (target instanceof Witch witch) return witch(self, witch);
        if (charging(self, target)) return true;
        return sweeping(self, target);
    }

    /** A fully covered target produces a lateral peek or a safe flank, never a frozen wait. */
    private boolean cover(CompanionPlayer self, LivingEntity target) {
        if (!CombatHitboxAim.fullyOccluded(self, target)) return false;
        TerrainContext.Access access = new TerrainContext(self).access();
        if (target instanceof EnderMan && !CombatMobTacticsPolicy.preferHeadroomCover(headroom(access, self))) return false;
        Vec3 forward = target.position().subtract(self.position());
        if (forward.horizontalDistanceSqr() < 1.0E-6) return false;
        Vec3 flat = new Vec3(forward.x, 0.0, forward.z).normalize();
        Vec3 left = CombatMovementPlanner.rotateHorizontal(flat, 90.0);
        boolean leftOpen = CombatMovementPlanner.safePosition(access,
                BlockPos.containing(self.position().add(left.scale(CombatMovementPlanner.COVER_PEEK_DISTANCE))));
        boolean rightOpen = CombatMovementPlanner.safePosition(access,
                BlockPos.containing(self.position().add(left.scale(-CombatMovementPlanner.COVER_PEEK_DISTANCE))));
        Vec3 peek = CombatMovementPlanner.coverPeekDirection(forward, leftOpen, rightOpen);
        if (!peek.equals(Vec3.ZERO)) {
            FollowModule.face(self, forward);
            FollowModule.walk(self, false, true, 0.0F);
            self.xxa = (float) Math.copySign(CombatPvpPolicy.STRAFE_INPUT, peek.dot(left));
            self.zza = 0.0F;
            self.setSprinting(true);
            return true;
        }
        Vec3 escape = CombatMovementPlanner.flankEscape(access, self.position(), target.position());
        if (escape.equals(Vec3.ZERO)) return false;
        move(self, escape, true, true);
        return true;
    }

    private boolean pvp(CompanionPlayer self, LivingEntity target) {
        double distance = CombatDefenseAndWeapon.attackDistance(self, target);
        boolean opening = CombatPvpPolicy.opening(distance, self.onGround());
        if (opening && self.getAttackAnim(0.0F) > 0.0F) openingSwing = 2;
        if (CombatPvpPolicy.hurtJumpPulse(self.hurtTime, self.onGround())) {
            move(self, target.position().subtract(self.position()), true, true);
            return true;
        }
        boolean tap = openingSwing > 0;
        if (tap) openingSwing--;
        boolean follow = CombatPvpPolicy.followUp(distance, self.getBlackboard().isKnockbackActive(),
                target.isUsingItem() || target.isBlocking());
        if (follow && baitTicks == 0 && baitCycle < 2 && distance <= CombatPvpPolicy.OPENING_RANGE) {
            baitDuration = 2 + baitCycle++ % 2;
            if (CombatPvpPolicy.reverseComboBait(0, baitDuration)) baitTicks = baitDuration;
        }
        if (baitTicks > 0) {
            int tick = baitDuration - baitTicks;
            if (!CombatPvpPolicy.reverseComboBait(tick, baitDuration)) {
                baitTicks = 0;
                return false;
            }
            FollowModule.face(self, target.position().subtract(self.position()));
            FollowModule.walk(self, false, false);
            self.zza = -1.0F;
            self.xxa = 0.0F;
            self.setSprinting(false);
            baitTicks--;
            return true;
        }
        if (!opening && !tap && !follow) return false;
        double reach = CombatDefenseAndWeapon.attackReach(CombatDefenseAndWeapon.inspect(self).reach());
        if (distance > reach) {
            move(self, target.position().subtract(self.position()), true,
                    CombatMovementPlanner.shouldSprintJump(distance, self.onGround()));
        } else {
            strafe(self, target);
            if (follow && self.onGround()) self.setJumping(true);
        }
        return true;
    }

    private void strafe(CompanionPlayer self, LivingEntity target) {
        FollowModule.face(self, target.position().subtract(self.position()));
        FollowModule.clearInputs(self);
        self.xxa = strafe.tick();
        self.setSprinting(true);
    }

    private boolean creeper(CompanionPlayer self, Creeper creeper) {
        double distance = CombatDefenseAndWeapon.attackDistance(self, creeper);
        boolean retreat = creeper.getSwellDir() > 0 && distance <= CombatMobTacticsPolicy.CREEPER_RETREAT
                && CombatMobTacticsPolicy.creeperRetreat(creeper.getSwellDir(), self.getAttackStrengthScale(0.5F));
        if (!retreat && !CombatMobTacticsPolicy.creeperInReach(distance)) return false;
        FollowModule.face(self, creeper.position().subtract(self.position()));
        FollowModule.walk(self, false, false);
        self.zza = (float) (CombatMobTacticsPolicy.creeperInReach(distance)
                ? CombatMobTacticsPolicy.creeperBackstep(distance) : -1.0);
        self.setSprinting(false);
        return true;
    }

    private boolean ranged(CompanionPlayer self, LivingEntity target) {
        int draw = target.getTicksUsingItem();
        boolean falling = !self.onGround() && self.getDeltaMovement().y < 0.0;
        if (CombatMobTacticsPolicy.bowSprintCrit(CombatMobTacticsPolicy.bowPreRaise(draw), self.fallDistance,
                self.getAttackStrengthScale(0.5F), falling)) {
            move(self, target.position().subtract(self.position()), true, true);
            return true;
        }
        if (CombatMobTacticsPolicy.bowPreRaise(draw)) {
            FollowModule.clearInputs(self);
            return true;
        }
        return false;
    }

    private boolean heavy(CompanionPlayer self, LivingEntity target) {
        double distance = CombatDefenseAndWeapon.attackDistance(self, target);
        boolean ready = CombatDefenseAndWeapon.attackCooldownReady(self.getAttackStrengthScale(0.5F));
        if (CombatMobTacticsPolicy.heavyKite(distance, ready)) {
            Vec3 escape = CombatMovementPlanner.flankEscape(new TerrainContext(self).access(), self.position(), target.position());
            if (escape.equals(Vec3.ZERO)) FollowModule.clearInputs(self);
            else move(self, escape, true, false);
            return true;
        }
        if (CombatMobTacticsPolicy.heavyStrike(distance, ready)
                && distance > CombatDefenseAndWeapon.attackReach(CombatDefenseAndWeapon.inspect(self).reach())) {
            move(self, target.position().subtract(self.position()), true, false);
            return true;
        }
        return false;
    }

    private boolean witch(CompanionPlayer self, Witch witch) {
        if (!CombatMobTacticsPolicy.witchDrinkingRush(witch.isDrinkingPotion())) return false;
        move(self, witch.position().subtract(self.position()), true, false);
        return true;
    }

    private boolean charging(CompanionPlayer self, LivingEntity target) {
        if (!CombatMobTacticsPolicy.chargingMob(target, self.position())) return false;
        FollowModule.clearInputs(self);
        return true;
    }

    /** Four or more melee mobs use a real one-block doorway/gap funnel with Sweeping Edge. */
    private boolean sweeping(CompanionPlayer self, LivingEntity target) {
        if (!hasSweepingEdge(self)) return false;
        double radius = 8.0;
        List<Monster> mobs = self.level().getEntitiesOfClass(Monster.class, self.getBoundingBox().inflate(radius),
                mob -> mob.isAlive() && !(mob instanceof Creeper) && !(mob instanceof RangedAttackMob)
                        && mob.distanceToSqr(self) <= radius * radius);
        if (!CombatMobTacticsPolicy.sweepingEdgeFunnel(mobs.size())) return false;
        Vec3 funnel = funnel(self, target);
        if (funnel.equals(Vec3.ZERO)) return false;
        move(self, funnel, true, false);
        return true;
    }

    private Vec3 funnel(CompanionPlayer self, LivingEntity target) {
        TerrainContext.Access access = new TerrainContext(self).access();
        Vec3 toward = target.position().subtract(self.position());
        if (toward.horizontalDistanceSqr() < 1.0E-6) return Vec3.ZERO;
        Vec3 flat = new Vec3(toward.x, 0.0, toward.z).normalize();
        for (int distance = 1; distance <= 4; distance++) {
            BlockPos pos = BlockPos.containing(self.position().add(flat.scale(distance)));
            boolean doorway = TerrainContext.isOpenDoorway(access.stateAt(pos));
            boolean gap = CombatMobTacticsPolicy.oneBlockFunnel(1.0) && oneBlockGap(access, pos);
            if (doorway || gap) return new Vec3(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5).subtract(self.position());
        }
        return Vec3.ZERO;
    }

    private static boolean oneBlockGap(TerrainContext.Access access, BlockPos pos) {
        if (!TerrainContext.bodyClear(access, pos) || !TerrainContext.canWalkOn(access, pos.below())) return false;
        boolean xWalls = access.isLoaded(pos.east()) && access.isLoaded(pos.west())
                && !access.clearAt(pos.east()) && !access.clearAt(pos.west());
        boolean zWalls = access.isLoaded(pos.north()) && access.isLoaded(pos.south())
                && !access.clearAt(pos.north()) && !access.clearAt(pos.south());
        return xWalls || zWalls;
    }

    private static int headroom(TerrainContext.Access access, CompanionPlayer self) {
        int count = 0;
        for (int i = 1; i <= 3 && access.clearAt(self.blockPosition().above(i)); i++) count++;
        return count;
    }

    private static boolean isBowDraw(LivingEntity target) {
        return target.isUsingItem() && target.getUseItem().getItem() instanceof BowItem;
    }

    private static boolean hasSweepingEdge(CompanionPlayer self) {
        return EnchantmentHelper.getItemEnchantmentLevel(self.getServer().registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SWEEPING_EDGE), self.getMainHandItem()) > 0;
    }

    private static void move(CompanionPlayer self, Vec3 direction, boolean sprint, boolean jump) {
        FollowModule.face(self, direction);
        FollowModule.walk(self, jump, sprint);
    }
}
