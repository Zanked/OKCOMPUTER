package com.garderob.client;

import com.garderob.client.mesh.Mesh;
import com.garderob.wear.Cloth;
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
            if (mesh.has("tail")) tail(mesh.part("tail"), m.body, pose, vc, light, ov, walk, Math.min(1, speed), age);
        }
        c = Cloth.of(s[Cloth.BOTTOM]);
        if (c != null) {
            on(m.body, c, "hips", 0, pose, vc, light, ov);
            on(m.rightLeg, c, "rleg", 0, pose, vc, light, ov);
            on(m.leftLeg, c, "lleg", 0, pose, vc, light, ov);
        }
    }

    static Mesh mesh(Cloth c) { return Mesh.get(Cloth.SETS[c.set()]); }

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
