package com.povrax.aicompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.spawn.CompanionSpawner;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /companion spawn, followdistance and followrange commands. */
public final class CompanionCommand {

    private static final double MIN_FOLLOW_VALUE = 0.0;
    private static final double MAX_FOLLOW_VALUE = 32.0;

    private CompanionCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("companion")
                .then(Commands.literal("spawn")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(ctx -> {
                                    ServerPlayer owner = ctx.getSource().getPlayerOrException();
                                    CompanionSpawner.spawn(owner, StringArgumentType.getString(ctx, "name"));
                                    return 1;
                                })))
                .then(Commands.literal("followdistance")
                        .executes(ctx -> following(ctx, false, null))
                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                                .executes(ctx -> following(ctx, false,
                                        DoubleArgumentType.getDouble(ctx, "value")))))
                .then(Commands.literal("followrange")
                        .executes(ctx -> following(ctx, true, null))
                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                                .executes(ctx -> following(ctx, true,
                                        DoubleArgumentType.getDouble(ctx, "value"))))));
    }

    private static int following(CommandContext<CommandSourceStack> context, boolean range, Double value)
            throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        CompanionPlayer companion = CompanionManager.INSTANCE.getByOwner(owner.getUUID()).orElse(null);
        if (companion == null) {
            owner.sendSystemMessage(Component.literal("No companion belongs to this player."));
            return 0;
        }
        CompanionBlackboard board = companion.getBlackboard();
        if (value != null) {
            if (range) {
                board.followRange = value;
            } else {
                board.followDistance = value;
            }
        }
        double current = range ? board.followRange : board.followDistance;
        owner.sendSystemMessage(Component.literal((range ? "Follow range: " : "Follow distance: ") + current));
        return 1;
    }
}
