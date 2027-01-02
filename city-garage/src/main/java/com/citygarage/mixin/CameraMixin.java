package com.citygarage.mixin;

import com.citygarage.client.Cam;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** В машине камера стоит там, где решили её виды. */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow private float xRot, yRot;
    @Shadow @Final private Quaternionf rotation;
    @Shadow protected abstract void setPosition(Vec3 p);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"))
    private void city_garage$view(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float pt, CallbackInfo ci) {
        Cam.View v = Cam.frame(entity, position, yRot, xRot, pt);
        if (v == null) return;
        setRotation(v.yaw(), v.pitch());
        setPosition(v.pos());
        if (Cam.roll != 0) rotation.rotateZ(-Cam.roll * Mth.DEG_TO_RAD);
    }
}
