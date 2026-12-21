package com.retrotech.games.engine;

/** Реплика персонажа: облачко над головой держится несколько секунд. */
public final class Talk {
    public String text = "";
    private float left, quiet;

    public void say(String s, float seconds) {
        text = s;
        left = seconds;
        quiet = 0;
    }

    public void hush() {
        left = 0;
    }

    public void update(float dt) {
        left = Math.max(0, left - dt);
        if (left <= 0) quiet += dt;
    }

    public boolean on() {
        return left > 0;
    }

    /** Сколько секунд уже молчит. */
    public float quiet() {
        return quiet;
    }

    /** Нарисовать над точкой (x, bottom) — кончиком хвостика. */
    public void draw(Ui ui, float x, float bottom) {
        if (on()) ui.bubble(text, x, bottom, Math.min(1, left * 8));
    }
}
