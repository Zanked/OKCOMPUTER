package com.mycloset.mixin;

import com.mycloset.client.ClientOutfits;
import com.mycloset.wear.Cloth;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Броня защищает по-прежнему, но под одеждой её не видно. */
@Mixin(HumanoidArmorLayer.class)
public abstract class ArmorLayerMixin {
    @Inject(method = "renderArmorPiece*", at = @At("HEAD"), cancellable = true)
    private void my_closet$under(CallbackInfo ci, @Local(argsOnly = true) LivingEntity e, @Local(argsOnly = true) EquipmentSlot slot) {
        if (e instanceof Player && ClientOutfits.covers(e, slot == EquipmentSlot.HEAD ? Cloth.HEAD : slot == EquipmentSlot.CHEST ? Cloth.TOP : Cloth.BOTTOM)) ci.cancel();
    }
}
