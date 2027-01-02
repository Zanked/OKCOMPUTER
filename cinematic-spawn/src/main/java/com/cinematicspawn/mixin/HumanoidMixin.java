package com.cinematicspawn.mixin;

import com.cinematicspawn.client.Puppet;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пассажир такси сидит и встаёт. Поза ставится до того, как её повторят броня и верхний слой одежды. */
@Mixin(HumanoidModel.class)
public abstract class HumanoidMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void cinematic_spawn$sit(LivingEntity e, float a, float b, float c, float d, float f, CallbackInfo ci) { Puppet.pose((HumanoidModel<?>) (Object) this); }
}
