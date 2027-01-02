package com.povrax.aicompanion.command;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Target-first Follow-only jump-sprint setting command. */
final class CompanionJumpSprintCommand {
    private CompanionJumpSprintCommand() {
    }

    static ArgumentBuilder<CommandSourceStack, ?> targets() {
        return Commands.argument("targets", StringArgumentType.string())
                .suggests(CompanionTargets.suggestions())
                .then(Commands.literal("jumpsprint")
                        .then(Commands.argument("value", BoolArgumentType.bool())
                                .executes(CompanionJumpSprintCommand::apply)));
    }

    private static int apply(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        List<CompanionPlayer> targets = CompanionTargets.resolve(context, null);
        if (targets.isEmpty()) {
            context.getSource().getPlayerOrException().sendSystemMessage(
                    Component.literal("No owned companions matched the target."));
            return 0;
        }
        boolean enabled = BoolArgumentType.getBool(context, "value");
        for (CompanionPlayer companion : targets) {
            companion.getBlackboard().behavior.followJumpSprint = enabled;
        }
        context.getSource().getPlayerOrException().sendSystemMessage(Component.literal(
                "Follow jump-sprint updated for " + targets.size() + " companion(s)."));
        return targets.size();
    }
}
