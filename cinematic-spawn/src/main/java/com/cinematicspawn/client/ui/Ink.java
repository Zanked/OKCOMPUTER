package com.cinematicspawn.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.cinematicspawn.CinematicSpawn;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import org.joml.Matrix4f;

/** Чернила и бумага: свои буквы, рисунки с нерастягивающимися краями. */
public final class Ink {
    public static final int INK = 0x4A3F4F, SOFT = 0x8C7A78, LINE = 0xDECEB0, RED = 0xC6564E, GOLD = 0xC08A34, GREEN = 0x6F9468, WHITE = 0xFFFCF4;
    private static final Style TEXT = Style.EMPTY.withFont(CinematicSpawn.id("text")), TITLE = Style.EMPTY.withFont(CinematicSpawn.id("title")), BIG = Style.EMPTY.withFont(CinematicSpawn.id("big"));

    public interface Quad { void put(float x0, float y0, float x1, float y1, float u0, float v0, float u1, float v1); }

    public static Component text(String s) { return Component.literal(s).withStyle(TEXT); }
    public static Component title(String s) { return Component.literal(s).withStyle(TITLE); }
    public static Component big(String s) { return Component.literal(s).withStyle(BIG); }
    public static Font font() { return Minecraft.getInstance().font; }
    public static int width(String s) { return font().width(text(s)); }
    public static int wide(String s) { return font().width(title(s)); }

    /** Режет рисунок на части: углы как есть, середина и края повторяются. */
    public static void nine(Art.Pic p, float x, float y, float w, float h, Quad q) {
        float W = p.w(), H = p.h();
        if (p.kx() == 0) {
            q.put(x, y, x + w, y + h, 0, 0, 1, 1);
            return;
        }
        float a = Math.min(p.kx(), w / 2), b = Math.min(p.ky(), h / 2);
        for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) {
            float x0 = i == 0 ? 0 : i == 1 ? a : w - a, x1 = i == 0 ? a : i == 1 ? w - a : w, y0 = j == 0 ? 0 : j == 1 ? b : h - b, y1 = j == 0 ? b : j == 1 ? h - b : h;
            float u0 = i == 0 ? 0 : i == 1 ? p.kx() : W - a, u1 = i == 0 ? a : i == 1 ? W - p.kx() : W, v0 = j == 0 ? 0 : j == 1 ? p.ky() : H - b, v1 = j == 0 ? b : j == 1 ? H - p.ky() : H;
            if (x1 <= x0 || y1 <= y0) continue;
            float sx = i == 1 ? u1 - u0 : x1 - x0, sy = j == 1 ? v1 - v0 : y1 - y0;
            for (float yy = y0; yy < y1 - 0.01F; yy += sy) for (float xx = x0; xx < x1 - 0.01F; xx += sx) {
                float r = Math.min(xx + sx, x1), d = Math.min(yy + sy, y1);
                q.put(x + xx, y + yy, x + r, y + d, u0 / W, v0 / H, (u0 + r - xx) / W, (v0 + d - yy) / H);
            }
        }
    }

    public static void pic(GuiGraphics g, String name, float x, float y, float w, float h) { pic(g, name, x, y, w, h, -1); }

    public static void pic(GuiGraphics g, String name, float x, float y, float w, float h, int color) {
        Art.Pic p = Art.get(name);
        RenderSystem.setShaderTexture(0, p.file());
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        nine(p, x, y, w, h, (x0, y0, x1, y1, u0, v0, u1, v1) -> {
            b.addVertex(m, x0, y0, 0).setUv(u0, v0).setColor(color);
            b.addVertex(m, x0, y1, 0).setUv(u0, v1).setColor(color);
            b.addVertex(m, x1, y1, 0).setUv(u1, v1).setColor(color);
            b.addVertex(m, x1, y0, 0).setUv(u1, v0).setColor(color);
        });
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
    }

    /** Рисунок в свой размер, серединой в точку. */
    public static void icon(GuiGraphics g, String name, float cx, float cy) { icon(g, name, cx, cy, -1); }
    public static void icon(GuiGraphics g, String name, float cx, float cy, int color) {
        Art.Pic p = Art.get(name);
        pic(g, name, Math.round(cx - p.w() / 2F), Math.round(cy - p.h() / 2F), p.w(), p.h(), color);
    }

    /** align: 0 — слева, 1 — посередине, 2 — справа; y — верх строчных букв с запасом, высота строки 13. */
    public static int text(GuiGraphics g, String s, float x, float y, int color, int align) { return put(g, text(s), x, y, color, align); }
    public static int title(GuiGraphics g, String s, float x, float y, int color, int align) { return put(g, title(s), x, y, color, align); }

    public static int big(GuiGraphics g, String s, float x, float y, int color, int align) { return put(g, big(s), x, y, color, align); }

    private static int put(GuiGraphics g, Component c, float x, float y, int color, int align) {
        int w = font().width(c);
        g.drawString(font(), c.getVisualOrderText(), Math.round(align == 0 ? x : align == 1 ? x - w / 2F : x - w), Math.round(y), (color >>> 24 == 0 ? 0xFF000000 : 0) | color, false);
        return w;
    }

    public static String fit(String s, int max) {
        if (width(s) <= max) return s;
        int n = s.length();
        while (n > 0 && width(s.substring(0, n) + "…") > max) n--;
        return s.substring(0, n).stripTrailing() + "…";
    }

    /** Перенос по словам; длинное слово режется. */
    public static List<String> wrap(String s, int max) {
        List<String> o = new ArrayList<>();
        for (String par : s.split("\n", -1)) {
            StringBuilder l = new StringBuilder();
            for (String w : par.split(" ", -1)) {
                String t = l.isEmpty() ? w : l + " " + w;
                if (width(t) <= max) {
                    l.setLength(0);
                    l.append(t);
                    continue;
                }
                if (!l.isEmpty()) o.add(l.toString());
                while (width(w) > max && w.length() > 1) {
                    int n = w.length();
                    while (n > 1 && width(w.substring(0, n)) > max) n--;
                    o.add(w.substring(0, n));
                    w = w.substring(n);
                }
                l.setLength(0);
                l.append(w);
            }
            o.add(l.toString());
        }
        return o;
    }

    private Ink() {}
}
