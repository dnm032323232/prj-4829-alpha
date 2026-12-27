package com.povrax.aicompanion.mixin;

import com.povrax.aicompanion.core.CompanionPersistentState;
import com.povrax.aicompanion.core.CompanionPlayer;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps companion stats and advancements out of PlayerList's private global maps.
 * Real players continue through the original vanilla methods unchanged.
 */
@Mixin(PlayerList.class)
public abstract class PlayerListMixin {

    @Inject(
            method = "getPlayerStats(Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/stats/ServerStatsCounter;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void aicompanion$getCompanionStats(Player player,
                                                CallbackInfoReturnable<ServerStatsCounter> cir) {
        if (player instanceof CompanionPlayer companion) {
            cir.setReturnValue(CompanionPersistentState.stats(companion));
        }
    }

    @Inject(
            method = "getPlayerAdvancements(Lnet/minecraft/server/level/ServerPlayer;)Lnet/minecraft/server/PlayerAdvancements;",
            at = @At("HEAD"),
            cancellable = true
    )
    private void aicompanion$getCompanionAdvancements(ServerPlayer player,
                                                       CallbackInfoReturnable<PlayerAdvancements> cir) {
        if (player instanceof CompanionPlayer companion) {
            cir.setReturnValue(CompanionPersistentState.advancements(companion));
        }
    }
}
