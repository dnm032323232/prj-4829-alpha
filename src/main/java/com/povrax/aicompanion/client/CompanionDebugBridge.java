package com.povrax.aicompanion.client;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Copies common debug events into client-only, immutable render snapshots. */
public final class CompanionDebugBridge {
    private static final int TRAIL_LIMIT = 64;
    private static final Map<UUID, Visual> VISUALS = new ConcurrentHashMap<>();
    private static final Map<UUID, List<Vec3>> PLAYER_TRAILS = new ConcurrentHashMap<>();
    private static boolean registered;

    private CompanionDebugBridge() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        CompanionDebugEvents.registerLogListener(CompanionDebugLog::add);
        CompanionDebugEvents.registerFrameListener(CompanionDebugBridge::accept);
        ClientTickEvents.END_CLIENT_TICK.register(CompanionDebugBridge::recordPlayerTrails);
        registered = true;
    }

    private static void accept(CompanionDebugEvents.Frame frame) {
        Visual previous = VISUALS.get(frame.id());
        List<Vec3> trail = appendTrail(previous == null ? null : previous.trail(), frame.position());
        VISUALS.put(frame.id(), new Visual(frame, trail));
    }

    private static void recordPlayerTrails(Minecraft minecraft) {
        if (minecraft.level == null) {
            PLAYER_TRAILS.clear();
            VISUALS.clear();
            return;
        }
        Set<UUID> activePlayers = new HashSet<>();
        for (Player player : minecraft.level.players()) {
            UUID id = player.getUUID();
            activePlayers.add(id);
            PLAYER_TRAILS.put(id, appendTrail(PLAYER_TRAILS.get(id), player.position()));
        }
        removeStaleVisuals(VISUALS, activePlayers);
    }

    static void removeStaleVisuals(Map<UUID, Visual> visuals, Set<UUID> activePlayers) {
        visuals.entrySet().removeIf(entry -> {
            Visual visual = entry.getValue();
            return !activePlayers.contains(entry.getKey()) || visual == null
                    || visual.frame().route().isEmpty();
        });
    }

    private static List<Vec3> appendTrail(List<Vec3> previous, Vec3 position) {
        List<Vec3> trail = previous == null ? new ArrayList<>() : new ArrayList<>(previous);
        trail.add(position);
        if (trail.size() > TRAIL_LIMIT) {
            trail.remove(0);
        }
        return List.copyOf(trail);
    }

    public static List<Visual> visuals() {
        return List.copyOf(VISUALS.values());
    }

    public static List<Vec3> playerTrail(UUID id) {
        List<Vec3> trail = PLAYER_TRAILS.get(id);
        return trail == null ? List.of() : List.copyOf(trail);
    }

    public record Visual(CompanionDebugEvents.Frame frame, List<Vec3> trail) {
        public Visual {
            trail = trail == null ? List.of() : List.copyOf(trail);
        }
    }
}
