package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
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

/** Внеэкранный кадр для стекла терминала: в него рисуют как в обычный GUI. У автобуса и метро экраны разной высоты, поэтому их два; каждый создаётся при первом открытии. */
final class KioskLayer {
    static final int W = 192, BUS_H = 220, METRO_H = 284, DETAIL = 2;
    private static final KioskLayer[] ALL = new KioskLayer[2];

    private final int h;
    private final TextureTarget target;
    private final ResourceLocation id;
    private Matrix4f proj;
    private VertexSorting sort;

    private KioskLayer(boolean metro) {
        h = metro ? METRO_H : BUS_H;
        id = CityVehicles.id("dynamic/" + (metro ? "metro" : "bus") + "_kiosk");
        target = new TextureTarget(W * DETAIL, h * DETAIL, true, Minecraft.ON_OSX);
        target.setFilterMode(GL11.GL_NEAREST);
        Minecraft.getInstance().getTextureManager().register(id, new Texture(target));
    }

    static boolean ready(boolean metro) { return ALL[metro ? 1 : 0] != null; }
    static ResourceLocation id(boolean metro) { return ALL[metro ? 1 : 0].id; }

    static KioskLayer of(boolean metro) {
        int i = metro ? 1 : 0;
        return ALL[i] != null ? ALL[i] : (ALL[i] = new KioskLayer(metro));
    }

    GuiGraphics begin() {
        Minecraft mc = Minecraft.getInstance();
        mc.renderBuffers().bufferSource().endBatch();
        target.setClearColor(1, 1, 1, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        proj = new Matrix4f(RenderSystem.getProjectionMatrix());
        sort = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, W * DETAIL, h * DETAIL, 0, 1000F, 21000F), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0, 0, -11000F);
        RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        g.pose().scale(DETAIL, DETAIL, DETAIL);
        return g;
    }

    void end(GuiGraphics g) {
        g.flush();
        RenderSystem.colorMask(false, false, false, true);                   // экран непрозрачный: альфа = 1 везде
        g.fill(0, 0, W, h, 0xFF000000);
        g.flush();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.getModelViewStack().popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(proj, sort);
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Отдаёт рендеру цвет кадра. */
    private static final class Texture extends AbstractTexture {
        private final TextureTarget t;

        Texture(TextureTarget t) { this.t = t; }

        @Override public void load(ResourceManager manager) {}
        @Override public int getId() { return t.getColorTextureId(); }
        @Override public void releaseId() {}
    }
}
