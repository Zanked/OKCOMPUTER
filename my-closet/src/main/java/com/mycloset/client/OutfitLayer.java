package com.mycloset.client;

import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.wear.Cloth;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;

/** Одежда на игроке: тонкие оболочки, привязанные к его рукам, ногам и голове, — повторяют любое движение. */
public final class OutfitLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private final boolean slim;

    public OutfitLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent, boolean slim) {
        super(parent);
        this.slim = slim;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buf, int light, AbstractClientPlayer p, float walk, float speed, float pt, float age, float yaw, float pitch) {
        int[] s = ClientOutfits.seen(p);
        if (s == null || p.isInvisible() && p.isInvisibleTo(Minecraft.getInstance().player)) return;
        PlayerModel<AbstractClientPlayer> m = getParentModel();
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        int ov = LivingEntityRenderer.getOverlayCoords(p, 0);
        Cloth c = Cloth.of(s[Cloth.HEAD]);
        if (c != null) on(m.head, c, "head", 0, pose, vc, light, ov);
        c = Cloth.of(s[Cloth.TOP]);
        if (c != null) {
            on(m.body, c, "body", 0, pose, vc, light, ov);
            on(m.rightArm, c, "rarm", slim ? -1 : 0, pose, vc, light, ov);
            on(m.leftArm, c, "larm", slim ? 1 : 0, pose, vc, light, ov);
            Mesh mesh = mesh(c);
            if (mesh.has("tail") && s[Cloth.BACK] < 0) tail(mesh.part("tail"), m.body, pose, vc, light, ov, walk, Math.min(1, speed), age);
        }
        c = Cloth.of(s[Cloth.BOTTOM]);
        if (c != null) {
            on(m.body, c, "hips", 0, pose, vc, light, ov);
            on(m.rightLeg, c, "rleg", 0, pose, vc, light, ov);
            on(m.leftLeg, c, "lleg", 0, pose, vc, light, ov);
        }
        c = Cloth.of(s[Cloth.BACK]);
        if (c != null && m.body.visible && !p.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
            on(m.body, c, "straps", 0, pose, vc, light, ov);
            pose.pushPose();
            m.body.translateAndRotate(pose);
            pose.scale(1, -1, -1);
            pose.translate(0, -0.2F / 16, -2.36F / 16);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            float run = Math.min(1, speed);
            pose.mulPose(Axis.XP.rotationDegrees(-Mth.abs(Mth.cos(walk * 0.6662F)) * 3 * run));      // подпрыгивает на бегу
            Dress.bag(c, pose, 0, Mth.sin(age * 0.07F) * 6 + Mth.cos(walk * 0.6662F) * 18 * run, (part, at) -> Mesh.draw(part, at, vc, light, ov, true));
            pose.popPose();
        }
    }

    static Mesh mesh(Cloth c) { return Mesh.get(c.mesh()); }

    /** @param slim 0 — обычная рука, ±1 — тонкая левая или правая */
    static void on(ModelPart bone, Cloth c, String part, int slim, PoseStack pose, VertexConsumer vc, int light, int ov) {
        if (!bone.visible) return;
        pose.pushPose();
        bone.translateAndRotate(pose);
        pose.scale(1, -1, -1);
        if (slim != 0) {                                                     // тонкая рука: рукав уже, ось — ближе к плечу
            pose.translate(slim * 0.5F / 16, 0, 0);
            pose.scale(0.79F, 1, 1);
            pose.translate(-slim / 16F, 0, 0);
        }
        Mesh.draw(mesh(c).part(part), pose.last(), vc, light, ov, true);
        pose.popPose();
    }

    /** Хвост отстаёт и покачивается: стоишь — чуть-чуть, идёшь — сильнее. */
    private static void tail(Mesh.Part t, ModelPart body, PoseStack pose, VertexConsumer vc, int light, int ov, float walk, float speed, float age) {
        pose.pushPose();
        body.translateAndRotate(pose);
        pose.scale(1, -1, -1);
        pose.translate(t.px, t.py, t.pz);
        pose.mulPose(Axis.YP.rotationDegrees(Mth.sin(age * 0.07F) * 5 + Mth.cos(walk * 0.6662F) * 16 * speed));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(age * 0.05F) * 2 + speed * 8));
        Mesh.draw(t, pose.last(), vc, light, ov, true);
        pose.popPose();
    }

    /** Рукав от первого лица. */
    public static void hand(AbstractClientPlayer p, ModelPart arm, boolean right, boolean slim, PoseStack pose, MultiBufferSource buf, int light) {
        int[] s = ClientOutfits.seen(p);
        Cloth c = s == null ? null : Cloth.of(s[Cloth.TOP]);
        if (c != null) on(arm, c, right ? "rarm" : "larm", !slim ? 0 : right ? -1 : 1, pose, buf.getBuffer(Sheets.cutoutBlockSheet()), light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);
    }
}
