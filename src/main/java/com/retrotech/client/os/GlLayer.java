package com.retrotech.client.os;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.retrotech.RetroTech;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;
import org.lwjgl.opengl.GL11;

/**
 * Слой: внеэкранный буфер кадра, в который рисуют как в обычный GUI (1 единица = 1 пиксель буфера).
 * Экран монитора — один такой слой 480x320 (его текстура натянута на стекло в мире); окна и меню рисуются в свои
 * слои и затем накладываются с прозрачностью, масштабом и скруглением — отсюда плавные анимации и обрезка содержимого.
 * Слои вкладываются: begin/end ведут собственный стек целей и матриц.
 */
public final class GlLayer {
    private record Saved(Matrix4f projection, VertexSorting sorting) {}

    private static final Deque<GlLayer> TARGETS = new ArrayDeque<>();
    private static final Deque<Saved> SAVED = new ArrayDeque<>();
    private static int counter;

    private final ResourceLocation id;
    private TextureTarget target;
    private int w, h;

    public GlLayer(int w, int h) {
        this.w = w;
        this.h = h;
        this.id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "dynamic/os_layer_" + counter++);
    }

    public ResourceLocation texture() {
        return id;
    }

    public int width() {
        return w;
    }

    public int height() {
        return h;
    }

    public void resize(int nw, int nh) {
        w = Math.max(1, nw);
        h = Math.max(1, nh);
    }

    private void ensure() {
        if (target == null) {
            target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_NEAREST);
            Minecraft.getInstance().getTextureManager().register(id, new LayerTexture());
        } else if (target.width != w || target.height != h) {
            target.resize(w, h, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_NEAREST);
        }
    }

    /** Создать буфер и зарегистрировать текстуру заранее (чтобы монитор в мире не запросил её раньше времени). */
    public void prepare() {
        ensure();
    }

    /** Начать рисовать в слой (он очищается в прозрачный). */
    public GuiGraphics begin() {
        ensure();
        target.setClearColor(0, 0, 0, 0);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        TARGETS.push(this);
        SAVED.push(new Saved(new Matrix4f(RenderSystem.getProjectionMatrix()), RenderSystem.getVertexSorting()));
        RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, w, h, 0, 1000F, 21000F), VertexSorting.ORTHOGRAPHIC_Z);
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.pushMatrix();
        mv.translation(0, 0, -11000F);
        RenderSystem.applyModelViewMatrix();
        Minecraft mc = Minecraft.getInstance();
        return new GuiGraphics(mc, mc.renderBuffers().bufferSource());
    }

    public void end(GuiGraphics g) {
        g.flush();
        Matrix4fStack mv = RenderSystem.getModelViewStack();
        mv.popMatrix();
        RenderSystem.applyModelViewMatrix();
        Saved s = SAVED.pop();
        RenderSystem.setProjectionMatrix(s.projection(), s.sorting());
        TARGETS.pop();
        GlLayer outer = TARGETS.peek();
        if (outer != null) outer.target.bindWrite(true);
        else Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
    }

    /** Сделать слой полностью непрозрачным (альфа = 1 везде, цвет не трогаем) — для экрана монитора. */
    public void opaque(GuiGraphics g) {
        g.flush();
        RenderSystem.colorMask(false, false, false, true);
        g.fill(0, 0, w, h, 0xFF000000);
        g.flush();
        RenderSystem.colorMask(true, true, true, true);
    }

    /** Наложить участок слоя (sx, sy, sw, sh) в прямоугольник (dx, dy, dw, dh) текущей цели с прозрачностью alpha. */
    public void draw(GuiGraphics g, int sx, int sy, int sw, int sh, int dx, int dy, int dw, int dh, float alpha) {
        if (target == null || dw <= 0 || dh <= 0 || alpha <= 0.003F) return;
        OsDraw.blend();
        g.setColor(1, 1, 1, Math.min(1, alpha));
        // у буфера кадра строки идут снизу вверх — переворачиваем v
        g.blit(id, dx, dy, dw, dh, sx, h - sy, sw, -sh, w, h);
        g.setColor(1, 1, 1, 1);
    }

    /** То же 1:1, со скруглёнными углами радиуса r (угловые пиксели просто не переносятся). */
    public void drawRounded(GuiGraphics g, int sx, int sy, int sw, int sh, int dx, int dy, int r, float alpha) {
        int[] p = r <= 0 ? new int[0] : OsDraw.corner(r);
        int n = Math.min(p.length, sh / 2);
        for (int i = 0; i < n; i++) {
            draw(g, sx + p[i], sy + i, sw - 2 * p[i], 1, dx + p[i], dy + i, sw - 2 * p[i], 1, alpha);
            draw(g, sx + p[i], sy + sh - 1 - i, sw - 2 * p[i], 1, dx + p[i], dy + sh - 1 - i, sw - 2 * p[i], 1, alpha);
        }
        draw(g, sx, sy + n, sw, sh - 2 * n, dx, dy + n, sw, sh - 2 * n, alpha);
    }

    /** Текстура слоя для рендер-типов (монитор в мире). Без своего id: отдаёт цветовую текстуру буфера. */
    private final class LayerTexture extends AbstractTexture {
        @Override
        public void load(ResourceManager manager) {}

        @Override
        public int getId() {
            return target != null ? target.getColorTextureId() : super.getId();
        }

        @Override
        public void releaseId() {}
    }
}
