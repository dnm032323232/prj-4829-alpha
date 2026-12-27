package com.povrax.aicompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;

import com.povrax.aicompanion.spawn.CompanionSpawner;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@code /companion spawn <name>} — spawns a companion that follows the command sender.
 * Further subcommands (gamemode, respawn, inv, attack, sit/stand…) arrive in later milestones.
 */
public final class CompanionCommand {

    private CompanionCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("companion")
                        .then(Commands.literal("spawn")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .suggests((ctx, builder) -> SharedSuggestionProvider.suggest(new String[]{}, builder))
                                        .executes(ctx -> {
                                            ServerPlayer owner = ctx.getSource().getPlayerOrException();
                                            String name = StringArgumentType.getString(ctx, "name");
                                            CompanionSpawner.spawn(owner, name);
                                            return 1;
                                        }))));
    }
}
