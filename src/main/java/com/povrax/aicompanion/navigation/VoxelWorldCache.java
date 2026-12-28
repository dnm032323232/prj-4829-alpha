package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Immutable, packed voxel snapshot used by asynchronous navigation searches.
 * Four voxels share one byte: 0 unknown, 1 open, 2 solid and 3 hazard.
 * Water is open; the existing water movement path remains separate.
 */
public final class VoxelWorldCache {
    public static final int UNKNOWN = 0;
    public static final int OPEN = 1;
    public static final int SOLID = 2;
    public static final int HAZARD = 3;
    private static final int MAX_VOXELS = 1_000_000;

    private final BlockPos origin;
    private final int sizeX;
    private final int sizeY;
    private final int sizeZ;
    private final int volume;
    private final byte[] packed;

    private VoxelWorldCache(BlockPos origin, int sizeX, int sizeY, int sizeZ) {
        long count = (long) sizeX * sizeY * sizeZ;
        if (sizeX <= 0 || sizeY <= 0 || sizeZ <= 0 || count > MAX_VOXELS) {
            throw new IllegalArgumentException("Invalid voxel cache dimensions");
        }
        this.origin = origin;
        this.sizeX = sizeX;
        this.sizeY = sizeY;
        this.sizeZ = sizeZ;
        this.volume = (int) count;
        this.packed = new byte[(volume + 3) / 4];
    }

    /** Build a snapshot from x-fastest, then y, then z ordered states (mainly for tests/tools). */
    public static VoxelWorldCache fromStates(BlockPos origin, int sizeX, int sizeY, int sizeZ,
                                             int... states) {
        VoxelWorldCache cache = new VoxelWorldCache(origin, sizeX, sizeY, sizeZ);
        if (states.length != cache.volume) {
            throw new IllegalArgumentException("Expected " + cache.volume + " voxel states");
        }
        for (int i = 0; i < states.length; i++) {
            cache.putIndex(i, states[i]);
        }
        return cache;
    }

    /** Capture on the server thread; the returned object contains no Level reference. */
    public static VoxelWorldCache capture(ServerLevel level, BlockPos center,
                                          int radiusX, int radiusY, int radiusZ) {
        BlockPos origin = new BlockPos(center.getX() - radiusX, center.getY() - radiusY,
                center.getZ() - radiusZ);
        VoxelWorldCache cache = new VoxelWorldCache(origin, radiusX * 2 + 1,
                radiusY * 2 + 1, radiusZ * 2 + 1);
        for (int x = origin.getX(); x <= origin.getX() + radiusX * 2; x++) {
            for (int y = origin.getY(); y <= origin.getY() + radiusY * 2; y++) {
                for (int z = origin.getZ(); z <= origin.getZ() + radiusZ * 2; z++) {
                    BlockPos pos = new BlockPos(x, y, z);
                    if (!level.isLoaded(pos)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(pos);
                    int value = HazardEvaluator.isHazard(state) ? HAZARD
                            : state.getCollisionShape(level, pos).isEmpty() ? OPEN : SOLID;
                    cache.put(pos, value);
                }
            }
        }
        return cache;
    }

    public boolean contains(BlockPos pos) {
        return index(pos) >= 0;
    }

    public int state(BlockPos pos) {
        int index = index(pos);
        if (index < 0) {
            return UNKNOWN;
        }
        int value = packed[index / 4] & 0xFF;
        return (value >>> ((index % 4) * 2)) & 3;
    }

    public boolean isKnown(BlockPos pos) {
        return state(pos) != UNKNOWN;
    }

    public boolean isOpen(BlockPos pos) {
        return state(pos) == OPEN;
    }

    public boolean isSolid(BlockPos pos) {
        return state(pos) == SOLID;
    }

    public boolean isHazard(BlockPos pos) {
        return state(pos) == HAZARD;
    }

    public BlockPos origin() {
        return origin;
    }

    public int volume() {
        return volume;
    }

    public int packedByteCount() {
        return packed.length;
    }

    private void put(BlockPos pos, int value) {
        int index = index(pos);
        if (index >= 0) {
            putIndex(index, value);
        }
    }

    private void putIndex(int index, int value) {
        if (value < UNKNOWN || value > HAZARD) {
            throw new IllegalArgumentException("Invalid voxel state: " + value);
        }
        int byteIndex = index / 4;
        int shift = (index % 4) * 2;
        int old = packed[byteIndex] & 0xFF;
        packed[byteIndex] = (byte) ((old & ~(3 << shift)) | (value << shift));
    }

    private int index(BlockPos pos) {
        long x = (long) pos.getX() - origin.getX();
        long y = (long) pos.getY() - origin.getY();
        long z = (long) pos.getZ() - origin.getZ();
        if (x < 0 || y < 0 || z < 0 || x >= sizeX || y >= sizeY || z >= sizeZ) {
            return -1;
        }
        return (int) (x + sizeX * (y + sizeY * z));
    }
}
