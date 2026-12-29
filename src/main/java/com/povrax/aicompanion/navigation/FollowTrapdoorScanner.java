package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Finds closed wooden trapdoors in the companion's own three-block column. */
final class FollowTrapdoorScanner {
    static final double RANGE = FollowTrapdoorPolicy.RANGE;

    private FollowTrapdoorScanner() {
    }

    static BlockPos find(CompanionPlayer self) {
        ServerLevel level = self.serverLevel();
        for (BlockPos candidate : candidates(self.blockPosition())) {
            if (!level.isLoaded(candidate)) continue;
            BlockState state = level.getBlockState(candidate);
            if (!isClosedWoodenTrapdoor(state) || !inRange(self.position(), candidate)
                    || headCollides(self.getBoundingBox(), self.getEyeY(), candidate)
                    || !FollowTrapdoorPolicy.canInteract(self.position(), self.getBoundingBox(), candidate, state)
                    || !FollowBarrierClearance.hasRearClearance(self, level, candidate)) continue;
            return candidate;
        }
        return null;
    }

    static List<BlockPos> candidates(BlockPos feet) {
        return List.of(feet, feet.above(), feet.above(2));
    }

    static boolean isClosedWoodenTrapdoor(BlockState state) {
        return FollowTrapdoorPolicy.isClosedWooden(state);
    }

    static boolean inRange(Vec3 playerPos, BlockPos pos) {
        return FollowTrapdoorPolicy.inRange(playerPos, pos);
    }

    /** Only the eye-to-top portion of the player box is treated as the head. */
    static boolean headCollides(AABB playerBox, double eyeY, BlockPos pos) {
        double headBottom = Math.min(playerBox.maxY, Math.max(playerBox.minY, eyeY));
        AABB head = new AABB(playerBox.minX, headBottom, playerBox.minZ,
                playerBox.maxX, playerBox.maxY, playerBox.maxZ);
        return head.intersects(new AABB(pos));
    }
}
