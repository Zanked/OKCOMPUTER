package com.retrotech.client.camera;

import com.retrotech.client.os.OsDraw;
import net.minecraft.client.gui.GuiGraphics;

/** Как положить снимок в прямоугольник: «заполнить» (с обрезкой, зумом и сдвигом — для эффекта Кена Бёрнса) или «вписать». */
public final class PhotoDraw {
    /** Заполнить прямоугольник; zoom ≥ 1 — крупнее, panX/panY −1..1 — куда сдвинуть видимую часть; alpha 0..1. */
    public static void cover(GuiGraphics g, Photos.Tex t, int x, int y, int w, int h, float zoom, float panX, float panY, float alpha) {
        if (t == null || t.id == null || w <= 0 || h <= 0 || alpha <= 0.01F) return;
        float s = Math.max(w / (float) t.w, h / (float) t.h) * Math.max(1, zoom);
        float vw = w / s, vh = h / s;
        float u = (t.w - vw) / 2 * (1 + clamp(panX)), v = (t.h - vh) / 2 * (1 + clamp(panY));
        int iu = Math.max(0, Math.min(t.w - 1, Math.round(u))), iv = Math.max(0, Math.min(t.h - 1, Math.round(v)));
        int iw = Math.max(1, Math.min(t.w - iu, Math.round(vw))), ih = Math.max(1, Math.min(t.h - iv, Math.round(vh)));
        boolean tinted = alpha < 0.999F;
        if (tinted) OsDraw.tint(1, 1, 1, alpha);
        OsDraw.blit(g, t.id, x, y, w, h, iu, iv, iw, ih, t.w, t.h);
        if (tinted) OsDraw.untint();
    }

    /** Вписать целиком по центру; возвращает {x, y, w, h} картинки на экране (или null, пока не загружена). */
    public static int[] fit(Photos.Tex t, int x, int y, int w, int h) {
        if (t == null || t.id == null || t.w <= 0 || t.h <= 0) return null;
        float s = Math.min(w / (float) t.w, h / (float) t.h);
        int dw = Math.max(1, Math.round(t.w * s)), dh = Math.max(1, Math.round(t.h * s));
        return new int[] {x + (w - dw) / 2, y + (h - dh) / 2, dw, dh};
    }

    public static void draw(GuiGraphics g, Photos.Tex t, int[] r, float alpha) {
        if (r == null) return;
        boolean tinted = alpha < 0.999F;
        if (tinted) OsDraw.tint(1, 1, 1, alpha);
        OsDraw.blit(g, t.id, r[0], r[1], r[2], r[3], 0, 0, t.w, t.h, t.w, t.h);
        if (tinted) OsDraw.untint();
    }

    /** То же, но не выходя за рамку cx, cy, cw, ch: что снаружи — отрезается. */
    public static void draw(GuiGraphics g, Photos.Tex t, int[] r, float alpha, int cx, int cy, int cw, int ch) {
        if (r == null || r[2] <= 0 || r[3] <= 0) return;
        int x0 = Math.max(r[0], cx), y0 = Math.max(r[1], cy), x1 = Math.min(r[0] + r[2], cx + cw), y1 = Math.min(r[1] + r[3], cy + ch);
        if (x1 <= x0 || y1 <= y0) return;
        float kx = t.w / (float) r[2], ky = t.h / (float) r[3];
        int u = Math.round((x0 - r[0]) * kx), v = Math.round((y0 - r[1]) * ky);
        int uw = Math.max(1, Math.min(t.w - u, Math.round((x1 - x0) * kx))), vh = Math.max(1, Math.min(t.h - v, Math.round((y1 - y0) * ky)));
        boolean tinted = alpha < 0.999F;
        if (tinted) OsDraw.tint(1, 1, 1, alpha);
        OsDraw.blit(g, t.id, x0, y0, x1 - x0, y1 - y0, u, v, uw, vh, t.w, t.h);
        if (tinted) OsDraw.untint();
    }

    /** Проявление после загрузки: 0..1 за 0,25 с. */
    public static float appear(Photos.Tex t) {
        if (t == null || t.id == null) return 0;
        return Math.min(1, (System.nanoTime() - t.readyAt) / 2.5e8F);
    }

    private static float clamp(float v) {
        return Math.max(-1, Math.min(1, v));
    }

    private PhotoDraw() {}
}
