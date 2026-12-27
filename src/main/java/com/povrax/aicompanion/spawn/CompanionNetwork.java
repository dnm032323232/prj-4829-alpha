package com.povrax.aicompanion.spawn;

import com.mojang.authlib.GameProfile;
import com.povrax.aicompanion.core.CompanionPlayer;

import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.TickablePacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Owns the private no-socket connection and packet-discarding listener for one companion. */
final class CompanionNetwork {

    private CompanionNetwork() {
    }

    static void attach(MinecraftServer server, CompanionPlayer companion,
                       GameProfile profile, ClientInformation clientInfo) {
        CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, clientInfo, false);
        DiscardConnection connection = new DiscardConnection();
        CompanionPacketListener listener = new CompanionPacketListener(server, connection, companion, cookie);
        companion.connection = listener;
        // Vanilla login attaches the server container listener/synchronizer here as well.
        companion.initInventoryMenu();
    }

    static boolean isAttached(CompanionPlayer companion) {
        return companion.connection instanceof CompanionPacketListener;
    }

    static void tick(CompanionPlayer companion) {
        if (companion.connection instanceof CompanionPacketListener listener) {
            listener.tick();
        }
    }

    /** A connection with no Netty channel; packets addressed to the companion are discarded. */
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
            // No client channel exists.
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener) {
            // Do not leave work queued on a nonexistent channel.
        }

        @Override
        public void send(Packet<?> packet, PacketSendListener listener, boolean flush) {
            // Do not leave work queued on a nonexistent channel.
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

    /** Discards its own packets and supplies the player tick a real connection would drive. */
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
            if (!companion.isDying() && companion.getBlackboard().alive && companion.isAlive()
                    && !companion.isRemoved() && !companion.hasDisconnected()) {
                companion.doTick();
                discardPendingChunks();
            }
        }

        private void discardPendingChunks() {
            // The server drains chunk senders only for global PlayerList players.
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
            // Do not run the real-player PlayerList removal path.
            requestRemoval();
        }

        private void requestRemoval() {
            companion.getBlackboard().alive = false;
        }
    }
}
