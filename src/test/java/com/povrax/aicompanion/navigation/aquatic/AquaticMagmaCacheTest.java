package com.povrax.aicompanion.navigation.aquatic;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AquaticMagmaCacheTest {
    @Test
    public void cacheUsesFifteenTickWindowAndInvalidatesExpiredEntries() {
        BlockPos eye = new BlockPos(0, 64, 0), magma = eye.east();
        FakeAccess access = new FakeAccess(eye, eye.above(), eye.above(2));
        access.addMagma(magma);
        UUID companion = UUID.randomUUID();
        AquaticMagmaCache cache = new AquaticMagmaCache();
        assertEquals(magma, cache.find(companion, null, 100, access, eye.getCenter()));
        access.states.remove(magma);
        assertEquals(magma, cache.find(companion, null, 114, access, eye.getCenter()));
        assertNull(cache.find(companion, null, 115, access, eye.getCenter()));
        assertTrue(AquaticMagmaCache.fresh(100, 114));
        assertFalse(AquaticMagmaCache.fresh(100, 115));
        assertFalse(AquaticMagmaCache.fresh(115, 114));
    }

    @Test
    public void cacheSeparatesCompanionsAndSupportsTargetInvalidation() {
        BlockPos eye = new BlockPos(0, 64, 0), firstMagma = eye.east(), secondMagma = eye.west();
        FakeAccess first = new FakeAccess(eye, eye.above(), eye.above(2));
        FakeAccess second = new FakeAccess(eye, eye.above(), eye.above(2));
        first.addMagma(firstMagma); second.addMagma(secondMagma);
        UUID one = UUID.randomUUID(), two = UUID.randomUUID();
        AquaticMagmaCache cache = new AquaticMagmaCache();
        assertEquals(firstMagma, cache.find(one, null, 0, first, eye.getCenter()));
        assertEquals(secondMagma, cache.find(two, null, 0, second, eye.getCenter()));
        cache.invalidate(one); first.states.remove(firstMagma);
        assertNull(cache.find(one, null, 1, first, eye.getCenter()));
        assertEquals(secondMagma, cache.find(two, null, 1, second, eye.getCenter()));
    }

    private static final class FakeAccess implements AquaticContext.Access {
        private final Set<BlockPos> water = new HashSet<>(), clear = new HashSet<>(), fitted = new HashSet<>();
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private FakeAccess(BlockPos... nodes) { for (BlockPos pos : nodes) addWater(pos); }
        private void addWater(BlockPos pos) { water.add(pos); clear.add(pos); fitted.add(pos); }
        private void addMagma(BlockPos pos) {
            states.put(pos, Blocks.MAGMA_BLOCK.defaultBlockState());
            water.remove(pos); clear.remove(pos); fitted.remove(pos);
            addWater(pos.above()); addWater(pos.above(2));
        }
        @Override public BlockState stateAt(BlockPos pos) { return states.get(pos); }
        @Override public boolean waterAt(BlockPos pos) { return water.contains(pos); }
        @Override public boolean clearAt(BlockPos pos) { return clear.contains(pos); }
        @Override public boolean fitsSwimBox(BlockPos pos) { return fitted.contains(pos); }
    }
}
