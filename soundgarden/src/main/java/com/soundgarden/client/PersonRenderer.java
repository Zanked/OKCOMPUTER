package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.entity.Person;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** Музыканты и зрители: обычная фигурка игрока со своими движениями, моргает и улыбается. */
final class PersonRenderer extends LivingEntityRenderer<Person, PersonRenderer.Model> {
    private static final Map<String, ResourceLocation> PICS = new HashMap<>();

    static final class Model extends PlayerModel<Person> {
        Model(ModelPart root) { super(root, false); }

        @Override
        public void setupAnim(Person e, float swing, float amount, float age, float yaw, float pitch) {
            rightLeg.visible = leftLeg.visible = rightPants.visible = leftPants.visible = true;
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
        addLayer(new Phone(this));
    }

    @Override
    protected void setupRotations(Person e, PoseStack pose, float age, float yaw, float pt, float scale) {
        Crowd.Move v = e.artist() ? null : Poses.shift(e, pt);
        if (v == null) {
            float down = e.artist() ? Play.drop(e, pt) : 0;
            if (down > 0) pose.translate(0, -down, 0);
            super.setupRotations(e, pose, age, yaw, pt, scale);
            if (e.artist()) Tricks.move(pose, e, pt);
            return;
        }
        pose.translate(v.x(), v.y(), v.z());
        super.setupRotations(e, pose, age, Float.isNaN(v.yaw()) ? yaw : v.yaw(), pt, scale);
        if (v.lie() > 0) {
            pose.translate(0, 0.12F * v.lie(), -0.9F * v.lie());
            pose.mulPose(Axis.XP.rotationDegrees(90 * v.lie()));
        }
    }

    /** Музыкант в луче освещён лучом, даже если вокруг ночь. */
    @Override protected int getBlockLightLevel(Person e, BlockPos p) { return e.artist() ? Math.max(super.getBlockLightLevel(e, p), Lights.onStar(e)) : super.getBlockLightLevel(e, p); }

    @Override
    public void render(Person e, float yaw, float pt, PoseStack pose, MultiBufferSource buf, int light) {
        super.render(e, yaw, pt, pose, buf, light);
        if (e.bravo > 0.3F && e.getId() % 3 == (int) (Poses.chant(e) / 4) % 3) shout(e, "crowd.soundgarden.bravo", e.bravo, pose, buf);
        if (e.chant > 0.3F && e.getId() % 3 == (int) (Poses.chant(e) / 4) % 3) shout(e, "crowd.soundgarden.encore", e.chant, pose, buf);
        float wow = e.artist() ? 0 : Crowd.hype(e) * e.dance;
        if (wow > 0.25F && Crowd.loud() && e.getId() % 4 == 0 && e.chant + e.bravo < 0.1F) word(Component.translatable("crowd.soundgarden.wow" + e.getId() / 4 % 3), e, 0.027F * Math.min(1, (wow - 0.25F) * 2.4F), 0.1F, pose, buf);
    }

    /** «Ещё!» над головой: появляется у каждого третьего по очереди. */
    private void shout(Person e, String what, float on, PoseStack pose, MultiBufferSource buf) {
        double t = Poses.chant(e) % 4;
        float pop = (float) Math.min(1, t * 3) * (float) Math.min(1, (4 - t) * 3) * on, k = 0.026F * pop * (1 + 0.10F * (float) Math.max(0, Math.cos(t * Math.PI)));
        word(Component.translatable(what), e, k, 0.1F * (float) Math.min(1, t), pose, buf);
    }

    private void word(Component s, Person e, float k, float up, PoseStack pose, MultiBufferSource buf) {
        if (k < 0.004F) return;
        var f = getFont();
        pose.pushPose();
        pose.translate(0, 2.18 + up, 0);
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.scale(k, -k, k);
        f.drawInBatch8xOutline(s.getVisualOrderText(), -f.width(s) / 2F, -4, new int[]{0xFFFFC44A, 0xFFF5E9CE, 0xFFFF9AA8}[e.getId() / 3 % 3], 0xFF2A1C1A, pose.last().pose(), buf, LightTexture.FULL_BRIGHT);
        pose.popPose();
    }

    /** Телефон с фонариком в поднятой руке. */
    private static final class Phone extends RenderLayer<Person, Model> {
        Phone(PersonRenderer r) { super(r); }

        @Override
        public void render(PoseStack pose, MultiBufferSource buf, int light, Person e, float swing, float amount, float pt, float age, float yaw, float pitch) {
            float k = Poses.phone(e, pt);
            if (k < 0.5F || Crowd.diving(e)) return;
            float flash = Crowd.flash(e);
            pose.pushPose();
            getParentModel().rightArm.translateAndRotate(pose);
            pose.translate(-1F / 16, 9.4F / 16, -0.4F / 16);               // кисть: телефон торчит вдоль руки, экраном к хозяину
            Baked.draw("phone", pose, buf, light);
            pose.translate(0, 2.15F / 16, -0.34F / 16);
            Glow.torch(pose.last().pose().getTranslation(new org.joml.Vector3f()), k * (1 + flash));   // огонёк дорисует общий проход света
            pose.popPose();
        }
    }

    /** В рисунках людей нет полупрозрачных точек: сортировать их грани незачем. */
    @Override
    protected net.minecraft.client.renderer.RenderType getRenderType(Person e, boolean seen, boolean ghost, boolean glow) { return seen && !ghost && !Baked.old ? net.minecraft.client.renderer.RenderType.entityCutoutNoCull(getTextureLocation(e)) : super.getRenderType(e, seen, ghost, glow); }

    @Override protected void scale(Person e, PoseStack pose, float pt) { pose.scale(0.9375F, 0.9375F, 0.9375F); }
    @Override protected boolean shouldShowName(Person e) { return e.hasCustomName() && super.shouldShowName(e); }

    @Override
    public ResourceLocation getTextureLocation(Person e) {
        int t = Math.floorMod(e.tickCount + e.getId() * 13, 100000);
        PlayState s = e.artist() ? Band.of(e) : null;
        boolean joy = !e.artist() && Crowd.hype(e) > 0.4F || s != null && s.trick != null || e.clap > 0.5F || e.dance > 0.5F && (t / 90 + e.getId()) % 3 != 0 || s != null && s.heat > 0.6F && (t / 70 + e.getId()) % 3 == 0;
        float open = s != null && (s.inst == com.soundgarden.music.Hit.VOICE || s.inst == com.soundgarden.music.Hit.OPERA) ? s.mouth * (0.72F + 0.28F * net.minecraft.util.Mth.sin((e.tickCount + e.getId()) * 0.9F)) : 0;
        int mouth = s == null ? 0 : s.face(open);
        String n = e.lookName() + (mouth == 2 ? "_shout" : mouth == 1 ? "_sing" : joy ? "_joy" : t % 83 < 3 ? "_blink" : "");
        return PICS.computeIfAbsent(n, k -> Soundgarden.id("textures/entity/people/" + k + ".png"));
    }
}
