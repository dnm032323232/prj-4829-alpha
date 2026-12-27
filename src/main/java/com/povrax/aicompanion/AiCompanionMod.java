package com.povrax.aicompanion;

import com.povrax.aicompanion.command.CompanionCommand;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.spawn.CompanionSpawner;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.server.MinecraftServer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mod entry point. Wires the {@code /companion} command, late-join profile synchronization,
 * and the lifecycle/player-tick and AI server-tick hooks.
 */
public class AiCompanionMod implements ModInitializer {

    public static final String MOD_ID = "aicompanion";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("AI Companion mod initializing…");

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                CompanionCommand.register(dispatcher));

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                CompanionSpawner.syncPlayerInfo(handler.player));

        ServerTickEvents.END_SERVER_TICK.register((MinecraftServer server) -> {
            CompanionSpawner.serverTick(server);
            CompanionManager.INSTANCE.serverTick(server);
        });

        ServerLifecycleEvents.SERVER_STOPPING.register(CompanionSpawner::removeAll);
    }
}
