package com.povrax.aicompanion.spawn;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;

/** Refreshes player-info and entity tracking after an appearance-only profile change. */
final class CompanionAppearance {
    private static final double TRACKING_RANGE_SQR = 64.0 * 64.0;

    private CompanionAppearance() {
    }

    static void refresh(CompanionPlayer companion) {
        MinecraftServer server = companion.getServer();
        ServerLevel level = companion.serverLevel();
        if (server == null || level == null || companion.isRemoved()) {
            return;
        }
        List<ServerPlayer> viewers = new ArrayList<>();
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (viewer != companion && viewer.serverLevel() == level && viewer.connection != null
                    && viewer.distanceToSqr(companion) <= TRACKING_RANGE_SQR) {
                viewers.add(viewer);
            }
        }
        if (!viewers.isEmpty()) {
            ClientboundPlayerInfoRemovePacket remove = new ClientboundPlayerInfoRemovePacket(
                    List.of(companion.getUUID()));
            ClientboundPlayerInfoUpdatePacket update = ClientboundPlayerInfoUpdatePacket
                    .createPlayerInitializing(List.of(companion));
            for (ServerPlayer viewer : viewers) {
                viewer.connection.send(remove);
            }
            for (ServerPlayer viewer : viewers) {
                viewer.connection.send(update);
            }
        }
        level.getChunkSource().removeEntity(companion);
        level.getChunkSource().addEntity(companion);
    }
}
