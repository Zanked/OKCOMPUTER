package com.gruppa.client;

import com.gruppa.entity.Person;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Толпа: слэм у сцены, прыжок со сцены на руки, фонарики в медленных песнях. Сами люди стоят на местах — сдвигается только картинка. */
final class Crowd {
    /** Сколько долей длится прыжок: разбег, полёт, по рукам, обратно. */
    private static final double RUN = 5, FLY = 7.5, CARRY = 22, DOWN = 25;
    private static final int WINDOW = 32;

    private static List<Person> fans = List.of();
    /** Где сцена и где середина зала. */
    private static Vec3 stage, hall;
    private static int scan, diver = -1;
    private static long window = Long.MIN_VALUE, last;
    private static double flown;

    /** Сдвиг человека, разворот и насколько он лежит (0..1). */
    record Move(double x, double y, double z, float yaw, float lie, float run) {}

    static void clear() {
        fans = List.of();
        stage = hall = null;
        diver = -1;
        Person.rocking = false;
    }

    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || --scan > 0) return;
        scan = 10;
        List<Person> l = new ArrayList<>();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (Entity e : mc.level.entitiesForRendering()) if (e instanceof Person p && !p.artist() && p.mood() == Person.WATCH && p.distanceToSqr(eye) < 48 * 48) l.add(p);
        l.sort(Comparator.comparingInt(Entity::getId));
        fans = l;
        if (l.size() < 3) {
            stage = hall = null;
            return;
        }
        Vec3 h = Vec3.ZERO, s = Vec3.ZERO;
        for (Person p : l) h = h.add(p.position());
        h = h.scale(1.0 / l.size());
        int n = 0;
        double floor = 1e9;
        for (Map.Entry<Integer, PlayState> en : Band.playing().entrySet()) if (mc.level.getEntity(en.getKey()) instanceof Entity e && e.position().distanceToSqr(h) < 20 * 20) {
            s = s.add(e.position());
            if (!e.isPassenger()) floor = Math.min(floor, e.getY());
            n++;
        }
        hall = h;
        stage = n == 0 ? null : new Vec3(s.x / n, floor > 1e8 ? s.y / n : floor, s.z / n);
    }

    /** Каждый кадр: пора ли кому-то прыгать. */
    static void frame() {
        long now = Util.getMillis();
        double dt = Math.min(200, now - last);
        last = now;
        double[] b = stage == null ? null : Show.beat(hall);
        boolean wild = b != null && b[1] >= 2.8 && b[2] == 2;
        Person.rocking = wild && fans.size() >= 4;
        if (diver >= 0) {
            double beat = b == null ? 500 : Math.max(280, Math.min(560, b[3]));
            flown += dt / beat;
            if (flown > DOWN || Minecraft.getInstance().level == null || Minecraft.getInstance().level.getEntity(diver) == null) diver = -1;
            return;
        }
        if (!wild || fans.size() < 6) return;
        long w = (long) Math.floor(b[0] / WINDOW);
        if (w == window || Math.floorMod((long) Math.floor(b[0]), WINDOW) > 8) return;
        window = w;
        diver = fans.get((int) Math.floorMod(w * 7 + fans.size() / 3, fans.size())).getId();
        flown = 0;
    }

    static boolean diving(Person p) { return p.far = p.getId() == diver; }

    /** Кто сейчас летит над головами: остальные тянут к нему руки. */
    static boolean carrying() { return diver >= 0 && flown > RUN && flown < CARRY + 1; }

    private static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Прыжок со сцены: добежал до края, прыгнул спиной на руки, проехал по залу и слез на своё место. */
    static Move dive(Person p, float pt) {
        if (stage == null || hall == null) return null;
        Vec3 me = p.getPosition(pt), to = new Vec3(hall.x - stage.x, 0, hall.z - stage.z);
        double far = to.length();
        if (far < 1) return null;
        to = to.scale(1 / far);
        Vec3 side = new Vec3(-to.z, 0, to.x), edge = new Vec3(stage.x, me.y, stage.z).add(to.scale(Math.min(far - 1, 2.2))), mid = new Vec3(hall.x, me.y, hall.z);
        float front = (float) Math.toDegrees(Math.atan2(-to.x, to.z));
        double t = flown, up = 1.72, high = Mth.clamp(stage.y - me.y, 0, 3);
        Vec3 at;
        float yaw = front, lie = 1, run = 0;
        double h = up;
        if (t < RUN) {
            double k = ease(t / (RUN - 0.8));
            // обежать сбоку, а не сквозь толпу
            double out = (me.subtract(mid).dot(side) >= 0 ? 1 : -1) * (4.6 - Math.abs(me.subtract(mid).dot(side)) * 0.5) * Math.sin(Math.PI * k);
            at = me.lerp(edge, k).add(side.scale(out));
            lie = 0;
            h = high * ease((k - 0.62) / 0.2);                             // на сцену он запрыгивает
            run = t < RUN - 0.9 ? 1 : 0;
            yaw = t < RUN - 0.9 ? front + 180 : front;
        } else if (t < FLY) {
            double k = (t - RUN) / (FLY - RUN);
            at = edge.lerp(mid.subtract(to.scale(0.8)), ease(k));
            h = Mth.lerp(k, high, up) + 1.1 * Math.sin(Math.PI * k);
            lie = (float) ease(k * 1.3);
        } else if (t < CARRY) {
            double k = (t - FLY) / (CARRY - FLY), e = Math.sin(Math.PI * k);
            at = mid.subtract(to.scale(0.8)).lerp(me, ease(k * k)).add(side.scale(1.9 * Math.sin(Math.PI * 2 * k))).add(to.scale(0.9 * e));
            h = up + 0.07 * Math.sin(t * Math.PI * 2);
            yaw = front + 50 * (float) Math.sin(Math.PI * 2 * k);
        } else {
            double k = ease((t - CARRY) / (DOWN - CARRY));
            at = me;
            h = up * (1 - k);
            lie = (float) (1 - k);
        }
        return new Move(at.x - me.x, h, at.z - me.z, yaw, lie, run);
    }

    /** Слэм: первые ряды толкаются у сцены. Каждый мечется вокруг своего места и тянется к середине. */
    static Move mosh(Person p, float pt, double beats, float how) {
        if (stage == null || hall == null || how < 0.01F) return null;
        int id = p.getId();
        double a = beats * Math.PI * (0.5 + id % 5 * 0.07) + id * 2.4, b = beats * Math.PI * (0.38 + id % 7 * 0.05) + id * 1.3;
        Vec3 me = p.getPosition(pt), in = new Vec3(hall.x - me.x, 0, hall.z - me.z);
        double far = in.length();
        Vec3 pull = far < 0.01 ? Vec3.ZERO : in.scale(Math.min(1.1, far * 0.38) / far);
        double push = 0.5 + 0.5 * Math.sin(beats * Math.PI * 0.25);
        return new Move((pull.x * push + Math.cos(a) * 0.62) * how, Math.abs(Math.sin(beats * Math.PI + id)) * 0.16 * how, (pull.z * push + Math.sin(b) * 0.62) * how, p.yBodyRot + how * 70 * (float) Math.sin(a * 0.8), 0, 0);
    }

    /** Сколько людей сейчас в зале: одиночка не слэмится. */
    static int size() { return fans.size(); }

    private Crowd() {}
}
