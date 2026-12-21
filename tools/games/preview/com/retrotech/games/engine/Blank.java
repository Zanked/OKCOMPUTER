package com.retrotech.games.engine;

/** Ничего не рисует, но следит, чтобы интерфейс не вылезал за экран. */
public final class Blank implements Stage {
    public long calls;
    public int parts;

    @Override
    public void begin(Cam cam) {
        parts = 0;
    }

    @Override
    public void part(int id, float[] m, int color, boolean blend) {
        calls++;
        parts++;
        for (float f : m) if (!Float.isFinite(f)) throw new IllegalStateException("матрица сломана у детали " + id);
    }

    @Override
    public void quad(float[] p, Spr s, int color) {
        calls++;
    }

    @Override
    public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {
        calls++;
        if (!Float.isFinite(x + y + depth)) throw new IllegalStateException("частица сломана");
    }

    @Override
    public void end() {}

    @Override
    public void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color) {
        calls++;
        if (!Float.isFinite(x + y + w + h)) throw new IllegalStateException("картинка сломана");
    }
}
