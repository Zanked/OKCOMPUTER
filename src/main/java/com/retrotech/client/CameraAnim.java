package com.retrotech.client;

import com.retrotech.block.ComputerBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;

/**
 * Кинематографичный наезд на монитор: взгляд плавно поворачивается к центру экрана, угол обзора сужается,
 * пока экран не займёт место окна ОС. Положение игрока не меняется — только камера при рендере.
 */
public final class CameraAnim {
    private static final float OPEN_S = 0.55F, CLOSE_S = 0.4F;
    private static double tx, ty, tz;
    private static boolean opening;
    private static long changedAt;
    private static float from;
    private static double screenFraction = 0.6;

    public static void open(BlockPos pos, Direction facing) {
        double[] c = ComputerBlock.screenCenter(pos, facing);
        float now = raw();
        tx = c[0];
        ty = c[1];
        tz = c[2];
        from = now;
        opening = true;
        changedAt = System.nanoTime();
    }

    public static void close() {
        if (!opening) return;
        from = raw();
        opening = false;
        changedAt = System.nanoTime();
    }

    public static void setScreenFraction(double f) {
        screenFraction = Mth.clamp(f, 0.2, 1.0);
    }

    private static float raw() {
        float s = (System.nanoTime() - changedAt) / 1e9F;
        if (opening) return Math.min(1F, from + s / OPEN_S);
        return Math.max(0F, from - s / CLOSE_S);
    }

    /** 0 — обычная камера, 1 — экран во весь кадр (со сглаживанием). */
    public static float value() {
        if (changedAt == 0) return 0;
        float t = raw();
        return t * t * (3 - 2 * t);
    }

    public static boolean active() {
        return value() > 0.001F;
    }

    public static double[] target() {
        return new double[] {tx, ty, tz};
    }

    /** Вертикальный FOV (град.), при котором стекло монитора займёт долю экрана screenFraction. */
    public static double fovFor(double distance) {
        double half = (ComputerBlock.SCREEN_Y1 - ComputerBlock.SCREEN_Y0) / 16.0 / 2.0 / screenFraction;
        return Math.toDegrees(2 * Math.atan(half / Math.max(0.3, distance)));
    }

    private CameraAnim() {}
}
