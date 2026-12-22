package com.retrotech.games.race;

import static com.retrotech.games.race.Race.*;

import com.retrotech.games.race.Course.Hazard;
import com.retrotech.games.race.Course.Spot;
import com.retrotech.games.race.Course.Way;

/**
 * Водитель-бот. Нажимает те же кнопки, что и человек: держит гоночную линию, входит в занос перед поворотом и отпускает его
 * с искрами, объезжает лужи, лапы и соперников, срезает, когда это выгодно, и не тратит предметы зря. Чем ниже сила, тем
 * чаще он медлит и ошибается.
 */
final class Bot {
    private final Race r;
    private final Kart k;
    private final int level;
    /** Своя полоса, чтобы боты не ехали гуськом; с какого шага жать газ на старте. */
    private final float lane;
    private final int gas;
    private final float base;
    /** Срезка, на которую нацелился (0 — едем по дороге), и отметка, где уже решали. */
    private int cut, decided = -1;
    private int hold, wait, lost, corner, over;
    private boolean slide;

    Bot(Race r, Kart k, int level) {
        this.r = r;
        this.k = k;
        this.level = level;
        lane = (r.random(100) - 50) / 100F * (level == 2 ? 0.8F : 1.4F);
        int good = level == 0 ? 15 : level == 1 ? 50 : 85;
        gas = r.random(100) < good ? -36 - r.random(26) : r.random(2) == 0 ? -4 - r.random(12) : -90 - r.random(20);
        base = level == 0 ? 0.945F + r.random(30) / 1000F : level == 1 ? 0.975F + r.random(25) / 1000F : 0.995F + r.random(20) / 1000F;
    }

    boolean of(Race q) {
        return r == q;
    }

    float speed() {
        return base;
    }

    int ready(int tick) {
        return tick >= gas ? GAS : 0;
    }

    int think() {
        if (k.tube || k.vac > 0 || k.hurt == Kart.FALL) return GAS;
        Course c = r.course;
        Way w = c.ways[k.way];
        float v = Math.max(5, k.v), look = 4.2F + v * (k.drift != 0 ? 0.36F : 0.42F), s = k.t * w.ds;
        choose(c, s);
        // куда смотрим: точка впереди на дороге, на срезке или уже за ней
        int way = k.way;
        float t = k.t + look / w.ds;
        if (!w.closed && t > w.n - 1) {
            way = 0;
            t = c.main.wrap((w.b + (t - w.n + 1) * w.ds) / c.main.ds);
        } else if (w.closed) {
            t = w.wrap(t);
            if (cut > 0) {
                Way q = c.ways[cut];
                float in = s + look - q.a;
                if (in > 1 && s < q.a + 14) {
                    way = cut;
                    t = Math.min(q.n - 1, in / q.ds);
                }
            }
        }
        Way q = c.ways[way];
        float at = q.at(Math.round(t)), max = q.hw[(int) at] - 0.75F, lat = q.mix(q.line, t) + lane * Math.min(1, max / 2);
        lat = plan(c, w, s, v, look, lat, way == k.way);
        lat = Math.max(-max, Math.min(max, lat));
        float tx = q.px(t, lat), tz = q.pz(t, lat), dx = tx - k.x, dz = tz - k.z, d = (float) Math.sqrt(dx * dx + dz * dz);
        float dir = Trig.atan2(-dx, -dz), e = Trig.turn(k.drift != 0 ? k.m : k.h, dir);
        float need = 2 * Trig.sin(Math.max(-1.4F, Math.min(1.4F, e))) / Math.max(2, d) * v / TURN;          // какой нужен поворот (плюс — влево)
        int in = 0;
        float bend = way == k.way ? w.mix(w.bend, w.wrap(k.t + 3 / w.ds)) : -Trig.turn(dir, k.h);
        if (k.drift != 0) in = drifting(need, bend);
        else {
            float want = Math.max(-1, Math.min(1, -need * 1.05F));
            in = steer(want, 0.10F);
            if (starts(bend, v, need)) in = DRIFT | (bend > 0 ? LEFT : RIGHT);
        }
        // скорость: в слишком крутой поворот так быстро не войти — отпустить газ, а то и притормозить
        boolean sharp = Math.abs(e) > 0.85F && v > 9 && k.drift == 0;
        float tight = 0;
        for (float q1 = 2; q1 < v * 0.55F; q1 += 2) tight = Math.max(tight, Math.abs(curve(c, w, k.t + q1 / w.ds)));
        float most = tight < 0.02F ? 99 : TURN * (k.drift != 0 ? 1.42F : 0.90F) / tight;
        boolean fast = v > most + 0.8F && k.surf() != Course.ICE && !k.air;
        if (!sharp && !fast) in |= GAS;
        else if (fast && v > most + 3 && k.boost == 0) in |= BRAKE;
        if (Math.abs(e) > 1.5F && v > 6) in |= BRAKE;
        if (k.v < 1.5F && k.can()) {                               // упёрлись — сдать назад
            if (++lost > 50) {
                in = BRAKE | (e > 0 ? RIGHT : LEFT);
                if (lost > 95) lost = 0;
            }
        } else if (lost <= 50) lost = 0;
        else lost++;
        if (r.mode == Mode.BOMB) in = hunt(in, s);
        if (level > 0 && k.air && k.ramped && k.trick == 0 && k.airT == 4 + k.seat % 4 && (level == 2 || r.random(2) == 0)) in |= DRIFT;
        else if (k.air && k.ramped) in &= ~DRIFT;
        return in | items(s, bend);
    }

    /** Крутизна впереди; срезка кончилась — смотрим уже на дорогу за ней. */
    private static float curve(Course c, Way w, float t) {
        if (w.closed || t <= w.n - 1) return w.mix(w.curve, w.wrap(t));
        return c.main.mix(c.main.curve, c.main.wrap((w.b + (t - w.n + 1) * w.ds) / c.main.ds));
    }

    /** Руль — это нажатия: выбрать то, что ближе подведёт его к нужному положению. */
    private int steer(float want, float dead) {
        float d = want - k.steer;
        if (Math.abs(want) < dead && Math.abs(k.steer) < dead) return 0;
        if (want > 0.93F) return RIGHT;
        if (want < -0.93F) return LEFT;
        return d > 0.06F ? RIGHT : d < -0.06F ? LEFT : want > 0.1F ? r.tick % 2 == 0 ? RIGHT : 0 : want < -0.1F ? r.tick % 2 == 0 ? LEFT : 0 : 0;
    }

    /** Пора ли в занос. */
    private boolean starts(float bend, float v, float need) {
        if (corner > 0) corner--;
        if (Math.abs(bend) < 0.35F) {
            slide = level == 2 || r.random(100) < (level == 1 ? 72 : 22);          // решение на следующий поворот
            hold = 0;
        }
        if (k.air) return hold > 0 && hold-- > 0;
        if (hold > 0) {
            hold--;
            return Math.abs(bend) > 0.4F;
        }
        if (!slide || corner > 0 || v < 11 || Math.abs(bend) < 0.62F || k.lat * (bend > 0 ? -1 : 1) > 1.8F || need * bend < -0.05F) return false;
        if (k.held) return false;                                  // кнопку надо сперва отпустить
        hold = 26;
        corner = 40;
        return true;
    }

    private int drifting(float need, float bend) {
        int side = k.drift;                                        // 1 — вправо
        float rate = -need * side, want = Math.max(-1, Math.min(1, (rate - 0.92F) / 0.64F)) * side;
        int goal = level == 2 ? 3 : level == 1 ? 2 : 1;
        float left = -bend * side;                                 // сколько поворота ещё впереди
        Way w = r.course.ways[k.way];
        float inner = k.lat * side - w.hw[w.at(Math.round(k.t))];   // насколько заехали за внутренний край
        if (inner > -0.5F) want = -side;
        over = rate < 0.1F || inner > -0.2F ? over + 1 : 0;
        boolean enough = k.spark >= goal || k.spark > 0 && left < 0.36F, bad = rate < 0.12F && left < 0.5F || left < 0.05F || over > 9;
        if (enough && left < 0.75F || bad) {
            over = 0;
            return steer(want, 0.1F);
        }
        return DRIFT | steer(want, 0.05F);
    }

    /** Срезать ли: решаем один раз, подъезжая. */
    private void choose(Course c, float s) {
        if (k.way != 0) {
            cut = 0;
            return;
        }
        for (int i = 1; i < c.ways.length; i++) {
            Way q = c.ways[i];
            float d = q.a - s;
            if (d < 0 || d > 34) {
                if (cut == i && (d < -16 || d > 34)) cut = 0;
                continue;
            }
            int mark = (int) Math.floor(k.prog / c.len) * 8 + i;
            if (mark == decided) continue;
            decided = mark;
            int p;
            if (q.tube || q.gate) p = Course.open(q, r.tick + (int) (d / Math.max(8, k.v) * HZ) + 10) ? level == 2 ? 95 : level == 1 ? 60 : 30 : 0;
            else if (q.hard) p = k.item == Item.NIP || k.item == Item.NIP3 ? level == 2 ? 97 : level == 1 ? 70 : 15 : 0;
            else p = level == 2 ? 55 : level == 1 ? 35 : 15;
            cut = r.random(100) < p && k.laser == 0 && k.flat == 0 ? i : 0;
        }
    }

    // ------------------------------------------------------------------ что впереди
    private float plan(Course c, Way w, float s, float v, float look, float lat, boolean same) {
        if (!same) return lat;
        // коробки, рыбки
        boolean want = k.item == Item.NONE && k.roulette == 0 && r.mode != Mode.TRIAL && !k.done;
        float best = 9;
        if (want) for (int i = 0; i < c.boxes.length; i++) {
            Spot b = c.boxes[i];
            float d = ahead(b.s() - s, w);
            if (b.way() != k.way || r.boxWait[i] > d / v * HZ || d < 1.5F || d > look + 9) continue;
            float cost = Math.abs(b.lat() - k.lat) + Math.abs(b.lat() - lat) * 0.5F;
            if (cost < best) {
                best = cost;
                lat = b.lat();
            }
        }
        if (best > 8 && (r.mode == Mode.FISH || level > 0)) {
            float reach = r.mode == Mode.FISH ? 4.5F : 1.1F, gain = 99;
            for (int i = 0; i < c.fish.length; i++) {
                Spot f = c.fish[i];
                float d = ahead(f.s() - s, w);
                if (f.way() != k.way || r.fishWait[i] > 0 || d < 3 || d > look + 6 || Math.abs(f.lat() - lat) > reach) continue;
                float cost = d + 3 * Math.abs(f.lat() - k.lat);
                if (cost < gain) {
                    gain = cost;
                    best = f.lat();
                }
            }
            if (r.mode == Mode.FISH) for (Puddle p : r.puddles) {
                if (!p.fish || p.way != k.way) continue;
                float d = ahead(p.t * w.ds - s, w);
                if (d < 3 || d > look + 8) continue;
                float cost = d + 3 * Math.abs(p.lat - k.lat);
                if (cost < gain) {
                    gain = cost;
                    best = p.lat;
                }
            }
            if (gain < 90) lat = best;
        }
        // от чего держаться подальше
        if (level > 0 || r.random(4) > 0) for (Puddle p : r.puddles) {
            if (p.fish || p.way != k.way) continue;
            float d = ahead(p.t * w.ds - s, w);
            if (d > 1 && d < look + 5) lat = dodge(lat, p.lat, 1.35F);
        }
        for (Hazard h : c.hazards) {
            if (h.way != k.way) continue;
            float hs = h.type == Hazard.ROLL ? h.s(r.tick) : h.s, d = ahead(hs - s, w);
            if (h.type == Hazard.WAVE) {
                if (s > h.s - 12 && s < h.s1 && h.wave(r.tick + 40) + h.wave(r.tick + 10) > 0.05F) lat = Math.min(lat, 0.2F);
                continue;
            }
            if (d < 0.5F || d > look + (level == 0 ? 2 : 9)) continue;
            float close = h.type == Hazard.ROLL ? Math.max(2, v - h.v * Math.signum(h.s1 - h.s)) : v;
            int when = r.tick + (int) (d / close * HZ);
            if (!h.here(when) && !h.here(when + 12)) continue;
            if (h.type == Hazard.SLAM) {
                int q = h.clock(when);
                if (q < Hazard.WARN - 25 && level < 2) continue;
            }
            float hl = h.lat(when);
            if (h.type == Hazard.CROSS && h.v > 0) {
                if (hl > -6 && hl - h.len < 6) lat = Math.signum(lat) * 0.5F;
                continue;
            }
            lat = dodge(lat, hl, h.r + 0.95F);
        }
        for (Kart o : r.karts) {                                   // медленного соперника — объехать
            if (o == k || o.out || o.way != k.way || o.v > k.v - 1.5F || r.mode == Mode.BOMB) continue;
            float d = ahead(o.t * w.ds - s, w);
            if (d > 0.6F && d < 7) lat = dodge(lat, o.lat, 1.35F);
        }
        return lat;
    }

    private static float ahead(float d, Way w) {
        return w.closed && d < -w.len / 2 ? d + w.len : w.closed && d > w.len / 2 ? d - w.len : d;
    }

    private float dodge(float lat, float from, float gap) {
        if (Math.abs(lat - from) >= gap) return lat;
        Way w = r.course.ways[k.way];
        float max = w.hw[w.at(Math.round(k.t))] - 0.7F, left = from - gap, right = from + gap;
        if (left < -max) return Math.min(right, max);
        if (right > max) return Math.max(left, -max);
        return Math.abs(left - k.lat) + Math.abs(left - lat) < Math.abs(right - k.lat) + Math.abs(right - lat) ? left : right;
    }

    /** «Бомбочка»: с ней — догнать и коснуться, без неё — уйти. */
    private int hunt(int in, float s) {
        if (r.holder != k.seat) return in;
        Kart near = null;
        float best = 1e9F;
        for (Kart o : r.karts) {
            if (o == k || o.out || o.hurt == Kart.FALL) continue;
            float dx = o.x - k.x, dz = o.z - k.z, d = dx * dx + dz * dz;
            if (d < best) {
                best = d;
                near = o;
            }
        }
        if (near == null || best > 240) return in;
        float dir = Trig.atan2(-(near.x - k.x), -(near.z - k.z)), e = Trig.turn(k.h, dir);
        if (Math.abs(e) > 1.7F) return k.v > 9 ? BRAKE : GAS;       // все сзади — притормозить и подождать
        if (best < 90) return GAS | steer(Math.max(-1, Math.min(1, -e * 2.4F)), 0.08F);
        return in;
    }

    // ------------------------------------------------------------------ предметы
    private int items(float s, float bend) {
        if (k.item == Item.NONE || k.roulette > 0 || !k.can() || k.done) {
            wait = (level == 0 ? 90 : 30) + r.random(level == 0 ? 160 : 60);
            return 0;
        }
        if (wait > 0) {
            wait--;
            return 0;
        }
        if (r.tick % 6 != k.seat) return 0;
        Course c = r.course;
        Way w = c.ways[k.way];
        boolean go = false, back = false;
        Kart front = null, behind = null;
        float df = 99, db = 99, fx = -Trig.sin(k.h), fz = -Trig.cos(k.h);
        for (Kart o : r.karts) {
            if (o == k || o.out || o.done || Math.abs(o.y - k.y) > 2.5F) continue;
            float dx = o.x - k.x, dz = o.z - k.z, along = dx * fx + dz * fz, side = Math.abs(dx * fz - dz * fx);
            if (along > 0 && along < df && side < 0.8F + along * 0.09F) {
                df = along;
                front = o;
            }
            if (along < 0 && -along < db && side < 1.1F - along * 0.08F) {
                db = -along;
                behind = o;
            }
        }
        switch (k.item) {
            case YARN, YARN3 -> {
                go = front != null && df > 2 && df < 17 && front.safe == 0 && Math.abs(bend) < 0.55F;
                if (!go && behind != null && db < 8 && db > 1.5F && behind.v > k.v - 2) go = back = true;
                if (level == 0 && r.random(12) == 0) go = true;
            }
            case MOUSE -> go = k.place > 0 && (level < 2 || r.karts[r.order[k.place - 1]].safe == 0);
            case MILK -> go = behind != null && db > 1.5F && db < 12 || Math.abs(bend) > 0.8F && k.place < 2 && r.random(level == 2 ? 6 : 3) == 0;
            case NIP, NIP3 -> {
                if (cut > 0 && k.way == 0 && c.ways[cut].hard) break;                   // бережём на прыжок
                if (k.way != 0 && w.hard) {
                    go = s > jump(c, k.way) - 9 && k.boost < 12;
                    break;
                }
                go = k.boost < 8 && !k.air && k.drift == 0 && Math.abs(bend) < 0.45F && (!soon(c, s) || level == 0);
            }
            case BOX -> go = k.shield == 0 && (level < 2 || k.place < 3 || behind != null);
            case MEOW -> {
                int n = 0;
                for (Kart o : r.karts) {
                    float dx = o.x - k.x, dz = o.z - k.z;
                    if (o != k && !o.out && o.safe == 0 && Math.abs(o.y - k.y) < 3 && dx * dx + dz * dz < 26) n++;
                }
                go = n > 0;
            }
            case LASER -> {
                Kart o = r.prey(k);
                go = o != null && o.laser == 0 && (k.place > 0 || level < 2);
            }
            case VAC -> go = true;
            default -> {}
        }
        if (!go) return 0;
        wait = k.uses > 1 ? 34 : 10;
        return back ? USE | BRAKE : USE;
    }

    /** Скоро срезка, на которой турбо нужнее. */
    private boolean soon(Course c, float s) {
        if (level == 0) return false;
        for (int i = 1; i < c.ways.length; i++) {
            float d = c.ways[i].a - s;
            if (c.ways[i].hard && d > 0 && d < 110) return true;
        }
        return false;
    }

    private static float jump(Course c, int way) {
        for (Course.Ramp q : c.ramps) if (q.way() == way) return q.s();
        return 0;
    }
}
