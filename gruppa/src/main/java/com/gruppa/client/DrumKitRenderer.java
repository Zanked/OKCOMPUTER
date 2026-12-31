package com.gruppa.client;

import com.gruppa.entity.DrumKit;
import com.gruppa.music.Hit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Установка: неподвижная часть одним куском, тарелки и колотушка качаются от ударов. */
final class DrumKitRenderer extends EntityRenderer<DrumKit> {
    private static final String[] BASE = {"kit_cherry", "kit_mint", "kit_honey"};

    DrumKitRenderer(EntityRendererProvider.Context c) {
        super(c);
        shadowRadius = 0;
    }

    @Override
    public void render(DrumKit e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        super.render(e, yaw, pt, pose, buf, light);
        long now = Util.getMillis();
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(180 - yaw));
        float hurt = e.getHurtTime() - pt;
        if (hurt > 0) pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(hurt) * hurt * Math.max(0, e.getDamage() - pt) / 40 * e.getHurtDir()));
        pose.translate(0, 0.002F, 3 / 16F);
        Baked.draw(BASE[e.color()], pose, buf, light);
        float open = Mth.clamp((now - e.struck[Hit.OPEN]) / 900F, 0, 1);
        if (Math.max(Math.max(e.struck[Hit.HAT], e.struck[Hit.PEDAL]), 0) >= e.struck[Hit.OPEN]) open = 1;
        part("kit_hat", -9.0F, 13.2F + 0.35F + 0.7F * (1 - open), -4.2F, 0, 0, swing(now, Math.max(e.struck[Hit.HAT], e.struck[Hit.OPEN]), 0.05F, 160), pose, buf, light);
        part("kit_crash", -7.0F, 23.35F, -10.8F, 14, 8, swing(now, e.struck[Hit.CRASH], 0.30F, 900), pose, buf, light);
        part("kit_ride", 8.8F, 20.95F, -10.2F, 14, -10, swing(now, Math.max(e.struck[Hit.RIDE], e.struck[Hit.BELL]), 0.12F, 600), pose, buf, light);
        float k = (now - e.struck[Hit.KICK]) / 150F, kick = k < 0 || k > 1 ? 0 : k < 0.2F ? k / 0.2F : 1 - (k - 0.2F) / 0.8F;
        part("kit_beater", 0, 4.75F + 0.35F, -4.4F, 22 - kick * 34, 0, 0, pose, buf, light);
        pose.popPose();
    }

    private static float swing(long now, long at, float a, float decay) {
        float t = now - at;
        return t < 0 || t > decay * 5 ? 0 : a * (float) Math.exp(-t / decay) * Mth.sin(t / 48F);
    }

    private static void part(String n, float x, float y, float z, float rx, float rz, float swing, PoseStack pose, MultiBufferSource buf, int light) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.mulPose(Axis.XP.rotation(rx * Mth.DEG_TO_RAD + swing));
        pose.mulPose(Axis.ZP.rotation(rz * Mth.DEG_TO_RAD + swing * 0.5F));
        Baked.draw(n, pose, buf, light);
        pose.popPose();
    }

    @Override public ResourceLocation getTextureLocation(DrumKit e) { return TextureAtlas.LOCATION_BLOCKS; }
}
