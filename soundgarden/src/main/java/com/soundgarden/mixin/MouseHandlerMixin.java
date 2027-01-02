package com.soundgarden.mixin;

import com.soundgarden.client.Library;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Файл с нотами или музыкой бросили прямо в окно игры. */
@Mixin(MouseHandler.class)
abstract class MouseHandlerMixin {
    @Inject(method = "onDrop", at = @At("HEAD"), cancellable = true)
    private void soundgarden$drop(long window, List<Path> files, int failed, CallbackInfo ci) {
        if (Library.drop(files)) ci.cancel();
    }
}
