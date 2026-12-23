package com.retrotech.client.os;

import com.retrotech.block.ComputerBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * ОС живёт на стекле монитора: её кадр рисуется в слой {@link #SCREEN}, а {@code ComputerRenderer} натягивает его
 * на экран блока. Мышь переводится в пиксели экрана честно: углы стекла проецируются матрицами этого кадра,
 * и по четырём точкам строится перспективное преобразование — попадание точное под любым углом взгляда.
 */
public final class MonitorView {
    /** Экран рисуется втрое подробнее холста: пиксель-арт остаётся пиксельным, а движение — плавным, по долям пикселя. */
    public static final int DETAIL = 3;
    public static final GlLayer SCREEN = new GlLayer(OsDraw.W, OsDraw.H, DETAIL);
    /** Стекло в координатах блока (модель смотрит на север), как в ComputerRenderer. */
    public static final float X0 = 3.375F / 16, X1 = 12.625F / 16, Y0 = (float) ComputerBlock.SCREEN_Y0 / 16, Y1 = (float) ComputerBlock.SCREEN_Y1 / 16, Z = 5.52F / 16;
    /** Чёрная рамка вокруг экрана (как у ноутбука): тонкая: по бокам 0.09, сверху и снизу 0.06 пикселя блока — пропорции 3:2. */
    public static final float BX = 0.09F / 16, BY = 0.06F / 16;
    /** Сам экран внутри рамки. */
    public static final float SX0 = X0 + BX, SX1 = X1 - BX, SY0 = Y0 + BY, SY1 = Y1 - BY;

    private static BlockPos active, last;
    private static Direction facing = Direction.NORTH;
    private static final Matrix4f PROJ = new Matrix4f(), VIEW = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO;
    private static boolean captured;

    public static void show(BlockPos pos, Direction f) {
        active = pos.immutable();
        last = active;
        facing = f;
    }

    public static void hide() {
        active = null;
    }

    /** Последний кадр в буфере экрана принадлежит этому компьютеру (для анимации выключения). */
    public static boolean lastShown(BlockPos pos) {
        return last != null && last.equals(pos);
    }

    public static boolean showing(BlockPos pos) {
        return active != null && active.equals(pos);
    }

    /** Матрицы кадра (из RenderLevelStageEvent). */
    public static void capture(Matrix4f projection, Matrix4f view, Vec3 camera) {
        PROJ.set(projection);
        VIEW.set(view);
        cam = camera;
        captured = true;
    }

    /** Мышь (в единицах GUI) → пиксель экрана ОС, или null, если мимо стекла. */
    public static int[] map(double mouseX, double mouseY) {
        double[] f = mapF(mouseX, mouseY);
        return f == null ? null : new int[] {(int) Math.floor(f[0]), (int) Math.floor(f[1])};
    }

    /** То же с дробной частью — для плавного курсора. */
    public static double[] mapF(double mouseX, double mouseY) {
        if (active == null || !captured) return null;
        var win = Minecraft.getInstance().getWindow();
        double scale = win.getGuiScale();
        double nx = 2 * mouseX * scale / win.getWidth() - 1, ny = 1 - 2 * mouseY * scale / win.getHeight();
        double[][] q = new double[4][];
        float[][] uv = {{SX1, SY1}, {SX0, SY1}, {SX0, SY0}, {SX1, SY0}};   // углы экрана: (0,0) (1,0) (1,1) (0,1)
        for (int i = 0; i < 4; i++) {
            double[] p = ComputerBlock.rotatePoint(uv[i][0], uv[i][1], Z, facing);
            Vector4f v = new Vector4f((float) (active.getX() + p[0] - cam.x), (float) (active.getY() + p[1] - cam.y), (float) (active.getZ() + p[2] - cam.z), 1);
            VIEW.transform(v);
            PROJ.transform(v);
            if (v.w <= 1e-4F) return null;                          // стекло позади камеры
            q[i] = new double[] {v.x / v.w, v.y / v.w};
        }
        double[] h = homography(q);
        if (h == null) return null;
        double[] inv = invert(h);
        if (inv == null) return null;
        double w = inv[6] * nx + inv[7] * ny + inv[8];
        if (Math.abs(w) < 1e-9) return null;
        double u = (inv[0] * nx + inv[1] * ny + inv[2]) / w, t = (inv[3] * nx + inv[4] * ny + inv[5]) / w;
        if (u < -0.02 || u > 1.02 || t < -0.02 || t > 1.02) return null;
        return new double[] {u * OsDraw.W, t * OsDraw.H};
    }

    /** Единичный квадрат → четырёхугольник q (Heckbert). Матрица 3x3 построчно. */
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

    private MonitorView() {}
}
