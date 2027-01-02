package com.citycoins.client;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Камера плавно встаёт перед автоматом, чтобы были видны и полки, и панель, и лоток. Игрок остаётся где стоял. */
public final class VendCamera {
    private static final float OPEN_S = 0.55F, CLOSE_S = 0.4F;
    /** Откуда и куда смотрит камера, в единицах автомата (1/32 блока). */
    static final float EYE_Y = 36, FAR = 88, LOOK_Y = 29.5F, LOOK_Z = 12;
    private static BlockPos pos = BlockPos.ZERO;
    private static Direction facing = Direction.SOUTH;
    private static float dist = FAR, from;
    private static boolean started, opening;
    private static long changedAt;
    private static CameraType prevType;

    /** Точка автомата -> мир. */
    static Vec3 world(BlockPos p, Direction f, double x, double y, double z) {
        x /= 32;
        z /= 32;
        return new Vec3(p.getX() + 0.5 + x * f.getStepZ() + z * f.getStepX(), p.getY() + y / 32, p.getZ() + 0.5 - x * f.getStepX() + z * f.getStepZ());
    }

    public static void open(Level level, BlockPos p, Direction f) {
        pos = p.immutable();
        facing = f;
        dist = FAR;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {                                       // напротив стена — камера встаёт ближе, перед ней
            Vec3 a = world(p, f, 0, EYE_Y, 14), b = world(p, f, 0, EYE_Y, FAR + 4);
            HitResult h = level.clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, mc.player));
            if (h.getType() != HitResult.Type.MISS) dist = Math.max(34F, 14 + (float) h.getLocation().distanceTo(a) * 32 - 4);
        }
        from = started ? raw() : 0;
        started = opening = true;
        changedAt = System.nanoTime();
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

    public static float value() {
        float t = raw();
        return t * t * (3 - 2 * t);
    }

    public static boolean active() { return started && value() > 0.001F; }
    public static boolean arrived() { return started && opening && raw() >= 1F; }
    public static boolean closing() { return started && !opening; }
    public static boolean finished() { return started && !opening && raw() <= 0F; }

    public static void reset() {
        started = opening = false;
        if (prevType != null) {
            Minecraft.getInstance().options.setCameraType(prevType);
            prevType = null;
        }
    }

    /** Где камера сейчас: между глазами игрока и своим местом перед автоматом. */
    public static Vec3 at(Vec3 eyes) {
        return eyes.lerp(eye(), value());
    }

    static float eyeZ() { return dist; }
    static Vec3 eye() { return world(pos, facing, 0, EYE_Y, dist); }
    static Vec3 target() { return world(pos, facing, 0, LOOK_Y, LOOK_Z); }

    /** Угол, при котором в кадр помещается весь автомат по высоте и по ширине. */
    static double fov() {
        var win = Minecraft.getInstance().getWindow();
        double aspect = win.getWidth() / (double) Math.max(1, win.getHeight());
        double half = Math.max(31.5, 25 / aspect);
        return Mth.clamp(Math.toDegrees(2 * Math.atan(half / (dist - LOOK_Z))), 20, 120);
    }

    private VendCamera() {}
}
