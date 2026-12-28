package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Performs one vanilla player-like interaction for a closed door on the follow route. */
final class FollowDoorController {
    static final long COOLDOWN_TICKS = 20;
    private static final float HEAD_YAW_LIMIT = 55.0F;
    private BlockPos lastInteraction;
    private long lastInteractionTick = Long.MIN_VALUE;

    boolean tick(CompanionPlayer self, BlockPos next, Vec3 direction) {
        BlockPos pos = findInteraction(self, next, direction);
        long tick = self.serverLevel().getServer().getTickCount();
        if (pos == null || isRepeatedInteraction(lastInteraction, pos, lastInteractionTick, tick)) {
            return false;
        }
        BlockState state = self.serverLevel().getBlockState(pos);
        Vec3 center = pos.getCenter();
        faceDoor(self, center);
        self.swing(InteractionHand.MAIN_HAND, true);
        state.useWithoutItem(self.serverLevel(), self, new BlockHitResult(center, Direction.UP, pos, false));
        lastInteraction = pos.immutable();
        lastInteractionTick = tick;
        return true;
    }

    private static BlockPos findInteraction(CompanionPlayer self, BlockPos next, Vec3 direction) {
        ServerLevel level = self.serverLevel();
        BlockPos front = front(self.blockPosition(), next, direction);
        BlockPos[] candidates = {next, front};
        for (BlockPos candidate : candidates) {
            BlockPos pos = interactionPosition(level, candidate);
            if (pos != null && canInteract(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    private static BlockPos interactionPosition(ServerLevel level, BlockPos candidate) {
        if (!level.isLoaded(candidate)) {
            return null;
        }
        BlockState state = level.getBlockState(candidate);
        if (state.getBlock() instanceof DoorBlock
                && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
            BlockPos lower = candidate.below();
            if (level.isLoaded(lower) && level.getBlockState(lower).getBlock() instanceof DoorBlock) {
                return lower;
            }
        }
        return candidate;
    }

    private static boolean canInteract(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR)) {
            return false;
        }
        if (state.getBlock() instanceof DoorBlock door) {
            return !state.getValue(DoorBlock.OPEN) && door.type().canOpenByHand();
        }
        return state.getBlock() instanceof TrapDoorBlock && !state.getValue(TrapDoorBlock.OPEN);
    }

    static BlockPos front(BlockPos self, BlockPos next, Vec3 direction) {
        double dx = next.getX() - self.getX();
        double dz = next.getZ() - self.getZ();
        if (Math.abs(dx) < 1.0E-6 && Math.abs(dz) < 1.0E-6) {
            dx = direction.x;
            dz = direction.z;
        }
        if (Math.abs(dx) >= Math.abs(dz) && Math.abs(dx) > 1.0E-6) {
            return self.offset(dx >= 0.0 ? 1 : -1, 0, 0);
        }
        if (Math.abs(dz) > 1.0E-6) {
            return self.offset(0, 0, dz >= 0.0 ? 1 : -1);
        }
        return next;
    }

    static boolean isRepeatedInteraction(BlockPos last, BlockPos current, long lastTick, long tick) {
        if (!current.equals(last)) {
            return false;
        }
        long elapsed = tick - lastTick;
        return elapsed >= 0 && elapsed < COOLDOWN_TICKS;
    }

    private static void faceDoor(CompanionPlayer self, Vec3 center) {
        Vec3 delta = center.subtract(self.getEyePosition());
        double horizontal = Math.hypot(delta.x, delta.z);
        if (horizontal <= 1.0E-6) {
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        float relative = wrapDeg(yaw - self.yBodyRot);
        relative = Math.max(-HEAD_YAW_LIMIT, Math.min(HEAD_YAW_LIMIT, relative));
        self.setYHeadRot(wrapDeg(self.yBodyRot + relative));
        self.setXRot(Math.max(-55.0F, Math.min(55.0F, pitch)));
    }

    private static float wrapDeg(float value) {
        while (value > 180.0F) value -= 360.0F;
        while (value < -180.0F) value += 360.0F;
        return value;
    }
}
