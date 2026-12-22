package com.retrotech.games.engine;

/** Ничего не рисует, но следит за порядком: у настоящей видеокарты после искр детали этой камеры уже не нарисовать. */
public final class Blank implements Stage {
    public long calls;
    public int parts;
    /** 0 — кадр закрыт, 1 — рисуем детали, 2 — уже искры. */
    private int stage;

    private void need(boolean ok, String what) {
        if (!ok) throw new IllegalStateException("порядок рисования: " + what);
    }

    @Override
    public void begin(Cam cam) {
        need(stage == 0, "begin без end");
        stage = 1;
        parts = 0;
    }

    @Override
    public void again(Cam cam) {
        need(stage > 0, "again после end");
        stage = 1;
    }

    @Override
    public void part(int id, float[] m, int color, boolean blend) {
        need(stage == 1, "деталь после искр или вне кадра");
        calls++;
        parts++;
        for (float f : m) if (!Float.isFinite(f)) throw new IllegalStateException("матрица сломана у детали " + id);
    }

    @Override
    public void quad(float[] p, Spr s, int color) {
        need(stage > 0, "картинка вне кадра");
        stage = 2;
        calls++;
    }

    @Override
    public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {
        need(stage > 0, "искра вне кадра");
        stage = 2;
        calls++;
        if (!Float.isFinite(x + y + depth)) throw new IllegalStateException("частица сломана");
    }

    @Override
    public void end() {
        need(stage > 0, "end без begin");
        stage = 0;
    }

    @Override
    public void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color) {
        need(stage == 0, "интерфейс до end");
        calls++;
        if (!Float.isFinite(x + y + w + h)) throw new IllegalStateException("картинка сломана");
    }
}
