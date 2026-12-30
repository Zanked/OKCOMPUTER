package com.garage.client;

import com.garage.block.PumpBlockEntity;
import com.garage.block.Refuel;
import com.garage.entity.CarEntity;
import com.garage.entity.CarSolid;
import com.garage.net.Net;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Сценка у колонки: камеры для покупателя и тех, кто сидит в машине. Все кадры ставятся один раз в начале: для каждого
 * берётся место, откуда ничего не загораживает, потом камера только плавно едет.
 */
final class Scene {
    /** Кадр: откуда и куда едет камера, на что смотрит (на точку или на заправщика), угол зрения и до какого такта. */
    private record Shot(Vec3 from, Vec3 to, Vec3 look, float follow, double fov, float start, float end) {}

    private static final int DIM = 5;
    private static PumpBlockEntity pump;
    private static CarEntity car;
    private static final List<Shot> SHOTS = new ArrayList<>();
    /** Кто стоит рядом: за спиной у игрока камере делать нечего. */
    private static final List<AABB> PEOPLE = new ArrayList<>();
    private static CameraType before;
    private static double fov = 60;
    private static boolean jump;
    private static float hurt;
    /** Сценка, которую уже досмотрели или пропустили. */
    private static long seen = Long.MIN_VALUE;
    /** Когда сценка кончилась: экран светлеет. */
    private static long over = -1;

    static boolean on() { return pump != null; }
    static double fov() { return fov; }

    // ---------------------------------------------------------------- такт
    static void tick(PumpBlockEntity b) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        if (pump == b) {
            float t = b.time(0);
            if (!b.busy() || car.isRemoved() || !p.isAlive() || p.getHealth() < hurt - 0.01F || p.level() != b.getLevel() || t >= last(b) || b.start != seen) {
                end();
                return;
            }
            hurt = p.getHealth();
            if (!p.isPassenger() && mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            return;
        }
        if (pump != null || !b.busy() || b.start == seen || b.time(0) > Refuel.TAKE || !(b.getLevel().getEntity(b.car) instanceof CarEntity c)) return;
        if (p.getId() != b.buyer && p.getVehicle() != c) return;
        begin(mc, b, c);
    }

    private static float last(PumpBlockEntity b) { return b.go + 14; }

    private static void begin(Minecraft mc, PumpBlockEntity b, CarEntity c) {
        pump = b;
        car = c;
        seen = b.start;
        hurt = mc.player.getHealth();
        jump = true;                                                         // пробел мог быть нажат ещё в машине
        before = mc.options.getCameraType();
        if (mc.screen instanceof RadioView) mc.setScreen(null);
        plan();
    }

    /** Колонку сломали или мир сменился: камера возвращается к игроку. */
    static void watch() { if (on() && (pump.isRemoved() || pump.getLevel() != Minecraft.getInstance().level)) end(); }

    static void end() {
        Minecraft mc = Minecraft.getInstance();
        if (pump != null && (mc.player == null || !(mc.player.getVehicle() instanceof CarEntity)) && before != null) mc.options.setCameraType(before);
        if (pump != null) over = net.minecraft.Util.getMillis();
        pump = null;
        car = null;
        SHOTS.clear();
    }

    /** Пока идёт сценка, кнопки ходьбы молчат, а прыжок её пропускает. */
    static void input(Input in) {
        if (!on()) return;
        boolean now = in.jumping;
        in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
        in.forwardImpulse = in.leftImpulse = 0;
        if (now && !jump && pump.time(0) > 10) {
            if (Minecraft.getInstance().player.getId() == pump.buyer) PacketDistributor.sendToServer(new Net.Skip(pump.getBlockPos()));
            end();
        }
        jump = now;
    }

    // ---------------------------------------------------------------- кадры
    private static boolean clear(Vec3 a, Vec3 b) { return pump.getLevel().clip(new ClipContext(a, b, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, Minecraft.getInstance().player)).getType() == HitResult.Type.MISS; }

    /** Свободно ли место для камеры и видно ли оттуда точку. */
    private static boolean sees(Vec3 cam, Vec3 what, boolean past) {
        if (!clear(cam, what) || !clear(what, cam) || past && CarSolid.crosses(car, cam, what)) return false;
        for (AABB b : PEOPLE) if (b.contains(cam) || b.clip(cam, what).isPresent()) return false;
        return true;
    }

    /** Насколько близко к камере пройдёт заправщик. */
    private static double walked(Vec3 cam) {
        double best = 9;
        List<Vec3> p = pump.plan.path();
        for (int i = 1; i < p.size(); i++) {
            Vec3 a = p.get(i - 1), d = p.get(i).subtract(a);
            double k = d.lengthSqr() < 1e-6 ? 0 : Mth.clamp(cam.subtract(a).dot(d) / d.lengthSqr(), 0, 1);
            Vec3 q = a.add(d.scale(k));
            best = Math.min(best, Math.hypot(cam.x - q.x, cam.z - q.z));
        }
        return best;
    }

    private static boolean open(Vec3 cam) {
        for (int i = 0; i < 6; i++) {
            Vec3 d = new Vec3(i == 0 ? 0.22 : i == 1 ? -0.22 : 0, i == 2 ? 0.2 : i == 3 ? -0.2 : 0, i == 4 ? 0.22 : i == 5 ? -0.22 : 0);
            if (!clear(cam, cam.add(d))) return false;
        }
        for (AABB b : PEOPLE) if (b.inflate(0.6).contains(cam)) return false;
        return CarSolid.list(pump.getLevel()).stream().noneMatch(c -> c.level() == pump.getLevel() && inside(c, cam));
    }

    private static boolean inside(CarEntity c, Vec3 p) {
        Vec3 v = CarSolid.local(c, p);
        return Math.abs(v.x) < c.kind().body.wide() + 0.3 && Math.abs(v.z) < c.kind().body.length() + 0.3 && v.y > -0.2 && v.y < c.kind().body.high() + 0.25;
    }

    /** Лучшее место вокруг точки: перебор по кругу, больше — лучше; что видно, важнее красоты. */
    private static Vec3 around(Vec3 mid, double[] far, double[] high, List<Vec3> see, ToDoubleFunction<Vec3> nice) {
        Vec3 best = null;
        double top = -1e9;
        for (double r : far) for (double h : high) for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            Vec3 cam = mid.add(Math.cos(a) * r, h, Math.sin(a) * r);
            if (!open(cam)) continue;
            double s = nice.applyAsDouble(cam) - Math.max(0, 1.7 - walked(cam)) * 2;
            for (Vec3 v : see) if (!sees(cam, v, true)) s -= 5;
            if (s > top) {
                top = s;
                best = cam;
            }
        }
        return best == null ? mid.add(0, 2.6, 0.01) : best;
    }

    private static Vec3 swing(Vec3 cam, Vec3 mid, double angle, double closer) {
        Vec3 d = cam.subtract(mid).yRot((float) Math.toRadians(angle)).scale(1 - closer);
        Vec3 to = mid.add(d.x, (cam.y - mid.y) * (1 - closer * 0.5), d.z);
        return clear(cam, to) && open(to) && walked(to) > 1.4 ? to : cam;
    }

    private static void add(Vec3 from, Vec3 to, Vec3 look, float follow, double fov, float start, float end) { if (end - start > 2) SHOTS.add(new Shot(from, to, look, follow, fov, start, end)); }

    private static void plan() {
        SHOTS.clear();
        PEOPLE.clear();
        for (var e : pump.getLevel().players()) if (!e.isPassenger() && !e.isSpectator() && e.distanceToSqr(car) < 256) PEOPLE.add(e.getBoundingBox().inflate(0.2, 0.1, 0.2));
        PumpBlockEntity b = pump;
        int side = b.plan.side();
        List<Vec3> way = b.plan.path();
        Vec3 up = new Vec3(0, 1, 0), home = way.get(0), stand = way.get(way.size() - 1), chest = home.add(0, 1.25, 0), mid = car.position().add(0, 0.7, 0), cap = Refuel.cap(car, side), out = Refuel.into(car, side).multiply(-1, 0, -1).normalize();
        double yaw = Math.toRadians(car.getYRot()), size = car.kind().body.length();
        Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), face = Vec3.directionFromRotation(0, b.yaw()), top = Vec3.atBottomCenterOf(b.getBlockPos()).add(0, 1.5, 0);
        // ---- 1. общий: машина у колонки, заправщик появляется и машет
        Vec3 see = chest.lerp(mid, 0.45);
        Vec3 wide = around(see, new double[]{6.6, 5.6, 4.6, 7.6}, new double[]{0.4, 1.2, 2.4}, List.of(chest, home.add(0, 0.4, 0), top), v -> {
            Vec3 d = v.subtract(mid).multiply(1, 0, 1).normalize(), n = v.subtract(home).multiply(1, 0, 1).normalize();
            return d.dot(fwd) * 0.9 + Math.abs(d.dot(out)) * 0.5 + n.dot(face) * 0.6 - Math.abs(v.y - see.y - 0.5) * 0.15 + (sees(v, mid.add(fwd.scale(size * 0.7)), false) ? 0.8 : 0) + Math.min(6.2, v.distanceTo(mid)) * 0.25;
        });
        add(wide, swing(wide, see, 9, 0.10), see, 0, 52, 0, Refuel.LEAVE - 2);
        // ---- 2. идёт к машине: камера низко у колеса, шланг тянется за ним
        Vec3 half = way.size() > 1 ? home.lerp(stand, 0.5) : home;
        Vec3 low = around(stand.add(0, 0.55, 0), new double[]{2.4, 1.9, 3.0}, new double[]{0, 0.35, 1.1}, List.of(stand.add(0, 1.1, 0), half.add(0, 1.0, 0), chest), v -> {
            Vec3 d = v.subtract(stand).multiply(1, 0, 1).normalize();
            return -d.dot(home.subtract(stand).multiply(1, 0, 1).normalize()) * 0.8 + Math.abs(d.dot(fwd)) * 0.6 - (v.y - stand.y) * 0.1;
        });
        add(low, swing(low, stand.add(0, 0.55, 0), -7, 0.06), stand.add(0, 1.0, 0), 0.85F, 56, Refuel.LEAVE - 2, b.come + 3);
        // ---- 3. крупно: пистолет входит в бак
        Vec3 aim = cap.add(out.scale(0.16)).add(0, 0.05, 0), away = fwd.scale(-side), near = null;
        for (double[] k : car.kind().bike != null ? new double[][]{{0.30, -1.25, 0.62}, {-0.60, -1.10, 0.75}, {0.9, 0.9, 0.8}} : new double[][]{{1.30, 0.62, 0.26}, {1.05, 0.55, 0.42}, {0.85, 0.90, 0.60}, {-1.45, 0.60, 0.40}, {0.20, 0.80, 1.05}}) {
            Vec3 v = cap.add(away.scale(k[0])).add(out.scale(k[1])).add(0, k[2], 0);
            if (open(v) && sees(v, aim, car.kind().bike == null)) {
                near = v;
                break;
            }
        }
        float close = b.pour + (b.stop - b.pour) * 0.34F;
        if (near != null) add(near, near.lerp(aim, 0.16), aim, 0, 46, b.come + 3, close);
        else close = b.come + 3;
        // ---- 4. экран колонки: бегут цифры
        Vec3 screen = top.add(face.scale(0.28)).add(0, -0.40, 0), front = screen.add(face.scale(1.25)).add(new Vec3(face.z, 0, -face.x).scale(0.34)).add(0, 0.14, 0);
        float digits = close + Math.max(34, (b.stop - b.pour) * 0.3F);
        if (open(front) && sees(front, screen, true)) add(front, front.lerp(screen, 0.18), screen, 0, 40, close, digits);
        else digits = close;
        // ---- 5. красивый: машина спереди, за ней заправщик
        Vec3 hero = around(mid, new double[]{size + 1.9, size + 1.2, size + 2.8}, new double[]{-0.15, 0.5, 1.4}, List.of(stand.add(0, 1.5, 0), stand.add(0, 0.8, 0), mid.add(fwd.scale(size * 0.6)), mid), v -> {
            Vec3 d = v.subtract(mid).multiply(1, 0, 1).normalize();
            return 1.4 - Math.abs(d.dot(fwd) - 0.72) * 1.3 + d.dot(out) * 0.5 - Math.abs(v.y - mid.y) * 0.1;
        });
        float leave = Math.max(b.back + 4, b.home - 26);
        Vec3 both = mid.lerp(stand.add(0, 1.0, 0), 0.35);
        add(hero, swing(hero, mid, 10 * side, 0.08), both, 0, 50, digits, leave);
        // ---- 6. уходит, вешает пистолет
        Vec3 from = around(home.add(0, 1.2, 0), new double[]{3.4, 2.8, 4.2}, new double[]{0.1, 0.6, 1.4}, List.of(chest, home.add(0, 0.5, 0), top), v -> {
            Vec3 d = v.subtract(home).multiply(1, 0, 1).normalize(), w = v.subtract(home.add(0, 1.2, 0)), z = wide.subtract(home);
            return d.dot(face) * 0.6 - d.dot(z.multiply(1, 0, 1).normalize()) * 0.3 - Math.abs(w.y) * 0.1;
        });
        add(from, swing(from, home.add(0, 1.2, 0), 8, 0.05), home.add(0, 1.15, 0), 0.6F, 50, leave, b.hang + 3);
        // ---- 7. прощается
        Vec3 bye = around(home.add(0, 1.35, 0), new double[]{2.9, 2.4, 3.5, 1.9}, new double[]{0.0, 0.3}, List.of(home.add(0, 1.6, 0), home.add(0, 0.7, 0)), v -> v.subtract(home).multiply(1, 0, 1).normalize().dot(mid.subtract(home).multiply(1, 0, 1).normalize()) + v.subtract(home).multiply(1, 0, 1).normalize().dot(face) * 0.4);
        add(bye, bye.lerp(home.add(0, 1.35, 0), 0.10), home.add(0, 1.28, 0), 0, 48, b.hang + 3, 1e6F);
    }

    /** Где камера сейчас; null — сценки нет. */
    static Cam.View frame(float pt) {
        if (!on() || SHOTS.isEmpty()) return null;
        float t = pump.time(pt);
        Shot s = SHOTS.get(SHOTS.size() - 1);
        for (Shot q : SHOTS) if (t < q.end) {
            s = q;
            break;
        }
        float k = Mth.clamp((t - s.start) / Math.min(140, s.end - s.start), 0, 1);
        k = Mth.lerp(0.45F, k, k * k * (3 - 2 * k));
        Vec3 pos = s.from.lerp(s.to, k), look = s.look;
        if (s.follow > 0 && !car.isRemoved()) look = look.lerp(Attendant.spot(pump, car, t).at().add(0, 1.05, 0), s.follow);
        fov = s.fov;
        Vec3 d = look.subtract(pos);
        return new Cam.View(pos, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
    }

    // ---------------------------------------------------------------- поверх кадра
    static void draw(GuiGraphics g, float pt) {
        int w = g.guiWidth(), h = g.guiHeight();
        if (!on()) {
            float a = over < 0 ? 0 : 1 - (net.minecraft.Util.getMillis() - over) / 320F;
            if (a > 0) g.fill(0, 0, w, h, Ui.alpha(0xFF000000, a));
            else over = -1;
            return;
        }
        float t = pump.time(pt), in = Attendant.ease(0, 12, t);
        int bar = Math.round(h * 0.115F * in);
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float dark = Math.max(1 - t / DIM, (t - last(pump) + DIM) / DIM);
        if (dark > 0) g.fill(0, 0, w, h, Ui.alpha(0xFF000000, Math.min(1, dark)));
        float a = Attendant.ease(14, 24, t) * (1 - Attendant.ease(pump.hang - 10, pump.hang, t));
        if (a > 0.05F) {
            String s = Ui.tr("hud.garage.skip");
            String key = Hud.name(Minecraft.getInstance().options.keyJump);
            int kw = Ui.font().width(key), tw = Ui.font().width(s), x = w - 12 - tw, y = h - bar / 2 - 4;
            g.drawString(Ui.font(), key, x - kw - 5, y, Ui.alpha(0xFFFFB648, a), false);
            g.drawString(Ui.font(), s, x, y, Ui.alpha(0xFFD8D4E0, a), false);
        }
    }

    private Scene() {}
}
