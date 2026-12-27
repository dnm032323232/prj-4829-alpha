package com.povrax.aicompanion.core;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Per-companion shared state. Every {@link CompanionModule} reads and writes this board
 * instead of calling sibling modules, which prevents behaviour collisions.
 *
 * <p>One instance is owned by each {@link CompanionPlayer}.
 */
public final class CompanionBlackboard {

    /** Attitude toward hostile mobs. */
    public enum State { PASSIVE, NEUTRAL, AGGRESSIVE }

    // ---- Movement / follow ----
    /** The real player (or null) this companion is following. */
    public ServerPlayer followTarget = null;
    /** Minimum distance kept to the target — closer than this is forbidden (no overlap). */
    public double followDistance = 1.8;
    /** Detection and follow range. */
    public double followRange = 32.0;
    /** Last seen target position, used by the breadcrumb / raycast follow shortcut. */
    public Vec3 lastKnownTargetPos = null;

    // ---- Behaviour ----
    /** Attitude toward mobs. */
    public State state = State.PASSIVE;
    /** Attitude toward real players (kept separate from {@link #state}). */
    public State playerState = State.PASSIVE;
    /** When true the companion sits and the follow module pauses. */
    public boolean sitting = false;
    /** When true a combat module is engaged; follow must yield. */
    public boolean busyWithCombat = false;

    // ---- Lifecycle ----
    /** AI pipeline stops the instant this becomes false (death / removal). */
    public boolean alive = true;

    public boolean isFollowing() {
        return followTarget != null && !sitting && !busyWithCombat && alive;
    }

    /** Restore sensible defaults (used on (re)spawn). */
    public void reset() {
        followTarget = null;
        lastKnownTargetPos = null;
        state = State.PASSIVE;
        playerState = State.PASSIVE;
        sitting = false;
        busyWithCombat = false;
        alive = true;
    }
}
