package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Early, collision-checked jumping for one-block steps. */
public final class PreJumpController {

    private static final double LOOK_AHEAD = 0.65;

    public void tick(CompanionPlayer self, Vec3 desiredDirection) {
        if (!self.onGround() || self.isInWater()) {
            return;
        }
        if (desiredDirection == null) {
            return;
        }
        Vec3 velocity = self.getDeltaMovement();
        Vec3 direction = velocity.horizontalDistanceSqr() > 0.0025 ? velocity : desiredDirection;
        if (direction.horizontalDistanceSqr() < 0.0001) {
            return;
        }
        Vec3 flat = new Vec3(direction.x, 0.0, direction.z).normalize();
        BlockPos current = self.blockPosition();
        BlockPos ahead = BlockPos.containing(self.getX() + flat.x * LOOK_AHEAD,
                self.getY(), self.getZ() + flat.z * LOOK_AHEAD);
        if (ahead.equals(current)) {
            ahead = dominantStep(current, flat);
        }
        ServerLevel level = self.serverLevel();
        if (!level.isLoaded(ahead)) {
            return;
        }
        BlockState step = level.getBlockState(ahead);
        if (step.isAir() || step.getCollisionShape(level, ahead).isEmpty() || HazardEvaluator.isHazard(step)
                || !isAir(level, ahead.above()) || !isAir(level, ahead.above(2))) {
            return;
        }
        AABB landing = self.getBoundingBox().move(ahead.getX() + 0.5 - self.getX(), 1.0,
                ahead.getZ() + 0.5 - self.getZ());
        if (level.noCollision(self, landing) && !HazardEvaluator.intersectsHazard(level, landing, 0.0)) {
            self.setJumping(true);
        }
    }

    private static BlockPos dominantStep(BlockPos current, Vec3 direction) {
        if (Math.abs(direction.x) >= Math.abs(direction.z)) {
            return current.offset(direction.x >= 0.0 ? 1 : -1, 0, 0);
        }
        return current.offset(0, 0, direction.z >= 0.0 ? 1 : -1);
    }

    private static boolean isAir(ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && level.getBlockState(pos).isAir();
    }
}
