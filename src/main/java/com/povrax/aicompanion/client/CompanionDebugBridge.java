package com.povrax.aicompanion.client;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Copies common debug events into client-only, immutable render snapshots. */
public final class CompanionDebugBridge {
    private static final int TRAIL_LIMIT = 64;
    private static final Map<UUID, Visual> VISUALS = new ConcurrentHashMap<>();
    private static boolean registered;

    private CompanionDebugBridge() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }
        CompanionDebugEvents.registerLogListener(CompanionDebugLog::add);
        CompanionDebugEvents.registerFrameListener(CompanionDebugBridge::accept);
        registered = true;
    }

    private static void accept(CompanionDebugEvents.Frame frame) {
        Visual previous = VISUALS.get(frame.id());
        List<Vec3> trail = previous == null ? new ArrayList<>() : new ArrayList<>(previous.trail());
        if (previous == null || previous.frame().position().distanceToSqr(frame.position()) > 0.0001) {
            trail.add(frame.position());
            if (trail.size() > TRAIL_LIMIT) {
                trail.remove(0);
            }
        }
        VISUALS.put(frame.id(), new Visual(frame, List.copyOf(trail)));
    }

    public static List<Visual> visuals() {
        return List.copyOf(VISUALS.values());
    }

    public record Visual(CompanionDebugEvents.Frame frame, List<Vec3> trail) {
    }
}
