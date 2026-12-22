package com.retrotech.games.race;

import static com.retrotech.games.engine.Motion.*;

import com.retrotech.games.engine.Cam;
import com.retrotech.games.race.Course.Way;

/** Камера за картом: плавно поворачивает за ним, отъезжает на рывке, вздрагивает от ударов и облетает трассу перед стартом. */
final class Chase {
    private float yaw, high, tilt, back, wide, shake, side;
    private boolean fresh = true;
    /** Угол обзора в покое: на половинке экрана он меньше. */
    float fov = 56;
    /** Смотреть назад. */
    boolean behind;
    private float bx, by, bz;
    private int seat = -1;

    void reset() {
        fresh = true;
        shake = 0;
    }

    void jolt(float k) {
        shake = Math.max(shake, k);
    }

    /** Ехать за картом k, который на картинке стоит в p. */
    void follow(Cam cam, Session.Pose p, Kart k, Course c, float far, float dt, float time) {
        if (seat != k.seat) {
            seat = k.seat;
            fresh = true;
        }
        if (k.hurt == Kart.FALL && k.hurtT > Race.BACK_T - 26) {                 // падает: камера остаётся наверху и смотрит вслед
            float dx = p.x - bx, dz = p.z - bz, d = (float) Math.sqrt(dx * dx + dz * dz);
            tilt += ((float) Math.atan2(p.y + 0.6F - by, Math.max(1.5F, d)) - tilt) * Math.min(1, dt * 6);
            cam.set(bx, by, bz, yaw, tilt).zoom(fov, far);
            return;
        }
        if (k.hurt == Kart.FALL && k.hurtT >= Race.BACK_T - 28) fresh = true;    // пузырь подхватил: переставить камеру
        Way w = c.ways[k.way];
        float want = p.h + Trig.turn(p.h, k.v > 3 && k.hurt == 0 ? k.m : p.h) * 0.6F;
        float step = 1.6F / w.ds, y1 = height(w, k.t + step), y0 = height(w, k.t - step), rel = cos(Trig.turn(w.yaw(k.t), want)), slope = (float) Math.atan2(y1 - y0, 3.2F) * rel;
        if (k.tube || k.vac > 0) want = w.yaw(k.t);
        boolean fast = k.boost > 0 || k.vac > 0 || k.tube;
        if (fresh) {
            fresh = false;
            yaw = want;
            high = p.y;
            tilt = slope;
            back = 0;
            wide = 0;
            side = 0;
        }
        yaw += Trig.turn(yaw, want) * Math.min(1, dt * (k.drift != 0 ? 4.6F : 7));
        high += (p.y - high) * Math.min(1, dt * (k.air ? 5 : 14));
        tilt += (slope - tilt) * Math.min(1, dt * 4);
        back = chase(back, fast ? 1 : 0, fast ? 3.4F : 2.2F, dt);
        wide = chase(wide, fast ? 1 : 0, 5, dt);
        side = chase(side, k.drift * 0.42F, 3, dt);
        shake = down(shake, dt * 1.8F);
        float a = behind ? yaw + Trig.PI : yaw, s = sin(a), co = cos(a), d = 4.05F + 0.8F * back, q = shake * shake * 0.16F;
        bx = p.x + s * d + co * side * (behind ? -1 : 1) + q * sin(time * 71);
        bz = p.z + co * d - s * side * (behind ? -1 : 1) + q * sin(time * 83 + 1);
        by = high + 2.05F - tilt * (behind ? -d : d) * 0.80F + q * sin(time * 97 + 2);
        cam.set(bx, by, bz, a, -0.21F + (behind ? -tilt : tilt) * 0.9F).zoom(fov + 11 * wide, far);
    }

    static float height(Way w, float t) {
        return w.mix(w.y, w.closed ? w.wrap(t) : Math.max(0, Math.min(w.n - 1, t)));
    }

    /** Финиш: медленно облетаем победителя. */
    void circle(Cam cam, Session.Pose p, float t, float far) {
        float a = p.h + Trig.PI + 0.5F + t * 0.35F, d = 3.9F;
        yaw = a;
        fresh = true;
        cam.set(p.x + sin(a) * d, p.y + 1.5F, p.z + cos(a) * d, a, -0.13F).zoom(fov - 6, far);
    }

    /** Облёт перед стартом: k — от 0 до 1. Два красивых места трассы, потом решётка и своя машина. */
    void intro(Cam cam, Course c, Session.Pose p, float k, float far) {
        Way w = c.main;
        fresh = true;
        if (k < 0.62F) {
            boolean one = k < 0.31F;
            float u = one ? k / 0.31F : (k - 0.31F) / 0.31F, s = (one ? 0.16F : 0.56F) * w.len + u * 26, t = w.wrap(s / w.ds), up = one ? 5.4F - 1.6F * u : 3.2F + 1.8F * u;
            float a = w.yaw(t) + (one ? 0.34F : -0.30F) * (1 - 0.7F * u), lat = one ? 2.4F : -2.2F;
            cam.set(w.px(t, lat), height(w, t) + up, w.pz(t, lat), a, -0.24F - 0.03F * up).zoom(fov + 2, far);
            return;
        }
        float u = ease((k - 0.62F) / 0.38F), a = p.h + (1 - u) * 2.9F, d = 4.3F + 2.6F * sin(u * Trig.PI), up = 2.15F - 0.9F * sin(u * Trig.PI);
        cam.set(p.x + sin(a) * d, p.y + up, p.z + cos(a) * d, a, -0.21F + 0.06F * sin(u * Trig.PI)).zoom(fov, far);
    }
}
