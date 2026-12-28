package com.garderob.mixin;

import com.garderob.client.ClientOutfits;
import com.garderob.client.OutfitLayer;
import com.garderob.wear.Cloth;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Под одеждой прячется верхний слой скина (иначе он торчал бы сквозь неё), а от первого лица виден рукав. */
@Mixin(PlayerRenderer.class)
public abstract class PlayerRendererMixin {
    @Inject(method = "setModelProperties", at = @At("TAIL"))
    private void garderob$skin(AbstractClientPlayer p, CallbackInfo ci) {
        PlayerModel<AbstractClientPlayer> m = ((PlayerRenderer) (Object) this).getModel();
        if (ClientOutfits.covers(p, Cloth.HEAD)) m.hat.visible = false;
        if (ClientOutfits.covers(p, Cloth.TOP)) m.jacket.visible = m.leftSleeve.visible = m.rightSleeve.visible = false;
        if (ClientOutfits.covers(p, Cloth.BOTTOM)) m.leftPants.visible = m.rightPants.visible = false;
    }

    @Inject(method = "renderHand", at = @At("TAIL"))
    private void garderob$sleeve(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, ModelPart arm, ModelPart sleeve, CallbackInfo ci) {
        PlayerModel<AbstractClientPlayer> m = ((PlayerRenderer) (Object) this).getModel();
        OutfitLayer.hand(p, arm, arm == m.rightArm, p.getSkin().model() == PlayerSkin.Model.SLIM, pose, buf, light);
    }
}
