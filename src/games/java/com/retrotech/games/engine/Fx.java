package com.retrotech.games.engine;

import java.util.Random;

/** Частицы: искры, облачка, крошки, пар, конфетти. Живут в мире цеха (3D) или прямо на экране (2D). Память не выделяют. */
public final class Fx {
    public static final int DOT = 0, PLUS = 1, STAR = 2, HEART = 3, SPARK = 4, PUFF = 5, STEAM = 6, CRUMB = 7, CONFETTI = 8, SNORE = 9, NOTE = 10;
    private static final int MAX = 240;
    private final float[] x = new float[MAX], y = new float[MAX], z = new float[MAX], vx = new float[MAX], vy = new float[MAX], vz = new float[MAX];
    private final float[] age = new float[MAX], max = new float[MAX], grav = new float[MAX], seed = new float[MAX];
    private final int[] color = new int[MAX], kind = new int[MAX];
    private int n;
    public final Random rnd = new Random(7);

    public void clear() {
        n = 0;
    }

    public int size() {
        return n;
    }

    public void add(int k, float px, float py, float pz, float sx, float sy, float sz, float life, int c, float g) {
        if (n >= MAX) return;
        int i = n++;
        kind[i] = k;
        x[i] = px;
        y[i] = py;
        z[i] = pz;
        vx[i] = sx;
        vy[i] = sy;
        vz[i] = sz;
        age[i] = 0;
        max[i] = life;
        color[i] = c;
        grav[i] = g;
        seed[i] = rnd.nextFloat();
    }

    private float r(float a) {
        return (rnd.nextFloat() * 2 - 1) * a;
    }

    /** Разлёт во все стороны от точки. */
    public void burst(int k, int count, float px, float py, float pz, float spread, float speed, float up, float life, float g, int... colors) {
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * (i + rnd.nextFloat() * 0.8) / count;
            float s = speed * (0.55F + 0.45F * rnd.nextFloat());
            add(k, px + (float) Math.cos(a) * spread, py + r(spread * 0.35F), pz + (float) Math.sin(a) * spread * 0.8F, (float) Math.cos(a) * s, up * (0.6F + 0.6F * rnd.nextFloat()),
                    (float) Math.sin(a) * s * 0.7F, life * (0.7F + 0.5F * rnd.nextFloat()), colors[rnd.nextInt(colors.length)], g);
        }
    }

    /** Пар над горячим бисквитом. */
    public void steam(float px, float py, float pz) {
        for (float d : new float[] {-0.72F, -0.36F, 0.40F, 0.74F})
            add(STEAM, px + d, py + r(0.05F), pz + 0.55F, r(0.04F), 0.38F + rnd.nextFloat() * 0.12F, 0, 1.1F + rnd.nextFloat() * 0.35F, 0xFFFFFFFF, 0);
    }

    public void update(float dt) {
        for (int i = n - 1; i >= 0; i--) {
            age[i] += dt;
            if (age[i] >= max[i]) {
                drop(i);
                continue;
            }
            vy[i] -= grav[i] * dt;
            float k = kind[i] == PUFF ? (float) Math.exp(-3.5 * dt) : kind[i] == CONFETTI ? (float) Math.exp(-1.6 * dt) : 1;
            vx[i] *= k;
            vz[i] *= k;
            if (kind[i] == PUFF || kind[i] == CONFETTI) vy[i] *= k;
            x[i] += vx[i] * dt + (kind[i] == SNORE || kind[i] == NOTE ? 0.35F * (float) Math.cos(age[i] * 4 + seed[i] * 6) * dt : 0);
            y[i] += vy[i] * dt;
            z[i] += vz[i] * dt;
        }
    }

    private void drop(int i) {
        n--;
        x[i] = x[n];
        y[i] = y[n];
        z[i] = z[n];
        vx[i] = vx[n];
        vy[i] = vy[n];
        vz[i] = vz[n];
        age[i] = age[n];
        max[i] = max[n];
        grav[i] = grav[n];
        seed[i] = seed[n];
        color[i] = color[n];
        kind[i] = kind[n];
    }

    private static int alpha(int c, float a) {
        return Math.round((c >>> 24) * Math.max(0, Math.min(1, a))) << 24 | c & 0xFFFFFF;
    }

    private Spr sprite(int i, float t) {
        return switch (kind[i]) {
            case PLUS -> t > 0.75F ? Art.P_DOT : Art.P_PLUS;
            case STAR -> t > 0.8F ? Art.P_DOT : Art.P_STAR;
            case HEART -> Art.P_HEART;
            case SPARK -> t < 0.15F || t > 0.7F ? Art.P_PLUS : Art.P_SPARK;
            case PUFF -> Art.PUFF[Math.min(3, (int) (t * 4))];
            case STEAM -> Art.STEAM[seed[i] < 0.5F ? 0 : 1];
            case SNORE -> Art.P_Z;
            case NOTE -> Art.P_NOTE;
            default -> Ui.PIXEL;
        };
    }

    private float fade(int i, float t) {
        return switch (kind[i]) {
            case STEAM -> 0.75F * Math.min(1, t * 5) * Math.min(1, (1 - t) * 2.2F);
            case PUFF -> t > 0.75F ? (1 - t) * 4 : 1;
            case SNORE, NOTE -> 0.9F * Math.min(1, t * 6) * Math.min(1, (1 - t) * 2.5F);
            case PLUS, STAR, SPARK, HEART -> t > 0.85F ? 0.6F : 1;
            default -> Math.min(1, (1 - t) * 4);
        };
    }

    /** {ширина, высота} крошек и конфетти; остальным — по картинке. */
    private float w(int i, Spr s) {
        return kind[i] == CRUMB ? (seed[i] < 0.5F ? 2 : 1) : kind[i] == CONFETTI ? 1 + Math.round(2 * Math.abs((float) Math.sin(age[i] * 7 + seed[i] * 6))) : s.w();
    }

    private float h(int i, Spr s) {
        return kind[i] == CRUMB ? (seed[i] < 0.5F ? 2 : 1) : kind[i] == CONFETTI ? 3 : s.h();
    }

    public void draw3(Stage st, Cam cam) {
        for (int i = 0; i < n; i++) {
            float t = age[i] / max[i];
            Spr s = sprite(i, t);
            float w = w(i, s), h = h(i, s);
            cam.project(x[i], y[i], z[i]);
            st.spark(Math.round(cam.sx - w / 2), Math.round(cam.sy - h / 2), w, h, cam.sd, s, alpha(color[i], fade(i, t)));
        }
    }

    public void draw2(Stage st) {
        for (int i = 0; i < n; i++) {
            float t = age[i] / max[i];
            Spr s = sprite(i, t);
            float w = w(i, s), h = h(i, s);
            st.sprite(s, Math.round(x[i] - w / 2), Math.round(y[i] - h / 2), w, h, alpha(color[i], fade(i, t)));
        }
    }
}
