package com.povrax.aicompanion.core;

import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.navigation.FollowModule;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * The conductor. Extends ServerPlayer so the companion is a REAL player — real inventory,
 * armour, hunger, health and death — never a Mob. It contains NO business logic: each server
 * tick it runs the registered {@link CompanionModule}s in {@link CompanionModule#priority()}
 * order.
 *
 * <p>The AI pipeline is driven externally by {@link CompanionManager#serverTick} (wired to a
 * server tick event). The level still ticks this entity every tick for vanilla player upkeep
 * (hunger, regen, collisions, {@code travel}), so there is no tick() override here.
 */
public class CompanionPlayer extends ServerPlayer {

    private final CompanionBlackboard blackboard = new CompanionBlackboard();
    private final List<CompanionModule> modules = new ArrayList<>();
    private UUID ownerUuid;

    // 1.21.1 Mojang signature: ServerPlayer(MinecraftServer, ServerLevel, GameProfile, ClientInformation).
    public CompanionPlayer(MinecraftServer server, ServerLevel level, GameProfile profile, ClientInformation clientInfo) {
        super(server, level, profile, clientInfo);
        registerDefaultModules();
    }

    /** Wire the MVP behaviour set. Later milestones add CombatModule, StateModule, InventoryModule… */
    private void registerDefaultModules() {
        addModule(new FollowModule());
    }

    public void addModule(CompanionModule module) {
        modules.add(module);
        modules.sort(Comparator.comparingInt(CompanionModule::priority));
    }

    public CompanionBlackboard getBlackboard() {
        return blackboard;
    }

    public void setOwner(UUID owner) {
        this.ownerUuid = owner;
    }

    public UUID getOwner() {
        return ownerUuid;
    }

    /**
     * Run the AI pipeline exactly once. Guarded so a dead or removed companion can never act
     * (no invisible movement, targeting or attacking — the ghost-entity ban).
     */
    public void companionTick() {
        if (!blackboard.alive || !isAlive() || isRemoved() || hasDisconnected()) {
            return;
        }
        for (CompanionModule module : modules) {
            module.tick(blackboard, this);
        }
    }
}
