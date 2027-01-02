package com.soundgarden.mixin;

import com.soundgarden.client.Jam;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока в руках инструмент, клавиши сначала идут музыке — раньше игры и других модов. */
@Mixin(value = KeyboardHandler.class, priority = 2000)
abstract class KeyboardHandlerMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void soundgarden$play(long window, int key, int scan, int action, int mods, CallbackInfo ci) {
        if (window == Minecraft.getInstance().getWindow().getWindow() && Jam.keyboard(key, scan, action)) ci.cancel();
    }
}
