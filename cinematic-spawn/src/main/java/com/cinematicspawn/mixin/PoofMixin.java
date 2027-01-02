package com.cinematicspawn.mixin;

import com.cinematicspawn.client.Scenes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Серый дымок после смерти игрока не нужен, пока он рассыпается светом. */
@Mixin(LivingEntity.class)
public abstract class PoofMixin {
    @Inject(method = "makePoofParticles", at = @At("HEAD"), cancellable = true)
    private void cinematic_spawn$noSmoke(CallbackInfo ci) {
        if ((Object) this instanceof Player p && Scenes.hides(p)) ci.cancel();
    }
}
