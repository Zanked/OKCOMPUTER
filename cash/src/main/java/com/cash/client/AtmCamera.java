package com.cash.client;

import com.cash.block.AtmBlock;
import com.cash.block.AtmGeo;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Кинематографичный наезд на экран банкомата: камера плавно уезжает с места игрока на точку прямо перед стеклом,
 * поворачивается строго на него и сужает угол обзора, пока стекло не займёт FILL высоты кадра. Игрок остаётся на месте.
 */
public final class AtmCamera {
    /** Доля высоты кадра, которую занимает стекло в конце наезда. */
    public static final double FILL = 0.74;
    private static final float OPEN_S = 0.8F, CLOSE_S = 0.5F;
    private static Vec3 target = Vec3.ZERO;
    private static float yaw, pitch;
    private static double fov = 40;
    private static boolean opening, started;
    private static long changedAt;
    private static float from;
    private static CameraType prevType;

    public static void open(Level level, BlockPos lower) {
        BlockState st = level.getBlockState(lower);
        Direction facing = st.hasProperty(AtmBlock.FACING) ? st.getValue(AtmBlock.FACING) : Direction.NORTH;
        Vec3 c = Vec3.atLowerCornerOf(lower).add(AtmGeo.screenCenter(facing));
        Vec3 n = AtmGeo.screenNormal(facing);
        double d = 0.85;
        for (double t = 0.1; t <= 0.85; t += 0.05) {                       // не въезжаем в стену перед банкоматом
            BlockPos bp = BlockPos.containing(c.add(n.scale(t)));
            BlockState bs = level.getBlockState(bp);
            if (!(bs.getBlock() instanceof AtmBlock) && !bs.getCollisionShape(level, bp).isEmpty()) {
                d = t - 0.15;
                break;
            }
        }
        d = Mth.clamp(d, 0.32, 0.85);
        target = c.add(n.scale(d));
        yaw = (float) Math.toDegrees(Math.atan2(n.x, -n.z));               // смотрим на стекло: направление взгляда = -n
        pitch = (float) Math.toDegrees(-Math.asin(-n.y));
        fov = Math.toDegrees(2 * Math.atan(AtmGeo.SCREEN_H / (2 * d * FILL)));
        float now = raw();
        from = started ? now : 0;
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

    /** 0 — обычная камера, 1 — стекло во весь кадр (со сглаживанием). */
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

    /** Камера вернулась на место: можно закрывать экран. */
    public static boolean finished() {
        return started && !opening && raw() <= 0F;
    }

    /** Сбрасывает состояние и возвращает тип камеры. */
    public static void reset() {
        started = false;
        opening = false;
        if (prevType != null) {
            Minecraft.getInstance().options.setCameraType(prevType);
            prevType = null;
        }
    }

    public static Vec3 target() { return target; }
    public static float yaw() { return yaw; }
    public static float pitch() { return pitch; }
    public static double fov() { return fov; }

    private AtmCamera() {}
}
