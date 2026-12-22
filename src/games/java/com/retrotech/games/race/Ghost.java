package com.retrotech.games.race;

import com.retrotech.games.race.Session.Pose;
import java.nio.ByteBuffer;

/** Записанный заезд на время: где был карт каждую десятую долю секунды. Едет рядом полупрозрачным. */
final class Ghost {
    private static final int EVERY = 6, MAGIC = 0x4B47, MAX = 60 * 10 * 6;
    int look;
    /** Время заезда в шагах; 0 — ещё едет. */
    int time;
    private float[] data = new float[4 * 512];
    private int n;

    Ghost(int look) {
        this.look = look;
    }

    private int last = -1;
    private float lx, ly, lz, lh;

    /** Записать, где карт на этом шаге. Кадр бывает длиннее нескольких шагов — пропущенные отметки ставим между прошлым и этим. */
    void add(int tick, Kart k) {
        if (tick < 0 || tick <= last) return;
        for (; n * EVERY <= tick && n < MAX; n++) {
            float u = last < 0 ? 1 : (n * EVERY - last) / (float) (tick - last);
            if (n * 4 + 4 > data.length) data = java.util.Arrays.copyOf(data, data.length * 2);
            data[n * 4] = lx + (k.x - lx) * u;
            data[n * 4 + 1] = ly + (k.y - ly) * u;
            data[n * 4 + 2] = lz + (k.z - lz) * u;
            data[n * 4 + 3] = lh + Trig.turn(lh, k.h) * u;
        }
        last = tick;
        lx = k.x;
        ly = k.y;
        lz = k.z;
        lh = k.h;
    }

    /** Где он был в это мгновение; false — уже доехал. */
    boolean at(float tick, Pose o) {
        float t = Math.max(0, tick) / EVERY;
        int i = (int) t;
        if (i + 1 >= n) return false;
        float u = t - i;
        int a = i * 4, b = a + 4;
        o.x = data[a] + (data[b] - data[a]) * u;
        o.y = data[a + 1] + (data[b + 1] - data[a + 1]) * u;
        o.z = data[a + 2] + (data[b + 2] - data[a + 2]) * u;
        o.h = data[a + 3] + Trig.turn(data[a + 3], data[b + 3]) * u;
        return true;
    }

    byte[] save() {
        ByteBuffer b = ByteBuffer.allocate(14 + n * 8);
        b.putShort((short) MAGIC).putInt(look).putInt(time).putInt(n);
        for (int i = 0; i < n; i++) {
            for (int k = 0; k < 3; k++) b.putShort((short) Math.round(data[i * 4 + k] * 128));
            b.putShort((short) Math.round(Trig.turn(0, data[i * 4 + 3]) * 10000));
        }
        return b.array();
    }

    /** Прочитать; null — записи нет или она испорчена. */
    static Ghost load(byte[] raw) {
        if (raw == null || raw.length < 14) return null;
        ByteBuffer b = ByteBuffer.wrap(raw);
        if (b.getShort() != (short) MAGIC) return null;
        Ghost g = new Ghost(b.getInt());
        g.time = b.getInt();
        g.n = b.getInt();
        if (g.n < 2 || g.n > MAX || b.remaining() != g.n * 8) return null;
        g.data = new float[g.n * 4];
        for (int i = 0; i < g.n; i++) {
            for (int k = 0; k < 3; k++) g.data[i * 4 + k] = b.getShort() / 128F;
            g.data[i * 4 + 3] = b.getShort() / 10000F;
        }
        return g;
    }
}
