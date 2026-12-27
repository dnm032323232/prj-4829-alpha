package com.povrax.aicompanion.command;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** Resolves companion names/selectors from the manager and enforces ownership. */
final class CompanionTargets {
    private static final List<String> SELECTORS = List.of("@a", "@e", "@p", "@n", "@r", "@s");

    private CompanionTargets() {
    }

    /** Reads unquoted selector characters such as '@' without consuming the next argument. */
    static ArgumentType<String> targetArgument() {
        return new ArgumentType<>() {
            @Override
            public String parse(StringReader reader) throws CommandSyntaxException {
                if (!reader.canRead()) {
                    return "";
                }
                if (StringReader.isQuotedStringStart(reader.peek())) {
                    return reader.readString();
                }
                int start = reader.getCursor();
                while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
                    reader.skip();
                }
                return reader.getString().substring(start, reader.getCursor());
            }

            @Override
            public Collection<String> getExamples() {
                return SELECTORS;
            }
        };
    }

    static SuggestionProvider<CommandSourceStack> suggestions() {
        return (context, builder) -> {
            String remaining = builder.getRemaining();
            if (remaining.startsWith("@")) {
                for (String selector : SELECTORS) {
                    if (selector.startsWith(remaining)) {
                        builder.suggest(selector);
                    }
                }
                return builder.buildFuture();
            }
            ServerPlayer owner = context.getSource().getPlayer();
            if (owner != null) {
                boolean elevated = context.getSource().hasPermission(2);
                for (CompanionPlayer companion : ownedForResolution(owner, elevated)) {
                    builder.suggest(companion.getName().getString());
                }
            }
            for (String selector : SELECTORS) {
                builder.suggest(selector);
            }
            return builder.buildFuture();
        };
    }

    static List<CompanionPlayer> resolve(CommandContext<CommandSourceStack> context, String targetArg)
            throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        return resolve(owner, targetArg, context.getSource().hasPermission(2));
    }

    /** Owner-only resolution for callers that do not have a command source. */
    static List<CompanionPlayer> resolve(ServerPlayer owner, String targetArg) {
        return resolve(owner, targetArg, false);
    }

    private static List<CompanionPlayer> resolve(ServerPlayer owner, String targetArg, boolean elevated) {
        List<CompanionPlayer> ownedList = ownedForResolution(owner, elevated);
        if (ownedList.isEmpty()) {
            return List.of();
        }
        if ("@a".equals(targetArg) || "@e".equals(targetArg)) {
            return List.copyOf(ownedList);
        }
        if ("@p".equals(targetArg) || "@n".equals(targetArg)) {
            return nearest(ownedList, owner);
        }
        if ("@r".equals(targetArg)) {
            return List.of(ownedList.get(ThreadLocalRandom.current().nextInt(ownedList.size())));
        }
        if ("@s".equals(targetArg)) {
            return List.of(ownedList.get(0));
        }
        return ownedList.stream()
                .filter(companion -> companion.getName().getString().equalsIgnoreCase(targetArg))
                .toList();
    }

    private static List<CompanionPlayer> nearest(List<CompanionPlayer> companions, ServerPlayer owner) {
        CompanionPlayer nearest = null;
        double bestDistance = Double.MAX_VALUE;
        for (CompanionPlayer companion : companions) {
            double distance = companion.distanceToSqr(owner);
            if (distance < bestDistance) {
                nearest = companion;
                bestDistance = distance;
            }
        }
        return nearest == null ? List.of() : List.of(nearest);
    }

    static List<CompanionPlayer> owned(ServerPlayer owner) {
        return ownedForResolution(owner, false);
    }

    private static List<CompanionPlayer> ownedForResolution(ServerPlayer owner, boolean elevated) {
        List<CompanionPlayer> result = new ArrayList<>();
        for (CompanionPlayer companion : CompanionManager.INSTANCE.all()) {
            if (isLive(companion) && (elevated || owner.getUUID().equals(companion.getOwner()))) {
                result.add(companion);
            }
        }
        result.sort(Comparator.comparing(CompanionTargets::nameKey));
        return result;
    }

    private static boolean isLive(CompanionPlayer companion) {
        return companion.getBlackboard().alive && companion.isAlive() && !companion.isRemoved()
                && !companion.hasDisconnected();
    }

    private static String nameKey(CompanionPlayer companion) {
        return companion.getName().getString().toLowerCase(Locale.ROOT);
    }
}
