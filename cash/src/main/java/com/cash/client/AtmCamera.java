package com.cash.client;

import com.cash.block.AtmBlock;
import com.cash.block.AtmGeo;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Кинематографичный наезд на экран банкомата — как у компьютера: игрок и камера остаются на месте, взгляд плавно
 * поворачивается к центру стекла, а угол обзора сужается, пока стекло не займёт FILL высоты кадра.
 */
public final class AtmCamera {
    /** Доля высоты кадра, которую занимает стекло в конце наезда (вокруг видна рамка и ниша терминала). */
    public static final double FILL = 0.62;
    private static final float OPEN_S = 0.6F, CLOSE_S = 0.42F;
    private static Vec3 target = Vec3.ZERO;
    private static boolean opening, started;
    private static long changedAt;
    private static float from;
    private static CameraType prevType;

    public static void open(Level level, BlockPos lower) {
        BlockState st = level.getBlockState(lower);
        Direction facing = st.hasProperty(AtmBlock.FACING) ? st.getValue(AtmBlock.FACING) : Direction.NORTH;
        target = Vec3.atLowerCornerOf(lower).add(AtmGeo.screenCenter(facing));
        from = started ? raw() : 0;
        started = true;
        opening = true;
        changedAt = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (prevType == null) prevType = mc.options.getCameraType();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
    }

    public static void close() {
        if (!started || !opening) return;
        from = raw();
        opening = false;
        changedAt = System.nanoTime();
    }

    private static float raw() {
        if (!started) return 0;
        float s = (System.nanoTime() - changedAt) / 1e9F;
        return opening ? Math.min(1F, from + s / OPEN_S) : Math.max(0F, from - s / CLOSE_S);
    }

    /** 0 — обычная камера, 1 — экран в кадре (со сглаживанием). */
    public static float value() {
        float t = raw();
        return t * t * (3 - 2 * t);
    }

    public static boolean active() {
        return started && value() > 0.001F;
    }

    public static boolean arrived() {
        return started && opening && raw() >= 1F;
    }

    public static boolean closing() {
        return started && !opening;
    }

    public static boolean finished() {
        return started && !opening && raw() <= 0F;
    }

    public static void reset() {
        started = false;
        opening = false;
        if (prevType != null) {
            Minecraft.getInstance().options.setCameraType(prevType);
            prevType = null;
        }
    }

    public static Vec3 target() { return target; }

    /** Вертикальный угол обзора (град.), при котором стекло займёт FILL кадра с расстояния distance. */
    public static double fovFor(double distance) {
        double half = AtmGeo.SCREEN_H / 2.0 / FILL;
        return Math.toDegrees(2 * Math.atan(half / Math.max(0.3, distance)));
    }

    private AtmCamera() {}
}
