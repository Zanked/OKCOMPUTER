package com.retrotech.client.os;

import com.mojang.blaze3d.systems.RenderSystem;
import com.retrotech.RetroTech;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * Рисование в координатах холста 480x320 (1 единица ОС = 2 px). Весь текст ОС идёт через {@link #text}:
 * один размер шрифта, одна тень, обрезка «...» по ширине, если строка не влезла в свою ячейку.
 */
public final class OsDraw {
    public static final int WHITE = 0xFFFFFFFF;
    public static final int LIGHT = 0xFFE2F6E8;
    private static final int SHADOW = 0x99184640;
    public static final ResourceLocation ATLAS = tex("atlas");

    public static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/gui/os/" + name + ".png");
    }

    public static String tr(String key, Object... args) {
        return I18n.get(key, args);
    }

    private static Font font() {
        return Minecraft.getInstance().font;
    }

    // ------------------------------------------------------------------ textures
    public static void blit(GuiGraphics g, ResourceLocation t, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(t, x, y, w, h, u, v, uw, vh, tw, th);
    }

    public static void full(GuiGraphics g, ResourceLocation t) {
        blit(g, t, 0, 0, 480, 320, 0, 0, 480, 320, 480, 320);
    }

    public static void sprite(GuiGraphics g, Sprite s, int x, int y) {
        blit(g, ATLAS, x, y, s.w(), s.h(), s.u(), s.v(), s.w(), s.h(), OsAtlas.SIZE, OsAtlas.SIZE);
    }

    public static void spriteCentered(GuiGraphics g, Sprite s, int cx, int cy) {
        sprite(g, s, cx - s.w() / 2, cy - s.h() / 2);
    }

    /** 9-slice: углы не растягиваются, края и середина тянутся. */
    public static void nine(GuiGraphics g, Sprite s, int x, int y, int w, int h) {
        int b = Math.min(s.border(), Math.min(w, h) / 2);
        int sb = s.border();
        if (b <= 0) {
            blit(g, ATLAS, x, y, w, h, s.u(), s.v(), s.w(), s.h(), OsAtlas.SIZE, OsAtlas.SIZE);
            return;
        }
        int[] dx = {x, x + b, x + w - b}, dw = {b, w - 2 * b, b};
        int[] dy = {y, y + b, y + h - b}, dh = {b, h - 2 * b, b};
        int[] su = {s.u(), s.u() + sb, s.u() + s.w() - sb}, sw = {sb, s.w() - 2 * sb, sb};
        int[] sv = {s.v(), s.v() + sb, s.v() + s.h() - sb}, sh = {sb, s.h() - 2 * sb, sb};
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < 3; i++) {
                if (dw[i] <= 0 || dh[j] <= 0) continue;
                blit(g, ATLAS, dx[i], dy[j], dw[i], dh[j], su[i], sv[j], sw[i], sh[j], OsAtlas.SIZE, OsAtlas.SIZE);
            }
        }
    }

    public static void nine(GuiGraphics g, Sprite s, int[] r) {
        nine(g, s, r[0], r[1], r[2], r[3]);
    }

    /** Предмет игры размером size px (16, 32 или 64). */
    public static void item(GuiGraphics g, ItemStack stack, int x, int y, int size, boolean decorations) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        float k = size / 16F;
        g.pose().scale(k, k, 1);
        g.renderItem(stack, 0, 0);
        if (decorations) g.renderItemDecorations(font(), stack, 0, 0);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ text
    private static Component comp(String s, boolean bold) {
        MutableComponent c = Component.literal(s);
        return bold ? c.withStyle(ChatFormatting.BOLD) : c;
    }

    /** Ширина строки на холсте (px). */
    public static int width(String s, boolean bold) {
        return 2 * font().width(comp(s, bold));
    }

    /** Строка, обрезанная с «...» под maxPx. */
    public static String fit(String s, int maxPx, boolean bold) {
        if (s == null) return "";
        if (width(s, bold) <= maxPx) return s;
        int n = s.length();
        while (n > 0 && width(s.substring(0, n).stripTrailing() + "...", bold) > maxPx) n--;
        return n == 0 ? "" : s.substring(0, n).stripTrailing() + "...";
    }

    /** Левый край в x. Возвращает ширину нарисованного. */
    public static int text(GuiGraphics g, String s, int x, int y, int color, boolean bold, int maxPx) {
        String t = fit(s, maxPx, bold);
        if (t.isEmpty()) return 0;
        draw(g, comp(t, bold), x, y, color, 1);
        return width(t, bold);
    }

    public static void textCentered(GuiGraphics g, String s, int cx, int y, int color, boolean bold, int maxPx) {
        String t = fit(s, maxPx, bold);
        draw(g, comp(t, bold), cx - width(t, bold) / 2, y, color, 1);
    }

    public static void textRight(GuiGraphics g, String s, int rx, int y, int color, boolean bold, int maxPx) {
        String t = fit(s, maxPx, bold);
        draw(g, comp(t, bold), rx - width(t, bold), y, color, 1);
    }

    /** Крупный текст (часы): scale = во сколько раз больше обычного. */
    public static void textBig(GuiGraphics g, String s, int cx, int y, int color, int scale) {
        Component c = comp(s, false);
        draw(g, c, cx - width(s, false) * scale / 2, y, color, scale);
    }

    private static void draw(GuiGraphics g, Component c, int x, int y, int color, int scale) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(2 * scale, 2 * scale, 1);
        g.pose().pushPose();
        g.pose().translate(0.5F, 0.5F, 0);
        g.drawString(font(), c, 0, 0, SHADOW, false);
        g.pose().popPose();
        g.drawString(font(), c, 0, 0, color, false);
        g.pose().popPose();
    }

    // ------------------------------------------------------------------ hit tests
    public static boolean in(int[] r, int x, int y) {
        return x >= r[0] && y >= r[1] && x < r[0] + r[2] && y < r[1] + r[3];
    }

    public static boolean in(int rx, int ry, int rw, int rh, int x, int y) {
        return x >= rx && y >= ry && x < rx + rw && y < ry + rh;
    }

    public static boolean near(int[] p, int radius, int x, int y) {
        int dx = x - p[0], dy = y - p[1];
        return dx * dx + dy * dy <= radius * radius;
    }

    private OsDraw() {}
}
