package com.soundgarden.client;

import com.soundgarden.entity.Stand;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Рояль, пианино, арфа, литавры и ударные оркестра: каждый — одним куском, от ударов чуть вздрагивает. */
final class StandRenderer extends EntityRenderer<Stand> {
    StandRenderer(EntityRendererProvider.Context c) {
        super(c);
        shadowRadius = 0;
    }

    @Override
    public void render(Stand e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        super.render(e, yaw, pt, pose, buf, light);
        int k = e.kind();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float hurt = e.getHurtTime() - pt;
        if (hurt > 0) pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(hurt) * hurt * Math.max(0, e.getDamage() - pt) / 40 * e.getHurtDir()));
        pose.translate(0, 0.002F, Stand.SHIFT[k] / 16);
        if (k >= Stand.TIMPANI) {
            long now = Util.getMillis(), last = 0;
            for (long t : e.struck) last = Math.max(last, t);
            float j = Math.max(0, 1 - (now - last) / 120F);
            if (j > 0) pose.mulPose(Axis.XP.rotation(Mth.sin((now - last) * 0.09F) * j * 0.008F));
        }
        Baked.draw("big_" + Stand.NAMES[k], pose, buf, light);
        pose.popPose();
    }

    @Override public ResourceLocation getTextureLocation(Stand e) { return TextureAtlas.LOCATION_BLOCKS; }
}
