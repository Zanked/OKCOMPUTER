package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.entity.Person;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

/** Музыканты и зрители: обычная фигурка игрока со своими движениями, моргает и улыбается. */
final class PersonRenderer extends LivingEntityRenderer<Person, PersonRenderer.Model> {
    private static final Map<String, ResourceLocation> PICS = new HashMap<>();

    static final class Model extends PlayerModel<Person> {
        Model(ModelPart root) { super(root, false); }

        @Override
        public void setupAnim(Person e, float swing, float amount, float age, float yaw, float pitch) {
            head.zRot = body.zRot = 0;                                    // модель одна на всех, а наклон головы игра сама не сбрасывает
            super.setupAnim(e, swing, amount, age, yaw, pitch);
            Poses.apply(this, e, amount);
            if (!e.artist()) Poses.fan(this, e, age, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
            hat.copyFrom(head);
            jacket.copyFrom(body);
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);
            leftPants.copyFrom(leftLeg);
        }
    }

    PersonRenderer(EntityRendererProvider.Context c) {
        super(c, new Model(c.bakeLayer(ModelLayers.PLAYER)), 0.42F);
        addLayer(new ItemInHandLayer<>(this, c.getItemInHandRenderer()));
        addLayer(new InstrumentLayer<>(this));
    }

    @Override
    protected void setupRotations(Person e, PoseStack pose, float age, float yaw, float pt, float scale) {
        if (!e.artist()) pose.translate(0, Poses.hop(e, pt), 0);
        super.setupRotations(e, pose, age, yaw, pt, scale);
    }

    @Override protected void scale(Person e, PoseStack pose, float pt) { pose.scale(0.9375F, 0.9375F, 0.9375F); }
    @Override protected boolean shouldShowName(Person e) { return e.hasCustomName() && super.shouldShowName(e); }

    @Override
    public ResourceLocation getTextureLocation(Person e) {
        int t = Math.floorMod(e.tickCount + e.getId() * 13, 100000);
        PlayState s = e.artist() ? Band.of(e) : null;
        boolean joy = e.clap > 0.5F || e.dance > 0.5F && (t / 90 + e.getId()) % 3 != 0 || s != null && s.heat > 0.6F && (t / 70 + e.getId()) % 3 == 0;
        float open = s != null && s.inst == com.gruppa.music.Hit.VOICE ? s.mouth * (0.72F + 0.28F * net.minecraft.util.Mth.sin((e.tickCount + e.getId()) * 0.9F)) : 0;
        String n = e.lookName() + (open > 0.68F ? "_shout" : open > 0.22F ? "_sing" : joy ? "_joy" : t % 83 < 3 ? "_blink" : "");
        return PICS.computeIfAbsent(n, k -> Gruppa.id("textures/entity/people/" + k + ".png"));
    }
}
