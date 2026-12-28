package com.povrax.aicompanion.navigation;

import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Performs one vanilla player-like interaction for an openable block on the follow route. */
final class FollowDoorController {
    static final long COOLDOWN_TICKS = 20;
    static final double INTERACTION_DISTANCE = 2.2;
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
        faceBlock(self, center);
        self.swing(InteractionHand.MAIN_HAND, true);
        Direction face = horizontalFace(center, self.position());
        state.useWithoutItem(self.serverLevel(), self, new BlockHitResult(center, face, pos, false));
        lastInteraction = pos.immutable();
        lastInteractionTick = tick;
        return true;
    }

    boolean tickTrapdoorAt(CompanionPlayer self, BlockPos pos) {
        if (self.serverLevel().isLoaded(pos)
                && self.serverLevel().getBlockState(pos).getBlock() instanceof TrapDoorBlock) {
            return tick(self, pos, pos.getBottomCenter().subtract(self.position()));
        }
        return false;
    }

    private static BlockPos findInteraction(CompanionPlayer self, BlockPos next, Vec3 direction) {
        ServerLevel level = self.serverLevel();
        BlockPos front = front(self.blockPosition(), next, direction);
        BlockPos[] candidates = {next, front};
        for (BlockPos candidate : candidates) {
            BlockPos pos = interactionPosition(level, candidate);
            if (pos != null && canInteract(self, level, pos)) {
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

    private static boolean canInteract(CompanionPlayer self, ServerLevel level, BlockPos pos) {
        return level.isLoaded(pos) && withinRange(self.position(), pos, INTERACTION_DISTANCE)
                && isClosedOpenable(level.getBlockState(pos));
    }

    static boolean isClosedOpenable(BlockState state) {
        if (!isOpenable(state)) {
            return false;
        }
        if (state.getBlock() instanceof DoorBlock) {
            return !state.getValue(DoorBlock.OPEN);
        }
        if (state.getBlock() instanceof TrapDoorBlock) {
            return !state.getValue(TrapDoorBlock.OPEN);
        }
        return !state.getValue(FenceGateBlock.OPEN);
    }

    /** Iron doors/trapdoors are excluded; all other supported types use vanilla hand interaction. */
    static boolean isOpenable(BlockState state) {
        if (state.is(Blocks.IRON_DOOR) || state.is(Blocks.IRON_TRAPDOOR)) {
            return false;
        }
        if (state.getBlock() instanceof DoorBlock door) {
            return door.type().canOpenByHand();
        }
        return state.getBlock() instanceof TrapDoorBlock || state.getBlock() instanceof FenceGateBlock;
    }

    static boolean withinRange(Vec3 playerPos, BlockPos pos, double range) {
        return playerPos.distanceToSqr(pos.getCenter()) <= range * range;
    }

    /** The hit face points from the block toward the player and is always horizontal. */
    static Direction horizontalFace(Vec3 center, Vec3 playerPos) {
        double dx = playerPos.x - center.x;
        double dz = playerPos.z - center.z;
        if (Math.abs(dx) >= Math.abs(dz)) {
            return dx >= 0.0 ? Direction.EAST : Direction.WEST;
        }
        return dz >= 0.0 ? Direction.SOUTH : Direction.NORTH;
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

    private static void faceBlock(CompanionPlayer self, Vec3 center) {
        Vec3 delta = center.subtract(self.getEyePosition());
        double horizontal = Math.hypot(delta.x, delta.z);
        if (horizontal <= 1.0E-6) {
            return;
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-delta.x, delta.z));
        float pitch = (float) -Math.toDegrees(Math.atan2(delta.y, horizontal));
        self.setYRot(yaw);
        self.yBodyRot = yaw;
        self.yHeadRot = yaw;
        self.setXRot(pitch);
    }
}
