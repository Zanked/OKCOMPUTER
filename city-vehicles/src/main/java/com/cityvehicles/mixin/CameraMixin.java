package com.cityvehicles.mixin;

import com.cityvehicles.client.KioskCam;
import com.cityvehicles.client.RideCam;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** В поездке камера стоит там, где решила сценка, а игрок в автобусе виден со стороны. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private boolean detached;
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void city_vehicles$ride(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float pt, CallbackInfo ci) {
        Vec3 p = RideCam.frame(pt);
        if (p == null) {
            if (KioskCam.active()) {                                         // у терминала камера стоит перед его экраном
                Vec3 k = KioskCam.at(entity.getEyePosition(pt));
                setPosition(k.x, k.y, k.z);
            }
            return;
        }
        setPosition(p.x, p.y, p.z);
        this.detached = true;
    }
}
