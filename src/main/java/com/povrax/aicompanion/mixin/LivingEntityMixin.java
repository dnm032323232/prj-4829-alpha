package com.povrax.aicompanion.mixin;

import com.povrax.aicompanion.core.CompanionPlayer;
import com.povrax.aicompanion.spawn.CompanionEquipment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;

/** Replaces only the companion's private vanilla equipment broadcast path. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {

    @Inject(method = "handleEquipmentChanges(Ljava/util/Map;)V", at = @At("HEAD"), cancellable = true)
    private void aicompanion$handleEquipmentChanges(Map<EquipmentSlot, ItemStack> changes, CallbackInfo ci) {
        if ((Object) this instanceof CompanionPlayer companion) {
            CompanionEquipment.broadcast(companion, changes);
            ci.cancel();
        }
    }
}
