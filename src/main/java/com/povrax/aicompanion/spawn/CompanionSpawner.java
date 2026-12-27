package com.povrax.aicompanion.spawn;

import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Creates and spawns a companion without adding it to the global {@code PlayerList}.
 *
 * <p>The companion is a real {@link ServerPlayer} registered with its level's entity manager.
 * Real viewers receive its PlayerInfo before the level/entity tracker sends its body. A private
 * no-socket connection and listener discard packets addressed to the companion; the server-tick
 * hook explicitly drives the player tick that a real connection would otherwise drive.
 *
 * <p>The profile uses a fresh UUID on every spawn. Texture copying is best-effort: a Mojang
 * signature is not asserted to be valid for this independent UUID, and skin rendering still
 * requires an in-game check.
 */
public final class CompanionSpawner {

    private static final ExecutorService SKIN_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "companion-skin-lookup");
        t.setDaemon(true);
        return t;
    });

    private CompanionSpawner() {
    }

    /** Begin spawning: kicks off an async skin lookup, then finishes on the server thread. */
    public static void spawn(ServerPlayer owner, String name) {
        MinecraftServer server = owner.getServer();
        if (server == null) {
            return;
        }
        if (CompanionManager.INSTANCE.hasName(name)) {
            owner.sendSystemMessage(Component.literal("§cA companion named '" + name + "' already exists."));
            return;
        }
        SKIN_EXECUTOR.submit(() -> {
            GameProfile profile = CompanionSkin.buildProfile(name);
            server.execute(() -> finishSpawn(server, owner, profile));
        });
    }

    private static void finishSpawn(MinecraftServer server, ServerPlayer owner, GameProfile profile) {
        // The lookup is asynchronous; the owner may have logged out or died meanwhile.
        if (owner.hasDisconnected() || owner.isRemoved() || !owner.isAlive()) {
            return;
        }
        // A second request with the same name may have completed while this lookup was running.
        if (CompanionManager.INSTANCE.hasName(profile.getName())) {
            if (owner.connection != null) {
                owner.sendSystemMessage(Component.literal(
                        "§cA companion named '" + profile.getName() + "' already exists."));
            }
            return;
        }

        ServerLevel level = owner.serverLevel();
        ClientInformation clientInfo = ClientInformation.createDefault();
        CompanionPlayer companion = new CompanionPlayer(server, level, profile, clientInfo);

        CompanionNetwork.attach(server, companion, profile, clientInfo);

        // Initial placement only; subsequent movement is resolved by vanilla player tick/travel().
        Vec3 ownerPos = owner.position();
        BlockPos base = BlockPos.containing(ownerPos);
        double safeY = findSafeY(level, base);
        companion.absMoveTo(ownerPos.x, safeY, ownerPos.z, owner.getYRot(), owner.getXRot());

        // Final collision guard: if still embedded, nudge straight up.
        if (!level.noCollision(companion)) {
            companion.absMoveTo(ownerPos.x, base.getY() + 2.0, ownerPos.z, owner.getYRot(), owner.getXRot());
        }

        companion.setOwner(owner.getUUID());
        companion.getBlackboard().followTarget = owner;

        // Profile first, so clients know the player before the body arrives.
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            sendPlayerInfo(viewer, List.<ServerPlayer>of(companion));
        }

        // Add only to the level/entity tracker, never to the global PlayerList.
        level.addNewPlayer(companion);
        CompanionManager.INSTANCE.register(companion);

        owner.sendSystemMessage(Component.literal("§aCompanion '" + profile.getName() + "' spawned."));
    }

    /**
     * Send all live companion profiles to a real player at Fabric's JOIN hook. This runs during
     * vanilla login, before the joining player is added to level entity tracking.
     */
    public static void syncPlayerInfo(ServerPlayer viewer) {
        if (viewer == null || viewer.connection == null) {
            return;
        }
        List<ServerPlayer> companions = new ArrayList<>();
        for (CompanionPlayer companion : CompanionManager.INSTANCE.all()) {
            if (isLive(companion)) {
                companions.add(companion);
            }
        }
        sendPlayerInfo(viewer, companions);
    }

    /**
     * Drive the fake listener and remove dead/disconnected companions. Called before the normal
     * AI pipeline at the end of each server tick, matching vanilla's level-then-connection order.
     */
    public static void serverTick(MinecraftServer server) {
        for (CompanionPlayer companion : List.copyOf(CompanionManager.INSTANCE.all())) {
            if (!isLive(companion)) {
                removeCompanion(server, companion);
                continue;
            }
            if (!CompanionNetwork.isAttached(companion)) {
                removeCompanion(server, companion);
                continue;
            }
            if (companion.isDying()) {
                // Death has its own 20-tick clock; do not run player/AI ticks while it is locked.
                companion.tickCompanionDeath();
                if (!isLive(companion)) {
                    removeCompanion(server, companion);
                }
                continue;
            }
            CompanionNetwork.tick(companion);
            if (!isLive(companion)) {
                removeCompanion(server, companion);
            }
        }
    }

    /** Remove all companions while the server worlds are still available. */
    public static void removeAll(MinecraftServer server) {
        for (CompanionPlayer companion : List.copyOf(CompanionManager.INSTANCE.all())) {
            removeCompanion(server, companion);
        }
        // Also clear stale entries if a caller removed an entity outside the normal tick path.
        CompanionManager.INSTANCE.clear();
    }

    private static boolean isLive(CompanionPlayer companion) {
        if (companion.isRemoved() || companion.hasDisconnected()) {
            return false;
        }
        // A dying player is temporarily retained for the explicit death/removal window.
        return companion.isDying()
                || (companion.getBlackboard().alive && companion.isAlive());
    }

    private static void removeCompanion(MinecraftServer server, CompanionPlayer companion) {
        companion.getBlackboard().alive = false;
        if (!companion.hasDisconnected()) {
            // Vanilla's listener removal path marks the player disconnected before unloading it.
            companion.disconnect();
        }
        ServerLevel level = companion.serverLevel();
        if (level != null && !companion.isRemoved()) {
            // DISCARDED intentionally runs the entity-manager removal callback. The vanilla
            // UNLOADED_WITH_PLAYER reason is non-destroying and is not a cleanup shortcut here.
            level.removePlayerImmediately(companion, Entity.RemovalReason.DISCARDED);
        }
        // Match vanilla's listener cleanup; the companion advancement object has no global entry.
        companion.getAdvancements().stopListening();

        ClientboundPlayerInfoRemovePacket packet = new ClientboundPlayerInfoRemovePacket(
                List.of(companion.getUUID()));
        for (ServerPlayer viewer : server.getPlayerList().getPlayers()) {
            if (viewer.connection != null) {
                viewer.connection.send(packet);
            }
        }
        CompanionManager.INSTANCE.unregister(companion);
    }

    private static void sendPlayerInfo(ServerPlayer viewer, List<ServerPlayer> companions) {
        if (viewer.connection != null && !companions.isEmpty()) {
            viewer.connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(companions));
        }
    }

    /** Scan upward for a 2-block-tall, collision-free spot to stand on. */
    private static double findSafeY(ServerLevel level, BlockPos base) {
        for (int dy = 0; dy <= 3; dy++) {
            AABB box = new AABB(base.getX(), base.getY() + dy, base.getZ(),
                    base.getX() + 1.0, base.getY() + dy + 2.0, base.getZ() + 1.0);
            if (level.noCollision(box)) {
                return base.getY() + dy;
            }
        }
        return base.getY();
    }

}
