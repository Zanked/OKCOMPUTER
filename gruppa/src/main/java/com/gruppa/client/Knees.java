package com.gruppa.client;

import com.gruppa.Gruppa;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Ноги с коленями для тех, кто сидит: бедро лежит на стуле, голень стоит на полу. Краски берутся из того же скина, что и у прямых ног. */
final class Knees {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Gruppa.id("knees"), "main");
    /** На сколько пикселей садится тот, кто на стуле. */
    static final float DROP = 4;
    private static ModelPart root;

    static LayerDefinition mesh() {
        MeshDefinition m = new MeshDefinition();
        int[][] uv = {{0, 16}, {0, 32}, {16, 48}, {0, 48}};
        for (int i = 0; i < 4; i++) {
            CubeDeformation d = new CubeDeformation(i % 2 == 0 ? 0 : 0.25F);
            m.getRoot().addOrReplaceChild("thigh" + i, CubeListBuilder.create().texOffs(uv[i][0], uv[i][1]).addBox(-2, 0, -2, 4, 8, 4, d), PartPose.ZERO);
            m.getRoot().addOrReplaceChild("shin" + i, CubeListBuilder.create().texOffs(uv[i][0], uv[i][1] + 2).addBox(-2, 0, -2, 4, 10, 4, d), PartPose.ZERO);
        }
        return LayerDefinition.create(m, 64, 64);
    }

    static void bake(ModelPart p) { root = p; }

    /** Прямые ноги спрятать: вместо них нарисует слой. Поверх доспехов не рисуем — там ноги остаются прямыми. */
    static void bend(HumanoidModel<?> m, LivingEntity e) {
        if (!fits(e)) return;
        m.rightLeg.visible = m.leftLeg.visible = false;
        if (m instanceof net.minecraft.client.model.PlayerModel<?> p) p.rightPants.visible = p.leftPants.visible = false;
    }

    static boolean fits(LivingEntity e) { return root != null && e.getItemBySlot(EquipmentSlot.LEGS).isEmpty() && e.getItemBySlot(EquipmentSlot.FEET).isEmpty(); }

    /** @param floor где пол в осях модели; hip — на сколько бёдра выдвинуты вперёд от таза */
    static void draw(HumanoidModel<?> m, PoseStack pose, VertexConsumer v, int light, int overlay, float floor) {
        for (int s = 0; s < 2; s++) {
            ModelPart leg = s == 0 ? m.rightLeg : m.leftLeg;
            float yaw = leg.yRot, x = s == 0 ? -1.9F : 1.9F, kx = -(float) Math.sin(yaw) * 6, kz = -(float) Math.cos(yaw) * 6;
            for (int k = 0; k < 2; k++) {
                ModelPart t = root.getChild("thigh" + (s * 2 + k)), h = root.getChild("shin" + (s * 2 + k));
                t.setPos(x - kx / 3, 12, -kz / 3);                          // бедро начинается чуть позади таза: щели под корпусом нет
                t.xRot = -(float) Math.PI / 2;
                t.yRot = yaw;
                t.zRot = 0;
                h.setPos(x + kx, 10, kz);
                h.yRot = yaw;
                h.yScale = (floor - 10) / 10;
                t.render(pose, v, light, overlay);
                h.render(pose, v, light, overlay);
            }
        }
    }

    private Knees() {}
}
