package com.povrax.aicompanion.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.povrax.aicompanion.core.CompanionManager;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Resolves entity selectors/names and enforces companion ownership. */
final class CompanionTargets {
    private CompanionTargets() {
    }

    static List<CompanionPlayer> resolve(CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        ServerPlayer owner = context.getSource().getPlayerOrException();
        boolean elevated = context.getSource().hasPermission(2);
        List<CompanionPlayer> result = new ArrayList<>();
        for (Entity entity : EntityArgument.getEntities(context, "targets")) {
            if (entity instanceof CompanionPlayer companion
                    && (elevated || owner.getUUID().equals(companion.getOwner()))) {
                result.add(companion);
            }
        }
        return result;
    }

    static List<CompanionPlayer> owned(ServerPlayer owner) {
        List<CompanionPlayer> result = new ArrayList<>();
        for (CompanionPlayer companion : CompanionManager.INSTANCE.all()) {
            if (owner.getUUID().equals(companion.getOwner())) {
                result.add(companion);
            }
        }
        result.sort(Comparator.comparing(companion -> companion.getName().getString().toLowerCase(Locale.ROOT)));
        return result;
    }
}
