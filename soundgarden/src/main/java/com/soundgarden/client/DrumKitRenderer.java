package com.soundgarden.client;

import com.soundgarden.entity.DrumKit;
import com.soundgarden.music.Hit;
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
    private static final String[] BASE = {"kit_cherry", "kit_mint", "kit_honey"}, BIG = {"kit_big_graphite", "kit_big_cherry", "kit_big_sky"};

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
        boolean big = e.big();
        pose.translate(0, 0.002F, (big ? 4.25F : 3) / 16F);
        Baked.draw((big ? BIG : BASE)[e.color()], pose, buf, light);
        long hat = Math.max(e.struck[Hit.HAT], e.struck[Hit.PEDAL]), loose = Math.max(e.struck[Hit.OPEN], e.struck[Hit.HALF]);
        float open = hat >= loose ? 1 : Mth.clamp((now - loose) / 900F, 0, 1);
        part("kit_hat", big ? -10.8F : -9.5F, 13.2F + 0.35F + 0.7F * (1 - open), big ? -2.6F : -3.9F, 0, 0, swing(now, Math.max(e.struck[Hit.HAT], loose), 0.05F, 160), pose, buf, light);
        long ride = Math.max(e.struck[Hit.RIDE], e.struck[Hit.BELL]);
        if (big) {
            part("kit_crash", -9.4F, 24.35F, -13.0F, 14, 9, swing(now, e.struck[Hit.CRASH], 0.30F, 900), pose, buf, light);
            part("kit_crash", 7.4F, 24.95F, -14.0F, 16, -6, swing(now, e.struck[Hit.CRASH2], 0.30F, 900), pose, buf, light);
            part("kit_ride", 12.6F, 20.15F, -8.4F, 16, -14, swing(now, ride, 0.12F, 600), pose, buf, light);
            part("kit_china", 16.0F, 23.75F, -9.6F, 20, -16, swing(now, e.struck[Hit.CHINA], 0.34F, 700), pose, buf, light);
            part("kit_splash", -0.6F, 24.75F, -14.6F, 18, 0, swing(now, e.struck[Hit.SPLASH], 0.36F, 420), pose, buf, light);
            part("kit_beater", 5.0F, 5.1F, -6.2F, 22 - kick(now, e.struck[Hit.KICK]) * 34, 0, 0, pose, buf, light);
            part("kit_beater", -5.0F, 5.1F, -6.2F, 22 - kick(now, e.struck[Hit.KICK2]) * 34, 0, 0, pose, buf, light);
        } else {
            part("kit_crash", -7.0F, 23.35F, -10.8F, 14, 8, swing(now, e.struck[Hit.CRASH], 0.30F, 900), pose, buf, light);
            part("kit_ride", 8.8F, 20.95F, -10.2F, 14, -10, swing(now, ride, 0.12F, 600), pose, buf, light);
            part("kit_beater", 0, 5.1F, -5.95F, 22 - kick(now, e.struck[Hit.KICK]) * 34, 0, 0, pose, buf, light);
        }
        DrumHints.letters(e, 180 - yaw, pose, buf);
        pose.popPose();
    }

    private static float kick(long now, long at) {
        float k = (now - at) / 150F;
        return k < 0 || k > 1 ? 0 : k < 0.2F ? k / 0.2F : 1 - (k - 0.2F) / 0.8F;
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
