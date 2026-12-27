package com.povrax.aicompanion.spawn;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.TickablePacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket;
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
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
            GameProfile profile = buildProfile(name);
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

        CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, clientInfo, false);
        DiscardConnection connection = new DiscardConnection();
        CompanionPacketListener listener = new CompanionPacketListener(server, connection, companion, cookie);
        companion.connection = listener;
        // Vanilla login attaches the server container listener/synchronizer here as well.
        companion.initInventoryMenu();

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
            if (!(companion.connection instanceof CompanionPacketListener listener)) {
                removeCompanion(server, companion);
                continue;
            }
            listener.tick();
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
        return companion.getBlackboard().alive
                && companion.isAlive()
                && !companion.isRemoved()
                && !companion.hasDisconnected();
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

    /** Random UUID profile (+ best-effort copied textures). Independent of any real player. */
    private static GameProfile buildProfile(String name) {
        GameProfile profile = new GameProfile(UUID.randomUUID(), name);
        GameProfile real = fetchRealProfile(name);
        if (real != null) {
            for (Property p : real.getProperties().get("textures")) {
                profile.getProperties().put("textures", p);
            }
        }
        return profile;
    }

    /** Async Mojang lookup (api.mojang.com + sessionserver). Returns null on any failure. */
    private static GameProfile fetchRealProfile(String name) {
        try {
            HttpClient client = HttpClient.newHttpClient();
            HttpRequest idReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + name))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> idResp = client.send(idReq, HttpResponse.BodyHandlers.ofString());
            if (idResp.statusCode() != 200) {
                return null;
            }
            JsonObject idObj = JsonParser.parseString(idResp.body()).getAsJsonObject();
            String dashed = dashUuid(idObj.get("id").getAsString());
            UUID uuid = UUID.fromString(dashed);

            HttpRequest profReq = HttpRequest.newBuilder()
                    .uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + dashed + "?unsigned=false"))
                    .timeout(Duration.ofSeconds(10)).GET().build();
            HttpResponse<String> profResp = client.send(profReq, HttpResponse.BodyHandlers.ofString());
            if (profResp.statusCode() != 200) {
                return new GameProfile(uuid, name);
            }
            JsonObject profObj = JsonParser.parseString(profResp.body()).getAsJsonObject();
            GameProfile gp = new GameProfile(uuid, name);
            if (profObj.has("properties")) {
                JsonArray props = profObj.getAsJsonArray("properties");
                for (int i = 0; i < props.size(); i++) {
                    JsonObject p = props.get(i).getAsJsonObject();
                    if ("textures".equals(p.get("name").getAsString())) {
                        gp.getProperties().put("textures",
                                new Property("textures", p.get("value").getAsString(), p.get("signature").getAsString()));
                    }
                }
            }
            return gp;
        } catch (Exception e) {
            return null;
        }
    }

    private static String dashUuid(String compact) {
        return compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-" + compact.substring(12, 16)
                + "-" + compact.substring(16, 20) + "-" + compact.substring(20, 32);
    }

    /**
     * A connection with no Netty channel. Every public network entry point used by the fake
     * listener is overridden; no channel field or Forge-only channel accessor is touched.
     */
    private static final class DiscardConnection extends Connection {
        private PacketListener listener;
        private boolean closed;

        private DiscardConnection() {
            super(PacketFlow.SERVERBOUND);
        }

        private void setListener(PacketListener listener) {
            this.listener = listener;
        }

        @Override
        public PacketListener getPacketListener() {
            return listener;
        }

        @Override
        public boolean isConnected() {
            return !closed;
        }

        @Override
        public boolean isConnecting() {
            return false;
        }

        @Override
        public boolean isMemoryConnection() {
            return true;
        }

        @Override
        public void send(Packet<?> packet) {
            // Discard packets addressed to the companion, not to real viewers.
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener) {
            // Discard without leaving work queued on a nonexistent channel.
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
            // Discard without leaving work queued on a nonexistent channel.
        }

        @Override
        public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocol, T listener) {
            this.listener = listener;
        }

        @Override
        public void setupOutboundProtocol(ProtocolInfo<?> protocol) {
            // No pipeline is installed for a no-socket connection.
        }

        @Override
        public void setListenerForServerboundHandshake(PacketListener listener) {
            this.listener = listener;
        }

        @Override
        public void setReadOnly() {
            // There is no channel to make read-only.
        }

        @Override
        public void flushChannel() {
            // There is no channel to flush.
        }

        @Override
        public void tick() {
            if (!closed && listener instanceof TickablePacketListener tickable) {
                tickable.tick();
            }
        }

        @Override
        public void handleDisconnection() {
            closed = true;
            if (listener instanceof CompanionPacketListener companionListener) {
                companionListener.requestRemoval();
            }
        }

        @Override
        public void disconnect(Component reason) {
            handleDisconnection();
        }

        @Override
        public void disconnect(DisconnectionDetails details) {
            handleDisconnection();
        }
    }

    /** A listener that discards its own packets and supplies the missing player tick. */
    private static final class CompanionPacketListener extends ServerGamePacketListenerImpl {
        private final CompanionPlayer companion;

        private CompanionPacketListener(MinecraftServer server, DiscardConnection connection,
                                        CompanionPlayer companion, CommonListenerCookie cookie) {
            super(server, connection, companion, cookie);
            this.companion = companion;
            connection.setListener(this);
        }

        @Override
        public void tick() {
            if (companion.getBlackboard().alive && companion.isAlive()
                    && !companion.isRemoved() && !companion.hasDisconnected()) {
                companion.doTick();
                discardPendingChunks();
            }
        }

        private void discardPendingChunks() {
            // MinecraftServer drains chunk senders only for global PlayerList players. A
            // companion is intentionally absent from that list, so discard its pending view
            // entries instead of simulating client batches/acknowledgements.
            if (companion.getChunkTrackingView() != null) {
                companion.getChunkTrackingView().forEach(pos ->
                        this.chunkSender.dropChunk(companion, pos));
            }
        }

        @Override
        public void send(Packet<?> packet) {
            // The companion has no client to receive these packets.
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener) {
            // Do not queue packets or invoke network callbacks for a nonexistent client.
        }

        @Override
        public void disconnect(Component reason) {
            requestRemoval();
        }

        @Override
        public void disconnect(DisconnectionDetails details) {
            requestRemoval();
        }

        @Override
        public void onDisconnect(DisconnectionDetails details) {
            // Do not run ServerGamePacketListenerImpl's real-player PlayerList removal path.
            requestRemoval();
        }

        private void requestRemoval() {
            companion.getBlackboard().alive = false;
        }
    }
}
