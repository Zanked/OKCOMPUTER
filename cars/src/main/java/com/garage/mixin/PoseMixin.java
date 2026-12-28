package com.garage.mixin;

import com.garage.entity.CarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поза в машине: водитель держит руль, пассажир — руки на коленях; ничего не торчит сквозь капот. */
@Mixin(HumanoidModel.class)
public abstract class PoseMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart rightArm, leftArm, rightLeg, leftLeg;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void garage$sit(T e, float a, float b, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(e instanceof Player) || !(e.getVehicle() instanceof CarEntity c)) return;
        boolean drives = c.left(e);
        float turn = drives ? c.steer * 0.012F : 0;
        rightArm.xRot = (drives ? -0.98F : -0.52F) - turn;
        leftArm.xRot = (drives ? -0.98F : -0.52F) + turn;
        rightArm.yRot = drives ? -0.22F : -0.10F;
        leftArm.yRot = -rightArm.yRot;
        rightArm.zRot = leftArm.zRot = 0;
        rightLeg.xRot = leftLeg.xRot = -1.42F;
        rightLeg.yRot = 0.10F;
        leftLeg.yRot = -0.10F;
        rightLeg.zRot = leftLeg.zRot = 0;
    }
}
