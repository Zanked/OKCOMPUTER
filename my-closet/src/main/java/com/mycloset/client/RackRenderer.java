package com.mycloset.client;

import com.mycloset.block.RackBlock;
import com.mycloset.block.RackBlockEntity;
import com.mycloset.block.WideBlock;
import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.money.Money;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Живая вешалка: вещь, на которую смотришь, выезжает к тебе, соседние раздвигаются, на ней качается бирка. */
public final class RackRenderer implements BlockEntityRenderer<RackBlockEntity> {
    private static final float U = Dress.U;

    public RackRenderer(BlockEntityRendererProvider.Context ctx) {}

    static void place(PoseStack pose, net.minecraft.world.level.block.state.BlockState s) {
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-s.getValue(WideBlock.FACING).toYRot()));
        pose.translate(0.5F, 0, 0);
    }

    @Override
    public void render(RackBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (!be.awake && be.linger <= 0) return;
        long t = Util.getMillis();
        float dt = Math.min(0.1F, (t - be.drawn) / 1000F), time = t % 1_000_000 / 50F;
        be.drawn = t;
        int sel = be.awake && Aim.what == Net.RACK && Aim.pos.equals(be.getBlockPos()) ? Aim.arg : -1;
        int[] view = new int[RackBlockEntity.SLOTS];
        for (int i = 0; i < view.length; i++) {
            view[i] = taken(be, i) ? -1 : be.view(i);
            be.out[i] += ((i == sel && view[i] >= 0 ? 1 : 0) - be.out[i]) * (1 - (float) Math.exp(-dt * 9));
            if (be.out[i] < 0.002F) be.out[i] = 0;
            be.swing[i] = Math.max(0, be.swing[i] - dt * 0.9F);
        }
        be.slide *= (float) Math.exp(-dt * 7);
        Vec3 eye = WideBlock.local(be.getBlockState(), be.getBlockPos(), ClientHooks.eye());
        float dir = eye.z >= 0 ? 1 : -1;
        pose.pushPose();
        place(pose, be.getBlockState());
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Dress.Out out = (p, at) -> Mesh.draw(p, at, vc, light, OverlayTexture.NO_OVERLAY);
        for (int i = 0; i < RackBlockEntity.HANGERS; i++) {
            float o = be.out[i], push = 0;
            for (int j = 0; j < RackBlockEntity.HANGERS; j++) if (j != i) push += Math.signum(i - j) * be.out[j] * 1.5F / (1 + 0.5F * (Math.abs(i - j) - 1));
            float x = Mth.clamp(Dress.hangerX(i) + push * U + be.slide * 9.2F * U, -13.2F * U, 13.2F * U);
            pose.pushPose();
            pose.translate(Mth.lerp(o * 0.35F, x, x * 0.8F), Dress.HANGER_Y - o * 0.05F, dir * ease(o) * 0.56F);
            pose.mulPose(Axis.YP.rotationDegrees(90 - dir * 90 * ease(o) + (dir < 0 ? 0 : 0)));
            pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time + i * 9, 1.6F * o) + Mth.sin(time * 0.55F) * 9 * be.swing[i] * be.swing[i]));
            Dress.hang(Cloth.of(view[i]), pose, Mth.lerp(o, Dress.HANG, 0.9F), out);
            pose.popPose();
        }
        for (int i = 0; i < 3; i++) {
            int slot = RackBlockEntity.HANGERS + i;
            Cloth c = Cloth.of(view[slot]);
            if (c == null) continue;
            float o = ease(be.out[slot]);
            pose.pushPose();
            pose.translate(Dress.hatX(i), Dress.SHELF_Y + Dress.sink(c) + o * 0.16F + Math.abs(be.slide) * 0.12F, dir * o * 0.42F);
            if (o > 0) pose.mulPose(Axis.YP.rotationDegrees((dir < 0 ? 180 : 0) * o + Paper.swing(time, 4 * o)));
            float s = Mth.lerp(o, Dress.hat(c), 1);
            pose.scale(s, s, s);
            Dress.draw(c, pose, out);
            pose.popPose();
        }
        for (int i = 0; i < view.length; i++) if (be.out[i] > 0.25F && view[i] >= 0) tag(be, Cloth.of(view[i]), i, dir, time, pose, buf, light);
        pose.popPose();
    }

    /** Эту вещь мы сами сняли на примерку — плечики пока пустые. */
    private static boolean taken(RackBlockEntity be, int slot) {
        Net.Wear v = ClientOutfits.mine();
        if (v == null || !be.shop()) return false;
        Cloth c = Cloth.of(be.view(slot));
        return c != null && slot < RackBlockEntity.HANGERS && v.trial()[c.kind()] == c.index() && !(Aim.what == Net.RACK && Aim.pos.equals(be.getBlockPos()) && Aim.arg == slot && be.swing[slot] <= 0);
    }

    private static void tag(RackBlockEntity be, Cloth c, int slot, float dir, float time, PoseStack pose, MultiBufferSource buf, int light) {
        float o = ease(Mth.clamp((be.out[slot] - 0.25F) / 0.6F, 0, 1));
        boolean hat = slot >= RackBlockEntity.HANGERS, shop = be.shop();
        Net.Wear v = ClientOutfits.mine();
        boolean on = v != null && v.trial()[c.kind()] == c.index();
        pose.pushPose();
        if (hat) pose.translate(Dress.hatX(slot - RackBlockEntity.HANGERS), Dress.SHELF_Y + 0.52F, dir * Math.max(0.80F, 0.48F + Dress.front(c)));
        else pose.translate(Dress.hangerX(slot) * 0.93F, Dress.HANGER_Y - 0.42F, dir * 0.80F);
        if (dir < 0) pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.translate(5.2F * U, 0, 0);
        pose.scale(o, o, o);
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time + 20, 4)));
        Paper.tag(pose, buf, light, List.of(new Paper.Line(c.setName().getString(), Paper.FADED), new Paper.Line(c.partName().getString(), Paper.INK),
                shop ? new Paper.Line(on ? Ui.tr("tag.my_closet.back") : Money.text(c.price()).getString(), on ? Paper.FADED : Paper.RED) : new Paper.Line(Ui.tr("tag.my_closet.own"), Paper.FADED)));
        pose.popPose();
    }

    static float ease(float t) { return t * t * (3 - 2 * t); }

    @Override public int getViewDistance() { return 12; }
    @Override public AABB getRenderBoundingBox(RackBlockEntity be) { return new AABB(be.getBlockPos()).inflate(1.5, 1.2, 1.5); }
}
