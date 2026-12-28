package com.povrax.aicompanion.client.mixin;

import com.povrax.aicompanion.core.CompanionModelPreference;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Changes only the model of companion PlayerSkin records; all texture records stay intact. */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {

    @Inject(method = "getSkin()Lnet/minecraft/client/resources/PlayerSkin;",
            at = @At("RETURN"), cancellable = true)
    private void aicompanion$applyModelPreference(CallbackInfoReturnable<PlayerSkin> cir) {
        PlayerSkin skin = cir.getReturnValue();
        Boolean slim = CompanionModelPreference.read(((PlayerInfo) (Object) this).getProfile());
        if (skin == null || slim == null) {
            return;
        }
        PlayerSkin.Model model = slim ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE;
        if (skin.model() == model) {
            return;
        }
        cir.setReturnValue(new PlayerSkin(skin.texture(), skin.textureUrl(), skin.capeTexture(),
                skin.elytraTexture(), model, skin.secure()));
    }
}
