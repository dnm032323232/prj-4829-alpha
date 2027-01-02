package com.povrax.aicompanion.combat;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class CombatHitboxAimTest {
    @Test
    public void swimmingHitboxIsASixTenthsCube() {
        AABB box = CombatHitboxAim.swimmingHitbox(new Vec3(2.0, 64.0, 3.0));
        assertEquals(0.6, box.maxX - box.minX, 0.000001);
        assertEquals(0.6, box.maxY - box.minY, 0.000001);
        assertEquals(0.6, box.maxZ - box.minZ, 0.000001);
        assertEquals(64.0, box.minY, 0.000001);
    }

    @Test
    public void rayIntersectionUsesTheClosestAabbEntryPoint() {
        AABB box = new AABB(1.0, 0.0, 1.0, 2.0, 2.0, 2.0);
        Vec3 hit = CombatHitboxAim.rayBox(new Vec3(0.0, 1.0, 1.5), new Vec3(3.0, 1.0, 1.5), box);
        assertEquals(1.0, hit.x, 0.000001);
        assertEquals(1.0, hit.y, 0.000001);
        assertNull(CombatHitboxAim.rayBox(new Vec3(0.0, 3.0, 1.5), new Vec3(3.0, 3.0, 1.5), box));
    }

    @Test
    public void blockedLowerBodySelectsExposedUpperBody() {
        AABB box = new AABB(1.0, 0.0, 1.0, 2.0, 2.0, 2.0);
        Vec3 eye = new Vec3(0.0, 0.25, 1.5);
        Vec3 selected = CombatHitboxAim.selectAimPoint(eye, box, point -> point.y >= 1.0);
        assertTrue(selected.y >= 1.0);
    }
}
