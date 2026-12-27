package com.povrax.aicompanion.core;

/**
 * A single, narrowly-scoped companion behaviour. The conductor ({@link CompanionPlayer})
 * runs every module's {@link #tick} once per server tick, in {@link #priority()} order.
 *
 * <p>Modules MUST NOT call each other directly. They communicate only through the shared
 * {@link CompanionBlackboard} so collisions are prevented (e.g. when {@code busyWithCombat}
 * is set, the follow module pauses automatically).
 */
public interface CompanionModule {

    /**
     * Advance this module's behaviour for one server tick.
     *
     * @param blackboard shared, per-companion state (never call other modules directly)
     * @param self       the companion owning this pipeline (a {@link ServerPlayer} subclass)
     */
    void tick(CompanionBlackboard blackboard, CompanionPlayer self);

    /**
     * Lower numbers run first. Default 100 keeps an unspecified but late ordering.
     */
    default int priority() {
        return 100;
    }

    /**
     * Human-readable id, used in logs and debugging.
     */
    default String name() {
        return getClass().getSimpleName();
    }
}
