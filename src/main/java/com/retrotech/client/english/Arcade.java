package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/**
 * Мини-игры на выученных словах: «Лови слова» (в корзину — только нужный перевод), «Блиц» (верно или нет, минута),
 * «Пары на время» и «Рыбка на крючке» (угадай слово по буквам).
 */
final class Arcade {
    static final String[] IDS = {"catch", "blitz", "pairs", "hook"}, NAMES = {"Лови слова", "Блиц", "Пары на время", "Рыбка на крючке"},
            SUBS = {"Корзинкой — только верный перевод", "Верно или нет? Минута на всё", "Соедини как можно больше пар", "Угадай слово по буквам"};

    private static final class Drop {
        Course.Word w;
        float x, y, v;
        boolean ok;
        int tw;
    }

    final Ui u;
    final int id;
    private final Random r = new Random();
    private final Maker maker;
    private final List<Course.Word> pool;
    private float startAt, endAt, flash = -9, catX = 0.5F;
    int score, lives = 3, combo;
    private boolean flashOk;
    boolean over, leave, record;
    int fish;
    // лови слова
    private final List<Drop> drops = new ArrayList<>();
    private Course.Word goal;
    private float nextDrop, goalAt;
    /** Котом правят стрелками, пока мышь лежит на месте. */
    private boolean keys;
    private int seenMx = -999;
    private float keyX = 0.5F;
    // блиц
    private Course.Word asked, shown;
    private float left = 60;
    // пары
    private Course.Word[] pairs = {};
    private int[] order = {};
    private boolean[] matched = {};
    private int selL = -1, selR = -1, badL = -1, badR = -1;
    // крючок
    private String hidden = "";
    private long used;
    private int misses;

    Arcade(Ui u, int id) {
        this.u = u;
        this.id = id;
        maker = new Maker(u.small, System.nanoTime());
        pool = words(u.small, id == 3);
        startAt = Ui.now();
        if (id == 0) goal();
        if (id == 1) ask();
        if (id == 2) deal();
        if (id == 3) hook();
    }

    /** Слова для игр: уже выученные, а если их мало — ещё и из открытых тем. */
    static List<Course.Word> words(boolean small, boolean single) {
        List<Course.Word> l = new ArrayList<>();
        Course c = Course.get();
        for (int pass = 0; pass < 2 && l.size() < 24; pass++)
            for (Course.Word w : c.words) {
                if (pass == 0 ? Progress.box(w) == 0 : !Progress.open(w.unit()) || Progress.box(w) > 0) continue;
                if (w.en().length() > (small ? 11 : 16) || w.ru().length() > (small ? 18 : 24) || single && !w.en().matches("[a-z]{4,10}")) continue;
                l.add(w);
            }
        return l;
    }

    private Course.Word any() {
        return pool.get(r.nextInt(pool.size()));
    }

    private Course.Word other(Course.Word w) {
        for (int i = 0; i < 60; i++) {
            Course.Word q = any();
            if (Maker.differ(q, w)) return q;
        }
        return maker.others(w, 1, false).get(0);
    }

    private void done() {
        if (over) return;
        over = true;
        endAt = Ui.now();
        record = score > Progress.num("top." + IDS[id], 0);
        if (record) Progress.put("top." + IDS[id], score);
        fish = Math.min(20, score / 2);
        if (score > 0) Progress.earn(Math.min(15, 3 + score / 3), fish);
        Awards.check();
        if (record) Snd.win();
        else Snd.lose();
    }

    private void hit(boolean ok) {
        flash = Ui.now();
        flashOk = ok;
        if (ok) {
            score++;
            combo++;
            Snd.right(combo);
        } else {
            combo = 0;
            Snd.wrong();
        }
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics g) {
        boolean s = u.small;
        fill(g, 0, 0, u.w, u.h, Theme.BG);
        if (over) {
            result(g);
            return;
        }
        int top = s ? 25 : 26;
        switch (id) {
            case 0 -> fall(g, top);
            case 1 -> blitz(g, top);
            case 2 -> table(g, top);
            default -> fishing(g, top);
        }
        // шапка поверх игры
        if (!s) {
            fill(g, 0, 0, u.w, 24, Theme.BG2);
            fill(g, 0, 24, u.w, 1, Theme.SEP);
            textCentered(g, NAMES[id], u.w / 2, 9, Theme.TEXT, Ui.bold(NAMES[id]), 200);
        }
        int y = s ? 16 : 10, x = s ? 6 : 58;
        Glyphs.draw(g, Glyphs.CROSS, x, y, Theme.TEXT2);
        u.hit(x - 6, y - 5, 18, 16, () -> leave = true);
        if (id == 0 || id == 3) for (int i = 0; i < (id == 0 ? 3 : 0); i++) Glyphs.draw(g, Glyphs.HEART, (s ? 20 : 78) + i * 10, y, i < lives ? Theme.BAD : Theme.CONTROL2);
        else u.bar(g, s ? 18 : 78, y + 1, s ? 74 : 90, 4, left / 60, left < 10 ? Theme.BAD : Theme.ACCENT);
        textRight(g, String.valueOf(score), u.w - (s ? 6 : 16), y - 1, Theme.TEXT, true, 60);
    }

    // ------------------------------------------------------------------ лови слова
    private void goal() {
        goal = any();
        goalAt = Ui.now();
        drops.clear();
        nextDrop = Ui.now() + 0.5F;
    }

    private void fall(GuiGraphics g, int top) {
        boolean s = u.small;
        int floor = u.h - (s ? 12 : 16);
        int sky = Theme.dark ? 0xFF1E2A44 : 0xFFDDF1FF, grass = Theme.dark ? 0xFF2E5A3A : 0xFF8AD47A;
        fill(g, 0, top - 2, u.w, u.h - top + 2, sky);
        for (int i = 0; i < 5; i++) {                                       // облака плывут еле-еле
            int cx = (int) ((i * 97 + u.t * (2 + i % 3)) % (u.w + 50)) - 40, cy = top + 14 + i * 31 % (s ? 50 : 90), c = Theme.dark ? 0x18FFFFFF : 0xB0FFFFFF;
            rect(g, cx, cy, 30, 8, 4, c);
            rect(g, cx + 7, cy - 5, 14, 6, 3, c);
        }
        fill(g, 0, floor, u.w, u.h - floor, grass);
        fill(g, 0, floor, u.w, 1, Theme.mix(grass, 0xFFFFFFFF, 0.35F));
        float el = u.t - startAt;
        // котик с корзиной идёт за мышью, пальцем или стрелками
        if (Math.abs(u.mx - seenMx) > 1) {
            seenMx = u.mx;
            keys = false;
        }
        float want = keys ? keyX : u.mx > -50 ? u.mx / (float) u.w : catX;
        want = Math.max(0.08F, Math.min(0.92F, want));
        catX += Math.max(-2.6F * u.dt, Math.min(2.6F * u.dt, want - catX));
        int cx = Math.round(catX * u.w), bw = s ? 34 : 54, by = floor - (s ? 66 : 100);
        if (u.t > nextDrop && drops.size() < (s ? 4 : 6)) {
            Drop d = new Drop();
            boolean have = false;
            for (Drop q : drops) have |= q.ok;
            d.ok = !have && r.nextInt(3) > 0;
            d.w = d.ok ? goal : other(goal);
            d.tw = width(d.w.en(), false) + (s ? 8 : 14);
            d.x = d.tw / 2F + 3 + r.nextFloat() * (u.w - d.tw - 6);
            d.y = top + (s ? 6 : 8);
            d.v = (s ? 19 : 34) * (1 + Math.min(1.1F, el / 80)) * (0.85F + r.nextFloat() * 0.3F);
            for (Drop q : drops) if (d != null && Math.abs(q.x - d.x) < (q.tw + d.tw) / 2F + 4 && q.y - d.y < 26) d = shift(d, q);
            if (d != null) drops.add(d);
            nextDrop = u.t + Math.max(0.55F, 1.25F - el / 90);
        }
        for (int i = drops.size() - 1; i >= 0; i--) {
            Drop d = drops.get(i);
            d.y += d.v * u.dt;
            boolean caught = d.y + 14 > by && d.y < by + 8 && Math.abs(d.x - cx) < (bw + d.tw) / 2F - 4;
            if (caught) {
                drops.remove(i);
                hit(d.ok);
                Progress.answer(goal, d.ok);
                if (d.ok) {
                    if (Progress.on("voice")) Voice.play(d.w.unit(), d.w.en(), false);
                    goal();
                    break;
                }
                if (--lives == 0) done();
                continue;
            }
            if (d.y > floor - 8) {
                drops.remove(i);
                continue;
            }
            int x = Math.round(d.x) - d.tw / 2, y = Math.round(d.y);
            u.option(g, x, y, d.tw, 14, 0);
            textCentered(g, d.w.en(), x + d.tw / 2, y + 3, Theme.TEXT, false, d.tw);
        }
        u.cat(g, s ? 2 : 1, u.t - flash < 0.7F ? flashOk ? EnglishArt.YAY : EnglishArt.SAD : EnglishArt.IDLE, 9, cx, floor + 1);
        int c = 0xFFC98A5E;
        rect(g, cx - bw / 2, by, bw, s ? 9 : 13, 3, 0xFF7A4A2A);
        rect(g, cx - bw / 2 + 1, by + 1, bw - 2, s ? 6 : 10, 2, c);
        for (int i = 4; i < bw - 3; i += 6) fill(g, cx - bw / 2 + i, by + 2, 1, s ? 4 : 8, 0xFFA8693F);
        // что ловить
        String q = goal.ru();
        int tw = width(q, false) + 18, ty = top + (s ? 2 : 6);
        rect(g, (u.w - tw) / 2, ty, tw, 15, 6, Theme.ACCENT);
        textCentered(g, q, u.w / 2, ty + 4, 0xFFFFFFFF, false, tw);
    }

    private Drop shift(Drop d, Drop q) {
        float x = q.x + (q.tw + d.tw) / 2F + 5;
        if (x + d.tw / 2F > u.w - 3) x = q.x - (q.tw + d.tw) / 2F - 5;
        if (x - d.tw / 2F < 3) return null;
        d.x = x;
        return d;
    }

    // ------------------------------------------------------------------ блиц
    private void ask() {
        asked = any();
        shown = r.nextBoolean() ? asked : other(asked);
        if (Progress.on("voice")) Voice.play(asked.unit(), asked.en(), false);
    }

    private void judge(boolean yes) {
        if (over) return;
        boolean ok = yes == (shown == asked);
        hit(ok);
        Progress.answer(asked, ok);
        if (!ok) left = Math.max(0.01F, left - 4);
        ask();
    }

    private void blitz(GuiGraphics g, int top) {
        boolean s = u.small;
        left -= u.dt;
        if (left <= 0) {
            done();
            return;
        }
        int cw = s ? 108 : 230, ch = s ? 62 : 96, x = (u.w - cw) / 2, y = top + (s ? 8 : 22), c = u.t - flash < 0.25F ? flashOk ? Theme.OK : Theme.BAD : Theme.CONTROL2;
        rect(g, x, y, cw, ch, 8, c);
        rect(g, x + 1, y + 1, cw - 2, ch - 2, 7, Theme.CARD);
        int ty = u.title(g, asked.en(), u.w / 2, y + (s ? 12 : 22), cw - 12, Theme.TEXT, true);
        u.paraC(g, shown.ru(), u.w / 2, ty + (s ? 1 : 6), cw - 12, Theme.ACCENT, false);
        int by = y + ch + (s ? 7 : 16), bw = (cw - 8) / 2, bh = s ? 22 : 30;
        u.button(g, x, by, bw, bh, "Нет", Theme.BAD, true, () -> judge(false));
        u.button(g, x + bw + 8, by, bw, bh, "Верно", Theme.OK, true, () -> judge(true));
        if (combo > 2) textCentered(g, combo + " подряд!", u.w / 2, by + bh + 4, Ui.WARM, true, u.w);
        else if (!s) textCentered(g, "стрелки влево и вправо тоже работают", u.w / 2, by + bh + 7, Theme.TEXT3, false, u.w);
    }

    // ------------------------------------------------------------------ пары
    private void deal() {
        int n = u.small ? 4 : 5;
        List<Course.Word> l = new ArrayList<>();
        for (int i = 0; i < 400 && l.size() < n; i++) {
            Course.Word w = any();
            boolean ok = width(w.en(), false) < (u.small ? 50 : 120) && width(w.ru(), false) < (u.small ? 96 : 130);
            for (Course.Word q : l) ok &= Maker.differ(q, w);
            if (ok) l.add(w);
        }
        pairs = l.toArray(new Course.Word[0]);
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < pairs.length; i++) o.add(i);
        java.util.Collections.shuffle(o, r);
        order = o.stream().mapToInt(Integer::intValue).toArray();
        matched = new boolean[pairs.length];
        selL = selR = badL = badR = -1;
    }

    private void table(GuiGraphics g, int top) {
        boolean s = u.small;
        left -= u.dt;
        if (left <= 0) {
            done();
            return;
        }
        int gap = s ? 4 : 24, cw = s ? 116 : 320, tw = (cw - gap) / 2, th = s ? 26 : 32, step = th + (s ? 3 : 7), x = (u.w - cw) / 2, y = top + (s ? 5 : 18);
        for (int i = 0; i < pairs.length; i++) {
            int k = i, ri = order[i], py = y + i * step;
            boolean bad = u.t - flash < 0.4F && !flashOk;
            cell(g, pairs[i].en(), x, py, tw, th, matched[i], i == selL ? Theme.ACCENT : bad && i == badL ? Theme.BAD : 0, () -> pick(k, true));
            cell(g, pairs[ri].ru(), x + tw + gap, py, tw, th, matched[ri], i == selR ? Theme.ACCENT : bad && i == badR ? Theme.BAD : 0, () -> pick(k, false));
        }
    }

    private void cell(GuiGraphics g, String t, int x, int y, int w, int h, boolean off, int mark, Runnable run) {
        if (off) {
            rect(g, x, y, w, h, 5, Theme.BG2);
            return;
        }
        u.option(g, x, y, w, h, mark);
        List<String> l = Ui.wrap(t, w - 8, false);
        int n = Math.min(2, l.size()), ty = y + (h - n * 9) / 2 + 1;
        for (int i = 0; i < n; i++) textCentered(g, l.get(i), x + w / 2, ty + i * 9, Theme.TEXT, false, w - 4);
        u.hit(x, y, w, h, run);
    }

    private void pick(int i, boolean en) {
        if (en) {
            selL = selL == i ? -1 : i;
            if (selL >= 0 && Progress.on("voice")) Voice.play(pairs[i].unit(), pairs[i].en(), false);
        } else selR = selR == i ? -1 : i;
        if (selL < 0 || selR < 0) return;
        boolean ok = order[selR] == selL;
        Progress.answer(pairs[selL], ok);
        if (ok) matched[selL] = true;
        badL = selL;
        badR = selR;
        selL = selR = -1;
        hit(ok);
        boolean all = true;
        for (boolean b : matched) all &= b;
        if (all) {
            left = Math.min(60, left + 5);
            deal();
        }
    }

    // ------------------------------------------------------------------ рыбка на крючке
    private void hook() {
        goal = any();
        hidden = goal.en();
        used = 0;
        misses = 0;
        goalAt = Ui.now();
    }

    private boolean guessed() {
        for (char c : hidden.toCharArray()) if ((used >> (c - 'a') & 1) == 0) return false;
        return true;
    }

    private void letter(int i) {
        if (over || (used >> i & 1) != 0 || misses >= 6 || guessed()) return;
        used |= 1L << i;
        if (hidden.indexOf('a' + i) >= 0) {
            Snd.note(3);
            if (guessed()) {
                hit(true);
                score++;                                                    // целое слово — два очка
                Progress.answer(goal, true);
                if (Progress.on("voice")) Voice.play(goal.unit(), goal.en(), false);
                goalAt = Ui.now();
            }
        } else {
            misses++;
            Snd.wrong();
            if (misses >= 6) {
                Progress.answer(goal, false);
                goalAt = Ui.now();
            }
        }
    }

    private void fishing(GuiGraphics g, int top) {
        boolean s = u.small, win = guessed(), lost = misses >= 6;
        if (win && u.t - goalAt > 1.4F) hook();
        if (lost && u.t - goalAt > 2.2F) {
            done();
            return;
        }
        // вода: чем больше ошибок, тем выше рыбка к крючку
        int wx = s ? 6 : 18, wy = top + (s ? 0 : 10), ww = s ? 34 : 104, wh = s ? 64 : u.h - wy - 16;
        rect(g, wx, wy, ww, wh, 6, Theme.dark ? 0xFF1F3F66 : 0xFFBFE4FF);
        int sea = wy + wh / 5;
        for (int i = 0; i < ww; i += 6) fill(g, wx + i, sea + (int) Math.round(Math.sin(u.t * 2 + i) * 1.2), Math.min(6, ww - i), 1, 0xA0FFFFFF);
        int hookY = sea + (s ? 6 : 14), low = wy + wh - (s ? 14 : 22), fy = lost ? hookY - 2 : win ? low : low - (low - hookY - 8) * misses / 6;
        int fx = wx + ww / 2 + Math.round((float) Math.sin(u.t * (win ? 9 : 1.6F)) * (lost ? 0 : ww / 5F));
        fill(g, wx + ww / 2, wy, 1, hookY - wy, Theme.dark ? 0xFFD8E4F4 : 0xFF5A6A84);
        fill(g, wx + ww / 2 - 2, hookY, 3, 1, 0xFF5A6A84);
        fill(g, wx + ww / 2 - 3, hookY - 3, 1, 3, 0xFF5A6A84);
        Ui.pic(g, EnglishArt.FISH, fx - EnglishArt.FISH.w() / 2, fy);
        int x = s ? 46 : 140, cw = u.w - x - (s ? 4 : 18), y = top + (s ? 0 : 12);
        if (!s) {
            text(g, "Осталось промахов: " + (6 - misses), x, y, Theme.TEXT2);
            y += 15;
        }
        y = s ? u.para(g, goal.ru(), x, y, cw, Theme.TEXT, true) : u.title(g, goal.ru(), x, y, cw, Theme.TEXT, false);
        if (s) text(g, "ещё " + (6 - misses), x, y + 1, Theme.TEXT3);
        // слово
        int n = hidden.length(), z = s ? Math.min(11, 114 / n) : Math.min(24, cw / n), hx = s ? 5 + (114 - n * z) / 2 : x, hy = s ? top + 68 : y + 8;
        for (int i = 0; i < n; i++) {
            char c = hidden.charAt(i);
            boolean on = (used >> (c - 'a') & 1) != 0;
            fill(g, hx + i * z + 1, hy + (s ? 9 : 14), z - 2, 1, win ? Theme.OK : Theme.TEXT3);
            if (on || lost) textCentered(g, String.valueOf(c), hx + i * z + z / 2 + 1, hy + (s ? 0 : 4), win ? Theme.OK : on ? Theme.TEXT : Theme.BAD, false, z + 3);
        }
        // клавиатура
        int per = s ? 9 : 9, k = s ? 12 : Math.min(24, cw / per - 3), step = s ? 13 : k + 3, kx = s ? 4 : x, ky = s ? hy + 13 : hy + 28;
        for (int i = 0; i < 26; i++) {
            int px = kx + i % per * step, py = ky + i / per * step, j = i;
            boolean was = (used >> i & 1) != 0, in = hidden.indexOf('a' + i) >= 0;
            if (was) rect(g, px, py, k, k, 3, in ? Theme.mix(Theme.OK, Theme.BG, 0.6F) : Theme.BG2);
            else {
                u.option(g, px, py, k, k, 0);
                u.hit(px, py, step, step, () -> letter(j));
            }
            textCentered(g, String.valueOf((char) ('a' + i)), px + k / 2 + 1, py + (k - 8) / 2, was ? Theme.TEXT3 : Theme.TEXT, false, k + 2);
        }
    }

    // ------------------------------------------------------------------ итог
    private void result(GuiGraphics g) {
        boolean s = u.small;
        int cx = u.w / 2, y = s ? 84 : 158;
        u.cat(g, s ? 2 : 0, record ? EnglishArt.YAY : EnglishArt.IDLE, u.t - endAt, cx, y);
        y = u.title(g, record ? "Рекорд: " + score + "!" : "Счёт: " + score, cx, y + (s ? 8 : 10), u.w - 10, Theme.TEXT, true);
        textCentered(g, record ? "+" + fish + " рыбок" : "Лучший: " + Progress.num("top." + IDS[id], 0) + "   +" + fish + " рыбок", cx, y, Theme.TEXT2, false, u.w - 6);
        if (u.t - endAt < 0.5F) return;
        int bw = s ? 54 : 98, by = s ? 137 : u.h - 30, bh = s ? 15 : 22;
        u.button(g, cx - bw - 2, by, bw, bh, "Выйти", Theme.CONTROL, true, () -> leave = true);
        u.button(g, cx + 2, by, bw, bh, "Ещё раз", Theme.ACCENT, true, () -> again = true);
    }

    boolean again;

    boolean key(int key) {
        if (over) {
            if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE) && u.t - endAt > 0.5F) again = true;
            return key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_SPACE;
        }
        if (id == 1 && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            judge(key == GLFW.GLFW_KEY_RIGHT);
            return true;
        }
        if (id == 3 && key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            letter(key - GLFW.GLFW_KEY_A);
            return true;
        }
        if (id == 0 && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {     // без отпускания клавиш: каждый нажим — шажок
if (!keys) keyX = catX;
            keys = true;
            keyX = Math.max(0.08F, Math.min(0.92F, keyX + (key == GLFW.GLFW_KEY_RIGHT ? 0.1F : -0.1F)));
            return true;
        }
        return false;
    }

    /** Для проверок: сыграть за игрока. */
    void auto(Random q) {
        if (over) return;
        switch (id) {
            case 0 -> {
                for (Drop d : drops) if (d.ok) u.mx = Math.round(d.x);
            }
            case 1 -> judge(q.nextInt(8) > 0 == (shown == asked));
            case 2 -> {
                int a = q.nextInt(pairs.length), b = q.nextInt(pairs.length);
                if (!matched[a] && !matched[order[b]]) {
                    pick(a, true);
                    pick(b, false);
                }
            }
            default -> letter(q.nextInt(26));
        }
    }
}
