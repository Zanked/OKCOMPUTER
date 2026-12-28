package com.garderob.client;

import com.garderob.client.mesh.Mesh;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;

/** Бирки и чек. Весь текст мода — на бумаге, одним шрифтом и двумя красками, и строка всегда ужимается до ширины листа. */
final class Paper {
    static final int INK = 0xFF4A3B40, FADED = 0xFF7C6A68, RED = 0xFFB04A44;
    private static final float U = 1 / 16F;

    record Line(String text, int color, String right) {
        Line(String text, int color) { this(text, color, null); }
    }

    /** Бирка на верёвочке: ноль — место, где привязана; лицо к +z. До трёх строк. */
    static void tag(PoseStack pose, MultiBufferSource buf, int light, List<Line> lines) {
        Mesh.draw(Mesh.get("paper").part("tag"), pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), light, OverlayTexture.NO_OVERLAY);
        float y = -1.95F, k = 0.118F;
        for (Line l : lines) {
            row(pose, buf, light, l.text, l.color, 0, y, 6.6F, k, 0);
            y -= 1.12F;
        }
    }

    /** Чек шириной 6, вырастает из прорези: h — сколько уже вылезло. Строки едут вместе с бумагой, первая — сверху. */
    static void receipt(PoseStack pose, MultiBufferSource buf, int light, List<Line> lines, float h) {
        pose.pushPose();
        pose.scale(1, h, 1);
        Mesh.draw(Mesh.get("paper").part("receipt"), pose.last(), buf.getBuffer(Sheets.cutoutBlockSheet()), light, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        float y = h - 0.45F, k = 0.068F;                                  // один размер на весь чек: самая длинная строка влезает целиком
        for (Line l : lines) {
            if (y - 9 * k < 0) break;                                        // эта строка ещё внутри
            if (l.right == null) row(pose, buf, light, l.text, l.color, 0, y, 5.5F, k, 0);
            else {
                float w = Math.min(2.9F, font().width(l.right) * k);
                row(pose, buf, light, l.right, l.color, 2.75F, y, 2.9F, k, 1);
                row(pose, buf, light, l.text, l.color, -2.75F, y, 5.3F - w, k, -1);
            }
            y -= 0.95F;
        }
    }

    /** Строка на бумаге: x, y и ширина — в точках мебели; al: -1 — от x вправо, 0 — по середине, 1 — до x. */
    private static void row(PoseStack pose, MultiBufferSource buf, int light, String s, int c, float x, float y, float w, float k, int al) {
        Font f = font();
        float full = f.width(s) * k, q = full > w ? w / full : 1;
        if (q < 0.5F) {                                                      // совсем длинное — с многоточием
            s = f.plainSubstrByWidth(s, (int) (w / 0.5F / k) - f.width("...")) + "...";
            q = 0.5F;
        }
        float tw = f.width(s) * k * q;
        pose.pushPose();
        pose.translate((al < 0 ? x : al > 0 ? x - tw : x - tw / 2) * U, (y - 4 * k * (1 - q)) * U, 0.05F * U);
        pose.scale(k * q * U, -k * q * U, k * U);
        f.drawInBatch(s, 0, 0, c, false, pose.last().pose(), buf, Font.DisplayMode.POLYGON_OFFSET, 0, light);
        pose.popPose();
    }

    static float swing(float t, float amp) { return Mth.sin(t * 0.13F) * amp; }
    private static Font font() { return Minecraft.getInstance().font; }

    private Paper() {}
}
