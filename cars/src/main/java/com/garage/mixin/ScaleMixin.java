package com.garage.mixin;

import com.garage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** В салоне фигурка чуть меньше: голова и причёска не выходят сквозь крышу. */
@Mixin(PlayerRenderer.class)
public abstract class ScaleMixin {
    @Inject(method = "scale(Lnet/minecraft/client/player/AbstractClientPlayer;Lcom/mojang/blaze3d/vertex/PoseStack;F)V", at = @At("TAIL"))
    private void garage$fit(AbstractClientPlayer p, PoseStack pose, float pt, CallbackInfo ci) {
        if (p.getVehicle() instanceof CarEntity) pose.scale(0.92F, 0.92F, 0.92F);
    }
}
