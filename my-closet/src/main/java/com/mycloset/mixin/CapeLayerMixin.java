package com.mycloset.mixin;

import com.mycloset.client.ClientOutfits;
import com.mycloset.wear.Cloth;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Плащ под рюкзаком не рисуем, иначе он протыкал бы его насквозь. */
@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
    @Inject(method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;FFFFFF)V", at = @At("HEAD"), cancellable = true)
    private void my_closet$bag(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, float a, float b, float c, float d, float e, float f, CallbackInfo ci) { if (ClientOutfits.covers(p, Cloth.BACK)) ci.cancel(); }
}
