package com.retrotech.games.pinball;

import static com.retrotech.games.pinball.Layout.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Физика стола: шарики, лапы, грибки, горка, запуск. Тысяча мелких шагов в секунду — шарик не проскакивает сквозь стенки
 * даже на полной скорости. Очки и задания знает {@link Rules}.
 */
final class Table {
    static final float STEP = 1 / 1000F, FAST = 44, TOP_Z = -16, REST_Z = 0.44F, LANE_X = 5.41F;
    static final int PLAY = 0, CLIMB = 1, HELD = 2;
    /** Кто держит шарик. */
    static final int IN_CAT = 1, IN_BOWL = 2;
    private static final float ON = 19.5F, OFF = 13, LIFT = 46;

    static final class Ball {
        float x, y, z, vx, vy, vz, roll;
        /** На горке: путь и скорость вдоль неё. */
        float s, v;
        int state, by;
        float hold, still, sx, sz, age;
        /** Сколько секунд шарик почти стоит. */
        float stuck;
        boolean passed, orbit;
    }

    interface Events {
        default void bump(int i, Ball b) {}

        default void sling(int side, Ball b) {}

        default void fish(int i, Ball b) {}

        default void lamp(int i) {}

        default void lane(int i, Ball b) {}

        default void bowl(Ball b, float speed) {}

        /** Шарик влетел обжоре в рот; сколько секунд он будет жевать. */
        default float eaten(Ball b) {
            return 1.1F;
        }

        default void spat(Ball b) {}

        default void ramp(Ball b, boolean done) {}

        default void orbit(Ball b) {}

        default void wall(float speed, Ball b) {}

        default void paw(float speed, Ball b) {}

        default void launched(Ball b) {}

        default void drained(Ball b) {}
    }

    final List<Ball> balls = new ArrayList<>();
    /** Лапы: 0 — левая, 1 — правая: угол, скорость, нажата ли. */
    final float[] angle = {REST, REST}, spin = new float[2];
    final boolean[] press = new boolean[2];
    final boolean[] fish = {true, true, true, true};
    /** Спаситель в левом крайнем проходе готов подбросить шарик. */
    boolean kickback, dead;
    /** Пружина: насколько оттянута; тяга поля и сила грибков. */
    float pull, gravity = 1, punch = 1;
    private final Random rnd;
    Events ev = new Events() {};
    private float left;

    Table(long seed) {
        rnd = new Random(seed);
    }

    // ------------------------------------------------------------------ шарики
    Ball serve() {
        for (Ball q : balls) if (q.state == PLAY && q.x > LANE && q.z > -6) {                                // место занято — подождёт своей очереди
            queue++;
            return q;
        }
        Ball b = new Ball();
        b.x = LANE_X;
        b.z = REST_Z;
        balls.add(b);
        return b;
    }

    /** Сколько шариков ждут, пока освободится пружина. */
    int queue;

    /** Шарик ждёт запуска. */
    Ball waiting() {
        for (Ball b : balls) if (b.state == PLAY && b.x > LANE + 0.05F && b.z > REST_Z - 0.03F && Math.abs(b.vz) < 0.6F) return b;
        return null;
    }

    void launch(float power) {
        Ball b = waiting();
        if (b == null) return;
        b.vz = -(21.5F + 15 * Math.max(0, Math.min(1, power))) * (float) Math.sqrt(gravity);
        b.vx = 0;
        b.z = REST_Z - 0.05F;
        b.age = 0;
        ev.launched(b);
    }

    /** Толкнуть стол. */
    void nudge(float x, float z) {
        for (Ball b : balls) if (b.state == PLAY && b.x < LANE) {
            b.vx += x;
            b.vz += z;
        }
    }

    /** Выбросить шарик изо рта обжоры. */
    Ball spit() {
        Ball b = new Ball();
        balls.add(b);
        toss(b, IN_CAT);
        return b;
    }

    private void toss(Ball b, int from) {
        b.state = PLAY;
        b.by = 0;
        b.y = 0;
        b.stuck = 0;
        if (from == IN_CAT) {
            b.x = CX + (rnd.nextFloat() - 0.5F) * 0.3F;
            b.z = -11.40F;
            b.vx = (rnd.nextFloat() - 0.5F) * 9;
            b.vz = 12 + rnd.nextFloat() * 4;
        } else {
            b.x = SPOTS[1][0] - 0.25F;
            b.z = SPOTS[1][1] + BOWL_OUT;
            b.vx = -2 - rnd.nextFloat() * 4;
            b.vz = 9 + rnd.nextFloat() * 4;
        }
        ev.spat(b);
    }

    private static final float BOWL_OUT = 1.24F;

    void hold(Ball b, int by, float seconds) {
        b.state = HELD;
        b.by = by;
        b.hold = seconds;
        b.vx = b.vz = 0;
        b.x = SPOTS[by == IN_CAT ? 2 : 1][0];
        b.z = SPOTS[by == IN_CAT ? 2 : 1][1];
    }

    // ------------------------------------------------------------------ ход времени
    void step(float dt) {
        left += Math.min(dt, 0.1F);
        while (left >= STEP) {
            left -= STEP;
            tick();
        }
    }

    private final List<Ball> gone = new ArrayList<>();

    private void tick() {
        for (int i = 0; i < 2; i++) {
            float to = press[i] && !dead ? UP : REST, was = angle[i];
            angle[i] = to > was ? Math.min(to, was + ON * STEP) : Math.max(to, was - OFF * STEP);
            spin[i] = (angle[i] - was) / STEP;
        }
        for (int i = 0; i < balls.size(); i++) {
            Ball b = balls.get(i);
            b.age += STEP;
            switch (b.state) {
                case HELD -> {
                    b.hold -= STEP;
                    if (b.hold <= 0) toss(b, b.by);
                }
                case CLIMB -> climb(b);
                default -> roll(b);
            }
        }
        for (int i = 0; i < balls.size(); i++) for (int k = i + 1; k < balls.size(); k++) clash(balls.get(i), balls.get(k));
        if (queue > 0) {
            queue--;
            serve();
        }
        if (!gone.isEmpty()) {
            for (Ball b : gone) if (balls.remove(b)) ev.drained(b);
            gone.clear();
        }
    }

    private void clash(Ball a, Ball b) {
        if (a.state != PLAY || b.state != PLAY || a.y > 0.5F || b.y > 0.5F) return;
        float dx = b.x - a.x, dz = b.z - a.z, d = dx * dx + dz * dz;
        if (d > 4 * BALL * BALL || d < 1e-8F) return;
        d = (float) Math.sqrt(d);
        dx /= d;
        dz /= d;
        float p = (2 * BALL - d) / 2, v = (b.vx - a.vx) * dx + (b.vz - a.vz) * dz;
        a.x -= dx * p;
        a.z -= dz * p;
        b.x += dx * p;
        b.z += dz * p;
        if (v > 0) return;
        v *= 0.92F;
        a.vx += dx * v;
        a.vz += dz * v;
        b.vx -= dx * v;
        b.vz -= dz * v;
        if (v < -3) ev.wall(-v, a);
    }

    private void climb(Ball b) {
        float g = 15 * gravity, at = b.s / RAMP_LEN * (RAMP.length - 1);
        int i = Math.max(0, Math.min(RAMP.length - 2, (int) at));
        float[] p = RAMP[i], q = RAMP[i + 1];
        float l = RAMP_LEN / (RAMP.length - 1), t = at - i, dy = (q[1] - p[1]) / l, dz = (q[2] - p[2]) / l;
        b.v += (-LIFT * gravity * dy + g * dz - 0.18F * b.v) * STEP;
        b.v = Math.max(-26, Math.min(30, b.v));
        b.s += b.v * STEP;
        b.x = p[0] + (q[0] - p[0]) * t;
        b.y = p[1] + (q[1] - p[1]) * t;
        b.z = p[2] + (q[2] - p[2]) * t;
        b.roll += b.v * STEP;
        if (!b.passed && b.s > RAMP_LEN * 0.5F) {
            b.passed = true;
            ev.ramp(b, true);
            if (b.state != CLIMB) return;                        // обжора поймал шарик прямо с горки
        }
        float n = Math.max(Math.abs(b.v), 1.5F);
        if (b.s <= 0) {
            float ux = (RAMP[1][0] - RAMP[0][0]) / l, uz = (RAMP[1][2] - RAMP[0][2]) / l;
            b.state = PLAY;
            b.y = 0;
            b.x = RAMP[0][0] - ux * 0.05F;
            b.z = RAMP[0][2] - uz * 0.05F;
            b.vx = -ux * n;
            b.vz = -uz * n;
        } else if (b.s >= RAMP_LEN) {
            b.state = PLAY;
            n = Math.min(n, 5);
            b.vx = 0;
            b.vz = n;
            b.vy = 0;
        }
    }

    private static float hyp(float a, float b) {
        return (float) Math.sqrt(a * a + b * b);
    }

    private void roll(Ball b) {
        if (b.y > 0) {
            b.vy -= 40 * STEP;
            b.y += b.vy * STEP;
            if (b.y <= 0) {
                b.y = 0;
                if (b.vy < -5) ev.wall(4, b);
                b.vy = 0;
            }
        }
        b.vz += 15 * gravity * STEP;
        b.vx += (rnd.nextFloat() - 0.5F) * 0.5F * STEP;
        float k = 1 - 0.10F * STEP;
        b.vx *= k;
        b.vz *= k;
        float v = hyp(b.vx, b.vz);
        if (v > FAST) {
            b.vx *= FAST / v;
            b.vz *= FAST / v;
        }
        float pz = b.z;
        b.x += b.vx * STEP;
        b.z += b.vz * STEP;
        b.roll += v * STEP;
        for (int i = 0; i < SEG.length; i++) {
            float[] s = SEG[i];
            float x0 = s[0] - b.x, z0 = s[1] - b.z, r = BALL + s[4], dx = s[2] - s[0], dz = s[3] - s[1];
            // дешёвая проверка: далеко — дальше не считать
            if (Math.min(x0, x0 + dx) > r || Math.max(x0, x0 + dx) < -r || Math.min(z0, z0 + dz) > r || Math.max(z0, z0 + dz) < -r) continue;
            float t = Math.max(0, Math.min(1, -(x0 * dx + z0 * dz) / (dx * dx + dz * dz))), nx = -(x0 + dx * t), nz = -(z0 + dz * t), d = nx * nx + nz * nz;
            if (d < r * r) touch(b, nx, nz, d, r, (int) s[5], i);
            if (b.state != PLAY) return;
        }
        for (int i = 0; i < CIR.length; i++) {
            float[] c = CIR[i];
            float nx = b.x - c[0], nz = b.z - c[1], r = BALL + c[2], d = nx * nx + nz * nz;
            if (d < r * r) touch(b, nx, nz, d, r, (int) c[3], i);
            if (b.state != PLAY) return;
        }
        for (int i = 0; i < 2; i++) paw(b, i);
        zones(b, pz);
    }

    private void touch(Ball b, float nx, float nz, float d, float r, int kind, int i) {
        if (kind == FISH && (!fish[fishOf(i)] || b.y > 0.7F)) return;
        if (kind == RAIL && b.y > 0.3F) return;
        d = (float) Math.sqrt(d);
        if (d < 1e-5F) {
            nx = 0;
            nz = 1;
            d = 1;
        }
        nx /= d;
        nz /= d;
        if (d == 1 && nx == 0) d = 0;
        float vn = b.vx * nx + b.vz * nz;
        if (kind == GATE) {                                      // калитка: снизу вверх — свободно, назад — нельзя
            float[] s = SEG[i];
            if (nx * (s[3] - s[1]) - nz * (s[2] - s[0]) < 0) return;
        }
        b.x += nx * (r - d);
        b.z += nz * (r - d);
        if (kind == BUMP) {
            float out = 15.5F * punch, tx = -nz * (b.vx * -nz + b.vz * nx) * 0.7F, tz = nx * (b.vx * -nz + b.vz * nx) * 0.7F;
            b.vx = tx + nx * out;
            b.vz = tz + nz * out;
            ev.bump(i - (CIR.length - 4), b);
            return;
        }
        if (vn >= 0) return;
        float e = switch (kind) {
            case POST -> 0.55F;
            case BOWL -> 0.55F;
            case RAIL, GATE -> 0.25F;
            default -> 0.36F;
        };
        if (-vn < 1.2F) e = 0;
        if (kind == SLING && vn < -3 && !dead) {
            b.vx += nx * (-vn + 13.5F * punch);
            b.vz += nz * (-vn + 13.5F * punch);
            ev.sling(b.x < CX ? 0 : 1, b);
            return;
        }
        if (kind == MOUTH && vn < -2.0F && Math.abs(b.x - CX) < 0.80F && nz > 0.7F && !eating()) {
            float t = ev.eaten(b);
            if (t > 0) {
                hold(b, IN_CAT, t);
                return;
            }
        }
        b.vx -= (1 + e) * vn * nx;
        b.vz -= (1 + e) * vn * nz;
        if (kind == FISH && vn < -1.5F) {
            fish[fishOf(i)] = false;
            ev.fish(fishOf(i), b);
        } else if (kind == BOWL && vn < -1.5F) ev.bowl(b, -vn);
        else if (vn < -3) ev.wall(-vn, b);
    }

    private static final int FIRST_FISH = first();

    private static int first() {
        for (int i = 0; i < SEG.length; i++) if (SEG[i][5] == FISH) return i;
        throw new IllegalStateException();
    }

    private static int fishOf(int i) {
        return i - FIRST_FISH;
    }

    boolean eating() {
        for (Ball b : balls) if (b.state == HELD && b.by == IN_CAT) return true;
        return false;
    }

    static float pawX(int i) {
        return CX + (i == 0 ? -PIVOT_X : PIVOT_X);
    }

    private void paw(Ball b, int i) {
        float px = pawX(i), dir = i == 0 ? 1 : -1, r = BALL + PAW_R, rx = b.x - px, rz = b.z - PIVOT_Z;
        if (rx * rx + rz * rz > (PAW_L + r) * (PAW_L + r)) return;
        float ux = dir * (float) Math.cos(angle[i]), uz = -(float) Math.sin(angle[i]), t = Math.max(0, Math.min(PAW_L, rx * ux + rz * uz)), nx = rx - ux * t, nz = rz - uz * t, d = nx * nx + nz * nz;
        if (d >= r * r || d < 1e-8F) return;
        d = (float) Math.sqrt(d);
        nx /= d;
        nz /= d;
        b.x += nx * (r - d);
        b.z += nz * (r - d);
        float cx = ux * t + nx * PAW_R, cz = uz * t + nz * PAW_R, w = spin[i] * dir, sx = cz * w, sz = -cx * w, vn = (b.vx - sx) * nx + (b.vz - sz) * nz;
        if (vn >= 0) return;
        float e = Math.abs(spin[i]) > 1 ? 0.30F : vn > -2 ? 0 : 0.28F;
        b.vx -= (1 + e) * vn * nx;
        b.vz -= (1 + e) * vn * nz;
        if (vn < -3) ev.paw(-vn, b);
    }

    private static final float[] UPHILL = uphill();

    private static float[] uphill() {
        float dx = RAMP[1][0] - RAMP[0][0], dz = RAMP[1][2] - RAMP[0][2], l = hyp(dx, dz);
        return new float[] {dx / l, dz / l};
    }

    private void zones(Ball b, float pz) {
        // горка: въезд снизу
        float ex = b.x - RAMP[0][0], ez = b.z - RAMP[0][2], along = ex * UPHILL[0] + ez * UPHILL[1], side = -ex * UPHILL[1] + ez * UPHILL[0];
        if (b.y < 0.2F && along > 0 && along < 0.9F && Math.abs(side) < 0.36F) {
            float v = b.vx * UPHILL[0] + b.vz * UPHILL[1];
            if (v > 2) {
                b.state = CLIMB;
                b.s = along;
                b.v = v;
                b.passed = false;
                ev.ramp(b, false);
                return;
            }
        }
        if (b.y < 0.2F && b.z < -2 && b.z > -7) for (int i = 0; i < LAMPS.length; i++) {
            float dx = b.x - LAMPS[i][0], dz = b.z - LAMPS[i][1];
            if (dx * dx + dz * dz < 0.12F) ev.lamp(i);
        }
        for (int i = 0; i < LANES.length; i++) if (b.y < 0.5F && pz < LANES[i][1] && b.z >= LANES[i][1] && Math.abs(b.x - LANES[i][0]) < 0.5F) ev.lane(i, b);
        // круг: вверх по левому краю и через верх
        if (b.x < -4.4F && b.z < -8 && b.z > -10 && b.vz < -6) b.orbit = true;
        else if (b.orbit && b.x > 3 && b.z < -9) {
            b.orbit = false;
            ev.orbit(b);
        } else if (b.z > -5) b.orbit = false;
        // запуск
        if (b.x > LANE && b.z > REST_Z) {
            b.z = REST_Z;
            if (b.vz > 0) b.vz = b.vz > 3 ? -b.vz * 0.25F : 0;
        }
        if (kickback && !dead && b.x < CX - 4.4F && b.z > -0.5F && b.vz > 0) {
            kickback = false;
            b.vz = -31 * (float) Math.sqrt(gravity);
            b.vx = 0;
            ev.launched(b);
        }
        float in = Math.abs(b.x - CX);
        if (b.x < LANE && b.z > 0.95F + (5.35F - Math.min(5.35F, Math.max(0.95F, in))) / 4.4F * 1.45F - 0.25F) {
            gone.add(b);
            return;
        }
        if (b.x < -6 || b.x > 6 || b.z < TOP_Z || !Float.isFinite(b.x + b.z)) {                              // не должно случаться; вернуть на пружину
            escapes++;
            home(b);
            return;
        }
        watch(b);
    }

    /** Сколько раз шарик пришлось спасать: вылетел за край; застрял. */
    int escapes, jams;

    private void home(Ball b) {
        b.x = LANE_X;
        b.z = REST_Z;
        b.y = b.vx = b.vz = b.vy = 0;
        b.stuck = 0;
        b.state = PLAY;
    }

    /** Шарик долго не двигается с места — котики его подтолкнут. */
    private void watch(Ball b) {
        b.still += STEP;
        if (b.still < 0.5F) return;
        b.still = 0;
        float d = hyp(b.x - b.sx, b.z - b.sz);
        b.sx = b.x;
        b.sz = b.z;
        if (d > 0.35F || b.x > LANE || b.z > -1.6F && (press[0] || press[1])) {
            b.stuck = 0;
            return;
        }
        b.stuck += 0.5F;
        if (b.stuck >= 9) home(b);
        else if (b.stuck >= 2) {
            jams++;
            b.vx = (rnd.nextFloat() - 0.5F) * 16;
            b.vz = -6 - rnd.nextFloat() * 8;
        }
    }
}
