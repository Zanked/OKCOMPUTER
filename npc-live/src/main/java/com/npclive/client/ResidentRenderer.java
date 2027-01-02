package com.npclive.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.npclive.client.ui.Art;
import com.npclive.client.ui.Ink;
import com.npclive.entity.Anim;
import com.npclive.entity.Resident;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Рисует жителя, его бирку с именем, облачко со словами и листок «есть поручение». */
final class ResidentRenderer extends LivingEntityRenderer<Resident, ResidentModel> {
    private final ResidentModel wide, slim;
    private boolean far;

    ResidentRenderer(EntityRendererProvider.Context c) {
        super(c, new ResidentModel(c.bakeLayer(ModelLayers.PLAYER), false), 0.45F);
        wide = model;
        slim = new ResidentModel(c.bakeLayer(ModelLayers.PLAYER_SLIM), true);
        addLayer(new CustomHeadLayer<>(this, c.getModelSet(), c.getItemInHandRenderer()));
        addLayer(new ItemInHandLayer<>(this, c.getItemInHandRenderer()));
    }

    @Override
    public void render(Resident e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        if (e.flag(Resident.HIDDEN) && !e.show.doll) return;
        double d = e.show.doll ? 0 : entityRenderDispatcher.distanceToSqr(e);
        far = d > 30 * 30;
        model = e.look().slim ? slim : wide;
        model.overlays(!far);
        shadowRadius = 0.42F * e.getScale();
        super.render(e, yaw, pt, pose, buf, light);
        if (d < 24 * 24 && !e.show.doll && !Cam.on()) above(e, d, pt, pose, buf, light);
    }

    @Override public ResourceLocation getTextureLocation(Resident e) { return Skins.of(e, far); }
    @Override protected boolean shouldShowName(Resident e) { return false; }
    @Override protected float getFlipDegrees(Resident e) { return 0; }

    @Override
    protected void setupRotations(Resident e, PoseStack pose, float age, float yaw, float pt, float scale) {
        super.setupRotations(e, pose, age, yaw, pt, scale);
        float[] p = ResidentModel.pose(e, 0, 0, age);
        if (p[Poses.TILT] != 0) pose.mulPose(Axis.ZP.rotation(p[Poses.TILT]));
        float f = p[Poses.FLAT];
        if (f > 0) {                                                         // лежит на спине, головой назад
            pose.translate(0, 0.14F * f, 0.9F * f);
            pose.mulPose(Axis.XP.rotationDegrees(-90 * f));
        }
    }

    /** Обычный размер игрока в игре — пятнадцать шестнадцатых. */
    @Override protected void scale(Resident e, PoseStack pose, float pt) { pose.scale(0.9375F, 0.9375F, 0.9375F); }

    // ---------------------------------------------------------------- над головой
    private void above(Resident e, double d, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        boolean say = !e.show.bubble.isEmpty() && e.tickCount < e.show.bubbleEnd, name = !say && d < 9 * 9 && e.flag(Resident.NAME) && !e.title().isEmpty();
        if (!say && !name && !e.show.mark) return;
        Anim a = e.anim();
        float top = (a.sit ? 1.42F : a == Anim.SLEEP ? 0.55F : 2.02F) * e.getScale() + 0.06F;
        pose.pushPose();
        pose.translate(0, top, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        float k = 0.0125F * Math.max(0.8F, (float) Math.sqrt(e.getScale()));
        pose.scale(k, -k, k);
        if (say) bubble(e, pt, pose, buf);
        else {
            if (name) {
                Font f = Minecraft.getInstance().font;
                Component n = Ink.title(e.title()), j = Ink.text(e.job());
                int w = Math.max(f.width(n), e.job().isEmpty() ? 0 : f.width(j)) + 14, h = e.job().isEmpty() ? 17 : 29;
                int al = (int) (255 * Mth.clamp((9 - Math.sqrt(d)) / 2, 0.05, 1));
                nine(pose, buf, "btn", -w / 2, -h, w, h, al << 24 | 0xFFFFFF, light);
                Matrix4f m = pose.last().pose();
                f.drawInBatch(n, -f.width(n) / 2F, -h + 5, al << 24 | Ink.INK, false, m, buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
                if (!e.job().isEmpty()) f.drawInBatch(j, -f.width(j) / 2F, -h + 17, al << 24 | Ink.SOFT, false, m, buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
                pose.translate(0, -h - 4, 0);
            }
            if (e.show.mark) {
                float y = Mth.sin((e.tickCount + pt) * 0.11F) * 2;
                nine(pose, buf, "i_quest", -9, (int) (-20 + y), 18, 18, -1, LightTexture.FULL_BRIGHT);
            }
        }
        pose.popPose();
    }

    private static void bubble(Resident e, float pt, PoseStack pose, MultiBufferSource buf) {
        Font f = Minecraft.getInstance().font;
        List<net.minecraft.util.FormattedCharSequence> l = f.split(Ink.text(e.show.bubble), 130);
        int w = 0, n = Math.min(6, l.size());
        for (int i = 0; i < n; i++) w = Math.max(w, f.width(l.get(i)));
        w += 16;
        int h = n * 13 + 9;
        float in = Mth.clamp((e.tickCount + pt - e.show.bubbleStart) / 5F, 0, 1), s = 0.6F + 0.4F * (1 - (1 - in) * (1 - in));
        pose.scale(s, s, s);
        nine(pose, buf, "sticker", -w / 2, -h - 5, w, h, -1, LightTexture.FULL_BRIGHT);
        nine(pose, buf, "nib", -5, -7, 10, 7, -1, LightTexture.FULL_BRIGHT);
        for (int i = 0; i < n; i++) f.drawInBatch(l.get(i), -w / 2F + 8, -h + 1 + i * 13, 0xFF000000 | Ink.INK, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
    }

    /** Рисунок из окон, но в мире. */
    private static void nine(PoseStack pose, MultiBufferSource buf, String name, int x, int y, int w, int h, int color, int light) {
        Art.Pic p = Art.get(name);
        VertexConsumer vc = buf.getBuffer(RenderType.text(p.file()));
        Matrix4f m = pose.last().pose();
        Ink.nine(p, x, y, w, h, (x0, y0, x1, y1, u0, v0, u1, v1) -> {
            vc.addVertex(m, x0, y0, 0).setColor(color).setUv(u0, v0).setLight(light);
            vc.addVertex(m, x0, y1, 0).setColor(color).setUv(u0, v1).setLight(light);
            vc.addVertex(m, x1, y1, 0).setColor(color).setUv(u1, v1).setLight(light);
            vc.addVertex(m, x1, y0, 0).setColor(color).setUv(u1, v0).setLight(light);
        });
    }
}
