package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.IntConsumer;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** «Котоглиш»: страницы приложения. Одно и то же на компьютере (окно) и на телефоне (124x160), успехи общие. */
final class Koto extends Ui {
    enum Page { HOME, WORDS, STORIES, RULES, GAMES, CAT, TOPICS, STORY, RULE, LEVEL }

    private static final Page[] TABS = {Page.HOME, Page.WORDS, Page.STORIES, Page.RULES, Page.GAMES, Page.CAT};
    private static final String[] TAB_NAMES = {"Учёба", "Слова", "Истории", "Правила", "Игры", "Мурр"};
    private static final String[][] TAB_ICONS = {Glyphs.HOME, Glyphs.BOOK, Glyphs.TALK, Glyphs.RULE, Glyphs.GAME, Glyphs.CAT};
    static final String[] LESSON_NAMES = {"Слова", "Слова 2", "Правило", "Фразы", "История", "Тест"};
    private static final String[][] LESSON_ICONS = {Glyphs.BOOK, Glyphs.EAR, Glyphs.RULE, Glyphs.MIC, Glyphs.TALK, Glyphs.FLAG};

    Page page = Page.HOME;
    Lesson lesson;
    Arcade game;
    private Course.Unit view, reading;
    private int level, top, topMax, wordTab, catTab, line;
    /** Где список на самом деле: мягко догоняет строку top. */
    private float topAt;
    private float pageAt, lineAt, toastAt = -9;
    private Awards.Award toast;
    private final StringBuilder find = new StringBuilder();
    private boolean findOn, choose;
    private List<Course.Word> found;
    private String foundKey = "";
    private int seen = -1;

    // ------------------------------------------------------------------ жизнь
    void open() {
        view = Progress.current();
        level = view.level.index;
        go(page == Page.STORY || page == Page.RULE ? Page.HOME : page);
    }

    void close() {
        Voice.stop();
        Progress.flush();
    }

    private void go(Page p) {
        page = p;
        top = topMax = 0;
        topAt = 0;
        pageAt = now();
        findOn = false;
        found = null;
        if (p == Page.HOME && view == null) view = Progress.current();
        if (p == Page.TOPICS && view != null) level = view.level.index;
    }

    private boolean fresh() {
        return Progress.num("hello", 0) == 0;
    }

    void render(GuiGraphics g, int w, int h, int mx, int my, boolean small) {
        begin(w, h, mx, my, small);
        Progress.tick();
        Snd.tick();
        if (view == null) open();
        if (lesson != null) {
            lesson.render(g);
            if (lesson.leave) endLesson();
        } else if (game != null) {
            game.render(g);
            if (game.again) game = new Arcade(this, game.id);
            else if (game.leave) {
                game = null;
                go(Page.GAMES);
            }
        } else if (fresh()) welcome(g);
        else page(g);
        toast(g);
        end(g);
    }

    private void page(GuiGraphics g) {
        fill(g, 0, 0, w, h, Theme.BG);
        int in = Math.round(8 * (1 - Anim.easeOut(Math.min(1, (t - pageAt) / 0.18F))));
        if (small) {
            int y = 15 + in;
            draw(g, 6, y, 112, 137);
            tabs(g);
        } else {
            sidebar(g);
            draw(g, 114, 12 + in, w - 128, h - 12);
        }
    }

    /** Верх строки r при высоте строк rowH. */
    private int rowY(int y, int r, int rowH) {
        return y + Math.round((r - topAt) * rowH);
    }

    private void draw(GuiGraphics g, int x, int y, int cw, int end) {
        switch (page) {
            case HOME -> home(g, x, y, cw, end);
            case TOPICS -> topics(g, x, y, cw, end);
            case LEVEL -> locked(g, x, y, cw, end);
            case WORDS -> words(g, x, y, cw, end);
            case STORIES -> stories(g, x, y, cw, end);
            case RULES -> rules(g, x, y, cw, end);
            case GAMES -> games(g, x, y, cw, end);
            case CAT -> me(g, x, y, cw, end);
            case STORY -> story(g, x, y, cw, end);
            case RULE -> {
                y = back(g, reading.ruleName, x, y, cw, Page.RULES);
                topMax = Pages.rule(this, g, reading, x, y, cw, end, topAt = glide(topAt, Math.min(top, Math.max(0, topMax))));
                if (!small && topMax == 0) samples(g, x, y + Pages.height(reading, cw) + 8, cw, end - 8);
            }
        }
    }

    private Page tabOf() {
        return switch (page) {
            case TOPICS, LEVEL -> Page.HOME;
            case STORY -> Page.STORIES;
            case RULE -> Page.RULES;
            default -> page;
        };
    }

    private void sidebar(GuiGraphics g) {
        rect(g, 0, 0, 100, h, winR, Theme.SIDEBAR, TL | BL);
        fill(g, 100, 0, 1, h, Theme.SEP);
        int y = 26;
        for (int i = 0; i < TABS.length; i++) {
            boolean on = tabOf() == TABS[i];
            int k = i;
            if (on) rect(g, 6, y, 88, 18, 4, Theme.SIDE_SEL);
            else if (over(6, y, 88, 18)) rect(g, 6, y, 88, 18, 4, Theme.HOVER);
            Glyphs.mid(g, TAB_ICONS[i], 17, y + 9, Theme.ACCENT, 1);
            text(g, TAB_NAMES[i], 28, y + 5, Theme.TEXT, false, 60);
            if (i == 1) {
                int n = Progress.version == seen ? weak : weak();
                if (n > 0) {
                    String s = n > 99 ? "99" : String.valueOf(n);
                    int bw = Math.max(12, width(s, false) + 6);
                    pill(g, 90 - bw, y + 3, bw, 12, WARM);
                    textCentered(g, s, 90 - bw / 2 + 1, y + 5, WHITE, false, bw);
                }
            }
            hit(6, y, 88, 18, () -> {
                Snd.click();
                go(TABS[k]);
            });
            y += 20;
        }
        int s = Progress.streak(), by = h - 32;
        boolean live = Progress.studiedToday();
        stretch(g, EnglishArt.YARN, 9, by - 2, EnglishArt.YARN.w(), EnglishArt.YARN.h(), live ? WHITE : s > 0 ? 0xC0FFFFFF : 0x60FFFFFF);
        text(g, s + " " + Lesson.days(s), 38, by, Theme.TEXT, true, 60);
        text(g, live ? "подряд" : s > 0 ? "продолжи!" : "начни!", 38, by + 11, Theme.TEXT2, false, 60);
        if (h > 230) {
            pic(g, EnglishArt.FISH, 13, by - 22);
            text(g, String.valueOf(Progress.fish()), 38, by - 18, Theme.TEXT2, false, 56);
        }
    }

    private int weak;

    private int weak() {
        seen = Progress.version;
        return weak = Progress.weakWords().size();
    }

    private void tabs(GuiGraphics g) {
        fill(g, 0, 138, w, 22, Theme.BG);
        fill(g, 0, 138, w, 1, Theme.SEP);
        for (int i = 0; i < 6; i++) {
            int x = 2 + i * 20, k = i;
            Glyphs.mid(g, TAB_ICONS[i], x + 10, 146, tabOf() == TABS[i] ? Theme.ACCENT : Theme.TEXT3, 1);
            if (i == 1 && (Progress.version == seen ? weak : weak()) > 0) rect(g, x + 14, 140, 4, 4, 2, WARM);
            hit(x, 138, 20, 15, () -> {
                Snd.click();
                go(TABS[k]);
            });
        }
    }

    // ------------------------------------------------------------------ знакомство
    private void welcome(GuiGraphics g) {
        fill(g, 0, 0, w, h, Theme.BG);
        boolean s = small;
        int x, y, cw;
        if (s) {
            if (!choose) cat(g, 2, EnglishArt.WAVE, t, w / 2, 86);
            x = 6;
            cw = 112;
            y = choose ? 18 : 92;
        } else {
            cat(g, 0, EnglishArt.WAVE, t, 108, h / 2 + 82);
            x = 206;
            cw = w - x - 24;
            y = Math.max(34, h / 2 - 84);
        }
        if (choose) {
            y = s ? para(g, "С какого уровня начнём?", x, y, cw, Theme.TEXT, true) + 3 : title(g, "Твой уровень?", x, y, cw, Theme.TEXT, false) + 4;
            for (Course.Level v : Course.get().levels) {
                int bh = s ? 16 : 23, k = v.index;
                option(g, x, y, cw, bh, 0);
                text(g, v.id, x + 7, y + (bh - 8) / 2, Theme.ACCENT, true, 20);
                text(g, v.name, x + (s ? 25 : 30), y + (bh - 8) / 2, Theme.TEXT, false, cw - 28);
                hit(x, y, cw, bh, () -> {
                    Progress.put("open", k);
                    hello();
                });
                y += bh + (s ? 2 : 4);
            }
            return;
        }
        if (!s) {
            y = title(g, "Привет!", x, y, cw, Theme.TEXT, false);
            y = para(g, "Я Мурр. Выучим английский вместе — от «hello» до свободной речи?", x, y + 2, cw, Theme.TEXT2, false) + 10;
        }
        String[] o = {"Начать с нуля", s ? "Проверить уровень" : "Проверить мой уровень", "Выбрать уровень"};
        for (int i = 0; i < 3; i++) {
            int bh = s ? 15 : 24, k = i;
            button(g, x, y, cw, bh, o[i], i == 0 ? Theme.ACCENT : Theme.CONTROL, true, () -> {
                if (k == 0) hello();
                else if (k == 2) choose = true;
                else {
                    hello();
                    probe();
                }
            });
            y += bh + (s ? 4 : 7);
        }
        if (!s) para(g, "Пять минут в день — и клубок катится. Начать можно с любого места: всё пройденное останется с тобой.", x, y + 4, cw, Theme.TEXT3, false);
    }

    private void hello() {
        Progress.put("hello", 1);
        Snd.meow();
        choose = false;
        view = Progress.current();
        go(Page.HOME);
    }

    // ------------------------------------------------------------------ уроки
    void start(Course.Unit u, int part) {
        Progress.put("unit", u.id);
        Maker m = new Maker(small, System.nanoTime());
        lesson = new Lesson(this, Lesson.Mode.LESSON, u, part, m.lesson(u, part), m);
    }

    private void review() {
        List<Course.Word> l = Progress.weakWords();
        if (l.isEmpty()) {
            for (Course.Word q : Course.get().words) if (Progress.box(q) > 0) l.add(q);
            l.sort((a, b) -> Progress.box(a) - Progress.box(b));
        }
        if (l.isEmpty()) return;
        Maker m = new Maker(small, System.nanoTime());
        lesson = new Lesson(this, Lesson.Mode.REVIEW, l.get(0).unit(), 0, m.review(l), m);
    }

    private void exam(int lev) {
        Maker m = new Maker(small, System.nanoTime());
        Course.Level v = Course.get().levels.get(lev);
        lesson = new Lesson(this, Lesson.Mode.EXAM, v.units.get(0), 0, m.exam(v), m);
    }

    private void probe() {
        Maker m = new Maker(small, System.nanoTime());
        lesson = new Lesson(this, Lesson.Mode.PROBE, Course.get().units.get(0), 0, m.probe(Course.get().levels.get(0)), m);
    }

    private void endLesson() {
        boolean on = lesson.mode == Lesson.Mode.LESSON && lesson.finished && !lesson.failed;
        Course.Unit was = lesson.unit;
        lesson = null;
        Voice.stop();
        Progress.flush();
        view = on && Progress.finished(was) && Progress.nextLesson(was) == 0 && was.index + 1 < 96 ? Course.get().units.get(was.index + 1) : on ? was : Progress.current();
        if (!Progress.open(view)) view = Progress.current();
        go(page == Page.WORDS ? Page.WORDS : Page.HOME);
    }

    // ------------------------------------------------------------------ главная
    private void step(int d) {
        view = Course.get().units.get(Math.floorMod(view.index + d, 96));
        pageAt = now();
        Snd.tap();
    }

    private void home(GuiGraphics g, int x, int y, int cw, int end) {
        Course.Unit u = view;
        boolean open = Progress.open(u);
        int next = Progress.nextLesson(u), done = Progress.done(u);
        String go = !open ? "Закрыто" : done == 0 ? "Начать" : Progress.finished(u) && done == 6 ? "Повторить" : "Продолжить";
        EnglishArt.Fr[] look = EnglishArt.LOOKS[Looks.index(Looks.worn(u))];
        int card = Theme.dark ? 0xFF26324A : 0xFFEAF2FF;
        if (small) {
            text(g, "Глава " + (u.index + 1) + "  " + u.level.id, x, y, Theme.TEXT2, false, 80);
            textRight(g, String.valueOf(Progress.streak()), x + cw, y, WARM, true, 24);
            pic(g, EnglishArt.YARN_S, x + cw - 11 - EnglishArt.YARN_S.w() - (width(String.valueOf(Progress.streak()), true) - 6), y - 1);
            boolean bb = bold(u.name);
            List<String> n = wrap(u.name, cw, bb);
            for (int i = 0; i < Math.min(2, n.size()); i++) text(g, n.get(i), x, y + 11 + i * 9, Theme.TEXT, bb, cw);
            int cy = y + 11 + Math.min(2, n.size()) * 9 + 1, ch = 102 - cy + (y - 15);
            rect(g, x, cy, cw, ch, 6, card);
            shade(g, x + cw / 2, cy + ch - 5, 19);
            cat(g, look[2].s().h() > ch - 5 ? EnglishArt.LOOKS[0][2] : look[2], x + cw / 2, cy + ch - 5);
            arrow(g, x + 3, cy + ch / 2 - 8, false);
            arrow(g, x + cw - 15, cy + ch / 2 - 8, true);
            int dy = 106 + (y - 15);
            for (int i = 0; i < 6; i++) {
                boolean ok = Progress.stars(u, i) > 0, can = Progress.open(u, i);
                int px = x + 1 + i * 19, k = i;
                rect(g, px, dy, 16, 13, 4, ok ? Theme.mix(Theme.OK, Theme.BG, 0.72F) : i == next && open ? Theme.ACCENT : Theme.CONTROL);
                Glyphs.mid(g, ok ? Glyphs.TICK : can ? LESSON_ICONS[i] : Glyphs.LOCK, px + 8, dy + 6, ok ? Theme.OK : i == next && open ? WHITE : Theme.TEXT3, 1);
                if (can) hit(px, dy, 18, 14, () -> start(u, k));
            }
            button(g, x, 121 + (y - 15), 86, 14, go, Theme.ACCENT, open, () -> start(u, next));
            rect(g, x + 90, 121 + (y - 15), 22, 14, 5, Theme.CONTROL);
            Glyphs.mid(g, Glyphs.LIST, x + 101, 128 + (y - 15), Theme.TEXT2, 1);
            hit(x + 90, 119, 24, 18, () -> go(Page.TOPICS));
            return;
        }
        int ch = Math.min(150, h - 120), room = cw - 142;
        rect(g, x, y, cw, ch, 7, card);
        shade(g, x + cw - 72, y + ch - 10, 34);
        cat(g, look[t % 4.6F < 0.7F && pageAt + 2 < t ? 1 : 0], x + cw - 72, y + ch - 10);
        int ty = y + 12, tx = x + 14;
        text(g, "ГЛАВА " + (u.index + 1), tx, ty, Theme.ACCENT, true, room);
        rect(g, tx + 62, ty - 3, 20, 13, 4, Theme.mix(Theme.ACCENT, card, 0.8F));
        textCentered(g, u.level.id, tx + 72, ty, Theme.ACCENT, false, 18);
        ty += 14;
        List<String> n = wrap(u.name, room / 2, false);
        boolean big = n.size() <= 2;
        for (String q : n) big &= width(q, false) * 2 <= room + 4;
        if (big) for (String q : n) {
            big(g, q, tx, ty, Theme.TEXT);
            ty += 18;
        } else ty = para(g, u.name, tx, ty, room, Theme.TEXT, true);
        ty = para(g, u.sub, tx, ty + 3, room, Theme.TEXT2, false);
        int by = y + ch - 27;
        if (by - ty >= 20) {
            bar(g, tx, by - 18, Math.min(118, room), 3, done / 6F, Theme.ACCENT);
            text(g, done + " из 6 уроков", tx, by - 11, Theme.TEXT2, false, room);
        } else bar(g, tx, by - 7, Math.min(118, room), 3, done / 6F, Theme.ACCENT);
        button(g, tx, by + 2, 96, 18, go, Theme.ACCENT, open, () -> start(u, next));
        arrow(g, x + cw - 34, y + 6, false);
        arrow(g, x + cw - 18, y + 6, true);
        // уроки темы
        int ly = y + ch + 10;
        text(g, "Уроки", x, ly, Theme.TEXT, true, 60);
        String all = "Все темы";
        int aw = width(all, false);
        text(g, all, x + cw - aw - 8, ly, over(x + cw - aw - 12, ly - 3, aw + 14, 13) ? Theme.TEXT : Theme.ACCENT);
        Glyphs.draw(g, Glyphs.NEXT, x + cw - 4, ly + 1, Theme.ACCENT);
        hit(x + cw - aw - 12, ly - 3, aw + 14, 13, () -> go(Page.TOPICS));
        int today = Progress.xpOn(Progress.today()), goal = Progress.goal();
        bar(g, x + 52, ly + 2, 60, 4, today / (float) goal, today >= goal ? Theme.OK : WARM);
        text(g, Math.min(today, goal) + "/" + goal, x + 118, ly, Theme.TEXT2, false, 60);
        if (over(x + 48, ly - 3, 100, 13)) tooltip("Цель на день: " + goal + " опыта", x + 90, ly);
        int cell = cw / 6, iy = ly + 15, d = 32;
        for (int i = 0; i < 6; i++) {
            int st = Progress.stars(u, i), cx = x + cell * i + cell / 2, k = i;
            boolean can = Progress.open(u, i), cur = open && i == next && !(done == 6), ov = can && over(cx - 22, iy, 44, 54);
            int bg = cur ? Theme.ACCENT : Theme.dark ? Theme.CARD : 0xFFF0F0F4;
            int lift = ov ? 1 : 0;
            rect(g, cx - 16, iy - lift, d, d, 8, ov ? Theme.mix(bg, cur ? WHITE : Theme.ACCENT, 0.12F) : bg);
            Glyphs.mid(g, can ? LESSON_ICONS[i] : Glyphs.LOCK, cx, iy + 16 - lift, cur ? WHITE : can ? Theme.ACCENT : Theme.TEXT3, 2);
            textCentered(g, LESSON_NAMES[i], cx, iy + 37, cur ? Theme.ACCENT : can ? Theme.TEXT : Theme.TEXT3, false, cell);
            if (st > 0) for (int j = 0; j < 3; j++) Glyphs.draw(g, Glyphs.STAR, cx - 12 + j * 8, iy + 47, j < st ? 0xFFFFC23A : Theme.CONTROL2);
            if (can) hit(cx - 24, iy, 48, 56, () -> start(u, k));
        }
    }

    private void arrow(GuiGraphics g, int x, int y, boolean right) {
        boolean ov = over(x, y, 13, 16);
        if (ov) rect(g, x, y, 13, 16, 4, Theme.HOVER);
        Glyphs.mid(g, right ? Glyphs.NEXT : Glyphs.BACK, x + 7, y + 8, ov ? Theme.TEXT : Theme.TEXT2, 1);
        hit(x, y, 13, 16, () -> step(right ? 1 : -1));
    }

    // ------------------------------------------------------------------ все темы
    private int back(GuiGraphics g, String s, int x, int y, int cw, Page to) {
        Glyphs.draw(g, Glyphs.BACK, x, y + 2, Theme.ACCENT);
        hit(x - 6, y - 4, 18, 16, () -> go(to));
        if (small) return para(g, s, x + 9, y, cw - 9, Theme.TEXT, true) + 3;
        text(g, s, x + 12, y, Theme.TEXT, bold(s), cw - 12);
        return y + 18;
    }

    private void levels(GuiGraphics g, int x, int y, int cw) {
        int n = 6, gw = small ? 2 : 5, bw = (cw - gw * (n - 1)) / n, bh = small ? 12 : 17;
        for (Course.Level v : Course.get().levels) {
            int px = x + v.index * (bw + gw), k = v.index;
            boolean on = v.index == level;
            rect(g, px, y, bw, bh, small ? 4 : 6, on ? Theme.ACCENT : Theme.CONTROL);
            textCentered(g, v.id, px + bw / 2, y + (bh - 7) / 2, on ? WHITE : Theme.TEXT2, false, bw);
            hit(px, y, bw, bh, () -> {
                level = k;
                top = 0;
                topAt = 0;
                Snd.tap();
            });
        }
    }

    private void topics(GuiGraphics g, int x, int y, int cw, int end) {
        Course.Level v = Course.get().levels.get(level);
        y = back(g, small ? v.name : v.id + ". " + v.name, x, y, cw, Page.HOME);
        levels(g, x, y - (small ? 0 : 3), cw);
        y += small ? 15 : 19;
        if (!small) {
            text(g, v.sub, x, y, Theme.TEXT2, false, cw);
            y += 12;
        }
        int cols = small ? 1 : 2, rowH = small ? 21 : Math.max(18, Math.min(24, (end - y - 26) / 8)), rows = (16 + cols - 1) / cols, bottom = small ? end : end - 26;
        int shown = Math.min(rows, (bottom - y) / rowH), cwid = (cw - (cols - 1) * 8) / cols;
        topMax = rows + (small ? 1 : 0) - shown;
        if (small) shown = Math.min(shown, rows + 1);
        top = Math.max(0, Math.min(top, Math.max(0, topMax)));
        topAt = glide(topAt, top);
        int all = rows + (small ? 1 : 0);
        window(g, x - 2, y, cw + 4, shown * rowH);
        for (int r = (int) topAt; r < all && rowY(y, r, rowH) < y + shown * rowH; r++) for (int c = 0; c < cols; c++) {
            int i = r + c * rows;
            int px = x + c * (cwid + 8), py = rowY(y, r, rowH);
            if (small && i == 16) {
                button(g, x, py + 2, cw - 6, 15, Progress.exam(level) ? "Экзамен сдан" : "Экзамен " + v.id, Theme.ACCENT, true, () -> exam(level));
                continue;
            }
            if (i >= 16) continue;
            Course.Unit u = v.units.get(i);
            boolean open = Progress.open(u), fin = Progress.finished(u), ov = over(px, py, cwid, rowH - 1);
            if (ov) rect(g, px, py, cwid - (small ? 5 : 0), rowH - 1, 4, Theme.HOVER);
            int ic = small ? 12 : 15, iy = py + (rowH - 1 - ic) / 2;
            rect(g, px + 1, iy, ic, ic, 4, fin ? Theme.OK : open ? Theme.ACCENT_SOFT : Theme.CONTROL);
            if (fin) Glyphs.mid(g, Glyphs.TICK, px + 1 + ic / 2, iy + ic / 2, WHITE, 1);
            else if (!open) Glyphs.mid(g, Glyphs.LOCK, px + 1 + ic / 2, iy + ic / 2, Theme.TEXT3, 1);
            else textCentered(g, String.valueOf(i + 1), px + 2 + ic / 2, iy + ic / 2 - 3, Theme.ACCENT, false, ic + 2);
            int dn = Progress.done(u);
            if (small) {
                List<String> nm = wrap(u.name, cwid - ic - 12, false);
                for (int j = 0; j < Math.min(2, nm.size()); j++) text(g, nm.get(j), px + ic + 6, py + (nm.size() == 1 ? 6 : 2 + j * 9), open ? Theme.TEXT : Theme.TEXT2);
            } else text(g, u.name, px + ic + 6, py + (rowH - 8) / 2, open ? Theme.TEXT : Theme.TEXT2, false, cwid - ic - (small ? 12 : dn > 0 ? 29 : 8));
            if (!small && dn > 0) textRight(g, dn + "/6", px + cwid - 3, py + (rowH - 8) / 2, Theme.TEXT3, false, 22);
            hit(px, py, cwid - (small ? 5 : 0), rowH - 1, () -> {
                Snd.click();
                if (open) {
                    view = u;
                    go(Page.HOME);
                } else go(Page.LEVEL);
            });
        }
        windowEnd(g);
        if (small) {
            rail(g, x + cw - 2, y, end - y, Math.round(topAt * rowH), shown * rowH, (rows + 1) * rowH);
            return;
        }
        boolean ok = Progress.exam(level);
        button(g, x, h - 28, 130, 18, ok ? "Экзамен сдан" : "Сдать экзамен " + v.id, ok ? Theme.OK : Theme.ACCENT, true, () -> exam(level));
        int dn = 0;
        for (Course.Unit u : v.units) if (Progress.finished(u)) dn++;
        textRight(g, "Пройдено " + dn + " из 16", x + cw, h - 23, Theme.TEXT2, false, 150);
    }

    private void locked(GuiGraphics g, int x, int y, int cw, int end) {
        Course.Level v = Course.get().levels.get(level);
        y = back(g, "Пока закрыто", x, y, cw, Page.TOPICS);
        if (!small) cat(g, 1, EnglishArt.THINK, t, x + 46, y + 140);
        int tx = small ? x : x + 104, tw = small ? cw : cw - 104;
        y = para(g, small ? "Темы открываются по порядку." : "Темы открываются по порядку: пройди тест предыдущей, и эта откроется. А если уровень уже по силам — его можно открыть сразу.", tx, y + (small ? 2 : 14), tw, Theme.TEXT2, false) + 8;
        int bh = small ? 15 : 22;
        if (level > 0) {
            int p = level - 1;
            button(g, tx, y, Math.min(tw, 170), bh, "Экзамен " + Course.get().levels.get(p).id, Theme.ACCENT, true, () -> exam(p));
            y += bh + 5;
        }
        button(g, tx, y, Math.min(tw, 170), bh, small ? "Проверить себя" : "Проверить мой уровень", level > 0 ? Theme.CONTROL : Theme.ACCENT, true, this::probe);
        y += bh + 5;
        button(g, tx, y, Math.min(tw, 170), bh, "Открыть уровень " + v.id, Theme.CONTROL, true, () -> {
            for (Course.Unit u : v.units) if (!Progress.open(u)) Progress.put("free." + v.index, 1);
            Progress.openLevel(Math.min(5, v.index + (v.index == 5 ? 0 : 1)));
            if (!Progress.open(v.units.get(0))) Progress.put("open", v.index);
            go(Page.TOPICS);
            level = v.index;
        });
    }

    // ------------------------------------------------------------------ слова
    private void words(GuiGraphics g, int x, int y, int cw, int end) {
        String key = wordTab + "|" + find + "|" + (wordTab == 2 ? "" : Progress.version);
        if (found == null || !key.equals(foundKey)) {
            foundKey = key;
            found = new ArrayList<>();
            String q = find.toString().trim().toLowerCase(Locale.ROOT);
            for (Course.Word a : wordTab == 1 ? Progress.weakWords() : Course.get().words)
                if ((wordTab != 0 || Progress.box(a) > 0) && (q.isEmpty() || a.en().toLowerCase(Locale.ROOT).contains(q) || a.ru().toLowerCase(Locale.ROOT).contains(q))) found.add(a);
            top = 0;
        }
        String[] tabs = small ? new String[] {"Мои", "Слабые", "Все"} : new String[] {"Мои слова", "Слабые", "Все"};
        int total = Course.get().words.size();
        if (small) {
            tabsRow(g, tabs, wordTab, x, y - 1, cw, 12, i -> wordTab = i);
            y += 14;
            find(g, x, y, cw, 13);
            y += 16;
        } else {
            text(g, "Слова", x, y, Theme.TEXT, true, 100);
            textRight(g, "Выучено " + Progress.known + " из " + total, x + cw, y, Theme.TEXT2, false, 170);
            y += 14;
            tabsRow(g, tabs, wordTab, x, y, 176, 17, i -> wordTab = i);
            find(g, x + 184, y, cw - 184, 17);
            y += 23;
        }
        int rowH = 21, foot = small ? 17 : 30, shown = Math.max(1, (end - y - foot) / rowH);
        topMax = Math.max(0, found.size() - shown + (small ? 1 : 0));
        top = Math.max(0, Math.min(top, topMax));
        topAt = glide(topAt, top);
        int low = small ? end - foot : y + shown * rowH, py = y;
        window(g, x, y, cw, low - y);
        for (int r = (int) topAt; r < found.size() && py < low; r++) {
            Course.Word q = found.get(r);
            List<String> ru = wrap(q.ru(), small ? 102 : cw - 142 - 34, false), en = wrap(q.en(), small ? 84 : 120, false);
            int st = Progress.strength(q), rh = small ? 3 + 9 * (en.size() + ru.size()) : rowH;
            if (r == (int) topAt) py -= Math.round((topAt - r) * rh);
            boolean ov = over(x, py, cw - 6, rh - 1);
            if (ov) rect(g, x, py, cw - 6, rh - 1, 4, Theme.HOVER);
            if (small) {
                int ty = para(g, q.en(), x + 2, py + 2, 84, Theme.TEXT, false);
                para(g, q.ru(), x + 2, ty, 102, Theme.TEXT2, false);
                dots(g, x + cw - 24, py + 3, st, 4);
            } else {
                Glyphs.draw(g, Glyphs.SPEAKER, x + 5, py + 7, ov ? Theme.ACCENT : Theme.TEXT3);
                int ew = Math.min(118, width(q.en(), false));
                para(g, q.en(), x + 18, py + (en.size() > 1 ? 1 : 6), 120, Theme.TEXT, false);
                if (ov && !q.say().isEmpty()) {                            // как читается: рядом со словом, а не влезло — после перевода
                    String say = "[" + q.say() + "]";
                    int sw = width(say, false), rw = width(q.ru(), false);
                    if (en.size() == 1 && 24 + ew + sw <= 139) text(g, say, x + 24 + ew, py + 6, Theme.ACCENT, false, sw + 2);
                    else if (ru.size() == 1 && 142 + rw + 6 + sw <= cw - 34) text(g, say, x + 142 + rw + 6, py + 6, Theme.ACCENT, false, sw + 2);
                }
                para(g, q.ru(), x + 142, py + (ru.size() > 1 ? 1 : 6), cw - 142 - 34, Theme.TEXT2, false);
                dots(g, x + cw - 30, py + 8, st, 4);
            }
            hit(x, py, cw - 6, rh - 1, () -> Voice.play(q.unit(), q.en(), false));
            py += rh;
        }
        windowEnd(g);
        if (found.isEmpty()) {
            String e = !find.isEmpty() ? "Ничего не нашлось" : wordTab == 1 ? "Слабых слов нет — ты молодец!" : "Здесь появятся слова из уроков";
            paraC(g, e, x + cw / 2, y + (small ? 14 : 50), cw - 10, Theme.TEXT2, false);
        }
        rail(g, x + cw - 2, y, shown * rowH, Math.round(topAt * rowH), shown * rowH, found.size() * rowH);
        int n = Progress.version == seen ? weak : weak();
        String label = n > 0 ? "Повторить: " + n : "Повторить слова";
        if (small) button(g, x, end - 15, cw, 14, label, Theme.ACCENT, Progress.known > 0, this::review);
        else {
            button(g, x, h - 28, 130, 18, label, Theme.ACCENT, Progress.known > 0, this::review);
            textRight(g, n > 0 ? "слова начали забываться" : Progress.known > 0 ? "всё свежо в памяти" : "сначала пройди урок", x + cw, h - 23, Theme.TEXT2, false, cw - 140);
        }
    }

    private void dots(GuiGraphics g, int x, int y, int st, int n) {
        int c = st <= 1 ? Theme.BAD : st == 2 ? 0xFFF7A21B : Theme.OK;
        for (int i = 0; i < n; i++) rect(g, x + i * 6, y, 4, 4, 1, i < st ? c : Theme.CONTROL2);
    }

    private void find(GuiGraphics g, int x, int y, int cw, int fh) {
        rect(g, x, y, cw, fh, 5, findOn ? Theme.ACCENT : Theme.CONTROL2);
        rect(g, x + 1, y + 1, cw - 2, fh - 2, 4, Theme.CARD);
        Glyphs.draw(g, Glyphs.FIND, x + 5, y + (fh - 6) / 2, Theme.TEXT3);
        String s = find.toString();
        int ty = y + (fh - 7) / 2;
        if (s.isEmpty() && !findOn) text(g, "Поиск", x + 15, ty, Theme.TEXT3, false, cw - 20);
        else {
            while (width(s, false) > cw - 24) s = s.substring(1);
            int tw = s.isEmpty() ? 0 : text(g, s, x + 15, ty, Theme.TEXT, false, 999);
            if (findOn && t % 1 < 0.55F) fill(g, x + 15 + tw, ty - 1, 1, 10, Theme.ACCENT);
        }
        hit(x, y, cw, fh, () -> findOn = true);
        if (!find.isEmpty()) {
            Glyphs.draw(g, Glyphs.CROSS, x + cw - 10, y + (fh - 5) / 2, Theme.TEXT2);
            hit(x + cw - 14, y, 14, fh, () -> find.setLength(0));
        }
    }

    private void tabsRow(GuiGraphics g, String[] s, int sel, int x, int y, int cw, int bh, IntConsumer pick) {
        rect(g, x, y, cw, bh, bh / 3, Theme.CONTROL);
        // ширина вкладок — по подписям, чтобы длинные не обрезались
        int sum = 0;
        for (String q : s) sum += width(q, false);
        int free = cw - 4 - sum, px = x + 2;
        for (int i = 0; i < s.length; i++) {
            int bw = i == s.length - 1 ? x + cw - 2 - px : width(s[i], false) + free / s.length, k = i;
            if (i == sel) rect(g, px, y + 2, bw, bh - 4, Math.max(2, bh / 3 - 1), Theme.dark ? Theme.CONTROL2 : Theme.CARD);
            textCentered(g, s[i], px + bw / 2, y + (bh - 7) / 2, i == sel ? Theme.TEXT : Theme.TEXT2, false, bw + 2);
            hit(px, y, bw, bh, () -> {
                Snd.tap();
                top = 0;
                topAt = 0;
                pick.accept(k);
            });
            px += bw;
        }
    }

    // ------------------------------------------------------------------ истории и правила
    private interface Label {
        String of(Course.Unit u);
    }

    private void books(GuiGraphics g, String head, String sub, Label name, String[] icon, int lessonNo, int x, int y, int cw, int end, Page to) {
        List<Course.Unit> l = Course.get().units;
        if (!small) {
            text(g, head, x, y, Theme.TEXT, true, 100);
            textRight(g, sub, x + cw, y, Theme.TEXT2, false, 200);
            y += 17;
        }
        int rowH = small ? 21 : 25, shown = Math.max(1, (end - y - (small ? 0 : 6)) / rowH);
        topMax = Math.max(0, l.size() - shown);
        top = Math.max(0, Math.min(top, topMax));
        topAt = glide(topAt, top);
        window(g, x, y, cw, shown * rowH);
        for (int r = (int) topAt; r < l.size() && rowY(y, r, rowH) < y + shown * rowH; r++) {
            Course.Unit u = l.get(r);
            int py = rowY(y, r, rowH), ic = small ? 14 : 18;
            boolean open = Progress.open(u), ok = Progress.stars(u, lessonNo) > 0, ov = open && over(x, py, cw - 6, rowH - 1);
            if (ov) rect(g, x, py, cw - 6, rowH - 1, 4, Theme.HOVER);
            rect(g, x + 2, py + (rowH - 1 - ic) / 2, ic, ic, 4, ok ? Theme.OK : open ? Theme.ACCENT_SOFT : Theme.CONTROL);
            Glyphs.mid(g, !open ? Glyphs.LOCK : ok ? Glyphs.TICK : icon, x + 2 + ic / 2, py + rowH / 2, ok ? WHITE : open ? Theme.ACCENT : Theme.TEXT3, 1);
            int tx = x + ic + 7;
            int tw = x + cw - (small ? 5 : 8) - tx, ink = open ? Theme.TEXT : Theme.TEXT2;
            List<String> nm = wrap(name.of(u), tw, false);
            if (small && nm.size() > 1) {                                  // длинное название — в две строки вместо подписи
                text(g, nm.get(0), tx, py + 2, ink, false, tw);
                text(g, nm.size() > 2 ? nm.get(1) + " " + nm.get(2) : nm.get(1), tx, py + 11, ink, false, tw);
            } else {
                text(g, name.of(u), tx, py + (small ? 2 : 4), ink, false, tw);
                if (small) text(g, u.level.id + ", глава " + (u.index + 1), tx, py + 11, Theme.TEXT2, false, tw);
                else text(g, u.level.id + ", глава " + (u.index + 1) + ": " + u.name, tx, py + 14, Theme.TEXT2, false, tw);
            }
            if (open) hit(x, py, cw - 6, rowH - 1, () -> {
                Snd.click();
                reading = u;
                line = 0;
                lineAt = now();
                go(to);
                if (to == Page.STORY) sayLine();
            });
        }
        windowEnd(g);
        rail(g, x + cw - 2, y, shown * rowH, Math.round(topAt * rowH), shown * rowH, l.size() * rowH);
    }

    private void stories(GuiGraphics g, int x, int y, int cw, int end) {
        books(g, "Истории", "96 разговоров с озвучкой", u -> u.storyName, Glyphs.TALK, 4, x, y, cw, end, Page.STORY);
    }

    private void rules(GuiGraphics g, int x, int y, int cw, int end) {
        books(g, "Правила", "вся грамматика по-человечески", u -> u.ruleName, Glyphs.RULE, 2, x, y, cw, end, Page.RULE);
    }

    /** Под правилом — живые примеры с озвучкой. */
    private void samples(GuiGraphics g, int x, int y, int cw, int end) {
        if (y + 40 > end) return;
        fill(g, x, y, cw, 1, Theme.SEP);
        text(g, "Примеры", x, y + 7, Theme.TEXT2, false, 100);
        y += 21;
        for (Course.Gap q : reading.gaps) {
            int hh = lines(q.full(), cw - 22, false) * 10 + lines(q.ru(), cw - 22, false) * 9 + 3;
            if (y + hh > end) return;
            speaker(g, x, y, 14, Theme.ACCENT, () -> Voice.play(reading, q.full(), false));
            int ty = english(g, q.full(), x + 20, y, cw - 22, Theme.TEXT, false);
            y = para(g, q.ru(), x + 20, ty, cw - 22, Theme.TEXT2, false) + 3;
        }
    }

    private void sayLine() {
        if (Progress.on("voice")) Voice.play(reading, reading.lines.get(line).en(), false);
    }

    private void story(GuiGraphics g, int x, int y, int cw, int end) {
        y = back(g, reading.storyName, x, y, cw, Page.STORIES);
        int foot = small ? 17 : 32;
        Pages.talk(this, g, reading, line, x, y, cw, end - foot, t - lineAt);
        boolean last = line == reading.lines.size() - 1;
        int by = small ? end - 15 : h - 28, bh = small ? 14 : 18, bw = small ? 84 : 98;
        button(g, x + cw - bw, by, bw, bh, last ? "Сначала" : "Дальше", Theme.ACCENT, true, this::turn);
        text(g, (line + 1) + "/" + reading.lines.size(), x + 2, by + (bh - 7) / 2, Theme.TEXT2, false, 40);
    }

    private void turn() {
        line = line == reading.lines.size() - 1 ? 0 : line + 1;
        lineAt = now();
        sayLine();
    }

    // ------------------------------------------------------------------ игры
    private void games(GuiGraphics g, int x, int y, int cw, int end) {
        if (!small) {
            text(g, "Игры", x, y, Theme.TEXT, true, 100);
            textRight(g, "на словах, которые ты учишь", x + cw, y, Theme.TEXT2, false, 200);
            y += 17;
        }
        int[] c = {0xFF5CB85C, 0xFFF7A21B, 0xFF4A9CF0, 0xFF1FB8A6};
        String[][] ic = {Glyphs.CAT, Glyphs.BOLT, Glyphs.LIST, Glyphs.HEART};
        for (int i = 0; i < 4; i++) {
            int gw = small ? cw : (cw - 10) / 2, gh = small ? 28 : Math.min(104, (end - y - 16) / 2), px = x + (small ? 0 : i % 2 * (gw + 10)), py = y + (small ? i * 30 : i / 2 * (gh + 8)), k = i;
            boolean ov = over(px, py, gw, gh);
            option(g, px, py, gw, gh, 0);
            long best = Progress.num("top." + Arcade.IDS[i], 0);
            if (small) {
                rect(g, px + 4, py + 5, 17, 17, 4, c[i]);
                icon(g, i, ic[i], px + 12, py + 13, 1);
                text(g, Arcade.NAMES[i], px + 24, py + 5, Theme.TEXT, false, gw - 26);
                text(g, best > 0 ? "рекорд " + best : "сыграем?", px + 24, py + 15, Theme.TEXT2, false, gw - 26);
            } else {
                rect(g, px + 4, py + 4, gw - 8, gh - 45, 4, Theme.mix(c[i], Theme.CARD, ov ? 0.6F : 0.72F));
                scene(g, i, px + 4, py + 4, gw - 8, gh - 45, c[i], ov);
                text(g, Arcade.NAMES[i], px + 9, py + gh - 37, Theme.TEXT, bold(Arcade.NAMES[i]), gw - 14);
                List<String> l = wrap(best > 0 ? "Рекорд: " + best : Arcade.SUBS[i], gw - 16, false);
                for (int j = 0; j < Math.min(2, l.size()); j++) text(g, l.get(j), px + 9, py + gh - 25 + j * 9, Theme.TEXT2, false, gw - 14);
            }
            hit(px, py, gw, gh, () -> {
                Snd.click();
                game = new Arcade(this, k);
            });
        }
    }

    private void icon(GuiGraphics g, int i, String[] m, int cx, int cy, int k) {
        if (i == 3) pic(g, EnglishArt.FISH, cx - EnglishArt.FISH.w() / 2, cy - EnglishArt.FISH.h() / 2);
        else Glyphs.mid(g, m, cx, cy, WHITE, k);
    }

    /** Живая картинка на карточке игры. */
    private void scene(GuiGraphics g, int i, int x, int y, int sw, int sh, int c, boolean ov) {
        float q = ov ? t : 0;
        int cx = x + sw / 2, cy = y + sh / 2;
        if (sh < 24) return;
        switch (i) {
            case 0 -> {
                String[] s = {"cat", "sun", "tea"};
                for (int j = 0; j < 3; j++) {
                    int px = x + 10 + j * (sw - 40) / 2, py = y + 5 + (int) ((j * 13 + q * 22) % (sh - 20));
                    rect(g, px, py, 26, 13, 4, Theme.CARD);
                    textCentered(g, s[j], px + 13, py + 3, Theme.TEXT, false, 26);
                }
                rect(g, cx - 18, y + sh - 8, 36, 8, 3, 0xFFC98A5E);
                fill(g, cx - 14, y + sh - 6, 28, 1, 0xFFA8693F);
            }
            case 1 -> {
                rect(g, cx - 34, cy - 10, 30, 20, 6, Theme.BAD);
                rect(g, cx + 4, cy - 10, 30, 20, 6, Theme.OK);
                Glyphs.mid(g, Glyphs.CROSS, cx - 19, cy, WHITE, 2);
                Glyphs.mid(g, Glyphs.TICK, cx + 19, cy, WHITE, 2);
            }
            case 2 -> {
                for (int j = 0; j < 2; j++) {
                    int py = cy - 14 + j * 16;
                    rect(g, cx - 46, py, 36, 13, 4, Theme.CARD);
                    rect(g, cx + 10, py, 36, 13, 4, Theme.CARD);
                    textCentered(g, j == 0 ? "cat" : "dog", cx - 28, py + 3, Theme.TEXT, false, 34);
                    textCentered(g, j == 0 ? "пёс" : "кот", cx + 28, py + 3, Theme.TEXT, false, 34);
                }
                for (int j = 0; j < 20; j++) {
                    float f = j / 19F, e = f * f * (3 - 2 * f);
                    fill(g, cx - 10 + j, cy - 8 + Math.round(16 * e), 1, 2, c);
                    fill(g, cx - 10 + j, cy + 8 - Math.round(16 * e), 1, 2, c);
                }
            }
            default -> {
                fill(g, cx, y, 1, sh / 2 - 4, Theme.TEXT2);
                fill(g, cx - 3, y + sh / 2 - 4, 4, 1, Theme.TEXT2);
                pic(g, EnglishArt.FISH, cx - 26 + Math.round((float) Math.sin(q * 2) * 14), cy + 1);
                for (int j = 0; j < 4; j++) {
                    fill(g, cx + 12 + j * 11, cy + 9, 8, 1, Theme.TEXT);
                    if (j < 2) textCentered(g, j == 0 ? "c" : "a", cx + 17 + j * 11, cy, Theme.TEXT, true, 12);
                }
            }
        }
    }

    // ------------------------------------------------------------------ Мурр: наряды, награды, успехи, настройки
    private void me(GuiGraphics g, int x, int y, int cw, int end) {
        String[] tabs = small ? new String[] {"Вид", "Приз", "Итог", "Ещё"} : new String[] {"Наряды", "Награды", "Успехи", "Настройки"};
        if (small) {
            tabsRow(g, tabs, catTab, x, y - 1, cw, 12, i -> catTab = i);
            y += 15;
        } else {
            tabsRow(g, tabs, catTab, x, y - 2, Math.min(cw, 250), 17, i -> catTab = i);
            String f = String.valueOf(Progress.fish());
            textRight(g, f, x + cw, y + 3, Theme.TEXT, true, 50);
            pic(g, EnglishArt.FISH, x + cw - width(f, true) - 19, y - 1);
            y += 24;
        }
        switch (catTab) {
            case 0 -> looks(g, x, y, cw, end);
            case 1 -> awards(g, x, y, cw, end);
            case 2 -> stats(g, x, y, cw, end);
            default -> settings(g, x, y, cw, end);
        }
    }

    private int lookAt = -1;

    private void looks(GuiGraphics g, int x, int y, int cw, int end) {
        List<String> ids = Looks.ids();
        String wear = Progress.get("wear"), show = lookAt >= 0 ? ids.get(lookAt) : Looks.worn(view);
        EnglishArt.Fr[] f = EnglishArt.LOOKS[Looks.index(show)];
        int lx = x, lw = cw, rowH = small ? 13 : 18;
        if (small) {
            rect(g, x, y, cw, 68, 6, Theme.dark ? 0xFF26324A : 0xFFEAF2FF);
            shade(g, x + 38, y + 63, 19);
            cat(g, f[2], x + 38, y + 63);
            pic(g, EnglishArt.FISH, x + cw - 26, y + 6);
            textCentered(g, String.valueOf(Progress.fish()), x + cw - 18, y + 24, Theme.TEXT, true, 34);
            y += 71;
        } else {
            int pw = 132, ph = Math.min(170, end - y - 12);
            rect(g, x, y, pw, ph, 7, Theme.dark ? 0xFF26324A : 0xFFEAF2FF);
            shade(g, x + 62, y + ph - 14, 34);
            cat(g, f[0], x + 62, y + ph - 14);
            lx = x + pw + 10;
            lw = cw - pw - 10;
        }
        int shown = Math.max(1, (end - y - (small ? 0 : 10)) / rowH), n = ids.size() + 1;
        topMax = Math.max(0, n - shown);
        top = Math.max(0, Math.min(top, topMax));
        java.util.Set<String> own = Progress.looks();
        topAt = glide(topAt, top);
        window(g, lx, y, lw, shown * rowH);
        for (int r = (int) topAt; r < n && rowY(y, r, rowH) < y + shown * rowH; r++) {
            int i = r - 1, py = rowY(y, r, rowH);
            String id = i < 0 ? "" : ids.get(i);
            boolean have = i < 0 || own.contains(id), on = wear.equals(id), ov = over(lx, py, lw - 5, rowH - 1);
            if (on || ov) rect(g, lx, py, lw - 5, rowH - 1, 4, on ? Theme.ACCENT_SOFT : Theme.HOVER);
            text(g, i < 0 ? "По теме урока" : Looks.name(id), lx + 5, py + (rowH - 8) / 2, have ? Theme.TEXT : Theme.TEXT2, false, lw - (small ? 36 : 44));
            if (on) Glyphs.draw(g, Glyphs.TICK, lx + lw - 16, py + (rowH - 7) / 2, Theme.ACCENT);
            else if (!have) {
                int pr = Looks.price(id);
                textRight(g, String.valueOf(pr), lx + lw - 9, py + (rowH - 8) / 2, Progress.fish() >= pr ? FISH : Theme.TEXT3, false, 30);
            }
            hit(lx, py, lw - 5, rowH - 1, () -> {
                Snd.click();
                if (have) {
                    Progress.put("wear", id);
                    lookAt = -1;
                } else if (lookAt == i && Progress.spend(Looks.price(id))) {     // первый щелчок — примерить, второй — купить
                    Progress.gain(id);
                    Progress.put("wear", id);
                    lookAt = -1;
                    Snd.meow();
                    Awards.check();
                } else lookAt = i;
            });
            if (ov && !have && !small) tooltip(lookAt == i ? Progress.fish() >= Looks.price(id) ? "Щёлкни ещё раз, чтобы купить" : "Не хватает рыбок: они даются за уроки" : "Щёлкни, чтобы примерить", lx + lw / 2, py);
        }
        windowEnd(g);
        rail(g, lx + lw - 2, y, shown * rowH, Math.round(topAt * rowH), shown * rowH, n * rowH);
    }

    private void awards(GuiGraphics g, int x, int y, int cw, int end) {
        int rowH = small ? 28 : 27, shown = Math.max(1, (end - y - (small ? 0 : 8)) / rowH), n = Awards.ALL.length;
        topMax = Math.max(0, n - shown);
        top = Math.max(0, Math.min(top, topMax));
        topAt = glide(topAt, top);
        window(g, x, y, cw, shown * rowH);
        for (int r = (int) topAt; r < n && rowY(y, r, rowH) < y + shown * rowH; r++) {
            Awards.Award a = Awards.ALL[r];
            int py = rowY(y, r, rowH), have = a.done() ? a.goal() : Math.min(a.goal(), a.have().getAsInt()), ic = small ? 16 : 20;
            rect(g, x, py + 2, ic, ic, 5, a.done() ? a.color() : Theme.CONTROL);
            Glyphs.mid(g, a.icon(), x + ic / 2, py + 2 + ic / 2, a.done() ? WHITE : Theme.TEXT3, 1);
            int tx = x + ic + 5, tw = cw - ic - 12;
            text(g, a.name(), tx, py + 2, a.done() ? Theme.TEXT : Theme.TEXT2, false, small ? tw : tw - 80);
            if (small) {
                bar(g, tx, py + 14, tw - 4, 3, have / (float) a.goal(), a.done() ? Theme.OK : Theme.ACCENT);
                text(g, have + "/" + a.goal(), tx, py + 18, Theme.TEXT2, false, tw);
            } else {
                text(g, a.text(), tx, py + 13, Theme.TEXT2, false, tw - 84);
                bar(g, x + cw - 84, py + 6, 74, 3, have / (float) a.goal(), a.done() ? Theme.OK : Theme.ACCENT);
                textRight(g, a.done() ? "+" + a.fish() + " рыбок" : have + "/" + a.goal(), x + cw - 10, py + 13, Theme.TEXT2, false, 80);
            }
        }
        windowEnd(g);
        rail(g, x + cw - 2, y, shown * rowH, Math.round(topAt * rowH), shown * rowH, n * rowH);
    }

    private void stats(GuiGraphics g, int x, int y, int cw, int end) {
        topMax = 0;
        int day = Progress.today(), max = Progress.goal();
        for (int i = 0; i < 7; i++) max = Math.max(max, Progress.xpOn(day - i));
        String[] wd = {"пн", "вт", "ср", "чт", "пт", "сб", "вс"};
        int ch = small ? 27 : 62, bw = small ? 11 : 22, gap = (cw - 7 * bw) / 7, base = y + ch + (small ? 2 : 12);
        if (!small) text(g, "Опыт за неделю", x, y, Theme.TEXT2, false, 200);
        int gy = base - Math.round((ch - 4) * Progress.goal() / (float) max);
        for (int i = x; i < x + cw - 4; i += 6) fill(g, i, gy, 3, 1, Theme.CONTROL2);
        for (int i = 0; i < 7; i++) {
            int d = day - 6 + i, v = Progress.xpOn(d), bh = v == 0 ? 2 : Math.max(3, Math.round((ch - 4) * v / (float) max)), px = x + gap / 2 + i * (bw + gap);
            rect(g, px, base - bh, bw, bh, bh > 5 ? 3 : 0, v >= Progress.goal() ? Theme.OK : v > 0 ? Theme.ACCENT : Theme.CONTROL);
            textCentered(g, wd[Math.floorMod(d + 3, 7)], px + bw / 2, base + 4, i == 6 ? Theme.TEXT : Theme.TEXT3, false, bw + gap);
            if (!small && v > 0 && bh < ch - 12) textCentered(g, String.valueOf(v), px + bw / 2, base - bh - 10, Theme.TEXT2, false, bw + gap);
        }
        y = base + (small ? 14 : 22);
        String[][] s = {{String.valueOf(Progress.known), "слов"}, {Progress.lessonsDone() + "", "уроков"}, {Progress.unitsDone() + "/96", "тем"}, {String.valueOf(Progress.num("best", 0)), "лучший клубок"}, {String.valueOf(Progress.xp()), "опыта"}, {Awards.count() + "/" + Awards.ALL.length, "наград"}};
        int cols = small ? 2 : 3, bw2 = (cw - (cols - 1) * 6) / cols, bh = small ? 18 : 38;
        for (int i = 0; i < 6; i++) {
            int px = x + i % cols * (bw2 + 6), py = y + i / cols * (bh + (small ? 2 : 6));
            rect(g, px, py, bw2, bh, 5, Theme.dark ? Theme.CARD : Theme.BG2);
            textCentered(g, s[i][0], px + bw2 / 2, py + (small ? 1 : 8), Theme.TEXT, true, bw2);
            textCentered(g, small && i == 3 ? "рекорд" : s[i][1], px + bw2 / 2, py + (small ? 10 : 21), Theme.TEXT2, false, bw2);
        }
    }

    private void settings(GuiGraphics g, int x, int y, int cw, int end) {
        topMax = 0;
        int rowH = small ? 18 : 25;
        String[][] sw = {{"voice", "Голос"}, {"sound", small ? "Звуки" : "Звуки и мелодии"}};
        for (String[] s : sw) {
            boolean on = Progress.on(s[0]);
            text(g, s[1], x, y + (rowH - 8) / 2, Theme.TEXT, false, cw - 40);
            float k = Anim.to(Anim.key(s[0].hashCode(), small ? 1 : 0, 77), on, 8);
            int px = x + cw - 24, py = y + (rowH - 13) / 2;
            pill(g, px, py, 23, 13, Theme.mix(Theme.CONTROL2, Theme.OK, k));
            pill(g, px + 1 + Math.round(10 * k), py + 1, 11, 11, WHITE);
            hit(x, y, cw, rowH, () -> {
                Progress.flip(s[0]);
                Snd.tap();
            });
            y += rowH;
            fill(g, x, y - 1, cw, 1, Theme.SEP);
        }
        text(g, "Цель на день", x, y + (small ? 3 : (rowH - 8) / 2), Theme.TEXT, false, 100);
        int[] goals = {20, 40, 60, 100};
        int gw = small ? 26 : 34, gx = small ? x : x + cw - 4 * (gw + 3) + 3, gy = small ? y + 13 : y + 4;
        for (int i = 0; i < 4; i++) {
            boolean on = Progress.goal() == goals[i];
            int px = gx + i * (gw + 3), v = goals[i];
            rect(g, px, gy, gw, small ? 13 : 17, 5, on ? Theme.ACCENT : Theme.CONTROL);
            textCentered(g, String.valueOf(v), px + gw / 2, gy + (small ? 3 : 5), on ? WHITE : Theme.TEXT2, false, gw);
            hit(px, gy, gw, 17, () -> {
                Progress.put("goal", v);
                Snd.tap();
            });
        }
        y += small ? 30 : rowH;
        fill(g, x, y - 1, cw, 1, Theme.SEP);
        int ice = (int) Progress.num("ice", 0);
        if (small) {
            text(g, "Заморозка: " + ice, x, y + 4, Theme.TEXT, false, 80);
            button(g, x + cw - 38, y + 1, 38, 14, "100", FISH, ice < 3 && Progress.fish() >= 100, this::ice);
            y += 19;
            button(g, x, y + 2, cw, 14, "Проверить уровень", Theme.CONTROL, true, this::probe);
            return;
        }
        text(g, "Заморозка клубка: " + ice, x, y + 4, Theme.TEXT, false, 180);
        text(g, "спасёт, если пропустишь день", x, y + 15, Theme.TEXT3, false, 200);
        button(g, x + cw - 82, y + 5, 82, 17, ice >= 3 ? "Запас полон" : "100 рыбок", FISH, ice < 3 && Progress.fish() >= 100, this::ice);
        y += 30;
        fill(g, x, y - 1, cw, 1, Theme.SEP);
        text(g, "Уровень: " + Course.get().levels.get(Progress.openLevel()).id, x, y + 9, Theme.TEXT, false, 150);
        button(g, x + cw - 120, y + 5, 120, 17, "Проверить уровень", Theme.CONTROL, true, this::probe);
        y += 34;
        if (y + 20 < h) para(g, "Наведи мышь на английское слово в тексте — покажу перевод. В уроках работают клавиши 1–4, пробел и Enter.", x, y, cw, Theme.TEXT3, false);
    }

    private void ice() {
        if (Progress.num("ice", 0) < 3 && Progress.spend(100)) Progress.put("ice", Progress.num("ice", 0) + 1);
    }

    // ------------------------------------------------------------------ новая награда
    private void toast(GuiGraphics g) {
        if (toast == null && !Awards.FRESH.isEmpty() && game == null && (lesson == null || lesson.finished)) {
            toast = Awards.FRESH.poll();
            toastAt = t;
        }
        if (toast == null) return;
        float q = t - toastAt;
        if (q > 3.2F) {
            toast = null;
            return;
        }
        float k = Math.min(1, Math.min(q / 0.25F, (3.2F - q) / 0.25F));
        int tw = small ? 116 : 176, th = 28, x = small ? 4 : w - tw - 10, y = Math.round(-th + (th + (small ? 15 : 8)) * Anim.easeOut(k));
        if (y < 0) return;
        shadow(g, x, y, tw, th, 6, 30);
        rect(g, x, y, tw, th, 6, Theme.POPOVER | 0xFF000000);
        rect(g, x + 4, y + 4, 20, 20, 5, toast.color());
        Glyphs.mid(g, toast.icon(), x + 14, y + 14, WHITE, 1);
        text(g, toast.name(), x + 29, y + 5, Theme.TEXT, false, tw - 33);
        text(g, (small ? "Приз: +" : "Награда: +") + toast.fish() + " рыбок", x + 29, y + 16, Theme.TEXT2, false, tw - 33);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    void scroll(double d) {
        if (lesson != null) lesson.scroll(d);
        else if (game == null) top = Math.max(0, Math.min(Math.max(0, topMax), top - (int) Math.signum(d) * (!small && (page == Page.WORDS || page == Page.RULE) ? 3 : 1)));
    }

    boolean wantsText() {
        return lesson != null ? lesson.typing() : game != null ? game.id == 3 && !game.over : page == Page.WORDS && findOn;
    }

    boolean typed(char c) {
        if (lesson != null) return lesson.typed(c);
        if (game != null || fresh() || page != Page.WORDS || !findOn && small) return false;
        if (Character.isLetter(c) || c == ' ' && !find.isEmpty() || c == '-' || c == '\'') {
            findOn = true;
            if (find.length() < 24 && c < 0x500) find.append(c);
            return true;
        }
        return false;
    }

    boolean key(int key) {
        if (lesson != null) return lesson.key(key);
        if (game != null) return game.key(key);
        if (fresh()) return false;
        if (page == Page.WORDS && key == GLFW.GLFW_KEY_BACKSPACE && !find.isEmpty()) {
            find.setLength(find.length() - 1);
            return true;
        }
        if (page == Page.STORY && (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER)) {
            turn();
            return true;
        }
        if (page == Page.HOME && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            step(key == GLFW.GLFW_KEY_RIGHT ? 1 : -1);
            return true;
        }
        if (page == Page.HOME && key == GLFW.GLFW_KEY_ENTER && Progress.open(view)) {
            start(view, Progress.nextLesson(view));
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_UP) {
            scroll(key == GLFW.GLFW_KEY_UP ? 1 : -1);
            return true;
        }
        return false;
    }

    /** Шаг назад; false — выходить из приложения. */
    boolean back() {
        if (lesson != null) {
            if (lesson.finished) lesson.leave = true;
            else lesson.quitAsk = !lesson.quitAsk;
            return true;
        }
        if (game != null) {
            game.leave = true;
            return true;
        }
        if (choose) {
            choose = false;
            return true;
        }
        if (findOn || !find.isEmpty()) {
            findOn = false;
            find.setLength(0);
            return true;
        }
        Page p = switch (page) {
            case HOME -> null;
            case STORY -> Page.STORIES;
            case RULE -> Page.RULES;
            case LEVEL -> Page.TOPICS;
            default -> Page.HOME;
        };
        if (p == null) return false;
        go(p);
        return true;
    }

    // ------------------------------------------------------------------ для проверок
    void show(Page p, int tab, Course.Unit u, int upto) {
        go(p);
        if (p == Page.WORDS) wordTab = tab;
        if (p == Page.CAT) catTab = tab;
        if (u != null) {
            view = reading = u;
            level = u.level.index;
        }
        line = upto;
        pageAt = lineAt = now() - 5;
    }

    void play(int id) {
        game = new Arcade(this, id);
    }

    void scrollTo(int v) {
        top = v;
        topAt = v;
    }

    void random(Random r) {
        int x = r.nextInt(w), y = r.nextInt(h);
        switch (r.nextInt(12)) {
            case 0 -> key(new int[] {GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_SPACE, GLFW.GLFW_KEY_BACKSPACE, GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_9, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_A, GLFW.GLFW_KEY_E}[r.nextInt(10)]);
            case 1 -> typed("aet слk".charAt(r.nextInt(7)));
            case 2 -> scroll(r.nextInt(2) * 2 - 1);
            case 3 -> {
                if (r.nextInt(12) == 0) back();
            }
            default -> {
                press(x, y);
                if (r.nextInt(6) == 0) move(x + r.nextInt(30) - 15, y + r.nextInt(40) - 20);
                release(mx, my);
            }
        }
    }
}
