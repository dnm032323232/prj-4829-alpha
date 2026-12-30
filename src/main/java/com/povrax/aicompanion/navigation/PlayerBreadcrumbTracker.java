package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Bounded, ordered trail of supported player positions used for interim follow goals. */
public final class PlayerBreadcrumbTracker {
    public static final int MAX_BREADCRUMBS = 128;
    public static final double RECORD_DISTANCE = 1.5;
    public static final double PRUNE_DISTANCE = 1.5;
    public static final double VERTICAL_TRIGGER = 3.0;
    private final BlockPos[] ring = new BlockPos[MAX_BREADCRUMBS];
    private int start;
    private int size;
    private ServerPlayer trackedPlayer;
    private ServerLevel trackedLevel;
    private Vec3 lastPosition;

    /** Records supported movement and removes crumbs already reached by the companion. */
    public void update(CompanionPlayer self, ServerPlayer player) {
        ServerLevel level = self.serverLevel();
        if (player == null || player.serverLevel() != level) {
            clear();
            return;
        }
        if (trackedPlayer != player || trackedLevel != level) {
            clear();
            trackedPlayer = player;
            trackedLevel = level;
            lastPosition = player.position();
            if (supported(level, player.blockPosition())) record(player.blockPosition());
            prune(self.position());
            return;
        }
        prune(self.position());
        if (!hasMovedFarEnough(lastPosition, player.position())) return;
        if (!supported(level, player.blockPosition())) return;
        lastPosition = player.position();
        record(player.blockPosition());
        prune(self.position());
    }

    /** Appends one immutable position, overwriting the oldest entry when the ring is full. */
    public void record(BlockPos pos) {
        if (pos == null) return;
        BlockPos immutable = pos.immutable();
        if (size > 0 && ring[(start + size - 1) % ring.length].equals(immutable)) return;
        if (size == ring.length) {
            ring[start] = immutable;
            start = (start + 1) % ring.length;
            return;
        }
        ring[(start + size) % ring.length] = immutable;
        size++;
    }

    /** Removes crumbs within 1.5 blocks of the companion without changing trail order. */
    public void prune(Vec3 companionPosition) {
        if (size == 0) return;
        List<BlockPos> kept = new ArrayList<>(size);
        for (int index = 0; index < size; index++) {
            BlockPos pos = ring[(start + index) % ring.length];
            if (companionPosition.distanceToSqr(pos.getBottomCenter()) > PRUNE_DISTANCE * PRUNE_DISTANCE) {
                kept.add(pos);
            }
        }
        start = 0;
        size = 0;
        for (BlockPos pos : kept) record(pos);
    }

    /** Oldest-to-newest immutable snapshot; useful for route ordering and diagnostics. */
    public List<BlockPos> snapshot() {
        List<BlockPos> result = new ArrayList<>(size);
        for (int index = 0; index < size; index++) result.add(ring[(start + index) % ring.length]);
        return List.copyOf(result);
    }

    /** Furthest-first candidates inside the supplied horizon, excluding reached crumbs. */
    public List<BlockPos> candidates(Vec3 companionPosition, double horizon) {
        if (horizon < 0.0) return List.of();
        List<BlockPos> result = new ArrayList<>();
        double limit = horizon * horizon;
        for (BlockPos pos : snapshot()) {
            if (companionPosition.distanceToSqr(pos.getBottomCenter()) <= limit) result.add(pos);
        }
        result.sort((left, right) -> Double.compare(
                companionPosition.distanceToSqr(right.getBottomCenter()),
                companionPosition.distanceToSqr(left.getBottomCenter())));
        return List.copyOf(result);
    }

    public int size() {
        return size;
    }

    public void clear() {
        start = 0;
        size = 0;
        trackedPlayer = null;
        trackedLevel = null;
        lastPosition = null;
    }

    public static boolean shouldUseBreadcrumbGoal(double playerY, double companionY,
                                                   boolean directReachable) {
        return playerY >= companionY + VERTICAL_TRIGGER || !directReachable;
    }

    public static boolean hasMovedFarEnough(Vec3 previous, Vec3 current) {
        return previous != null && previous.distanceTo(current) >= RECORD_DISTANCE;
    }

    public static boolean supported(boolean solidBelow, boolean waterFeet,
                                    boolean waterBelow, boolean waterAbove) {
        return solidBelow || (waterFeet || waterBelow) && !waterAbove;
    }

    private static boolean supported(ServerLevel level, BlockPos feet) {
        return supported(solid(level, feet.below()), water(level, feet),
                water(level, feet.below()), water(level, feet.above()));
    }

    private static boolean solid(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static boolean water(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getFluidState(pos).is(FluidTags.WATER);
    }
}
