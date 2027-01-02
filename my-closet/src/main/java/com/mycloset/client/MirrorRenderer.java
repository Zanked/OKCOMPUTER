package com.mycloset.client;

import com.mycloset.block.MirrorBlockEntity;
import com.mycloset.client.mesh.Dress;
import com.mycloset.client.mesh.Mesh;
import com.mycloset.money.Money;
import com.mycloset.wear.Cloth;
import com.mycloset.wear.Shops;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/** Живое на зеркале: лампочки, отражение и бирка с названием наряда. */
public final class MirrorRenderer implements BlockEntityRenderer<MirrorBlockEntity> {
    static final int LAMPS = 11;
    /** Стекло: половина ширины, низ, верх и глубина, в блоках. */
    static final float GW = 13.5F / 16, G0 = 3F / 16, G1 = 30F / 16, GZ = -6.7F / 16;

    public MirrorRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(MirrorBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        float w = Mth.lerp(pt, be.wakeO, be.wake);
        if (w <= 0) return;
        pose.pushPose();
        RackRenderer.place(pose, be.getBlockState());
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        Mesh m = Mesh.get("mirror");
        for (int i = 0; i < Math.min(LAMPS, Math.round(w * LAMPS)); i++) Mesh.draw(m.part("lamp" + i), pose.last(), vc, Mesh.FULL_LIGHT, OverlayTexture.NO_OVERLAY);
        float a = Mth.clamp((w - 0.35F) / 0.4F, 0, 1);
        if (Reflection.active == be && Reflection.ready() && a > 0.02F) {
            VertexConsumer t = buf.getBuffer(RenderType.text(Reflection.ID));
            int c = (int) (a * 255) << 24 | 0xFFFFFF;
            float z = GZ + 0.004F;
            // картинка снята из-за стекла, поэтому слева направо она перевёрнута
            t.addVertex(pose.last().pose(), -GW, G0, z).setColor(c).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
            t.addVertex(pose.last().pose(), GW, G0, z).setColor(c).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
            t.addVertex(pose.last().pose(), GW, G1, z).setColor(c).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
            t.addVertex(pose.last().pose(), -GW, G1, z).setColor(c).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
            if (a > 0.9F && be.getLevel() != null && Shops.near(be.getLevel(), be.getBlockPos()) != null) tag(pose, buf, light);
        }
        pose.popPose();
    }

    /** Бирка на нижней лампочке: что сейчас надето. */
    private static void tag(PoseStack pose, MultiBufferSource buf, int light) {
        var v = ClientOutfits.mine();
        if (v == null) return;
        int set = -1, n = 0;
        for (int i : v.trial()) if (Cloth.of(i) != null) {
            n++;
            int s = Cloth.of(i).set();
            set = set == -1 || set == s ? s : -2;
        }
        long sum = ClientHooks.total();
        pose.pushPose();
        pose.translate(12.4F * Dress.U, 9.2F * Dress.U, -4.2F * Dress.U);
        pose.mulPose(Axis.ZP.rotationDegrees(Paper.swing(Util.getMillis() % 1_000_000 / 50F, 2.5F)));
        Paper.tag(pose, buf, light, n == 0 ? List.of(new Paper.Line("", 0), new Paper.Line(Ui.tr("tag.my_closet.mine"), Paper.INK)) :
                List.of(new Paper.Line(set == -2 ? Ui.tr("tag.my_closet.mix") : Cloth.setName(set).getString(), Paper.INK), new Paper.Line(Ui.tr("tag.my_closet.count", n), Paper.FADED), new Paper.Line(Money.text(sum).getString(), Paper.RED)));
        pose.popPose();
    }

    @Override public int getViewDistance() { return 16; }
    @Override public AABB getRenderBoundingBox(MirrorBlockEntity be) { return new AABB(be.getBlockPos()).inflate(1.2, 1.1, 1.2); }
}
