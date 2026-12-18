package com.retrotech.client.phone;

import com.retrotech.client.os.GlLayer;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Экран телефона: кадр ОС рисуется в свой слой (124x160, втрое подробнее), он натягивается на дисплей модели в руке.
 * Мышь переводится в пиксели экрана по четырём углам дисплея, спроецированным матрицами кадра (как у монитора).
 */
public final class PhoneView {
    public static final int W = 124, H = 160, DETAIL = 3;
    public static final GlLayer LAYER = new GlLayer(W, H, DETAIL);
    /** Углы дисплея в координатах экрана (NDC): (0,0) (1,0) (1,1) (0,1) кадра. */
    private static final double[][] Q = new double[4][2];
    private static boolean valid;

    /** Запомнить, где на экране оказался дисплей (вызывается при рисовании телефона у лица). */
    public static void capture(Matrix4f projection, Matrix4f modelView, Matrix4f pose) {
        float[][] c = {{-PhoneMesh.SX, PhoneMesh.SY_TOP}, {PhoneMesh.SX, PhoneMesh.SY_TOP}, {PhoneMesh.SX, PhoneMesh.SY_BOTTOM}, {-PhoneMesh.SX, PhoneMesh.SY_BOTTOM}};
        Matrix4f m = new Matrix4f(projection).mul(modelView).mul(pose);
        for (int i = 0; i < 4; i++) {
            Vector4f v = new Vector4f(c[i][0], c[i][1], PhoneMesh.SZ, 1);
            m.transform(v);
            if (v.w <= 1e-4F) {
                valid = false;
                return;
            }
            Q[i][0] = v.x / v.w;
            Q[i][1] = v.y / v.w;
        }
        valid = true;
    }

    public static void invalidate() {
        valid = false;
    }

    /** Мышь (единицы GUI) → пиксель экрана телефона с дробной частью, или null, если мимо. */
    public static double[] map(double mouseX, double mouseY) {
        double[] r = raw(mouseX, mouseY);
        if (r == null) return null;
        double u = r[0], t = r[1];
        if (u < -0.03 || u > 1.03 || t < -0.03 || t > 1.03) return null;
        return new double[] {u * W, t * H};
    }

    /**
     * Мышь над кнопкой-сердечком под дисплеем (крылатое сердце на крышке: x ±0.14, y 0.27..0.37 в модели).
     * Плоскость дисплея продолжаем вниз — сердечко почти в ней (выступает на 0.02).
     */
    public static boolean overButton(double mouseX, double mouseY) {
        double[] r = raw(mouseX, mouseY);
        if (r == null) return false;
        double u0 = (-0.14 + PhoneMesh.SX) / (2 * PhoneMesh.SX), u1 = (0.14 + PhoneMesh.SX) / (2 * PhoneMesh.SX);
        double h = PhoneMesh.SY_BOTTOM - PhoneMesh.SY_TOP;
        double t0 = (0.262 - PhoneMesh.SY_TOP) / h, t1 = (0.385 - PhoneMesh.SY_TOP) / h;
        return r[0] >= u0 && r[0] <= u1 && r[1] >= t0 && r[1] <= t1;
    }

    /** Мышь → доли дисплея (u, t) без проверки границ, или null. */
    private static double[] raw(double mouseX, double mouseY) {
        if (!valid) return null;
        var win = Minecraft.getInstance().getWindow();
        double scale = win.getGuiScale();
        double nx = 2 * mouseX * scale / win.getWidth() - 1, ny = 1 - 2 * mouseY * scale / win.getHeight();
        double[] h = homography(Q);
        if (h == null) return null;
        double[] inv = invert(h);
        if (inv == null) return null;
        double w = inv[6] * nx + inv[7] * ny + inv[8];
        if (Math.abs(w) < 1e-9) return null;
        return new double[] {(inv[0] * nx + inv[1] * ny + inv[2]) / w, (inv[3] * nx + inv[4] * ny + inv[5]) / w};
    }

    private static double[] homography(double[][] q) {
        double x0 = q[0][0], y0 = q[0][1], x1 = q[1][0], y1 = q[1][1], x2 = q[2][0], y2 = q[2][1], x3 = q[3][0], y3 = q[3][1];
        double dx1 = x1 - x2, dx2 = x3 - x2, dx3 = x0 - x1 + x2 - x3;
        double dy1 = y1 - y2, dy2 = y3 - y2, dy3 = y0 - y1 + y2 - y3;
        double den = dx1 * dy2 - dx2 * dy1;
        if (Math.abs(den) < 1e-12) return null;
        double g = (dx3 * dy2 - dx2 * dy3) / den, hh = (dx1 * dy3 - dx3 * dy1) / den;
        return new double[] {x1 - x0 + g * x1, x3 - x0 + hh * x3, x0, y1 - y0 + g * y1, y3 - y0 + hh * y3, y0, g, hh, 1};
    }

    private static double[] invert(double[] m) {
        double a = m[0], b = m[1], c = m[2], d = m[3], e = m[4], f = m[5], g = m[6], h = m[7], i = m[8];
        double A = e * i - f * h, B = -(d * i - f * g), C = d * h - e * g;
        double det = a * A + b * B + c * C;
        if (Math.abs(det) < 1e-12) return null;
        return new double[] {A / det, -(b * i - c * h) / det, (b * f - c * e) / det,
                B / det, (a * i - c * g) / det, -(a * f - c * d) / det,
                C / det, -(a * h - b * g) / det, (a * e - b * d) / det};
    }

    private PhoneView() {}
}
