package com.citygarage.client;

import com.citygarage.CityGarage;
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
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

/** Лицо магнитолы: в него рисуют как в обычный интерфейс, а видно его прямо на приборке. Один на игру — для машины, в которой сидит игрок. */
final class Panel {
    /** Точек интерфейса на лицо магнитолы и место экрана на нём. */
    static final int W = 338, H = 190, SX = 21, SY = 7, SW = 296, SH = 116;
    static final ResourceLocation ID = CityGarage.id("dynamic/radio");
    private static final int DETAIL = 4;
    private static TextureTarget target;
    private static Matrix4f proj;
    private static VertexSorting sort;

    static boolean ready() { return target != null; }

    static GuiGraphics begin() {
        Minecraft mc = Minecraft.getInstance();
        if (target == null) {
            target = new TextureTarget(W * DETAIL, H * DETAIL, true, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
            mc.getTextureManager().register(ID, new Texture());
        }
        mc.renderBuffers().bufferSource().endBatch();
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, W * DETAIL, H * DETAIL, 0, 1000F, 21000F), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0, 0, -11000F);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        g.pose().scale(DETAIL, DETAIL, DETAIL);
        return g;
    }

    static void end(GuiGraphics g) {
        g.flush();
        RenderSystem.colorMask(false, false, false, true);                   // стекло экрана непрозрачное
        g.pose().translate(0, 0, 200);
        g.fill(0, 0, W, H, 0xFF000000);
        g.flush();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(proj, sort);
        RenderSystem.bindTexture(target.getColorTextureId());
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);                           // издалека буквы не рябят
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Обрезать рисунок по рамке (обычные ножницы игры считают по окну, а не по этому кадру). */
    static void clip(GuiGraphics g, int x, int y, int w, int h) {
        g.flush();
        RenderSystem.enableScissor(x * DETAIL, (H - y - h) * DETAIL, w * DETAIL, h * DETAIL);
    }

    static void unclip(GuiGraphics g) {
        g.flush();
        RenderSystem.disableScissor();
    }

    private static final class Texture extends AbstractTexture {
        @Override public void load(ResourceManager manager) {}
        @Override public int getId() { return target.getColorTextureId(); }
        @Override public void releaseId() {}

        @Override
        public void setFilter(boolean blur, boolean mipmap) {
            RenderSystem.bindTexture(getId());
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 4);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        }
    }

    private Panel() {}
}
