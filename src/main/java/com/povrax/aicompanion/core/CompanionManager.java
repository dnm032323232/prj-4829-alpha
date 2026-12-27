package com.povrax.aicompanion.core;

import net.minecraft.server.MinecraftServer;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single registry of every live companion. Indexed both by lower-cased name and by UUID so
 * lookups from commands and the spawner never collide.
 *
 * <p>Driven once per server tick from {@code AiCompanionMod} via {@link #serverTick}; it runs
 * each companion's AI pipeline and drops any companion that is no longer alive.
 */
public final class CompanionManager {

    public static final CompanionManager INSTANCE = new CompanionManager();

    private final Map<String, CompanionPlayer> byName = new ConcurrentHashMap<>();
    private final Map<UUID, CompanionPlayer> byUuid = new ConcurrentHashMap<>();

    private CompanionManager() {
    }

    public void register(CompanionPlayer companion) {
        String key = companion.getName().getString().toLowerCase(Locale.ROOT);
        byName.put(key, companion);
        byUuid.put(companion.getUUID(), companion);
    }

    public void unregister(CompanionPlayer companion) {
        String key = companion.getName().getString().toLowerCase(Locale.ROOT);
        // Do not remove a newer registration if a stale cleanup runs after a respawn.
        byName.remove(key, companion);
        byUuid.remove(companion.getUUID(), companion);
    }

    public Optional<CompanionPlayer> getByName(String name) {
        return Optional.ofNullable(byName.get(name.toLowerCase(Locale.ROOT)));
    }

    public Optional<CompanionPlayer> getByUuid(UUID uuid) {
        return Optional.ofNullable(byUuid.get(uuid));
    }

    public Optional<CompanionPlayer> getByOwner(UUID owner) {
        return all().stream()
                .filter(companion -> companion.getOwner() != null && companion.getOwner().equals(owner))
                .findFirst();
    }

    public boolean hasName(String name) {
        return byName.containsKey(name.toLowerCase(Locale.ROOT));
    }

    public Collection<CompanionPlayer> all() {
        return byUuid.values();
    }

    /** Run every live companion's AI pipeline exactly once. Called from the server tick event. */
    public void serverTick(MinecraftServer server) {
        for (CompanionPlayer companion : byUuid.values()) {
            if (companion.getBlackboard().alive) {
                companion.companionTick();
            }
        }
    }

    /** Drop every companion (server shutdown / world unload). */
    public void clear() {
        byName.clear();
        byUuid.clear();
    }
}
