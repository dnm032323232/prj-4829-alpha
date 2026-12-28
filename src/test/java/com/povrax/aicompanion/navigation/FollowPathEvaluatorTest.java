package com.povrax.aicompanion.navigation;

import net.minecraft.world.level.pathfinder.PathType;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class FollowPathEvaluatorTest {
    @Test
    public void closedTrapdoorsRequireFallbackAndExcludeIron() {
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedTrapdoorType(false, false));
        assertEquals(PathType.BLOCKED, FollowPathEvaluator.closedTrapdoorType(true, true));
        assertEquals(PathType.WALKABLE_DOOR, FollowPathEvaluator.closedTrapdoorType(true, false));
    }
}
