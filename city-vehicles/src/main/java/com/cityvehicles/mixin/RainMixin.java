package com.cityvehicles.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.cityvehicles.entity.BusSolid;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Крыша машины — тоже крыша: в салоне дождь не идёт. Если погоду рисует другой мод, правка просто не понадобится. */
@Mixin(LevelRenderer.class)
public abstract class RainMixin {
    @WrapOperation(method = "renderSnowAndRain", require = 0, at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getHeight(Lnet/minecraft/world/level/levelgen/Heightmap$Types;II)I"))
    private int city_vehicles$roof(Level level, Heightmap.Types type, int x, int z, Operation<Integer> old) {
        int y = old.call(level, type, x, z), roof = BusSolid.roof(level, x + 0.5, z + 0.5, y);
        return Math.max(y, roof);
    }
}
