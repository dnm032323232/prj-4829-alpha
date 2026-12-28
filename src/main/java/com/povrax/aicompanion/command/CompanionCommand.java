package com.povrax.aicompanion.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.povrax.aicompanion.core.CompanionBlackboard;
import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.spawn.CompanionSpawner;
import com.povrax.aicompanion.spawn.CompanionSkin;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/** /companion spawn, ownership-safe appearance, follow, list and kill commands. */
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
                .then(Commands.literal("list").executes(CompanionCommand::list))
                .then(Commands.literal("followdistance")
                        .executes(ctx -> followingOwner(ctx, false, null))
                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                                .executes(ctx -> followingOwner(ctx, false,
                                        DoubleArgumentType.getDouble(ctx, "value"))))
                        .then(followingTargets(false)))
                .then(Commands.literal("followrange")
                        .executes(ctx -> followingOwner(ctx, true, null))
                        .then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                                .executes(ctx -> followingOwner(ctx, true,
                                        DoubleArgumentType.getDouble(ctx, "value"))))
                        .then(followingTargets(true)))
                .then(Commands.literal("changeskin").then(skinTargets()))
                .then(Commands.literal("changemodel").then(modelTargets()))
                .then(Commands.literal("kill").then(killTargets())));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> target() {
        return Commands.argument("targets", StringArgumentType.string())
                .suggests(CompanionTargets.suggestions());
    }

    private static ArgumentBuilder<CommandSourceStack, ?> followingTargets(boolean range) {
        ArgumentBuilder<CommandSourceStack, ?> target = target();
        target.then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                .executes(ctx -> followingTargets(ctx, range,
                        DoubleArgumentType.getDouble(ctx, "value"), null)));
        addSelectors(target, selector -> Commands.literal(selector)
                .then(Commands.argument("value", DoubleArgumentType.doubleArg(MIN_FOLLOW_VALUE, MAX_FOLLOW_VALUE))
                        .executes(ctx -> followingTargets(ctx, range,
                                DoubleArgumentType.getDouble(ctx, "value"), selector))));
        return target;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> skinTargets() {
        ArgumentBuilder<CommandSourceStack, ?> target = target();
        target.then(Commands.argument("player", StringArgumentType.word())
                .executes(CompanionCommand::changeSkin));
        addSelectors(target, selector -> Commands.literal(selector)
                .then(Commands.argument("player", StringArgumentType.word())
                        .executes(ctx -> changeSkin(ctx, selector))));
        return target;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> modelTargets() {
        ArgumentBuilder<CommandSourceStack, ?> target = target();
        target.then(Commands.literal("wide").executes(ctx -> changeModel(ctx, false, null)))
                .then(Commands.literal("slim").executes(ctx -> changeModel(ctx, true, null)));
        addSelectors(target, selector -> Commands.literal(selector)
                .then(Commands.literal("wide").executes(ctx -> changeModel(ctx, false, selector)))
                .then(Commands.literal("slim").executes(ctx -> changeModel(ctx, true, selector))));
        return target;
    }

    private static ArgumentBuilder<CommandSourceStack, ?> killTargets() {
        ArgumentBuilder<CommandSourceStack, ?> target = target();
        target.executes(CompanionCommand::kill);
        addSelectors(target, selector -> Commands.literal(selector)
                .executes(ctx -> kill(ctx, selector)));
        return target;
    }

    private static void addSelectors(ArgumentBuilder<CommandSourceStack, ?> target, SelectorBranch factory) {
        for (String selector : CompanionTargets.selectors()) {
            target.then(factory.create(selector));
        }
    }

    @FunctionalInterface
    private interface SelectorBranch {
        ArgumentBuilder<CommandSourceStack, ?> create(String selector);
    }

    private static int list(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        List<CompanionPlayer> companions = CompanionTargets.owned(owner);
        if (companions.isEmpty()) {
            owner.sendSystemMessage(Component.literal("No companions owned by you."));
            return 0;
        }
        for (CompanionPlayer companion : companions) {
            owner.sendSystemMessage(Component.literal(companion.getName().getString()));
        }
        return companions.size();
    }

    private static int followingOwner(CommandContext<CommandSourceStack> context, boolean range, Double value)
            throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        List<CompanionPlayer> companions = CompanionTargets.owned(owner);
        if (companions.isEmpty()) {
            owner.sendSystemMessage(Component.literal("No companion belongs to this player."));
            return 0;
        }
        return applyFollowing(List.of(companions.get(0)), range, value, owner);
    }

    private static int followingTargets(CommandContext<CommandSourceStack> context, boolean range,
                                        double value, String selector) throws CommandSyntaxException {
        List<CompanionPlayer> targets = resolveTargets(context, selector);
        if (targets.isEmpty()) {
            return noTargets(context);
        }
        return applyFollowing(targets, range, value, context.getSource().getPlayerOrException());
    }

    private static List<CompanionPlayer> resolveTargets(CommandContext<CommandSourceStack> context,
                                                         String selector) throws CommandSyntaxException {
        String target = selector == null ? StringArgumentType.getString(context, "targets") : selector;
        return CompanionTargets.resolve(context, target);
    }

    private static int applyFollowing(List<CompanionPlayer> targets, boolean range, Double value,
                                      ServerPlayer receiver) {
        if (value == null) {
            CompanionBlackboard board = targets.get(0).getBlackboard();
            double current = range ? board.followRange : board.followDistance;
            receiver.sendSystemMessage(Component.literal((range ? "Follow range: " : "Follow distance: ") + current));
            return 1;
        }
        for (CompanionPlayer companion : targets) {
            CompanionBlackboard board = companion.getBlackboard();
            if (range) {
                board.followRange = value;
            } else {
                board.followDistance = value;
            }
        }
        receiver.sendSystemMessage(Component.literal((range ? "Follow range" : "Follow distance")
                + " updated for " + targets.size() + " companion(s)."));
        return targets.size();
    }

    private static int changeSkin(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return changeSkin(context, null);
    }

    private static int changeSkin(CommandContext<CommandSourceStack> context, String selector)
            throws CommandSyntaxException {
        List<CompanionPlayer> targets = resolveTargets(context, selector);
        if (targets.isEmpty()) {
            return noTargets(context);
        }
        String playerName = StringArgumentType.getString(context, "player");
        int changed = 0;
        for (CompanionPlayer companion : targets) {
            if (CompanionSkin.changeSkin(companion, playerName)) {
                changed++;
            }
        }
        context.getSource().getPlayerOrException().sendSystemMessage(Component.literal(
                "Skin update requested for " + changed + " companion(s)."));
        return changed;
    }

    private static int changeModel(CommandContext<CommandSourceStack> context, boolean slim)
            throws CommandSyntaxException {
        return changeModel(context, slim, null);
    }

    private static int changeModel(CommandContext<CommandSourceStack> context, boolean slim, String selector)
            throws CommandSyntaxException {
        List<CompanionPlayer> targets = resolveTargets(context, selector);
        if (targets.isEmpty()) {
            return noTargets(context);
        }
        int changed = 0;
        for (CompanionPlayer companion : targets) {
            if (CompanionSkin.changeModel(companion, slim)) {
                changed++;
            }
        }
        context.getSource().getPlayerOrException().sendSystemMessage(Component.literal(
                "Model update applied to " + changed + " companion(s)."));
        return changed;
    }

    private static int kill(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        return kill(context, null);
    }

    private static int kill(CommandContext<CommandSourceStack> context, String selector)
            throws CommandSyntaxException {
        List<CompanionPlayer> targets = resolveTargets(context, selector);
        if (targets.isEmpty()) {
            return noTargets(context);
        }
        for (CompanionPlayer companion : targets) {
            companion.hurt(companion.damageSources().genericKill(), Float.MAX_VALUE);
        }
        context.getSource().getPlayerOrException().sendSystemMessage(Component.literal(
                "Kill requested for " + targets.size() + " companion(s)."));
        return targets.size();
    }

    private static int noTargets(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        context.getSource().getPlayerOrException().sendSystemMessage(
                Component.literal("No owned companions matched the target."));
        return 0;
    }
}
