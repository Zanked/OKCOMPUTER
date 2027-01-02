package com.citycoins.client;

import com.citycoins.block.AtmGeo;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Какой банкомат сейчас показывает живой экран, и перевод мыши в пиксели этого экрана: углы стекла проецируются матрицами
 * кадра, по четырём точкам строится перспективное преобразование — попадание точное под любым углом.
 */
public final class AtmView {
    private static BlockPos active;
    private static Direction facing = Direction.NORTH;
    private static final Matrix4f PROJ = new Matrix4f(), VIEW = new Matrix4f();
    private static Vec3 cam = Vec3.ZERO;
    private static boolean captured;

    public static void show(BlockPos pos, Direction f) {
        active = pos.immutable();
        facing = f;
    }

    public static void hide() {
        active = null;
    }

    public static boolean showing(BlockPos pos) {
        return active != null && active.equals(pos);
    }

    public static void capture(Matrix4f projection, Matrix4f view, Vec3 camera) {
        PROJ.set(projection);
        VIEW.set(view);
        cam = camera;
        captured = true;
    }

    /** Мышь (в единицах GUI) -> пиксель экрана банкомата (дробный), или null, если мимо стекла. */
    public static double[] map(double mouseX, double mouseY) {
        if (active == null || !captured) return null;
        var win = Minecraft.getInstance().getWindow();
        double scale = win.getGuiScale();
        double nx = 2 * mouseX * scale / win.getWidth() - 1, ny = 1 - 2 * mouseY * scale / win.getHeight();
        // углы холста (0,0) (1,0) (1,1) (0,1): зритель видит x = GX1 слева, верх стекла — дальний край наклона
        double[][] c = {{AtmGeo.GX1, AtmGeo.GT1}, {AtmGeo.GX0, AtmGeo.GT1}, {AtmGeo.GX0, AtmGeo.GT0}, {AtmGeo.GX1, AtmGeo.GT0}};
        double[][] q = new double[4][];
        for (int i = 0; i < 4; i++) {
            Vec3 l = AtmGeo.local(c[i][0], c[i][1], AtmGeo.GZ);
            Vec3 p = AtmGeo.rotatePoint(l.x, l.y, l.z, facing);
            Vector4f v = new Vector4f((float) (active.getX() + p.x - cam.x), (float) (active.getY() + p.y - cam.y), (float) (active.getZ() + p.z - cam.z), 1);
            VIEW.transform(v);
            PROJ.transform(v);
            if (v.w <= 1e-4F) return null;
            q[i] = new double[] {v.x / v.w, v.y / v.w};
        }
        double[] h = homography(q);
        if (h == null) return null;
        double[] inv = invert(h);
        if (inv == null) return null;
        double w = inv[6] * nx + inv[7] * ny + inv[8];
        if (Math.abs(w) < 1e-9) return null;
        double u = (inv[0] * nx + inv[1] * ny + inv[2]) / w, t = (inv[3] * nx + inv[4] * ny + inv[5]) / w;
        if (u < 0 || u > 1 || t < 0 || t > 1) return null;
        return new double[] {u * AtmLayer.W, t * AtmLayer.H};
    }

    /** Куда смотрит мышь: направление луча из камеры в мире (не единичное), или null, пока кадра не было. */
    static Vec3 ray(double mouseX, double mouseY) {
        if (!captured) return null;
        var win = Minecraft.getInstance().getWindow();
        double scale = win.getGuiScale();
        Vector4f v = new Vector4f((float) (2 * mouseX * scale / win.getWidth() - 1), (float) (1 - 2 * mouseY * scale / win.getHeight()), 0.5F, 1);
        new Matrix4f(PROJ).mul(VIEW).invert().transform(v);
        return Math.abs(v.w) < 1e-9F ? null : new Vec3(v.x / v.w, v.y / v.w, v.z / v.w);
    }

    static Vec3 camera() {
        return cam;
    }

    /** Единичный квадрат -> четырёхугольник q (Heckbert). */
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

    private AtmView() {}
}
