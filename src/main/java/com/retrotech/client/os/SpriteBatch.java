package com.retrotech.client.os;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;

/**
 * Пакет спрайтов из атласа ОС. Раньше каждый значок, глиф и уголок рисовался отдельным вызовом отрисовки
 * (сотни за кадр, плюс сброс всех заливок перед каждым) — в приложениях это и съедало FPS. Теперь подряд идущие
 * спрайты копятся в одном буфере и уходят на видеокарту одним вызовом; цвет и прозрачность запекаются в вершины.
 * Порядок с заливками и текстом сохраняется: при смене «вида» рисования накопленное другого вида сбрасывается.
 */
public final class SpriteBatch {
    private static final ByteBufferBuilder BYTES = new ByteBufferBuilder(1 << 16);
    private static BufferBuilder builder;

    public static boolean pending() {
        return builder != null;
    }

    private static net.minecraft.resources.ResourceLocation tex = OsDraw.ATLAS;
    private static float texW = OsAtlas.SIZE, texH = OsAtlas.SIZE;

    public static void add(GuiGraphics g, float x, float y, float w, float h, int u, int v, int uw, int vh, int color) {
        add(g, OsDraw.ATLAS, OsAtlas.SIZE, OsAtlas.SIZE, x, y, w, h, u, v, uw, vh, color);
    }

    /** Кусок любой текстуры (атлас, размытые обои); смена текстуры сбрасывает накопленное. */
    public static void add(GuiGraphics g, net.minecraft.resources.ResourceLocation t, int tw, int th, float x, float y, float w, float h,
                           float u, float v, float uw, float vh, int color) {
        if (builder != null && !t.equals(tex)) flush();
        tex = t;
        texW = tw;
        texH = th;
        if (builder == null) builder = new BufferBuilder(BYTES, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Matrix4f m = g.pose().last().pose();
        float u0 = u / texW, u1 = (u + uw) / texW, v0 = v / texH, v1 = (v + vh) / texH;
        int a = color >>> 24, r = color >> 16 & 0xFF, gg = color >> 8 & 0xFF, b = color & 0xFF;
        builder.addVertex(m, x, y, 0).setUv(u0, v0).setColor(r, gg, b, a);
        builder.addVertex(m, x, y + h, 0).setUv(u0, v1).setColor(r, gg, b, a);
        builder.addVertex(m, x + w, y + h, 0).setUv(u1, v1).setColor(r, gg, b, a);
        builder.addVertex(m, x + w, y, 0).setUv(u1, v0).setColor(r, gg, b, a);
    }

    /** Отрисовать накопленное (если есть). */
    public static void flush() {
        if (builder == null) return;
        BufferBuilder b = builder;
        builder = null;
        MeshData mesh = b.build();
        if (mesh == null) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, tex);
        OsDraw.blend();
        BufferUploader.drawWithShader(mesh);
    }

    private SpriteBatch() {}
}
