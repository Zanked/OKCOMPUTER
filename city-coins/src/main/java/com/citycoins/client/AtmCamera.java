package com.citycoins.client;

import com.citycoins.block.AtmBlock;
import com.citycoins.block.AtmGeo;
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
    /** То же, когда камера отъезжает показать, как вылезают купюры. */
    private static final double FILL_CASH = 0.36;
    private static final float PEEK_IN = 0.3F, PEEK_HOLD = 1.15F, PEEK_OUT = 0.45F;
    private static Vec3 target = Vec3.ZERO, cash = Vec3.ZERO;
    private static long peekAt;
    private static boolean opening, started;
    private static long changedAt;
    private static float from;
    private static CameraType prevType;

    public static void open(Level level, BlockPos lower) {
        BlockState st = level.getBlockState(lower);
        Direction facing = st.hasProperty(AtmBlock.FACING) ? st.getValue(AtmBlock.FACING) : Direction.NORTH;
        target = Vec3.atLowerCornerOf(lower).add(AtmGeo.screenCenter(facing));
        cash = Vec3.atLowerCornerOf(lower).add(AtmGeo.cashCenter(facing));
        peekAt = 0;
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

    /** Банкомат выдаёт деньги: на пару секунд отъехать и показать щель. */
    public static void peek() {
        peekAt = System.nanoTime();
    }

    /** 0 — в кадре экран, 1 — экран вместе со щелью. */
    private static float peekValue() {
        if (peekAt == 0) return 0;
        float s = (System.nanoTime() - peekAt) / 1e9F;
        float t = s < PEEK_IN ? s / PEEK_IN : s < PEEK_IN + PEEK_HOLD ? 1 : 1 - (s - PEEK_IN - PEEK_HOLD) / PEEK_OUT;
        if (t <= 0) { peekAt = 0; return 0; }
        return t * t * (3 - 2 * t);
    }

    public static Vec3 target() { return peekAt == 0 ? target : target.lerp(cash, peekValue()); }

    /** Вертикальный угол обзора (град.), при котором стекло займёт FILL кадра с расстояния distance. */
    public static double fovFor(double distance) {
        double half = AtmGeo.SCREEN_H / 2.0 / (FILL + (FILL_CASH - FILL) * peekValue());
        return Math.toDegrees(2 * Math.atan(half / Math.max(0.3, distance)));
    }

    private AtmCamera() {}
}
