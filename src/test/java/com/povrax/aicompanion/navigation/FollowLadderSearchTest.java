package com.povrax.aicompanion.navigation;

import net.minecraft.core.BlockPos;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FollowLadderSearchTest {
    @Test
    public void failedLadderIsIgnoredForExactlySixtyTicks() {
        FollowLadderSearch search = new FollowLadderSearch();
        BlockPos ladder = new BlockPos(1, 64, 1);
        BlockPos other = new BlockPos(2, 64, 1);
        search.ignore(ladder, 100);
        assertTrue(search.isIgnored(ladder, 159));
        assertFalse(search.isIgnored(other, 159));
        assertFalse(search.isIgnored(ladder, 160));
        search.ignore(ladder, 200);
        assertTrue(search.isIgnored(ladder, 259));
        assertFalse(search.isIgnored(ladder, 260));
    }

    @Test
    public void backwardsTickDoesNotClearCooldown() {
        FollowLadderSearch search = new FollowLadderSearch();
        BlockPos ladder = new BlockPos(1, 64, 1);
        search.ignore(ladder, 100);
        assertTrue(search.isIgnored(ladder, 99));
        assertTrue(search.isIgnored(ladder, 100));
    }
}
