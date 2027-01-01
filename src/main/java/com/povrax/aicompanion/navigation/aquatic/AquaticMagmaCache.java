package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-companion, per-dimension magma lookup cache with a bounded entry count. */
public final class AquaticMagmaCache {
    public static final int CACHE_TICKS = 15, MAX_ENTRIES = 32;
    private final Map<UUID, Entry> entries = new HashMap<>();

    public BlockPos find(UUID companion, ServerLevel level, long tick, AquaticContext.Access access, Vec3 eye) {
        Entry entry = entries.get(companion);
        if (entry != null && entry.level() == level && fresh(entry.tick(), tick)) return entry.magma();
        BlockPos result = AquaticAStarPathfinder.findMagmaOxygen(access, eye);
        if (entries.size() >= MAX_ENTRIES) entries.clear();
        entries.put(companion, new Entry(level, tick, result));
        return result;
    }
    public void invalidate(UUID companion) { entries.remove(companion); }
    public void clear() { entries.clear(); }
    public static boolean fresh(long cachedTick, long tick) {
        return tick >= cachedTick && tick - cachedTick < CACHE_TICKS;
    }
    private record Entry(ServerLevel level, long tick, BlockPos magma) {}
}
