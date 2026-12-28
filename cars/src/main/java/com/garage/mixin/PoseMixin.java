package com.garage.mixin;

import com.garage.client.Hands;
import com.garage.entity.CarEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Поза в машине: руки на руле, на коленях или у магнитолы (см. client/Hands), ноги вытянуты; ничего не торчит сквозь капот. */
@Mixin(HumanoidModel.class)
public abstract class PoseMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart rightArm, leftArm, rightLeg, leftLeg;

    @Unique private boolean garage$moved;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void garage$sit(T e, float a, float b, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(e instanceof Player) || !(e.getVehicle() instanceof CarEntity c)) {
            if (garage$moved) {                                              // у следующей фигурки руки обычные
                rightArm.yScale = leftArm.yScale = 1;
                garage$moved = false;
            }
            return;
        }
        garage$moved = true;
        float pt = age - (float) Math.floor(age);
        Hands.pose(c, c.left(e), true, rightArm, pt);
        Hands.pose(c, c.left(e), false, leftArm, pt);
        rightLeg.xRot = leftLeg.xRot = -1.42F;
        rightLeg.yRot = 0.10F;
        leftLeg.yRot = -0.10F;
        rightLeg.zRot = leftLeg.zRot = 0;
    }
}
