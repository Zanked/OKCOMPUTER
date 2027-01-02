package com.cityvehicles.mixin;

import com.cityvehicles.entity.BusEntity;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** В салоне горят лампы: пассажир освещён ими так же, как кресла вокруг него. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getPackedLightCoords", at = @At("RETURN"), cancellable = true)
    private void city_vehicles$lamps(Entity e, float pt, CallbackInfoReturnable<Integer> ci) {
        if (!(e.getVehicle() instanceof BusEntity b)) return;
        int l = ci.getReturnValue();
        if (LightTexture.block(l) < b.lamps()) ci.setReturnValue(LightTexture.pack(b.lamps(), LightTexture.sky(l)));
    }
}
