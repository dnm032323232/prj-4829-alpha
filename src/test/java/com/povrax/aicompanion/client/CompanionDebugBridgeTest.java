package com.povrax.aicompanion.client;

import com.povrax.aicompanion.core.CompanionDebugEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.assertEquals;

public class CompanionDebugBridgeTest {
    @Test
    public void cleanupRemovesMissingPlayersAndEmptyRoutes() {
        UUID active = UUID.randomUUID();
        UUID missing = UUID.randomUUID();
        UUID emptyRoute = UUID.randomUUID();
        Map<UUID, CompanionDebugBridge.Visual> visuals = new HashMap<>();
        visuals.put(active, visual(active, List.of(BlockPos.ZERO)));
        visuals.put(missing, visual(missing, List.of(BlockPos.ZERO)));
        visuals.put(emptyRoute, visual(emptyRoute, List.of()));

        CompanionDebugBridge.removeStaleVisuals(visuals, Set.of(active, emptyRoute));

        assertEquals(Set.of(active), visuals.keySet());
    }

    private static CompanionDebugBridge.Visual visual(UUID id, List<BlockPos> route) {
        CompanionDebugEvents.Frame frame = new CompanionDebugEvents.Frame(id, "test", Vec3.ZERO, null,
                Vec3.ZERO, route, Vec3.ZERO, Vec3.ZERO);
        return new CompanionDebugBridge.Visual(frame, List.of());
    }
}
