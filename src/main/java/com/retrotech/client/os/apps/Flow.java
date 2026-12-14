package com.retrotech.client.os.apps;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import com.retrotech.RetroTech;
import com.retrotech.client.os.OsDraw;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Переливающийся фон из цветов обложки: несколько мягких пятен медленно плывут и смешиваются, на басах фон
 * чуть вспыхивает. Считается в маленькой текстуре без квантования и растягивается с линейным сглаживанием —
 * получается чистый плавный градиент без зерна. Текстура обновляется каждый кадр (и это дёшево: она крошечная).
 */
final class Flow {
    private static int serial;

    private final ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_flow/" + serial++);
    private DynamicTexture tex;
    private int tw, th;
    private final int cell;
    private final float darken;
    /** Цвета плавно перетекают при смене трека. */
    private final float[][] col = new float[4][3];
    private boolean started;
    private double time;
    private long last = System.nanoTime();

    /** cell — размер пикселя фона в пикселях экрана; darken — насколько притемнить (под белый текст). */
    Flow(int cell, float darken) {
        this.cell = cell;
        this.darken = darken;
    }

    /** Нарисовать фон в прямоугольник; palette — 3 цвета ARGB; energy — громкость низов 0..1; speed — 0 на паузе. */
    void render(GuiGraphics g, int x, int y, int w, int h, int[] palette, float energy, float speed) {
        int bw = Math.max(1, (w + cell - 1) / cell), bh = Math.max(1, (h + cell - 1) / cell);
        if (tex == null || bw != tw || bh != th) {
            if (tex != null) Minecraft.getInstance().getTextureManager().release(id);
            tw = bw;
            th = bh;
            tex = new DynamicTexture(new NativeImage(bw, bh, false));
            Minecraft.getInstance().getTextureManager().register(id, tex);
            tex.setFilter(true, false);                                   // плавное растяжение
            tex.bind();
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - last) / 1e9F);
        last = now;
        time += dt * (0.35 + 0.65 * speed) * (1 + energy * 0.8);
        // цвета: 3 из обложки + четвёртый — их тёмная смесь
        int[] target = {palette[0], palette[1], palette[2], mixDark(palette[0], palette[2])};
        for (int i = 0; i < 4; i++) {
            float[] c = col[i];
            float r = (target[i] >> 16 & 0xFF), gg = (target[i] >> 8 & 0xFF), b = (target[i] & 0xFF);
            if (!started) {
                c[0] = r;
                c[1] = gg;
                c[2] = b;
            } else {
                float k = 1 - (float) Math.exp(-dt * 3);
                c[0] += (r - c[0]) * k;
                c[1] += (gg - c[1]) * k;
                c[2] += (b - c[2]) * k;
            }
        }
        started = true;
        fill(bw, bh, energy);
        tex.upload();
        OsDraw.blit(g, id, x, y, w, h, 0, 0, bw, bh, bw, bh);
    }

    private static int mixDark(int a, int b) {
        int r = ((a >> 16 & 0xFF) + (b >> 16 & 0xFF)) / 4, g = ((a >> 8 & 0xFF) + (b >> 8 & 0xFF)) / 4, bl = ((a & 0xFF) + (b & 0xFF)) / 4;
        return 0xFF000000 | r << 16 | g << 8 | bl;
    }

    private void fill(int bw, int bh, float energy) {
        NativeImage img = tex.getPixels();
        if (img == null) return;
        double t = time;
        float aspect = bw / (float) Math.max(1, bh);
        // центры пятен ходят по фигурам Лиссажу
        float[] bx = {
                (float) (0.28 + 0.22 * Math.sin(t * 0.31)) * aspect,
                (float) (0.74 + 0.20 * Math.cos(t * 0.23 + 1.3)) * aspect,
                (float) (0.52 + 0.30 * Math.sin(t * 0.17 + 2.1)) * aspect,
                (float) (0.18 + 0.16 * Math.cos(t * 0.27 + 4.0)) * aspect};
        float[] by = {
                (float) (0.30 + 0.24 * Math.cos(t * 0.21)),
                (float) (0.28 + 0.22 * Math.sin(t * 0.29 + 0.7)),
                (float) (0.82 + 0.16 * Math.cos(t * 0.19 + 1.9)),
                (float) (0.86 + 0.10 * Math.sin(t * 0.33 + 3.2))};
        float spread = 4.2F - 1.2F * energy;
        float dim = darken - 0.12F * energy;
        for (int py = 0; py < bh; py++) {
            float v = (py + 0.5F) / bh;
            for (int px = 0; px < bw; px++) {
                float u = (px + 0.5F) / bh;
                float sr = 0, sg = 0, sb = 0, sw = 0.04F;
                for (int i = 0; i < 4; i++) {
                    float dx = u - bx[i], dy = v - by[i];
                    float d = 1 + (dx * dx + dy * dy) * spread * spread;
                    float wgt = 1 / (d * d);
                    sr += col[i][0] * wgt;
                    sg += col[i][1] * wgt;
                    sb += col[i][2] * wgt;
                    sw += wgt;
                }
                float k = (1 - dim) / sw;
                int r = q(sr * k), gg = q(sg * k), b = q(sb * k);
                img.setPixelRGBA(px, py, 0xFF000000 | b << 16 | gg << 8 | r);   // ABGR
            }
        }
    }

    private static int q(float v) {
        return Math.max(0, Math.min(255, Math.round(v)));
    }

    void release() {
        if (tex != null) {
            Minecraft.getInstance().getTextureManager().release(id);
            tex = null;
        }
    }
}
