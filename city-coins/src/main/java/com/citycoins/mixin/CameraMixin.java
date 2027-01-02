package com.citycoins.mixin;

import com.citycoins.client.VendCamera;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Пока открыт автомат с напитками, камера стоит перед ним, а игрок остаётся на месте. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void city_coins$vending(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float pt, CallbackInfo ci) {
        if (!VendCamera.active()) return;
        Vec3 p = VendCamera.at(entity.getEyePosition(pt));
        setPosition(p.x, p.y, p.z);
    }
}
