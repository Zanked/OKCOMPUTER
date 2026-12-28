package com.retrotech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.retrotech.RetroTech;
import com.retrotech.client.gen.CourierMesh;
import com.retrotech.entity.CourierCat;
import net.minecraft.client.model.HierarchicalModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * Котик на самокате (сетка — {@code gen.CourierMesh}, в единицах 1/32 блока; колёса и ушки — не коробки, а отдельные грани). Анимации: колёса крутятся по пройденному
 * пути, котик отталкивается лапой и наклоняется на скорости, хвост и уши живут своей жизнью, моргает;
 * у получателя спрыгивает с самоката и протягивает коробку, уезжая — машет лапой.
 */
public class CourierModel extends HierarchicalModel<CourierCat> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "courier"), "main");
    private static final float TEX = 128F;
    private final ModelPart top, scooter, wheelF, wheelB, rider, legL, legR, body, head, earL, earR, lids, armL, armR, tail, tailTip, parcel;

    /** Путь от корня к детали со своими гранями: повороты берутся по очереди. */
    private final ModelPart[] toWheelF, toWheelB, toEarL, toEarR;
    private final Vector3f normal = new Vector3f();

    public CourierModel(ModelPart top) {
        super(RenderType::entityCutout);             // изнанку не рисуем: одинаковые грани спина к спине больше не мигают
        this.top = top;
        ModelPart root = top.getChild("root");
        scooter = root.getChild("scooter");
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
        toWheelF = new ModelPart[] {top, root, scooter, wheelF};
        toWheelB = new ModelPart[] {top, root, scooter, wheelB};
        toEarL = new ModelPart[] {top, root, rider, body, head, earL};
        toEarR = new ModelPart[] {top, root, rider, body, head, earR};
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vc, int light, int overlay, int color) {
        super.renderToBuffer(pose, vc, light, overlay, color);
        quads(pose, vc, light, overlay, color, toWheelF, CourierMesh.WHEEL);
        quads(pose, vc, light, overlay, color, toWheelB, CourierMesh.WHEEL);
        quads(pose, vc, light, overlay, color, toEarL, CourierMesh.EAR_L);
        quads(pose, vc, light, overlay, color, toEarR, CourierMesh.EAR_R);
    }

    private void quads(PoseStack pose, VertexConsumer vc, int light, int overlay, int color, ModelPart[] path, float[] v) {
        pose.pushPose();
        for (ModelPart p : path) p.translateAndRotate(pose);
        PoseStack.Pose at = pose.last();
        for (int q = 0; q < v.length; q += 20) {
            float ax = v[q + 5] - v[q], ay = v[q + 6] - v[q + 1], az = v[q + 7] - v[q + 2], bx = v[q + 10] - v[q], by = v[q + 11] - v[q + 1], bz = v[q + 12] - v[q + 2];
            normal.set(ay * bz - az * by, az * bx - ax * bz, ax * by - ay * bx).normalize();
            at.transformNormal(normal.x, normal.y, normal.z, normal);
            for (int i = q; i < q + 20; i += 5)
                vc.addVertex(at, v[i] / 16F, v[i + 1] / 16F, v[i + 2] / 16F).setColor(color).setUv(v[i + 3] / TEX, v[i + 4] / TEX)
                        .setOverlay(overlay).setLight(light).setNormal(normal.x, normal.y, normal.z);
        }
        pose.popPose();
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

        wheelF.xRot = wheelB.xRot = limb * 1.6F;
        float kick = Math.max(0, Mth.sin(limb * 0.5F)) * speed;
        legR.xRot = kick * 0.95F * ride;
        rider.y -= Math.abs(Mth.sin(limb * 0.5F)) * 0.7F * speed * ride;
        body.xRot = 0.14F * speed * ride;

        // спрыгнул: встаёт сбоку от самоката на землю, самокат — чуть в стороне и на подножке, чтобы руль не лез в мордочку
        float hop = Mth.sin(dm * Mth.PI) * 3F;
        rider.x += 8.5F * dm;
        rider.y += 5F * dm - hop;
        rider.z -= 2F * dm;
        scooter.x -= 8.5F * dm;
        scooter.zRot = -0.1F * dm;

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
