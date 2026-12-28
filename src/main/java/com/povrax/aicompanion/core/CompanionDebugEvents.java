package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * Loader-neutral debug events. The common/navigation code never imports client classes;
 * the client registers consumers and copies the immutable values into its own snapshots.
 */
public final class CompanionDebugEvents {
    private static final List<Consumer<String>> LOG_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<Frame>> FRAME_LISTENERS = new CopyOnWriteArrayList<>();

    private CompanionDebugEvents() {
    }

    public static void registerLogListener(Consumer<String> listener) {
        if (listener != null) {
            LOG_LISTENERS.add(listener);
        }
    }

    public static void registerFrameListener(Consumer<Frame> listener) {
        if (listener != null) {
            FRAME_LISTENERS.add(listener);
        }
    }

    public static void log(String source, String message) {
        String line = "[" + source + "] " + message;
        for (Consumer<String> listener : LOG_LISTENERS) {
            listener.accept(line);
        }
    }

    public static void emitFrame(Frame frame) {
        if (frame == null) {
            return;
        }
        for (Consumer<Frame> listener : FRAME_LISTENERS) {
            listener.accept(frame);
        }
    }

    /** A server-thread value object; no Entity, Level, Screen, or client object is retained. */
    public record Frame(UUID id, String name, Vec3 position, AABB hitbox, Vec3 target,
                        List<BlockPos> route, Vec3 viewStart, Vec3 viewEnd) {
        public Frame {
            route = route == null ? List.of() : List.copyOf(route);
            target = target == null ? position : target;
            viewStart = viewStart == null ? position : viewStart;
            viewEnd = viewEnd == null ? viewStart : viewEnd;
        }
    }
}
