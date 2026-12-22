package com.retrotech.games.race;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * Трасса глазами правил: осевые линии дороги и срезок, ширина, стены, покрытие, трамплины, коробки, рыбки, препятствия.
 * Файлы race/*.trk делает tools/games/race_layout.py. Не меняется, поэтому одна на все заезды.
 */
final class Course {
    static final String[] IDS = {"coast", "table", "snow", "neon", "mine", "orbit"};
    static final int ROAD = 0, ICE = 1, SAND = 2, GRASS = 3, WOOD = 4;
    /** Ниже этого — пустота: дороги под колёсами нет. */
    static final float HOLE = -900;
    /** Кротовая нора и ворота открыты первую часть каждого круга часов. */
    static final int TUBE_EVERY = 540, TUBE_OPEN = 300;

    /** Линия: место на ней — дробный номер точки t; lat — отступ вправо от середины. */
    static final class Way {
        boolean closed, tube, gate;
        /** Прыжок на срезке без турбо не перелететь. */
        boolean hard;
        int n;
        float ds, len, a, b;
        float[] x, y, z, rx, rz, hw, wl, wr, bank;
        /** Покрытие; с какой стороны нет стены (1 — слева, 2 — справа, 3 — с обеих). */
        byte[] surf, open;
        boolean[] gap, over;
        /** Гоночная линия: выгодный отступ; bend — насколько дорога повернёт за следующие 16 единиц (плюс — влево). */
        float[] line, bend;
        /** Насколько круто повёрнута гоночная линия (плюс — влево), 1/радиус. */
        float[] curve;

        int at(int i) {
            return closed ? Math.floorMod(i, n) : i < 0 ? 0 : Math.min(i, n - 1);
        }

        float wrap(float t) {
            if (!closed) return Math.max(0, Math.min(n - 1, t));
            return t < 0 ? t + n : t >= n ? t - n : t;
        }

        float mix(float[] q, float t) {
            int i = (int) Math.floor(t);
            float k = t - i;
            return q[at(i)] * (1 - k) + q[at(i + 1)] * k;
        }

        float px(float t, float lat) {
            return mix(x, t) + mix(rx, t) * lat;
        }

        float pz(float t, float lat) {
            return mix(z, t) + mix(rz, t) * lat;
        }

        /** Куда смотрит дорога (угол, как у камеры). */
        float yaw(float t) {
            return Trig.atan2(-mix(rz, t), mix(rx, t));
        }

        float lat(float qx, float qz, float t) {
            return (qx - mix(x, t)) * mix(rx, t) + (qz - mix(z, t)) * mix(rz, t);
        }

        /** Нет ли стены с этой стороны. */
        boolean free(int i, float lat) {
            return (open[i] & (lat > 0 ? 2 : 1)) != 0;
        }

        float limit(float t, boolean right) {
            return mix(right ? wr : wl, t);
        }

        /** Ближайшее место линии к точке: ищем рядом с t0. */
        float find(float qx, float qz, float t0, int reach) {
            int i0 = (int) Math.floor(t0) - reach, i1 = i0 + reach * 2 + 1;
            if (!closed) {
                i0 = Math.max(0, i0);
                i1 = Math.min(n - 2, i1);
            }
            float best = Float.MAX_VALUE, out = t0;
            for (int i = i0; i <= i1; i++) {
                int a = at(i), b = at(i + 1);
                float dx = x[b] - x[a], dz = z[b] - z[a], ex = qx - x[a], ez = qz - z[a];
                float u = Math.max(0, Math.min(1, (ex * dx + ez * dz) / (dx * dx + dz * dz)));
                float fx = ex - dx * u, fz = ez - dz * u, d = fx * fx + fz * fz;
                if (d < best) {
                    best = d;
                    out = i + u;
                }
            }
            return closed ? wrap(out) : out;
        }

        /** Самое близкое место по всей линии. */
        float find(float qx, float qz) {
            return find(qx, qz, n / 2F, n / 2 + 1);
        }
    }

    record Ramp(int way, float s, float lat, float w, float len, float h) {}

    record Spot(int way, float s, float lat) {}

    /** Препятствие: где оно — зависит только от номера шага, поэтому хранить и пересылать ничего не нужно. */
    static final class Hazard {
        static final int CROSS = 0, SLAM = 1, ROLL = 2, WAVE = 3;
        /** Удар: столько шагов предупреждает тенью, столько бьёт, столько лежит. */
        static final int WARN = 75, HIT = 8, REST = 40;
        int type, way, kind, period, phase, id;
        float s, s1, lat, amp, r, v, len;

        /** Шаг внутри круга часов. */
        int clock(int tick) {
            return Math.floorMod(tick + phase, period);
        }

        private int turn(int tick) {
            return Math.floorDiv(tick + phase, period);
        }

        /** Отступ от середины дороги. */
        float lat(float tick) {
            float c = Math.floorMod((int) tick + phase, period) + (tick - (int) tick);
            switch (type) {
                case CROSS -> {
                    if (v > 0) return -amp + c * v * Race.DT;                  // проезжает насквозь и пропадает до следующего раза
                    float u = c / period * 2;                                  // туда и обратно, на краях замирает
                    float k = u < 1 ? u : 2 - u;
                    k = Math.max(0, Math.min(1, k * 1.3F - 0.15F));
                    return -amp + 2 * amp * k;
                }
                case SLAM -> {
                    int h = Math.floorMod(turn((int) tick) * 7 + id * 5, 3);
                    return (h - 1) * amp;
                }
                case ROLL -> {
                    return lat + amp * Trig.sin(c * 0.045F + id * 2);
                }
                default -> {
                    return 0;
                }
            }
        }

        /** Место вдоль дороги (в единицах длины). */
        float s(float tick) {
            if (type != ROLL) return s;
            float c = Math.floorMod((int) tick + phase, period) + (tick - (int) tick);
            return s1 > s ? s + c * v * Race.DT : s - c * v * Race.DT;
        }

        /** Есть ли оно сейчас на дороге. */
        boolean here(int tick) {
            return switch (type) {
                case CROSS -> v <= 0 || lat(tick) < amp;
                case ROLL -> s1 > s ? s(tick) < s1 : s(tick) > s1;
                case SLAM -> clock(tick) < WARN + HIT + REST;
                default -> true;
            };
        }

        /** Волна: насколько вода зашла на дорогу, 0..1. */
        float wave(float tick) {
            float c = Math.floorMod((int) tick + phase, period) + (tick - (int) tick), u = c / 200;
            return u >= 1 ? 0 : Trig.sin(u * Trig.PI);
        }
    }

    final String id;
    final int index;
    float gravity;
    Way[] ways;
    Ramp[] ramps;
    Spot[] pads, boxes, fish;
    Hazard[] hazards;
    /** Главная дорога и её длина. */
    Way main;
    float len;

    private static final AtomicReferenceArray<Course> ALL = new AtomicReferenceArray<>(IDS.length);
    private static final Object[] GATE = java.util.stream.IntStream.range(0, IDS.length).mapToObj(i -> new Object()).toArray();

    /** Трасса по номеру; читается один раз. Пока читается одна, другие, уже готовые, никого не ждут. */
    static Course get(int index) {
        int i = Math.floorMod(index, IDS.length);
        Course c = ALL.get(i);
        if (c != null) return c;
        synchronized (GATE[i]) {
            if (ALL.get(i) == null) ALL.set(i, read(IDS[i]));
            return ALL.get(i);
        }
    }

    /** Прочитать все трассы в стороне от кадра: чтение каждой — это несколько миллисекунд. */
    static void warm() {
        CompletableFuture.runAsync(() -> {
            for (int i = 0; i < IDS.length; i++) get(i);
        });
    }

    private static Course read(String id) {
        try (InputStream in = Course.class.getResourceAsStream("/assets/retrotech_games/race/" + id + ".trk")) {
            if (in == null) throw new IOException("no course " + id);
            return new Course(id, new DataInputStream(new java.io.ByteArrayInputStream(in.readAllBytes())));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private Course(String id, DataInputStream in) throws IOException {
        this.id = id;
        index = java.util.Arrays.asList(IDS).indexOf(id);
        if (in.readInt() != 0x52544B31) throw new IOException("not a course: " + id);
        gravity = in.readFloat();
        ways = new Way[in.readByte()];
        for (int w = 0; w < ways.length; w++) ways[w] = way(in);
        main = ways[0];
        len = main.len;
        ramps = new Ramp[in.readInt()];
        for (int i = 0; i < ramps.length; i++) ramps[i] = new Ramp(in.readByte(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat(), in.readFloat());
        pads = spots(in);
        boxes = spots(in);
        fish = spots(in);
        hazards = new Hazard[in.readInt()];
        for (int i = 0; i < hazards.length; i++) {
            Hazard h = hazards[i] = new Hazard();
            h.id = i;
            h.type = in.readByte();
            h.way = in.readByte();
            h.kind = in.readByte();
            h.s = in.readFloat();
            h.s1 = in.readFloat();
            h.lat = in.readFloat();
            h.amp = in.readFloat();
            h.r = in.readFloat();
            h.v = in.readFloat();
            h.len = in.readFloat();
            h.period = in.readInt();
            h.phase = in.readInt();
        }
        for (Way w : ways) tune(w);
        for (int w = 1; w < ways.length; w++) ways[w].hard = hard(w);
    }

    /** Хватит ли обычной скорости, чтобы перелететь пропасть на срезке. */
    private boolean hard(int way) {
        Way w = ways[way];
        int hole = 0;
        for (boolean g : w.gap) if (g) hole++;
        if (hole == 0) return false;
        float far = 0;
        for (Ramp r : ramps) if (r.way == way) {
            float v = Race.TOP * (w.surf[w.at((int) (r.s / w.ds))] == SAND ? 0.8F : 1), up = v * r.h / r.len, g = Race.GRAVITY * gravity;
            far = Math.max(far, v * (up + (float) Math.sqrt(up * up + 2 * g * r.h)) / g);
        }
        return far < hole * w.ds + 1;
    }

    private static Spot[] spots(DataInputStream in) throws IOException {
        Spot[] o = new Spot[in.readInt()];
        for (int i = 0; i < o.length; i++) o[i] = new Spot(in.readByte(), in.readFloat(), in.readFloat());
        return o;
    }

    private static Way way(DataInputStream in) throws IOException {
        Way w = new Way();
        w.closed = in.readByte() == 1;
        w.tube = in.readByte() == 1;
        w.gate = in.readByte() == 1;
        int n = w.n = in.readInt();
        w.ds = in.readFloat();
        w.a = in.readFloat();
        w.b = in.readFloat();
        w.len = w.ds * (w.closed ? n : n - 1);
        w.x = new float[n];
        w.y = new float[n];
        w.z = new float[n];
        w.rx = new float[n];
        w.rz = new float[n];
        w.hw = new float[n];
        w.wl = new float[n];
        w.wr = new float[n];
        w.bank = new float[n];
        w.surf = new byte[n];
        w.open = new byte[n];
        w.gap = new boolean[n];
        w.over = new boolean[n];
        for (int i = 0; i < n; i++) {
            w.x[i] = in.readFloat();
            w.y[i] = in.readFloat();
            w.z[i] = in.readFloat();
            w.rx[i] = in.readFloat();
            w.rz[i] = in.readFloat();
            w.hw[i] = in.readFloat();
            w.wl[i] = in.readFloat();
            w.wr[i] = in.readFloat();
            w.bank[i] = in.readFloat();
            w.surf[i] = in.readByte();
            w.open[i] = in.readByte();
            w.gap[i] = in.readByte() == 1;
            w.over[i] = in.readByte() == 1;
        }
        return w;
    }

    /** Гоночная линия: натягиваем нитку внутри дороги — она сама срезает повороты по внутренней стороне. */
    private static void tune(Way w) {
        int n = w.n, reach = 5;
        float[] lat = new float[n], next = new float[n];
        for (int k = 0; k < 700; k++) {
            for (int i = 0; i < n; i++) {
                if (!w.closed && (i < 2 || i > n - 3)) continue;
                int a = w.at(i - reach), b = w.at(i + reach);
                float mx = (w.x[a] + w.rx[a] * lat[a] + w.x[b] + w.rx[b] * lat[b]) / 2, mz = (w.z[a] + w.rz[a] * lat[a] + w.z[b] + w.rz[b] * lat[b]) / 2;
                float want = (mx - w.x[i]) * w.rx[i] + (mz - w.z[i]) * w.rz[i], max = w.hw[i] - 0.95F;
                next[i] = Math.max(-max, Math.min(max, lat[i] + (want - lat[i]) * 0.6F));
            }
            float[] t = lat;
            lat = next;
            next = t;
        }
        w.line = lat;
        w.bend = new float[n];
        for (int i = 0; i < n; i++) {
            float sum = 0;
            for (int j = 0; j < Math.round(16 / w.ds); j++) {
                if (!w.closed && i + j + 1 >= n) break;
                sum += Trig.turn(w.yaw(i + j), w.yaw(i + j + 1));
            }
            w.bend[i] = sum;
        }
        w.curve = new float[n];
        for (int i = 0; i < n; i++) {
            int a = w.at(i - 4), b = w.at(i + 4);
            if (a == i || b == i) continue;                        // самый край срезки: дальше линии нет
            float ax = w.x[i] + w.rx[i] * lat[i] - w.x[a] - w.rx[a] * lat[a], az = w.z[i] + w.rz[i] * lat[i] - w.z[a] - w.rz[a] * lat[a];
            float bx = w.x[b] + w.rx[b] * lat[b] - w.x[i] - w.rx[i] * lat[i], bz = w.z[b] + w.rz[b] * lat[b] - w.z[i] - w.rz[i] * lat[i];
            float d = ((float) Math.sqrt(ax * ax + az * az) + (float) Math.sqrt(bx * bx + bz * bz)) / 2;
            w.curve[i] = d < 0.1F ? 0 : Trig.turn(Trig.atan2(-ax, -az), Trig.atan2(-bx, -bz)) / d;
        }
    }

    // ------------------------------------------------------------------ что под колёсами
    /** Высота трамплина в этом месте (0 — нет его). */
    float ramp(int way, float s, float lat) {
        for (Ramp r : ramps) {
            float d = s - r.s;
            if (r.way == way && d >= 0 && d < r.len && Math.abs(lat - r.lat) < r.w / 2 + 0.15F) return r.h * d / r.len;
        }
        return 0;
    }

    /** Высота земли или {@link #HOLE}. */
    float ground(int way, float t, float lat) {
        Way w = ways[way];
        int i = w.at(Math.round(t));
        if (w.gap[i] || w.free(i, lat) && Math.abs(lat) > w.hw[i] + 0.55F) return HOLE;
        return w.mix(w.y, t) + w.mix(w.bank, t) * lat + ramp(way, t * w.ds, lat);
    }

    /** Место на главной дороге, которому соответствует место на срезке. */
    float along(int way, float t) {
        Way w = ways[way];
        return way == 0 ? t * w.ds : w.a + (w.b - w.a) * t / (w.n - 1);
    }

    /** Открыт ли въезд: кротовая нора и ворота рынка работают по часам. */
    static boolean open(Way w, int tick) {
        return !w.tube && !w.gate || Math.floorMod(tick, TUBE_EVERY) < TUBE_OPEN;
    }
}
