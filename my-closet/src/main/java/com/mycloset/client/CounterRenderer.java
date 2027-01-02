package com.mycloset.client;

import com.mycloset.block.CounterBlockEntity;
import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.money.Money;
import com.mycloset.net.Net;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Outfit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Продавщица за прилавком: держит наряд дня, смотрит на тебя, машет и печатает чек. */
public final class CounterRenderer implements BlockEntityRenderer<CounterBlockEntity> {
    private static final float U = Dress.U, S = 0.9375F;
    /** Где она стоит (от середины прилавка назад) и где держит наряд дня. */
    static final float STAND = -0.86F, HOLD_X = 5.5F * U * S, HOLD_Z = STAND + 0.60F;

    public CounterRenderer(BlockEntityRendererProvider.Context ctx) {}

    /** Строки чека; пусто — примерки нет. */
    static List<Paper.Line> lines() {
        Net.Wear v = ClientOutfits.mine();
        List<Paper.Line> l = new ArrayList<>();
        if (v == null) return l;
        long sum = 0;
        for (int i : v.trial()) {
            Cloth c = Cloth.of(i);
            if (c == null) continue;
            sum += c.price();
            l.add(new Paper.Line(c.partName().getString(), Paper.INK, Money.text(c.price()).getString()));
        }
        if (l.isEmpty()) return l;
        l.add(0, new Paper.Line(Ui.tr("itemGroup.my_closet"), Paper.FADED));
        long n = ClientHooks.total();
        if (n < sum) l.add(new Paper.Line(Ui.tr("tag.my_closet.sale"), Paper.RED, "-" + Money.text(sum - n).getString()));
        l.add(new Paper.Line(Ui.tr("tag.my_closet.total"), Paper.INK, Money.text(n).getString()));
        l.add(new Paper.Line(Ui.tr(Money.cash() ? "tag.my_closet.pay" : "tag.my_closet.pay_emerald"), Paper.RED));
        return l;
    }

    @Override
    public void render(CounterBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        if (be.getLevel() == null) return;
        float time = be.getLevel().getGameTime() % 100_000 + pt, seed = be.getBlockPos().getX() * 7 + be.getBlockPos().getZ() * 13;
        boolean near = ClientHooks.eye().distanceToSqr(be.getBlockPos().getCenter()) < 14 * 14;
        Mesh m = Mesh.get("seller");
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        float breath = Mth.sin(time * 0.08F + seed), yaw = Mth.lerp(pt, be.yawO, be.yaw), pitch = Mth.lerp(pt, be.pitchO, be.pitch);
        float w = Mth.clamp((be.wave + pt) / 34F, 0, 1), th = Mth.clamp((be.thanks + pt) / 30F, 0, 1);
        float up = Mth.sin(w * Mth.PI), hi = Math.min(1, up * 1.8F), nod = Mth.sin(th * Mth.PI * 4) * (1 - th) * 14;
        pose.pushPose();
        RackRenderer.place(pose, be.getBlockState());
        pose.pushPose();
        pose.translate(0, 0, STAND);
        pose.scale(S, S, S);
        pose.mulPose(Axis.YP.rotationDegrees(yaw * 0.18F));
        part(m, "body", pose, vc, light, 0, 0, 0);
        part(m, "lleg", pose, vc, light, 0, 0, 0);
        part(m, "rleg", pose, vc, light, 0, 0, 0);
        part(m, "rarm", pose, vc, light, Mth.lerp(hi, -38 + breath * 1.2F, -158), 0, Mth.lerp(hi, 14, -8 + Mth.sin((be.wave + pt) * 0.7F) * 16));
        part(m, "larm", pose, vc, light, -98 + breath * 1.2F, 0, -3);
        Mesh.Part head = m.part("head");
        pose.pushPose();
        pose.translate(head.px, head.py + breath * 0.002F, head.pz);
        pose.mulPose(Axis.YP.rotationDegrees(yaw * 0.82F));
        pose.mulPose(Axis.XP.rotationDegrees(pitch + nod));
        pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.03F + seed) * 2.5F + hi * -5));
        Mesh.draw(head, pose.last(), vc, light, OverlayTexture.NO_OVERLAY);
        if (near && ((time + seed) % 83 < 3 || (time + seed) % 211 < 3)) Mesh.draw(m.part("lids"), pose.last(), vc, light, OverlayTexture.NO_OVERLAY);
        Mesh.Part tail = m.part("tail");                                     // коса качается следом за головой
        pose.translate(tail.px - head.px, tail.py - head.py, tail.pz - head.pz);
        pose.mulPose(Axis.XP.rotationDegrees(7 - pitch * 0.7F - nod * 0.5F + breath));
        pose.mulPose(Axis.ZP.rotationDegrees(yaw * 0.12F + Mth.sin(time * 0.05F + seed) * 2));
        Mesh.draw(tail, pose.last(), vc, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        pose.popPose();
        day(be, pose, buf, light, time, breath, near);
        float h = Mth.lerp(pt, be.paperO, be.paper);
        if (h > 0.05F) {                                                     // чек растёт из прорези и чуть отклоняется назад
            pose.pushPose();
            pose.translate(-5.2F * U, 17.1F * U, 0.1F * U);
            pose.mulPose(Axis.XP.rotationDegrees(-9 + Paper.swing(time, 0.7F)));
            pose.scale(1.16F, 1.16F, 1.16F);
            Paper.receipt(pose, buf, light, lines(), h);
            pose.popPose();
        }
        pose.popPose();
    }

    private static void day(CounterBlockEntity be, PoseStack pose, MultiBufferSource buf, int light, float time, float breath, boolean near) {
        Cloth c = new Cloth(ClientHooks.today(), Cloth.TOP);
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        boolean sel = Aim.what == Net.DAY && Aim.pos.equals(be.getBlockPos());
        pose.pushPose();
        pose.translate(HOLD_X, 1.42F + breath * 0.004F, HOLD_Z + (sel ? 0.05F : 0));
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time, sel ? 4 : 2)));
        pose.scale(0.86F, 0.86F, 0.86F);
        Dress.hang(c, pose, 0.72F, (p, at) -> Mesh.draw(p, at, vc, light, OverlayTexture.NO_OVERLAY));
        if (near) {
            pose.translate(5.8F * U, -0.6F * U, 3.4F * U);
            pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(time + 15, 3)));
            pose.scale(0.92F, 0.92F, 0.92F);
            long n = 0;
            for (int k = 0; k < Cloth.KINDS; k++) n += new Cloth(c.set(), k).price();
            Paper.tag(pose, buf, light, List.of(new Paper.Line(Ui.tr("tag.my_closet.day"), Paper.RED), new Paper.Line(c.setName().getString(), Paper.INK), new Paper.Line(Money.text(Outfit.sale(n)).getString(), Paper.RED)));
        }
        pose.popPose();
    }

    private static void part(Mesh m, String name, PoseStack pose, VertexConsumer vc, int light, float x, float y, float z) {
        Mesh.Part p = m.part(name);
        pose.pushPose();
        pose.translate(p.px, p.py, p.pz);
        if (z != 0) pose.mulPose(Axis.ZP.rotationDegrees(z));
        if (x != 0) pose.mulPose(Axis.XP.rotationDegrees(x));
        Mesh.draw(p, pose.last(), vc, light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override public int getViewDistance() { return 48; }
    @Override public AABB getRenderBoundingBox(CounterBlockEntity be) { return new AABB(be.getBlockPos()).inflate(1.6, 1.2, 1.6); }
}
