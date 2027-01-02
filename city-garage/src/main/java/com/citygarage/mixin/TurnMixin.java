package com.citygarage.mixin;

import com.citygarage.client.Cam;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Снаружи машины мышь крутит камеру вокруг неё, а водитель смотрит на дорогу. */
@Mixin(MouseHandler.class)
public abstract class TurnMixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void city_garage$orbit(LocalPlayer p, double x, double y, Operation<Void> old) {
        if (!Cam.turn(x, y)) old.call(p, x, y);
    }
}
