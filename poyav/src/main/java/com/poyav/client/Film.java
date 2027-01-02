package com.poyav.client;

import com.poyav.Done;
import com.poyav.Kind;
import com.poyav.Show;
import com.poyav.Spot;
import com.poyav.Style;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Камера своей сценки. Путь — вокруг игрока: угол, дальность и высота меняются плавно по нескольким опорным точкам.
 * Он выбирается один раз в начале: из нескольких вариантов берётся тот, где меньше стен на пути.
 */
public final class Film {
    public record View(Vec3 pos, float yaw, float pitch) {}

    /** Сколько камера возвращается в глаза игрока, мс. */
    private static final int BACK = 520;
    private static Scene scene, recent;
    private static float[] when, angle, away, high, look, wide;
    private static boolean indoor;
    private static View last;
    private static double lastFov = 60;
    private static long over = -1, began;
    private static boolean jump, dead;
    /** Вход в мир: откуда и куда камера смотрит в небо; в помещение она попадает сквозь облачко в такт GATE. */
    private static Vec3 above;
    private static float aboveYaw;
    private static float gate = -1;
    private static final float UP = -24, HIGH = 44;

    /** Сценка идёт: управление и худ спрятаны. */
    static boolean on() { return scene != null; }
    static Scene scene() { return scene; }
    static boolean wakes() { return scene != null ? scene.s.kind() == Kind.WAKE : recent != null && recent.s.kind() == Kind.WAKE; }
    static boolean death() { return scene != null && scene.s.kind() == Kind.DEATH; }
    /** Камера ещё не вернулась в глаза. */
    static boolean busy() { return scene != null || over >= 0; }
    /** Эту сценку ещё рисовать: камера её показывает или только что показывала. */
    static boolean holds(Scene q) { return scene == q || over >= 0 && recent == q; }

    // ---------------------------------------------------------------- начало и конец
    static void start(Scene s) {
        Minecraft mc = Minecraft.getInstance();
        scene = s;
        over = -1;
        last = null;
        jump = true;
        dead = false;
        began = Util.getMillis();
        above = null;
        gate = -1;
        if (s.sky) {
            Vec3 at = s.place(1);
            double a = Math.toRadians(aboveYaw = mc.player.getYRot()), base = Math.max(at.y, mc.level.getLevelData().getHorizonHeight(mc.level));
            above = new Vec3(at.x + Math.sin(a) * 22, base + HIGH, at.z - Math.cos(a) * 22);
        }
        plan(mc.player);
    }

    static void began() { began = Util.getMillis(); }
    /** Земля загрузилась: теперь видно, где стены и крыша, — путь вниз выбирается заново. Небо остаётся на месте. */
    static void again() { if (scene != null && Minecraft.getInstance().player != null) plan(Minecraft.getInstance().player); }

    /** Загрузилось то, что под камерой: если там башня, поднимаемся над ней. Птицы летят вместе с камерой, поэтому этого не видно. */
    static void rise() {
        if (above == null || scene == null) return;
        BlockPos b = BlockPos.containing(above);
        if (!scene.level.hasChunkAt(b)) return;
        double want = scene.level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, b.getX(), b.getZ()) + 9;
        if (want > above.y) above = above.add(0, Math.min(want - above.y, 0.6 + (want - above.y) * 0.2), 0);
    }

    private static float seconds() { return (Util.getMillis() - began) / 1000F; }
    /** Насколько ещё видно небо, 0..1. */
    static float sky() {
        if (scene == null || above == null) return 0;
        float d = scene.s.delay();
        return 1 - Glow.soft((scene.time(0) - Show.SKY - (d - Show.SKY) * 0.35F) / (d - Show.SKY));
    }
    /** Облачко, за которым камера проходит крышу, 0..1. */
    static float cloud(float t) { return gate < 0 || scene == null ? 0 : Glow.soft(1.35F - Math.abs(t - gate) / 7F); }

    static void birds(net.minecraft.client.renderer.MultiBufferSource.BufferSource buf, org.joml.Matrix4f pose) {
        Minecraft mc = Minecraft.getInstance();
        if (scene == null || above == null || !scene.started || scene.time(0) > scene.s.delay()) return;
        Birds.draw(buf, pose, above, mc.gameRenderer.getMainCamera().getPosition(), aboveYaw, seconds(), Birds.day(scene.level));
        buf.endBatch();
    }

    /** Пока камера смотрит в небо, игра готовит всё, что под ней. */
    static int calls;
    static String dbg = "";
    public static Frustum ground(Frustum f) {
        calls++;
        if (scene == null || above == null || !scene.started || scene.time(0) > Show.SKY || last == null) return f;
        Frustum g = new Frustum(new org.joml.Matrix4f().rotationX(Mth.HALF_PI), new org.joml.Matrix4f().perspective(2.62F, 1, 0.05F, 1024));
        g.prepare(last.pos.x, last.pos.y, last.pos.z);
        var pp = Minecraft.getInstance().player.position();
        dbg = last.pos + " cam " + g.isVisible(new net.minecraft.world.phys.AABB(last.pos.x - 4, last.pos.y - 4, last.pos.z - 4, last.pos.x + 4, last.pos.y + 4, last.pos.z + 4)) + " me " + g.isVisible(new net.minecraft.world.phys.AABB(pp.x - 4, pp.y - 4, pp.z - 4, pp.x + 4, pp.y + 4, pp.z + 4)) + " real " + f.isVisible(new net.minecraft.world.phys.AABB(pp.x - 4, pp.y - 4, pp.z - 4, pp.x + 4, pp.y + 4, pp.z + 4));
        return g;
    }

    static void end(boolean soft) {
        if (scene == null) return;
        boolean told = scene.s.kind() != Kind.DEATH && !scene.example;
        recent = scene;
        scene = null;
        over = soft && last != null ? Util.getMillis() : -1;
        var net = Minecraft.getInstance().getConnection();
        if (told && net != null && net.hasChannel(Done.TYPE)) PacketDistributor.sendToServer(new Done());
    }

    static void clear() {
        scene = null;
        recent = null;
        over = -1;
        last = null;
        above = null;
        gate = -1;
    }

    static void tick() {
        if (scene == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || scene.level != mc.level || mc.getCameraEntity() != mc.player) {
            clear();
            return;
        }
        if (death()) {
            if (mc.player.isDeadOrDying()) dead = true;                      // весть о смерти приходит чуть раньше, чем кончается здоровье
            if (!scene.preview() && !mc.player.isDeadOrDying() && (dead || scene.age > 60)) end(false);
            else if (scene.preview() && scene.time(0) > 62) end(true);
            return;
        }
        if (mc.player.isDeadOrDying()) end(false);
        else if (scene.time(0) >= finish()) end(true);
    }

    private static float finish() { return when[when.length - 1]; }

    /** Кнопки ходьбы молчат, прыжок пропускает сценку. */
    static void input(Input in) {
        if (scene == null) return;
        boolean now = in.jumping;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        in.forwardImpulse = in.leftImpulse = 0;
        if (now && !jump && scene.started && Util.getMillis() - began > 350 && !death()) skip();
        jump = now;
    }

    static void skip() {
        Scene s = scene;
        if (s == null) return;
        end(true);
        s.skipped = true;
    }

    // ---------------------------------------------------------------- путь
    private static void set(float[]... k) {
        int n = k.length;
        when = new float[n];
        angle = new float[n];
        away = new float[n];
        high = new float[n];
        look = new float[n];
        wide = new float[n];
        for (int i = 0; i < n; i++) {
            when[i] = k[i][0];
            angle[i] = k[i][1];
            away[i] = k[i][2];
            high[i] = k[i][3];
            look[i] = k[i][4];
            wide[i] = k[i][5];
        }
    }

    private static void plan(LocalPlayer p) {
        Vec3 at = scene.place(1);
        Kind kind = scene.s.kind();
        float d = scene.s.delay(), e = scene.length(), yaw = p.getYRot();
        Vec3 head = at.add(0, 1.7, 0);
        double roof = p.level().clip(new ClipContext(head, head.add(0, 48, 0), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getLocation().y - at.y;
        indoor = roof < 14;
        if (kind == Kind.WAKE) {
            set(new float[]{0, 0, 0, 0, 0, 52}, new float[]{46, 0, 0, 0, 0, 60});
            return;
        }
        if (kind == Kind.DEATH) {
            float s = Shards.hash(scene.age + (int) at.x * 31 + (int) at.z, 5) < 0.5F ? 1 : -1;
            float top = indoor ? (float) Math.max(2.2, roof - 0.5) : 7.5F;
            set(new float[]{0, yaw + 180, 0.4F, 1.62F, 1.45F, 66}, new float[]{16, yaw + 180 + 18 * s, 2.7F, Math.min(2.5F, top), 0.9F, 56}, new float[]{60, yaw + 180 + 52 * s, 4.3F, Math.min(4.2F, top), 1.3F, 52},
                    new float[]{170, yaw + 180 + 95 * s, 6.0F, top, 1.0F, 50}, new float[]{1400, yaw + 180 + 700 * s, 6.4F, top, 0.8F, 50});
            return;
        }
        // откуда лучше всего видно само появление
        Style w = scene.s.style();
        float base = switch (w) {
            case TAXI -> City.yaw(new Vec3(Spot.dir(scene.s.plan()).z, 0, -Spot.dir(scene.s.plan()).x).scale(-1));
            case LIFT -> City.yaw(Spot.dir(scene.s.plan()));
            default -> yaw;
        };
        float r = w == Style.TAXI ? 5.4F : w == Style.LIFT ? 4.4F : w == Style.BOOTH ? 4.3F : 3.5F, h = w == Style.TAXI ? 1.9F : w == Style.LIGHT ? 1.35F : 1.65F, l = w == Style.LIGHT ? 1.0F : 1.2F;
        float far = kind == Kind.JOIN ? 36 : kind == Kind.RESPAWN ? 12 : 24, up = kind == Kind.JOIN ? 50 : kind == Kind.RESPAWN ? 12 : 36;
        float s0 = above == null ? 0 : Show.SKY, go = d - s0;
        if (above != null) {
            far = 20;
            up = 34;
            gate = indoor ? d - 7 : -1;
        }
        float[][] best = null;
        double least = 1e9;
        for (int i = 0; i < 8; i++) {
            float s = i % 2 == 0 ? 1 : -1, z = i < 4 ? 1 : 0.68F, a = i % 4 < 2 ? 34 : 62, back = base + s * a + Mth.wrapDegrees(yaw + 180 - base - s * a);
            float side = Math.signum(back - base - s * a);
            float[][] k = indoor
                    ? new float[][]{{above == null ? 0 : d - 14, base + s * (a + 50), r * 1.2F * z, (float) Math.min(roof - 0.4, 2.7), l, 62}, {d + e * 0.55F, base + s * a, r * z, h, l, 54}, {d + e, base + s * (a - 10), r * 0.86F * z, h, l + 0.15F, 54}, {d + e + 14, back, 1.3F, 1.75F, 1.62F, 62}}
                    : new float[][]{{s0, base + s * (a + (kind == Kind.JOIN ? 110 : 95)), far, up, above != null ? 8 : kind == Kind.JOIN ? up * 0.62F : up * 0.3F, 64}, {s0 + go * 0.62F, base + s * (a + 48), far * 0.34F + r * 0.6F, up * 0.24F, up * 0.05F + l, 60}, {d + e * 0.30F, base + s * a, r * z, h, l, 54}, {d + e * 0.92F, base + s * (a - 12), r * 0.84F * z, h, l + 0.15F, 52}, {d + e + 14, back, 1.3F, 1.75F, 1.62F, 62}};
            double bad = Math.abs(back - base - s * a) / 400 + (i >= 4 ? 0.8 : 0) + (i % 4 >= 2 ? 0.3 : 0) + (side == 0 ? 0 : 0);
            set(k);
            int n = 26;
            for (int j = 0; j < n; j++) {
                float t = finish() * j / n;
                Vec3 v = spot(at, t);
                if (above != null && gate < 0 && t < d) v = above.lerp(v, Glow.soft((t - s0) / go));
                boolean show = t > d - 4;
                if (v.y - at.y < 90 && solid(p, v)) bad += show ? 3 : 1;
                if (show && !clear(p, v, at.add(0, 1.2, 0))) bad += 2;
                if (show && w != Style.LIGHT && t < d + e * 0.6F && !clear(p, v, at.add(0, 0.4, 0))) bad += 0.6;
            }
            if (bad < least) {
                least = bad;
                best = k;
            }
        }
        set(best);
    }

    private static boolean solid(LocalPlayer p, Vec3 v) {
        BlockPos b = BlockPos.containing(v);
        return p.level().getBlockState(b).isViewBlocking(p.level(), b);
    }

    private static boolean clear(LocalPlayer p, Vec3 a, Vec3 b) { return p.level().clip(new ClipContext(b, a, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getType() == HitResult.Type.MISS; }

    /** Гладкая кривая через точки, без перелётов. */
    static float curve(float[] v, float t) {
        int n = when.length;
        if (t <= when[0]) return v[0];
        if (t >= when[n - 1]) return v[n - 1];
        int i = 0;
        while (t > when[i + 1]) i++;
        float h = when[i + 1] - when[i], u = (t - when[i]) / h, a = slope(v, i), b = slope(v, i + 1), u2 = u * u, u3 = u2 * u;
        return (2 * u3 - 3 * u2 + 1) * v[i] + (u3 - 2 * u2 + u) * h * a + (3 * u2 - 2 * u3) * v[i + 1] + (u3 - u2) * h * b;
    }

    private static float slope(float[] v, int i) {
        int n = when.length;
        if (i == 0) return above != null && scene != null ? 0 : (v[1] - v[0]) / (when[1] - when[0]) * 0.8F;
        if (i == n - 1) return 0;
        float h0 = when[i] - when[i - 1], h1 = when[i + 1] - when[i], d0 = (v[i] - v[i - 1]) / h0, d1 = (v[i + 1] - v[i]) / h1;
        return d0 * d1 <= 0 ? 0 : (h0 + h1) * 3 / ((2 * h1 + h0) / d0 + (h1 + 2 * h0) / d1);
    }

    private static Vec3 spot(Vec3 at, float t) {
        double a = Math.toRadians(curve(angle, t)), r = curve(away, t);
        return at.add(-Math.sin(a) * r, curve(high, t), Math.cos(a) * r);
    }

    // ---------------------------------------------------------------- кадр
    public static View frame(Vec3 pos, float yaw, float pitch, float pt) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return null;
        if (scene != null && scene.level == mc.level) {
            float t = scene.time(mc.getTimer().getGameTimeDeltaPartialTick(true));
            Vec3 at = scene.place(pt);
            View v;
            if (scene.s.kind() == Kind.WAKE) {
                float k = Glow.soft(t / 46), q = 1 - (1 - k) * (1 - k);
                Vec3 eye = p.getEyePosition(pt);
                float y = p.getViewYRot(pt);
                v = new View(new Vec3(eye.x, Mth.lerp(q, at.y + 0.42, eye.y), eye.z), y + (1 - q) * 14, Mth.lerp(q, -74, p.getViewXRot(pt)));
            } else {
                Vec3 c = spot(at, t), aim = at.add(0, curve(look, t), 0);
                double r = curve(away, t);
                boolean still = above != null && (gate < 0 ? t < scene.s.delay() : t < gate);
                if (still) {                                                 // ещё в небе или на пути вниз
                    float s0 = Show.SKY, go = (gate < 0 ? scene.s.delay() : gate) - s0, k = Glow.soft((t - s0) / go);
                    if (gate >= 0) {
                        int roof = p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x), Mth.floor(at.z));
                        double a = Math.toRadians(aboveYaw);
                        c = new Vec3(at.x + Math.sin(a) * 5, Math.max(roof, at.y) + 7, at.z - Math.cos(a) * 5);
                        aim = new Vec3(at.x, Math.max(roof, at.y), at.z);
                    }
                    c = above.lerp(c, k);
                }
                if ((!still || gate < 0) && (r < 9 || indoor)) {                                       // близко камера не проходит сквозь стены
                    Vec3 from = at.add(0, Math.min(1.55, curve(high, t)), 0);
                    HitResult hit = p.level().clip(new ClipContext(from, c, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
                    if (hit.getType() != HitResult.Type.MISS) c = from.add(hit.getLocation().subtract(from).scale(0.88));
                }
                Vec3 d = aim.subtract(c);
                float vy = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), vp = (float) -Math.toDegrees(Math.atan2(d.y, Math.max(1e-4, d.horizontalDistance())));
                if (still) {
                    float s0 = Show.SKY, go = (gate < 0 ? scene.s.delay() : gate) - s0, k = Glow.soft((t - s0) / (go * 0.62F)), sec = seconds();
                    vy = Mth.rotLerp(k, aboveYaw + sec * 1.1F, vy);
                    vp = Mth.lerp(k, UP + Mth.sin(sec * 0.55F) * 0.9F, vp);
                }
                if (!death()) {                                              // к концу взгляд сам становится взглядом игрока
                    float k = Glow.soft((t - (finish() - 13)) / 13);
                    vy = Mth.rotLerp(k, vy, p.getViewYRot(pt));
                    vp = Mth.lerp(k, vp, p.getViewXRot(pt));
                }
                v = new View(c, vy, vp);
            }
            lastFov = curve(wide, t);
            return last = v;
        }
        if (over >= 0 && last != null) {
            float k = (Util.getMillis() - over) / (float) BACK;
            if (k < 1) {
                k = 1 - (1 - k) * (1 - k) * (1 - k);
                return new View(last.pos.lerp(pos, k), Mth.rotLerp(k, last.yaw, yaw), Mth.lerp(k, last.pitch, pitch));
            }
            over = -1;
            last = null;
        }
        return null;
    }

    static double fov(double was) {
        if (scene != null) return lastFov;
        if (over >= 0) return Mth.lerp(Mth.clamp((Util.getMillis() - over) / (float) BACK, 0, 1), lastFov, was);
        return was;
    }

    /** Камера почти в голове: тело рисовать нельзя. */
    static boolean close(Vec3 p) {
        if (!busy() || last == null) return false;
        Vec3 c = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double dx = c.x - p.x, dz = c.z - p.z;
        return dx * dx + dz * dz < 0.55 * 0.55 && c.y < p.y + 2.3 && c.y > p.y - 0.4;
    }

    private Film() {}
}
