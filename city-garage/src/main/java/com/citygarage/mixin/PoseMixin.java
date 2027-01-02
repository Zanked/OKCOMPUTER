package com.citygarage.mixin;

import com.citygarage.client.Hands;
import com.citygarage.entity.CarEntity;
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

/** Поза в машине: руки на руле, на коленях или у магнитолы (см. client/Hands), ноги вытянуты; ничего не торчит сквозь капот. На двух колёсах ноги на педалях или подножках. */
@Mixin(HumanoidModel.class)
public abstract class PoseMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart rightArm, leftArm, rightLeg, leftLeg, head, hat, body;

    @Unique private boolean city_garage$moved;

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void city_garage$sit(T e, float a, float b, float age, float yaw, float pitch, CallbackInfo ci) {
        if (!(e instanceof Player) || !(e.getVehicle() instanceof CarEntity c)) {
            if (city_garage$moved) {                                              // у следующей фигурки руки обычные
                rightArm.yScale = leftArm.yScale = rightLeg.yScale = leftLeg.yScale = 1;
                rightArm.xScale = leftArm.xScale = rightArm.zScale = leftArm.zScale = 1;
                city_garage$moved = false;
            }
            return;
        }
        city_garage$moved = true;
        float pt = age - (float) Math.floor(age);
        if (c.kind().bike != null) {
            boolean first = c.left(e);
            Hands.arm(c, first, true, rightArm, pt);
            Hands.arm(c, first, false, leftArm, pt);
            Hands.leg(c, first, true, rightLeg, pt);
            Hands.leg(c, first, false, leftLeg, pt);
            if (Hands.self) head.y = hat.y = body.y = 40000;                 // своя голова и грудь закрыли бы дорогу
            return;
        }
        rightLeg.yScale = leftLeg.yScale = 1;
        rightArm.xScale = leftArm.xScale = rightArm.zScale = leftArm.zScale = 1;
        Hands.pose(c, c.place(e), true, rightArm, pt, Hands.self ? Hands.low : 0);
        Hands.pose(c, c.place(e), false, leftArm, pt, Hands.self ? Hands.low : 0);
        if (Hands.self) head.y = hat.y = 40000;                              // вместе с головой уходят шлем и шапка
        rightLeg.xRot = leftLeg.xRot = -1.42F;
        rightLeg.yRot = 0.10F;
        leftLeg.yRot = -0.10F;
        rightLeg.zRot = leftLeg.zRot = 0;
    }
}
