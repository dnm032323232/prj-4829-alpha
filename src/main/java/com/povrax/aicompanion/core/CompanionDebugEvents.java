package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Loader-neutral debug events. The common/navigation code never imports client classes;
 * the client registers consumers and copies the immutable values into its own snapshots.
 */
public final class CompanionDebugEvents {
    private static final List<Consumer<String>> LOG_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<Consumer<Frame>> FRAME_LISTENERS = new CopyOnWriteArrayList<>();
    private static final List<BooleanSupplier> SYSTEM_LOG_STATES = new CopyOnWriteArrayList<>();
    private static final Map<String, String> TRANSITIONS = new ConcurrentHashMap<>();
    private static final StackWalker STACK_WALKER = StackWalker.getInstance();
    private static volatile LongSupplier TICK_SUPPLIER = () -> 0L;
    public static volatile boolean systemLogEnabled = false;

    private CompanionDebugEvents() {
    }

    public static void registerLogListener(Consumer<String> listener) {
        if (listener != null) {
            LOG_LISTENERS.add(listener);
        }
    }

    public static void unregisterLogListener(Consumer<String> listener) {
        LOG_LISTENERS.remove(listener);
    }

    public static void registerFrameListener(Consumer<Frame> listener) {
        if (listener != null) {
            FRAME_LISTENERS.add(listener);
        }
    }

    public static void registerSystemLogState(BooleanSupplier state) {
        if (state != null) {
            SYSTEM_LOG_STATES.add(state);
        }
    }

    public static boolean isSystemLogEnabled() {
        if (systemLogEnabled) {
            return true;
        }
        for (BooleanSupplier state : SYSTEM_LOG_STATES) {
            if (state.getAsBoolean()) {
                return true;
            }
        }
        return false;
    }

    /** Install a server-owned clock without introducing a loader dependency here. */
    public static void setTickSupplier(LongSupplier supplier) {
        TICK_SUPPLIER = supplier == null ? () -> 0L : supplier;
    }

    public static long currentTick() {
        try {
            return TICK_SUPPLIER.getAsLong();
        } catch (RuntimeException ignored) {
            return 0L;
        }
    }

    public static void log(String source, String message) {
        String line = "[" + source + "] " + message;
        for (Consumer<String> listener : LOG_LISTENERS) {
            listener.accept(line);
        }
    }

    /** Resolve the first application frame, excluding the tracing infrastructure itself. */
    public static String traceCallSite() {
        return STACK_WALKER.walk(frames -> frames
                .filter(frame -> !isInfrastructure(frame.getClassName()))
                .findFirst()
                .map(frame -> "[" + frame.getClassName() + "#" + frame.getMethodName() + "]")
                .orElse("[unknown#unknown]"));
    }

    private static boolean isInfrastructure(String className) {
        return className.equals(CompanionDebugEvents.class.getName())
                || className.equals("com.povrax.aicompanion.core.CompanionSystemLog");
    }

    private static String prefix(String site) {
        return "[T=" + currentTick() + "] " + site + " ";
    }

    private static String prefixAt(String classPath, String method) {
        return prefix("[" + classPath + "#" + method + "]");
    }

    private static void emitSystem(String line) {
        for (Consumer<String> listener : LOG_LISTENERS) {
            try {
                listener.accept(line);
            } catch (RuntimeException ignored) {
                // Telemetry must not replace the module result or its original exception.
            }
        }
    }

    public static void trace(String decision, String details) {
        if (isSystemLogEnabled()) {
            emitSystem(prefix(traceCallSite()) + decision + " | " + details);
        }
    }

    public static void traceAt(String classPath, String method, String decision, String details) {
        if (isSystemLogEnabled()) {
            emitSystem(prefixAt(classPath, method) + decision + " | " + details);
        }
    }

    /** Emit an already formatted event, used for the blackboard's exact diff records. */
    public static void traceMessageAt(String classPath, String method, String message) {
        if (isSystemLogEnabled()) {
            emitSystem(prefixAt(classPath, method) + message);
        }
    }

    public static void traceException(String decision, Throwable error) {
        if (isSystemLogEnabled() && error != null) {
            traceExceptionAtSite(traceCallSite(), decision, error);
        }
    }

    public static void traceExceptionAt(String classPath, String method, String decision, Throwable error) {
        if (isSystemLogEnabled() && error != null) {
            traceExceptionAtSite("[" + classPath + "#" + method + "]", decision, error);
        }
    }

    private static void traceExceptionAtSite(String site, String decision, Throwable error) {
        List<String> lines = exceptionLines(error);
        if (lines.isEmpty()) {
            return;
        }
        emitSystem(prefix(site) + decision + " | " + lines.get(0));
        for (int i = 1; i < lines.size(); i++) {
            emitSystem(prefix(site) + lines.get(i));
        }
    }

    /** Keep the complete throwable chain, including every cause and stack frame. */
    public static List<String> exceptionLines(Throwable error) {
        if (error == null) {
            return List.of();
        }
        StringWriter buffer = new StringWriter();
        PrintWriter writer = new PrintWriter(buffer);
        error.printStackTrace(writer);
        writer.flush();
        return List.of(buffer.toString().split("\\R"));
    }

    public static void heartbeat(String decision, String details) {
        if (isSystemLogEnabled() && currentTick() % 5 == 0) {
            trace("HEARTBEAT", decision + " | " + details);
        }
    }

    public static void transition(String key, String branch, String details) {
        if (!isSystemLogEnabled()) {
            return;
        }
        String previous = TRANSITIONS.put(key, branch);
        if (!branch.equals(previous)) {
            trace("TRANSITION", key + "=" + branch + " | " + details);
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
