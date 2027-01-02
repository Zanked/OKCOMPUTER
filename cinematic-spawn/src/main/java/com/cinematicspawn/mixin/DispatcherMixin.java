package com.cinematicspawn.mixin;

import com.cinematicspawn.client.Scenes;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Пока игрока рисует сценка, обычного рисунка (с тенью и именем) нет; прохожего, который оказался внутри такси, — тоже. */
@Mixin(EntityRenderDispatcher.class)
public abstract class DispatcherMixin {
    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private void cinematic_spawn$hide(Entity e, Frustum f, double x, double y, double z, CallbackInfoReturnable<Boolean> ci) {
        if (Scenes.hides(e)) ci.setReturnValue(false);
    }
}
