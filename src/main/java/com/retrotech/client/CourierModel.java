package com.retrotech.client;

import com.retrotech.RetroTech;
import com.retrotech.entity.CourierCat;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Котик на самокате (сетка — {@code gen.CourierMesh}, в единицах 1/32 блока). Анимации: колёса крутятся по пройденному
 * пути, котик отталкивается лапой и наклоняется на скорости, хвост и уши живут своей жизнью, моргает;
 * у получателя спрыгивает с самоката и протягивает коробку, уезжая — машет лапой.
 */
public class CourierModel extends HierarchicalModel<CourierCat> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "courier"), "main");
    private final ModelPart top, wheelF, wheelB, rider, legL, legR, body, head, earL, earR, lids, armL, armR, tail, tailTip, parcel;

    public CourierModel(ModelPart top) {
        this.top = top;
        ModelPart root = top.getChild("root");
        ModelPart scooter = root.getChild("scooter");
        wheelF = scooter.getChild("wheel_f");
        wheelB = scooter.getChild("wheel_b");
        rider = root.getChild("rider");
        legL = rider.getChild("leg_l");
        legR = rider.getChild("leg_r");
        body = rider.getChild("body");
        parcel = rider.getChild("parcel");
        head = body.getChild("head");
        earL = head.getChild("ear_l");
        earR = head.getChild("ear_r");
        lids = head.getChild("lids");
        armL = body.getChild("arm_l");
        armR = body.getChild("arm_r");
        tail = body.getChild("tail");
        tailTip = tail.getChild("tail_tip");
    }

    @Override
    public ModelPart root() {
        return top;
    }

    @Override
    public void setupAnim(CourierCat cat, float limb, float amount, float age, float yaw, float pitch) {
        top.getAllParts().forEach(ModelPart::resetPose);
        float pt = age - cat.tickCount;
        float dm = cat.dismount(pt);
        float ride = 1 - dm;
        float speed = Math.min(1, amount * 2.5F);

        wheelF.xRot = wheelB.xRot = -limb * 1.6F;
        float kick = Math.max(0, Mth.sin(limb * 0.5F)) * speed;
        legR.xRot = kick * 0.95F * ride;
        rider.y -= Math.abs(Mth.sin(limb * 0.5F)) * 0.7F * speed * ride;
        body.xRot = 0.14F * speed * ride;

        // спрыгнул: встаёт сбоку от самоката на землю
        float hop = Mth.sin(dm * Mth.PI) * 3F;
        rider.x += 9F * dm;
        rider.y += 7F * dm - hop;
        rider.z -= 3F * dm;

        armL.xRot = armR.xRot = Mth.lerp(dm, -1.5F, -1.2F);
        armL.zRot = Mth.lerp(dm, -0.08F, -0.12F);
        armR.zRot = Mth.lerp(dm, 0.08F, 0.12F);
        parcel.visible = dm > 0.35F && cat.state() != CourierCat.LEAVING;
        if (cat.state() == CourierCat.LEAVING) {      // уезжает и машет
            armR.xRot = -2.7F;
            armR.zRot = 0.35F + Mth.sin(age * 0.9F) * 0.35F;
        }

        head.yRot = yaw * Mth.DEG_TO_RAD * 0.7F;
        head.xRot = pitch * Mth.DEG_TO_RAD * 0.6F;
        head.zRot = Mth.sin(age * 0.09F) * 0.1F * dm;          // ждёт и наклоняет голову: «это тебе!»
        tail.yRot = Mth.sin(age * 0.16F) * 0.35F;
        tailTip.xRot += Mth.sin(age * 0.21F) * 0.18F;
        float twitch = age % 90F;
        if (twitch < 6) earL.zRot += Mth.sin(twitch * 1.05F) * 0.3F;
        float twitch2 = (age + 41) % 120F;
        if (twitch2 < 6) earR.zRot -= Mth.sin(twitch2 * 1.05F) * 0.3F;
        lids.visible = age % 76F < 3F || (age + 29) % 151F < 3F;
    }
}
