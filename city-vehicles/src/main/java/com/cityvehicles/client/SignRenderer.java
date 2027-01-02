package com.cityvehicles.client;

import com.cityvehicles.block.StopSignBlock;
import com.cityvehicles.block.StopSignBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

/** Название на табличке с двух сторон; когда автобус в пути, название сменяется отсчётом. */
public final class SignRenderer implements BlockEntityRenderer<StopSignBlockEntity> {
    private static final float K = 0.027F, WIDE = 1.14F / K;
    private final Font font;

    public SignRenderer(BlockEntityRendererProvider.Context ctx) { font = ctx.getFont(); }

    private static boolean metro(StopSignBlockEntity be) { return be.getBlockState().getBlock() instanceof com.cityvehicles.block.MetroSignBlock; }

    static String line(StopSignBlockEntity be) {
        long now = be.getLevel() == null ? 0 : be.getLevel().getGameTime(), left = be.eta() - now;
        if (be.eta() > 0 && left > -10 && (now / 36 & 1) == 0) return Component.translatable(metro(be) ? "sign.city_vehicles.eta.metro" : "sign.city_vehicles.eta", be.etaNumber(), Math.max(0, (left + 19) / 20)).getString();
        return be.name();
    }

    @Override
    public void render(StopSignBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        String t = line(be);
        if (t.isEmpty()) return;
        // свет берём с высоты таблички, а не у земли
        int l = be.getLevel() == null ? light : net.minecraft.client.renderer.LevelRenderer.getLightColor(be.getLevel(), be.getBlockPos().above());
        float w = font.width(t), k = Math.min(1F, WIDE / Math.max(1F, w));
        pose.pushPose();
        pose.translate(0.5F, 57.8F / 32, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(StopSignBlock.FACING).toYRot()));
        for (int i = 0; i < 2; i++) {
            pose.pushPose();
            if (i == 1) pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.translate(0, 0, 0.0415F);
            pose.scale(K * k, -K * k, K);
            font.drawInBatch(t, -w / 2, -3.5F, metro(be) ? 0xFFFFFAEE : 0xFF3A3448, false, pose.last().pose(), buf, Font.DisplayMode.NORMAL, 0, l);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override public int getViewDistance() { return 48; }

    @Override
    public AABB getRenderBoundingBox(StopSignBlockEntity be) { return new AABB(be.getBlockPos()).inflate(0.4, 0, 0.4).expandTowards(0, 2, 0); }
}
