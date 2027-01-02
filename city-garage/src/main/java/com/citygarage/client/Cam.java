package com.citygarage.client;

import com.citygarage.entity.CarEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.Util;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Камера в машине: пять видов по F5 и наклон к магнитоле. */
public final class Cam {
    /** Виды: из салона, сзади, сзади подальше, с капота, у переднего колеса. */
    static final int INSIDE = 0, CHASE = 1, FAR = 2, HOOD = 3, WHEEL = 4;
    public record View(Vec3 pos, float yaw, float pitch) {}

    static int mode;
    /** Когда вид сменили: на экране ненадолго появляется его название. */
    static long shown = -100_000;
    /** Наклон взгляда в повороте на двух колёсах, градусы. */
    public static float roll;
    private static boolean in;
    private static CameraType before = CameraType.FIRST_PERSON;
    private static float orbitYaw, orbitPitch, chase, lean;
    private static double dist, fov = 70;
    private static long moved, last;
    private static final Matrix4f TO_CAR = new Matrix4f();
    private static final Quaternionf LOOK = new Quaternionf();

    static boolean leaning() { return Minecraft.getInstance().screen instanceof RadioView; }
    /** Видно ли салон изнутри: рисуем руки и живой экран. */
    static boolean inside() { return !Scene.on() && (mode == INSIDE || leaning()); }
    /** Насколько камера уже у магнитолы. */
    static float near() { return ease(lean); }

    static void tick(Minecraft mc, CarEntity c) {
        if (c == null) {
            if (in) mc.options.setCameraType(before);
            in = false;
            return;
        }
        if (!in) {
            in = true;
            before = mc.options.getCameraType();
            chase = c.getYRot();
            orbitYaw = orbitPitch = lean = 0;
            dist = 3;
        }
        while (mc.options.keyTogglePerspective.consumeClick()) if (mc.screen == null && !Scene.on()) set((mode + 1) % 5, c);
        CameraType want = inside() ? CameraType.FIRST_PERSON : CameraType.THIRD_PERSON_BACK;
        if (mc.options.getCameraType() != want) {
            mc.options.setCameraType(want);
            mc.levelRenderer.needsUpdate();
        }
    }

    static void set(int m, CarEntity c) {
        mode = m;
        orbitYaw = orbitPitch = 0;
        chase = c.getYRot();
        dist = m == FAR ? 5 : 3;
        shown = Util.getMillis();
    }

    /** Мышь снаружи крутит камеру, а не голову водителя. */
    public static boolean turn(double dx, double dy) {
        if (Scene.on()) return true;
        if (inside() || ClientSetup.car() == null) return false;
        if (dx == 0 && dy == 0) return true;                                 // игра зовёт сюда каждый кадр, даже когда мышь стоит
        orbitYaw = Mth.wrapDegrees(orbitYaw + (float) dx * 0.15F);
        orbitPitch = Mth.clamp(orbitPitch + (float) dy * 0.15F, -60, 70);
        moved = Util.getMillis();
        return true;
    }

    private static float ease(float t) { return t * t * (3 - 2 * t); }

    /** Место камеры в этом кадре или null, если решает игра. */
    public static View frame(Entity e, Vec3 pos, float yaw, float pitch, float pt) {
        Minecraft mc = Minecraft.getInstance();
        roll = 0;
        View film = e == mc.player ? Scene.frame(pt) : null;
        if (film != null) return film;
        if (!(e instanceof LocalPlayer) || e != mc.player || !(e.getVehicle() instanceof CarEntity c)) return null;
        long t = Util.getMillis();
        float dt = Math.min(0.1F, (t - last) / 1000F);
        last = t;
        lean = leaning() ? Math.min(1, lean + dt / 0.28F) : mode == INSIDE ? Math.max(0, lean - dt / 0.22F) : 0;
        View v = null;
        Vec3 at = new Vec3(Mth.lerp(pt, c.xo, c.getX()), Mth.lerp(pt, c.yo, c.getY()), Mth.lerp(pt, c.zo, c.getZ()));
        float cy = Mth.rotLerp(pt, c.yRotO, c.getYRot()), cp = Mth.lerp(pt, c.xRotO, c.getXRot());
        if (inside()) {
            if (lean > 0) {
                float k = ease(lean);
                Vec3 to = local(at, cy, cp, -0.262, 1.044 + c.kind().oy, -0.045 + c.kind().oz);
                v = new View(pos.lerp(to, k), yaw + Mth.wrapDegrees(cy - yaw) * k, Mth.lerp(k, pitch, 4 + cp));
            } else if (c.kind().bike != null) {                              // голова наклоняется вместе с седоком, но не в стену
                Vec3 s = c.seat(e);
                float tip = Mth.lerp(pt, c.leanO, c.lean);
                double eye = pos.y - at.y - s.y - s.z * Math.tan(Math.toRadians(-cp));
                boolean first = c.left(e);                                   // водителю виден руль, пассажир смотрит поверх его головы
                Vector3f o = new Vector3f(0, (float) (s.y + eye * (first ? 0.90 : 1.24)), (float) s.z - (first ? 0.16F : 0.25F)).rotateZ(tip * Mth.DEG_TO_RAD).rotateX(cp * Mth.DEG_TO_RAD).rotateY(-cy * Mth.DEG_TO_RAD);
                Vec3 mid = new Vec3(pos.x, pos.y - eye * 0.10, pos.z), way = at.add(o.x, o.y, o.z).subtract(mid);
                double far = way.length();
                if (far > 0.02) far = Math.max(0, free(c, mid, way.scale(1 / far), far, 0) / far);
                roll = tip * 0.45F * Mth.cos((yaw - cy) * Mth.DEG_TO_RAD);
                v = new View(mid.add(way.scale(Math.min(1, far))), yaw, pitch);
            }
        } else {
            double[] k0 = c.kind().cams;
            boolean goes = Math.abs(c.speed()) > 0.05F;
            if (goes && t - moved > 2500) {                                  // поехал — камера сама возвращается назад
                float k = (float) Math.exp(-dt * 3);
                orbitYaw *= k;
                orbitPitch *= k;
            }
            float d = Mth.wrapDegrees(cy - chase);
            chase = Math.abs(d) > 100 ? cy : Mth.wrapDegrees(chase + d * (1 - (float) Math.exp(-dt * 7)));
            if (mode == CHASE || mode == FAR) {
                float a = chase + orbitYaw, p = Mth.clamp((mode == CHASE ? 11 : 20) + orbitPitch, -25, 85);
                Vec3 from = at.add(0, mode == CHASE ? k0[0] : k0[1], 0), back = Vec3.directionFromRotation(p, a).reverse();
                double free = free(c, from, back, mode == CHASE ? k0[2] : k0[3]);
                dist = Math.min(free, dist + (free - dist) * (1 - Math.exp(-dt * 6)));
                v = new View(from.add(back.scale(dist)), a, p);
            } else if (mode == HOOD) v = new View(local(at, cy, cp, 0, k0[4], k0[5]), cy + orbitYaw, Mth.clamp(5 + cp + orbitPitch, -80, 80));
            else {
                Vec3 from = local(at, cy, cp, c.kind().bike == null ? 1.0 : 0.2, 0.75, 0), to = local(at, cy, cp, k0[6], k0[7], k0[8]), way = to.subtract(from);
                double far = way.length();
                v = new View(from.add(way.scale(free(c, from, way.scale(1 / far), far) / far)), cy + 7 + orbitYaw, Mth.clamp(3 + cp + orbitPitch, -80, 80));
            }
        }
        ray(c, at, v == null ? new View(pos, yaw, pitch) : v, pt);
        return v;
    }

    /** Точка из осей машины (место и поворот — на этот кадр). */
    private static Vec3 local(Vec3 at, float yaw, float pitch, double x, double y, double z) {
        double a = Math.toRadians(yaw), c = Math.cos(a), s = Math.sin(a);
        return new Vec3(at.x + x * c - z * s, at.y + y + z * Math.tan(Math.toRadians(-pitch)), at.z + x * s + z * c);
    }

    /** Сколько можно отъехать, чтобы камера не ушла в стену: пять лучей, как у самой игры. */
    private static double free(CarEntity c, Vec3 from, Vec3 dir, double want) { return free(c, from, dir, want, 0.3); }

    private static double free(CarEntity c, Vec3 from, Vec3 dir, double want, double least) {
        for (int i = 0; i < 5; i++) {
            Vec3 o = i == 0 ? Vec3.ZERO : new Vec3((i & 1) == 0 ? 0.15 : -0.15, i > 2 ? 0.15 : -0.15, (i == 1 || i == 4) ? 0.15 : -0.15), a = from.add(o);
            HitResult h = c.level().clip(new ClipContext(a, a.add(dir.scale(want + 0.2)), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, c));
            if (h.getType() != HitResult.Type.MISS) want = Math.min(want, Math.max(least, h.getLocation().distanceTo(a) - 0.2));
        }
        return want;
    }

    // ---------------------------------------------------------------- мышь на магнитоле
    static double fov(double f) {
        if (Scene.on()) return fov = Scene.fov();
        CarEntity c = ClientSetup.car();
        if (c != null) f = inside() ? Mth.lerp(near(), f, 52) : f * (1 + 0.10 * Math.min(1, Math.abs(c.speed()) / 1.35));
        return fov = f;
    }

    private static void ray(CarEntity c, Vec3 at, View v, float pt) {
        PoseStack p = new PoseStack();
        p.translate(at.x - v.pos.x, at.y - v.pos.y, at.z - v.pos.z);
        CarRenderer.stand(c, pt, p);
        CarRenderer.sway(c, pt, p);
        TO_CAR.set(p.last().pose()).invertAffine();
        LOOK.identity().rotationYXZ((float) Math.PI - v.yaw * Mth.DEG_TO_RAD, -v.pitch * Mth.DEG_TO_RAD, 0);
    }

    /** Луч из точки окна (-1..1) в осях машины: откуда и куда. */
    static Vector3f[] ray(float x, float y) {
        Window w = Minecraft.getInstance().getWindow();
        float k = (float) Math.tan(Math.toRadians(fov / 2)), a = w.getWidth() / (float) Math.max(1, w.getHeight());
        Vector3f d = LOOK.transform(new Vector3f(x * k * a, y * k, -1));
        return new Vector3f[]{TO_CAR.transformPosition(new Vector3f()), TO_CAR.transformDirection(d)};
    }

    private Cam() {}
}
