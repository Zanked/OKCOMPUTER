package com.citygarage.mixin;

import com.citygarage.entity.CarSolid;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** В салоне дождь не идёт. Если погоду рисует другой мод, правка просто не понадобится. */
@Mixin(LevelRenderer.class)
public abstract class RainMixin {
    @WrapOperation(method = "renderSnowAndRain", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int city_garage$roof(Level level, Heightmap.Types type, int x, int z, Operation<Integer> old) {
        return CarSolid.roof(level, x + 0.5, z + 0.5, old.call(level, type, x, z));
    }
}
