package com.zanked.dancearcade.mixin;

import com.zanked.dancearcade.client.AirHockeyCameraController;
import com.zanked.dancearcade.client.ClawCameraController;
import com.zanked.dancearcade.client.DanceInputHandler;
import com.zanked.dancearcade.client.DinoCameraController;
import com.zanked.dancearcade.client.MiniArcadeCameraController;
import com.zanked.dancearcade.client.MoleCameraController;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow public abstract Vec3 getPosition();

    @Inject(method = "setup", at = @At("TAIL"))
    private void dancearcade$arcadeCameraZoom(BlockGetter level, Entity entity, boolean detached, boolean thirdPersonReverse, float partialTick, CallbackInfo ci) {
        Vec3 blended = null;
        if (DinoCameraController.isCameraActive()) {
            blended = DinoCameraController.computeBlendedCameraPos(this.getPosition(), partialTick);
        } else if (MoleCameraController.isCameraActive()) {
            blended = MoleCameraController.computeBlendedCameraPos(this.getPosition(), partialTick);
        } else if (AirHockeyCameraController.isCameraActive()) {
            blended = AirHockeyCameraController.computeBlendedCameraPos(this.getPosition(), partialTick);
        } else if (ClawCameraController.isCameraActive()) {
            blended = ClawCameraController.computeBlendedCameraPos(this.getPosition(), partialTick);
        } else if (MiniArcadeCameraController.isCameraActive()) {
            blended = MiniArcadeCameraController.computeBlendedCameraPos(this.getPosition(), partialTick);
        } else if (DanceInputHandler.isCameraActive()) {
            blended = DanceInputHandler.computeBlendedCameraPos(this.getPosition(), partialTick);
        }
        if (blended != null) this.setPosition(blended.x, blended.y, blended.z);
    }
}
