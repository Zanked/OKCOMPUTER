package com.retrotech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.os.MonitorView;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Включённый монитор в мире. Пока на этом компьютере открыта ParanoidOS — на стекле её живой кадр;
 * иначе — рабочий стол (обои, строка меню и док одной текстурой 480x320) и часы. Один квад и две строки текста; текст пропускается дальше 16 блоков.
 */
public class ComputerRenderer implements BlockEntityRenderer<ComputerBlockEntity> {
    /** Квад стекла с двух сторон; vTop/vBottom — координата v вверху и внизу (у буфера кадра они переставлены). */
    private static void quad(VertexConsumer vc, Matrix4f m, int light, float vTop, float vBottom) {
        // лицевая сторона смотрит на север (-z); зритель видит x = X1 слева
        vc.addVertex(m, X1, Y1, Z).setColor(255, 255, 255, 255).setUv(0, vTop).setLight(light);
        vc.addVertex(m, X0, Y1, Z).setColor(255, 255, 255, 255).setUv(1, vTop).setLight(light);
        vc.addVertex(m, X0, Y0, Z).setColor(255, 255, 255, 255).setUv(1, vBottom).setLight(light);
        vc.addVertex(m, X1, Y0, Z).setColor(255, 255, 255, 255).setUv(0, vBottom).setLight(light);
        vc.addVertex(m, X1, Y0, Z).setColor(255, 255, 255, 255).setUv(0, vBottom).setLight(light);
        vc.addVertex(m, X0, Y0, Z).setColor(255, 255, 255, 255).setUv(1, vBottom).setLight(light);
        vc.addVertex(m, X0, Y1, Z).setColor(255, 255, 255, 255).setUv(1, vTop).setLight(light);
        vc.addVertex(m, X1, Y1, Z).setColor(255, 255, 255, 255).setUv(0, vTop).setLight(light);
    }

    private static final ResourceLocation[] IDLE = new ResourceLocation[OsAtlas.WALLPAPERS.length];
    static {
        for (int i = 0; i < IDLE.length; i++) IDLE[i] = OsDraw.tex("idle_" + OsAtlas.WALLPAPERS[i]);
    }
    // стекло монитора (модель смотрит на север): x 3.5..12.5, y 6..12, плоскость z = 5
    private static final float X0 = 3.5F / 16, X1 = 12.5F / 16, Y0 = 6F / 16, Y1 = 12F / 16, Z = 4.97F / 16;

    private final Font font;

    public ComputerRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(ComputerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ComputerBlock) || !state.getValue(ComputerBlock.ON)) return;
        Direction facing = state.getValue(ComputerBlock.FACING);
        int times = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * times));
        pose.translate(-0.5F, 0, -0.5F);

        Matrix4f m = pose.last().pose();
        int full = LightTexture.FULL_BRIGHT;
        if (MonitorView.showing(be.getBlockPos())) {
            // ОС открыта на этом компьютере: на стекле — живой кадр ParanoidOS (буфер кадра, строки снизу вверх)
            quad(buffers.getBuffer(RenderType.text(MonitorView.SCREEN.texture())), m, full, 1, 0);
            pose.popPose();
            return;
        }
        int wall = Mth.clamp(be.wallpaper(), 0, IDLE.length - 1);
        quad(buffers.getBuffer(RenderType.text(IDLE[wall])), m, full, 0, 1);

        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var p = be.getBlockPos();
        if (be.getLevel() != null && cam.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 16 * 16) {
            // 1 пиксель экрана ОС = (9/16 блока) / 480; часы в плоскости стекла, чуть впереди
            float k = (9F / 16F) / OsDraw.W;
            pose.pushPose();
            pose.translate(X1, Y1, Z - 0.002F);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(k, -k, k);
            Matrix4f tm = pose.last().pose();
            long[] t = WorldInfo.time(be.getLevel());
            String clock = OsDraw.tr("os.retrotech.shell.day", t[2]) + "  " + WorldInfo.clock(be.getLevel());
            font.drawInBatch(clock, OsDraw.W - 8 - font.width(clock), 2, 0xFF1D1D1F, false, tm, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, full);
            pose.popPose();
        }
        pose.popPose();
    }
}
