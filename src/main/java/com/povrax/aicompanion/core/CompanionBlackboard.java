package com.povrax.aicompanion.core;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Per-companion shared state. Every {@link CompanionModule} reads and writes this board
 * instead of calling sibling modules, which prevents behaviour collisions.
 *
 * <p>One instance is owned by each {@link CompanionPlayer}.
 */
public final class CompanionBlackboard {

    public static final int KNOCKBACK_DURATION = 8;
    private static final long TRACE_INTERVAL_TICKS = 5;
    private final Map<String, Long> traceTicks = new HashMap<>();

    /** Attitude toward hostile mobs. */
    public enum State { PASSIVE, NEUTRAL, AGGRESSIVE }

    // ---- Movement / follow ----
    /** The real player (or null) this companion is following. */
    public ServerPlayer followTarget = null;
    /** Minimum distance kept to the target — closer than this is forbidden (no overlap). */
    public double followDistance = 3.0;
    /** Detection and follow range. */
    public double followRange = 32.0;
    /** Last seen target position, used by the breadcrumb / raycast follow shortcut. */
    public Vec3 lastKnownTargetPos = null;
    /** AI-requested swimming state preserved across vanilla entity-tick updates. */
    public boolean aiSwimming = false;
    /** Underwater standing target pose must override vanilla automatic swimming. */
    public boolean aiStandingUnderwater = false;
    /** Keeps the swimming pose while crossing a dry one-block-high route tunnel. */
    public boolean aiTunnelSwimming = false;
    /** Surface follow pose selected by the 3.8/5.5 block distance hysteresis. */
    public boolean aiSurfaceSwimming = false;
    /** Remaining ticks during which the selected surface pose must not change. */
    public int aiSurfacePoseLockTicks = 0;
    /** Whether the surface pose state has been initialized for this water session. */
    public boolean aiSurfacePoseInitialized = false;
    /** Whether a dry grounded exit target has selected the standing shore-exit state. */
    public boolean aiShoreExitActive = false;
    /** Low-air or Water Breathing surfacing suspends target following. */
    public boolean airSurfacing = false;
    /** Distinguishes Water Breathing interruption from low-air recovery hysteresis. */
    public boolean waterBreathingSurfacing = false;
    /** Limits only the active upward ascent/deep-dive/vertical-sprint travel path. */
    public boolean aiControlledAscent = false;
    /** Direction of the active ascent input, used for current-voxel horizontal centering. */
    public Vec3 aiAscentDirection = Vec3.ZERO;
    /** Next open water node used for ceiling slide-out steering. */
    public BlockPos aiAscentTarget = null;

    // ---- Knockback physics ----
    /** Delta vector captured when vanilla knockback was applied; never reapplied every tick. */
    public Vec3 knockbackVelocity = Vec3.ZERO;
    /** Remaining ticks during which AI movement input must yield to vanilla physics. */
    public int knockbackTicks = 0;
    /** Shared air-controller ownership: only this controller may write yaw and air braking. */
    public boolean airLocked = false;
    public float airLockedYaw = 0.0F;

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

    public void recordKnockback(Vec3 velocity) {
        knockbackVelocity = velocity == null ? Vec3.ZERO : velocity;
        knockbackTicks = KNOCKBACK_DURATION;
    }

    public void tickKnockback() {
        if (knockbackTicks <= 0) {
            return;
        }
        knockbackTicks--;
        if (knockbackTicks == 0) {
            knockbackVelocity = Vec3.ZERO;
        }
    }

    public boolean isKnockbackActive() {
        return knockbackTicks > 0;
    }

    public boolean isFollowing() {
        return followTarget != null && !sitting && !busyWithCombat && alive;
    }

    /** Allows one diagnostic per channel and companion every five server ticks. */
    public boolean shouldLogTrace(String channel, long serverTick) {
        Long previous = traceTicks.get(channel);
        if (previous != null && serverTick >= previous && serverTick - previous < TRACE_INTERVAL_TICKS) {
            return false;
        }
        traceTicks.put(channel, serverTick);
        return true;
    }

    /** Restore sensible defaults (used on (re)spawn). */
    public void reset() {
        followTarget = null;
        lastKnownTargetPos = null;
        aiSwimming = false;
        aiStandingUnderwater = false;
        aiTunnelSwimming = false;
        aiSurfaceSwimming = false;
        aiSurfacePoseLockTicks = 0;
        aiSurfacePoseInitialized = false;
        aiShoreExitActive = false;
        airSurfacing = false;
        waterBreathingSurfacing = false;
        aiControlledAscent = false;
        aiAscentDirection = Vec3.ZERO;
        aiAscentTarget = null;
        knockbackVelocity = Vec3.ZERO;
        knockbackTicks = 0;
        traceTicks.clear();
        airLocked = false;
        airLockedYaw = 0.0F;
        state = State.PASSIVE;
        playerState = State.PASSIVE;
        sitting = false;
        busyWithCombat = false;
        alive = true;
    }
}
