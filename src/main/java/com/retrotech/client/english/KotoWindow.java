package com.retrotech.client.english;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import net.minecraft.client.gui.GuiGraphics;

/** «Котоглиш» в окне на компьютере. */
public final class KotoWindow implements OsApp {
    private final Koto k = new Koto();
    private int w = 436, h = 266;

    @Override public String title() { return OsDraw.tr("os.retrotech.app.english"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 436; }
    @Override public int defaultHeight() { return 266; }
    @Override public int minWidth() { return 424; }
    @Override public int minHeight() { return 256; }
    @Override public void opened() { k.open(); }
    @Override public void closed() { k.close(); }
    @Override public void render(GuiGraphics g, int mx, int my, float pt) { k.render(g, w, h, mx, my, false); }
    @Override public boolean click(int mx, int my) { return k.press(mx, my); }
    @Override public void drag(int mx, int my) { k.move(mx, my); }
    @Override public void release() { k.release(k.mx, k.my); }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        k.scroll(delta);
        return true;
    }

    @Override public boolean key(int key, int mods) { return k.key(key); }
    @Override public boolean typed(char c) { return k.typed(c); }
    @Override public boolean ownSounds() { return true; }
    @Override public boolean back() { return k.back(); }

    // ------------------------------------------------------------------ для проверки в настоящей игре (src/shots)
    /** Страница по имени: вкладка, номер темы, реплика. */
    void show(String page, int tab, int unit, int line) {
        k.lesson = null;
        k.game = null;
        k.show(Koto.Page.valueOf(page), tab, Course.get().units.get(unit), line);
    }

    /** Урок из одного задания нужного вида. */
    void task(int unit, String kind) {
        Task.Kind q = Task.Kind.valueOf(kind);
        Course.Unit u = Course.get().units.get(unit);
        for (int seed = 0; seed < 40; seed++) for (int p = 0; p < Progress.LESSONS; p++) {
            Maker m = new Maker(false, seed);
            for (Task t : m.lesson(u, p)) if (t.kind == q) {
                k.lesson = new Lesson(k, Lesson.Mode.LESSON, u, p, java.util.List.of(t, t), m);
                return;
            }
        }
        throw new IllegalStateException("no task " + kind);
    }

    void auto(boolean ok) {
        k.lesson.auto(ok);
    }

    String state() {
        return k.lesson == null ? "page " + k.page : k.lesson.finished ? "finished" : "task " + k.lesson.task().kind + " typing " + k.lesson.typing();
    }

    void play(int id) {
        k.play(id);
    }

    void say(int unit, boolean slow) {
        Course.Unit u = Course.get().units.get(unit);
        Voice.play(u, u.phrases.get(0).en(), slow);
    }

    /** Все ли записи голоса на месте и читаются ли они; возвращает сводку. */
    String voices() {
        int n = 0, miss = 0, bad = 0;
        long ms = 0, t = System.nanoTime();
        StringBuilder b = new StringBuilder();
        for (Course.Unit u : Course.get().units) {
            java.util.List<String> l = new java.util.ArrayList<>();
            for (Course.Word w : u.words) l.add(w.en());
            for (Course.Phrase p : u.phrases) l.add(p.en());
            for (Course.Gap g : u.gaps) l.add(g.full());
            for (Course.Line q : u.lines) l.add(q.en());
            for (String s : l) {
                n++;
                try {
                    int d = Voice.length(u, s);
                    ms += d;
                    if (d < 180 || d > 9000) {
                        bad++;
                        b.append(" [").append(s).append(' ').append(d).append(']');
                    }
                } catch (java.io.IOException e) {
                    miss++;
                    if (miss < 8) b.append(" [no ").append(s).append(']');
                }
            }
        }
        return n + " clips, " + ms / 1000 + " s of speech, missing " + miss + ", odd " + bad + b + ", read in " + (System.nanoTime() - t) / 1_000_000 + " ms";
    }
}
