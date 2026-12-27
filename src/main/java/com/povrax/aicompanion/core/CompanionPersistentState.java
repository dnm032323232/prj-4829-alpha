package com.povrax.aicompanion.core;

import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.ServerAdvancementManager;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Path;

/**
 * Companion-only persistent-state objects.  A ServerPlayer constructor asks the global
 * PlayerList for stats and advancements; those methods normally create and retain entries in
 * private global maps.  The PlayerList mixin returns these objects for companions instead.
 *
 * <p>The paths are deliberately companion-specific and are never created.  The empty advancement
 * manager prevents automatic rewards/listeners, while the overrides make persistence and
 * advancement network broadcasts impossible even if another mod calls them directly.
 */
public final class CompanionPersistentState {

    private CompanionPersistentState() {
    }

    public static ServerStatsCounter stats(CompanionPlayer player) {
        // During ServerPlayer's superclass constructor this field is still null.  Afterwards,
        // return the exact object stored by vanilla so repeated lookups preserve identity.
        ServerStatsCounter existing = player.getStats();
        if (existing != null) {
            return existing;
        }
        MinecraftServer server = requireServer(player);
        Path path = companionPath(server, LevelResource.PLAYER_STATS_DIR, player);
        return new ServerStatsCounter(server, path.toFile()) {
            @Override
            public void save() {
                // Companions are ephemeral and must not create player-stat files.
            }
        };
    }

    public static PlayerAdvancements advancements(CompanionPlayer player) {
        // As with stats, the field is null only while the superclass constructor is running.
        PlayerAdvancements existing = player.getAdvancements();
        if (existing != null) {
            return existing;
        }
        MinecraftServer server = requireServer(player);
        Path path = companionPath(server, LevelResource.PLAYER_ADVANCEMENTS_DIR, player);
        // This manager is not registered for reloading and starts with an empty advancement map.
        // Consequently PlayerAdvancements.load has no automatic rewards or trigger listeners.
        ServerAdvancementManager emptyManager =
                new ServerAdvancementManager(server.registries().compositeAccess());
        PlayerAdvancements advancements = new NonPersistingPlayerAdvancements(
                server.getFixerUpper(), server.getPlayerList(), emptyManager, path, player);
        advancements.setPlayer(player);
        return advancements;
    }

    private static MinecraftServer requireServer(CompanionPlayer player) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            throw new IllegalStateException("Companion has no server during construction");
        }
        return server;
    }

    private static Path companionPath(MinecraftServer server, LevelResource directory,
                                      CompanionPlayer player) {
        return server.getWorldPath(directory)
                .resolve("aicompanion")
                .resolve(player.getUUID() + ".json");
    }

    /** A companion advancement holder with no disk, reward, or viewer side effects. */
    private static final class NonPersistingPlayerAdvancements extends PlayerAdvancements {
        private NonPersistingPlayerAdvancements(com.mojang.datafixers.DataFixer fixerUpper,
                                                PlayerList playerList,
                                                ServerAdvancementManager advancementManager,
                                                Path path, ServerPlayer player) {
            super(fixerUpper, playerList, advancementManager, path, player);
        }

        @Override
        public void save() {
            // Do not create companion advancement files.
        }

        @Override
        public void flushDirty(ServerPlayer player) {
            // Do not send advancement packets to a nonexistent companion client.
        }

        @Override
        public boolean award(AdvancementHolder advancement, String criterion) {
            return false;
        }

        @Override
        public boolean revoke(AdvancementHolder advancement, String criterion) {
            return false;
        }
    }
}
