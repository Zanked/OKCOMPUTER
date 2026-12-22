package com.retrotech.games.engine;

import java.util.List;
import java.util.function.Function;

/**
 * Репетиция за кулисами. Игра собирается и проигрывает несколько кадров перед пустым залом: хозяин ничего не записывает,
 * сцена ничего не рисует. К настоящему запуску её классы загружены и разогреты, и первый кадр не дёргается.
 */
public final class Rehearsal implements Host, Stage {
    private Rehearsal() {}

    /** Что бы тут ни сломалось, настоящему запуску это не мешает: он сам покажет, что не так. */
    public static void run(Function<Host, Shell> maker, int frames) {
        try {
            play(maker, frames);
        } catch (RuntimeException | LinkageError ignored) {
        }
    }

    static void play(Function<Host, Shell> maker, int frames) {
        Rehearsal hall = new Rehearsal();
        Shell game = maker.apply(hall);
        for (int i = 0; i < frames; i++) game.frame(hall, Cam.W / 2, Cam.H / 2, 1 / 60F);
    }

    // ------------------------------------------------------------------ хозяин, у которого ничего нет
    @Override
    public String tr(String key, Object... args) {
        return key;
    }

    @Override
    public boolean russian() {
        return true;
    }

    @Override
    public void sound(Snd s, float volume, float pitch) {}

    @Override
    public void music(Track t) {}

    @Override
    public List<Score> records() {
        return List.of();
    }

    @Override
    public void submit(int coins, int shift) {}

    @Override
    public String player() {
        return "";
    }

    @Override
    public boolean flag(String name, boolean def) {
        return def;
    }

    @Override
    public void flag(String name, boolean def, boolean value) {}

    @Override
    public int number(String name, int def) {
        return def;
    }

    @Override
    public void number(String name, int def, int value) {}

    @Override
    public boolean real() {
        return false;
    }

    @Override
    public boolean prepared(String sheet) {
        return false;
    }

    // ------------------------------------------------------------------ сцена, на которой ничего не видно
    @Override
    public void begin(Cam cam) {}

    @Override
    public void part(int id, float[] m, int color, boolean blend) {}

    @Override
    public void quad(float[] p, Spr s, int color) {}

    @Override
    public void spark(float x, float y, float w, float h, float depth, Spr s, int color) {}

    @Override
    public void end() {}

    @Override
    public void glyph(int u, int v, int uw, int vh, float x, float y, float w, float h, int color) {}
}
