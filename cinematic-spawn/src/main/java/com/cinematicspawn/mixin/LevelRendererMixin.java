package com.cinematicspawn.mixin;

import com.cinematicspawn.client.Film;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Пока камера смотрит в небо, готовится земля под ней: иначе она начала бы строиться, только попав в кадр. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @ModifyArg(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;setupRender(Lnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/culling/Frustum;ZZ)V"), index = 1, require = 0)
    private Frustum cinematic_spawn$ground(Frustum f) { return Film.ground(f); }
}
