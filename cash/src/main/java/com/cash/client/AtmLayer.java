package com.cash.client;

import com.cash.Cash;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Внеэкранный буфер кадра для экрана банкомата: в него рисуют как в обычный GUI (1 единица = DETAIL пикселей буфера),
 * а его текстура натягивается на стекло в мире. Один на всю игру, создаётся при первом открытии.
 */
public final class AtmLayer {
    public static final int W = 240, H = 180, DETAIL = 2;
    /** Интерфейс рисуется чуть меньше буфера: вокруг остаётся тёмное поле, как у настоящего дисплея. */
    public static final float INSET = 0.93F;
    public static final float OX = W * (1 - INSET) / 2, OY = H * (1 - INSET) / 2;
    public static final ResourceLocation ID = ResourceLocation.fromNamespaceAndPath(Cash.MODID, "dynamic/atm_screen");
    private static TextureTarget target;
    private static Matrix4f savedProj;
    private static VertexSorting savedSort;

    public static void prepare() {
        if (target != null) return;
        target = new TextureTarget(W * DETAIL, H * DETAIL, true, Minecraft.ON_OSX);
        target.setFilterMode(GL11.GL_NEAREST);
        Minecraft.getInstance().getTextureManager().register(ID, new LayerTexture());
    }

    public static boolean ready() {
        return target != null;
    }

    public static GuiGraphics begin() {
        prepare();
        Minecraft mc = Minecraft.getInstance();
        mc.renderBuffers().bufferSource().endBatch();
        target.setClearColor(0.106F, 0.114F, 0.141F, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        savedProj = new Matrix4f(RenderSystem.getProjectionMatrix());
        savedSort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, W * DETAIL, H * DETAIL, 0, 1000F, 21000F), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0, 0, -11000F);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        g.pose().scale(DETAIL, DETAIL, 1);
        g.pose().translate(OX, OY, 0);
        g.pose().scale(INSET, INSET, 1);
        g.fill(0, 0, W, H, 0xFFFFFFFF);                           // белый экран внутри тёмного поля
        return g;
    }

    public static void end(GuiGraphics g) {
        g.flush();
        // экран непрозрачный: альфа = 1 везде, цвет не трогаем
        RenderSystem.colorMask(false, false, false, true);
        g.fill(0, 0, W, H, 0xFF000000);
        g.flush();
        RenderSystem.colorMask(true, true, true, true);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(savedProj, savedSort);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Текстура для рендер-типов: отдаёт цветовую текстуру буфера. */
    private static final class LayerTexture extends AbstractTexture {
        @Override public void load(ResourceManager manager) {}
        @Override public int getId() { return target != null ? target.getColorTextureId() : super.getId(); }
        @Override public void releaseId() {}
    }

    private AtmLayer() {}
}
