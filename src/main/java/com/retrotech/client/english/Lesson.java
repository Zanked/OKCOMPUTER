package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.english.Task.Kind;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import org.lwjgl.glfw.GLFW;

/** Идущий урок: задания по очереди, проверка, сердечки в тестах, разбор ошибок и итог. */
final class Lesson {
    enum Mode { LESSON, REVIEW, EXAM, PROBE }

    /** Телефон: задание живёт между полоской сверху и кнопкой снизу. */
    static final int PH_TOP = 25, PH_END = 133;

    final Ui u;
    final Mode mode;
    final Course.Unit unit;
    final int part;
    private final Maker maker;
    private final List<Task> list;
    private int at, planned, solved;
    private Task task;
    /** 0 — думаем, 1 — верно, 2 — ошибка, 3 — верно, но с опечаткой. */
    private int state;
    private int pick = -1, scroll, scrollMax;
    private float scrollAt;
    private final List<Integer> placed = new ArrayList<>();
    private final StringBuilder input = new StringBuilder();
    private int left = -1, right = -1, wrongL = -1, wrongR = -1;
    private float wrongAt = -9, taskAt, stateAt = -9;
    private boolean[] matched = {};
    int hearts, mistakes, combo, maxCombo, rights;
    boolean finished, failed, quitAsk;
    private float doneAt;
    int gotXp, gotFish, stars;
    boolean grew;
    String gift = "";
    /** Входной тест: уровень, который проверяем, и ошибки на нём. */
    private int probeLevel, probeMiss, probeResult = -1;
    private String praise = "";
    private final float[][] confetti = new float[36][];
    private static final String[] PRAISE = {"Отлично!", "Верно!", "Супер!", "Так держать!", "Мур-р!", "Здорово!", "Точно!", "Красота!"},
            OOPS = {"Почти!", "Не совсем", "Бывает!", "Запомним это"};

    Lesson(Ui u, Mode mode, Course.Unit unit, int part, List<Task> list, Maker maker) {
        this.u = u;
        this.mode = mode;
        this.unit = unit;
        this.part = part;
        this.list = new ArrayList<>(list);
        this.maker = maker;
        planned = list.size();
        hearts = test() ? 4 : 0;
        probeLevel = mode == Mode.PROBE ? part : 0;
        show();
    }

    boolean test() {
        return mode == Mode.EXAM || mode == Mode.LESSON && part == Progress.LESSONS - 1;
    }

    /** Поместится ли сборка этой фразы на экране телефона. */
    static boolean phoneFits(String en, String ru) {
        return Ui.lines(ru, 112, false) <= 3 && Ui.lines(en, 108, false) <= 2;
    }

    // ------------------------------------------------------------------ ход урока
    private void show() {
        task = list.get(at);
        state = 0;
        pick = left = right = wrongL = wrongR = -1;
        scroll = scrollMax = 0;
        scrollAt = 0;
        placed.clear();
        input.setLength(0);
        matched = new boolean[task.pairs.length];
        taskAt = Ui.now();
        if (task.opts.length > 0 && u.small) shrink();
        String v = task.voice();
        if (v != null && Progress.on("voice")) Voice.play(task.word != null ? task.word.unit() : task.unit, v, false);
    }

    /** Длинные варианты на телефоне: лишние обманки убираем, пока всё не поместится. */
    private void shrink() {
        if (task.kind == Kind.GAP) return;
        String head = task.kind == Kind.PICK_RU ? task.word.en() : task.kind == Kind.PICK_EN ? task.word.ru() : task.kind == Kind.ASK ? task.ru : "";
        int room = PH_END - PH_TOP - 11 - (task.kind == Kind.HEAR ? 24 : Ui.lines(head, 98, true) * 9 + 5);
        while (task.opts.length > 2) {
            int n = 0;
            for (String s : task.opts) n += optionH(s) + 2;
            if (n - 2 <= room) return;
            int worst = -1;
            for (int i = 0; i < task.opts.length; i++) if (i != task.answer && (worst < 0 || task.opts[i].length() > task.opts[worst].length())) worst = i;
            List<String> l = new ArrayList<>(Arrays.asList(task.opts));
            l.remove(worst);
            if (worst < task.answer) task.answer--;
            task.opts = l.toArray(new String[0]);
        }
    }

    private static int optionH(String s) {
        return Ui.lines(s, 100, false) * 9 + 6;
    }

    private boolean ready() {
        return switch (task.kind) {
            case INTRO, RULE, LINE -> true;
            case PICK_RU, PICK_EN, PICTURE, HEAR, GAP, ASK -> pick >= 0;
            case TYPE -> !input.toString().isBlank();
            case SPELL -> placed.size() == task.target.length;
            case BUILD, HEAR_BUILD, BUILD_RU -> !placed.isEmpty();
            case PAIRS -> false;
        };
    }

    private void check(boolean dunno) {
        if (state != 0) return;
        int ok = 0;
        if (!dunno) ok = switch (task.kind) {
            case PICK_RU, PICK_EN, PICTURE, HEAR, GAP, ASK -> pick == task.answer ? 2 : 0;
            case TYPE -> Task.typed(input.toString(), task.word.en());
            case SPELL -> spelled().equals(String.join("", task.target)) ? 2 : 0;
            case BUILD, HEAR_BUILD, BUILD_RU -> Task.same(built(), task.target) ? 2 : 0;
            default -> 2;
        };
        grade(ok);
    }

    private void grade(int ok) {
        state = ok == 2 ? 1 : ok == 1 ? 3 : 2;
        stateAt = Ui.now();
        if (task.word != null && !(task.again && ok > 0)) Progress.answer(task.word, ok > 0);
        if (ok > 0) {
            solved++;
            rights++;
            combo++;
            maxCombo = Math.max(maxCombo, combo);
            praise = combo > 0 && combo % 5 == 0 ? combo + " подряд!" : PRAISE[(int) (Ui.now() * 97) % PRAISE.length];
            if (combo % 5 == 0) burst();
            Snd.right(combo);
            String v = task.after();
            if (v != null && Progress.on("voice")) Voice.play(task.word != null ? task.word.unit() : task.unit, v, false);
        } else {
            mistakes++;
            combo = 0;
            praise = OOPS[(int) (Ui.now() * 97) % OOPS.length];
            Snd.wrong();
            if (hearts > 0) hearts--;
            if (mode == Mode.PROBE) probeMiss++;
            else {                                                         // ошибка вернётся в конце урока, уже перемешанная
                Task again = task;
                again.again = true;
                list.add(again);
            }
        }
    }

    private void next() {
        if (state == 0) {                                                  // карточки слов, правил и реплики
            solved++;
        } else if (test() && hearts == 0) {
            failed = finished = true;
            doneAt = Ui.now();
            Snd.lose();
            return;
        }
        at++;
        if (mode == Mode.PROBE && at == list.size()) {
            if (probeMiss <= 1 && probeLevel < 5) {
                probeLevel++;
                probeMiss = 0;
                list.addAll(maker.probe(Course.get().levels.get(probeLevel)));
            } else {
                probeResult = probeMiss <= 1 ? 5 : probeLevel;
                Progress.put("open", probeResult);
                Progress.put("unit", "");
            }
        }
        if (at < list.size()) show();
        else finish();
    }

    private void finish() {
        finished = true;
        doneAt = Ui.now();
        stars = mistakes == 0 ? 3 : mistakes <= 2 ? 2 : 1;
        gotXp = switch (mode) {
            case LESSON -> test() ? 30 : 10 + stars * 3;
            case REVIEW -> 10 + Math.min(10, rights / 2);
            case EXAM -> 60;
            case PROBE -> 10;
        } + (maxCombo >= 10 ? 5 : 0);
        gotFish = switch (mode) {
            case LESSON -> test() ? 30 : 5 + stars * 5;
            case REVIEW -> 10;
            case EXAM -> 100;
            case PROBE -> 10;
        };
        if (mode == Mode.LESSON) {
            boolean first = part == Progress.LESSONS - 1 && !Progress.finished(unit);
            Progress.pass(unit, part, stars);
            if (first && Progress.gain(unit.look)) gift = unit.look;
        }
        if (mode == Mode.EXAM) {
            Progress.put("exam." + unit.level.index, 1);
            Progress.openLevel(unit.level.index + 1);
        }
        grew = Progress.earn(gotXp, gotFish);
        Awards.check();
        burst();
        Snd.win();
    }

    private void burst() {
        java.util.Random r = new java.util.Random();
        int[] c = {0xFFFF5F7A, 0xFFFFC93C, 0xFF5CC45A, 0xFF4A9CF0, 0xFF9F6CF0};
        for (int i = 0; i < confetti.length; i++) confetti[i] = new float[] {r.nextFloat(), r.nextFloat() * 0.3F - 0.35F, r.nextFloat() - 0.5F, 0.5F + r.nextFloat() * 0.5F, c[r.nextInt(5)], Ui.now()};
    }

    private void drawConfetti(GuiGraphics g) {
        for (float[] c : confetti) {
            if (c == null) continue;
            float q = u.t - c[5];
            if (q > 2.4F) continue;
            int x = Math.round((c[0] + c[2] * 0.12F * q) * u.w + (float) Math.sin(q * 6 + c[0] * 9) * 4), y = Math.round((c[1] + c[3] * q * 0.75F) * u.h);
            if (x > 2 && x < u.w - 4 && y > 0 && y < u.h - 4) fill(g, x, y, (int) (q * 8 + c[0] * 9) % 2 == 0 ? 3 : 2, 3, (int) c[4]);
        }
    }

    private List<String> built() {
        List<String> l = new ArrayList<>();
        for (int i : placed) l.add(task.tiles[i]);
        return l;
    }

    private String spelled() {
        return String.join("", built());
    }

    // ------------------------------------------------------------------ рисуем
    void render(GuiGraphics g) {
        fill(g, 0, 0, u.w, u.h, Theme.BG);
        if (finished) {
            result(g);
            drawConfetti(g);
            return;
        }
        head(g);
        int x, cw, top, end;
        if (u.small) {
            x = 6;
            cw = 112;
            top = PH_TOP;
            end = PH_END;
        } else {
            x = 152;
            cw = u.w - x - 18;
            top = 33;
            end = u.h - 44;
            cat(g);
        }
        int in = Math.round(10 * (1 - Anim.easeOut(Math.min(1, (u.t - taskAt) / 0.2F))));
        body(g, x + in, top, cw, end);
        foot(g);
        drawConfetti(g);
        if (quitAsk) quit(g);
    }

    private void head(GuiGraphics g) {
        float k = planned == 0 ? 0 : Math.min(1, solved / (float) (mode == Mode.PROBE ? list.size() : planned));
        k = Anim.value(Anim.key(1, u.small ? 2 : 1, 903), k, 8);
        if (u.small) {
            Glyphs.draw(g, Glyphs.CROSS, 6, 16, Theme.TEXT2);
            u.hit(0, 12, 16, 13, this::askQuit);
            u.bar(g, 16, 17, 84, 4, k, Theme.ACCENT);
            if (test()) hearts(g, 104, 15);
            else if (combo > 1) textRight(g, "x" + combo, 119, 15, Ui.WARM, false, 20);
            return;
        }
        fill(g, 0, 0, u.w, 24, Theme.BG2);
        fill(g, 0, 24, u.w, 1, Theme.SEP);
        Glyphs.draw(g, Glyphs.CROSS, 58, 10, Theme.TEXT2);
        u.hit(50, 3, 20, 19, this::askQuit);
        u.bar(g, 76, 10, u.w - 160, 4, k, Theme.ACCENT);
        if (test()) hearts(g, u.w - 68, 9);
        else if (combo > 1) text(g, "x" + combo, u.w - 72, 9, Ui.WARM, true, 60);
    }

    private void hearts(GuiGraphics g, int x, int y) {
        if (u.small) {
            Glyphs.draw(g, Glyphs.HEART, x, y, Theme.BAD);
            text(g, String.valueOf(hearts), x + 9, y - 1, Theme.TEXT);
            return;
        }
        for (int i = 0; i < 4; i++) Glyphs.draw(g, Glyphs.HEART, x + i * 11, y, i < hearts ? Theme.BAD : Theme.CONTROL2);
    }

    private void cat(GuiGraphics g) {
        float s = u.t - stateAt, q = u.t - taskAt;
        int act = state == 1 || state == 3 ? s < 2.5F ? EnglishArt.YAY : EnglishArt.IDLE : state == 2 ? EnglishArt.SAD : switch (task.kind) {
            case HEAR, HEAR_BUILD -> EnglishArt.LISTEN;
            case RULE -> EnglishArt.TALK;
            case INTRO, LINE -> q < 2.6F ? EnglishArt.TALK : EnglishArt.IDLE;
            case TYPE, SPELL, GAP, ASK -> EnglishArt.THINK;
            default -> at == 0 && q < 2 ? EnglishArt.WAVE : EnglishArt.IDLE;
        };
        u.cat(g, 0, act, state == 0 ? q : s, 76, u.h - 62);
    }

    private static final String[] ASKS = {"Новое слово", "Правило", "Выбери перевод", "Как это по-английски?", "Выбери картинку", "Что ты слышишь?", "Напечатай по-английски", "Собери слово", "Найди пары", "Собери фразу", "Собери, что слышишь", "Переведи на русский",
            "Вставь слово", "История", "Вопрос по истории"};

    /** Докуда по высоте дойдут плитки сборки на телефоне. */
    static int phoneBuild(Task q) {
        int y = PH_TOP + (q.kind == Kind.HEAR_BUILD ? 22 : q.kind == Kind.BUILD_RU ? Ui.lines(q.en, 94, false) * 10 + 2 : Ui.lines(q.ru, 112, false) * 9 + 3);
        y += Math.max(1, Ui.lines(String.join(" ", q.target), 108, false)) * 10 + 9;
        int px = 0;
        for (String s : q.tiles) {
            int tw = width(s, false) + 8;
            if (px > 0 && px + tw > 112) {
                px = 0;
                y += 15;
            }
            px += tw + 2;
        }
        return y + 13;
    }

    /** То же для пропуска: фраза с окошком и варианты. */
    static int phoneGap(Task q) {
        int blank = 0, px = 0, y = PH_TOP + 11;
        for (String o : q.opts) blank = Math.max(blank, width(o, false) + 8);
        if (blank > 104) return 999;
        String rest = q.after, stuck = rest.isEmpty() || rest.charAt(0) == ' ' ? "" : rest.split(" ")[0];
        List<Integer> ws = new ArrayList<>();
        for (String w : q.before.trim().split(" ")) if (!w.isEmpty()) ws.add(width(w, false));
        ws.add(blank + 1 + width(stuck, false));
        for (String w : rest.substring(stuck.length()).trim().split(" ")) if (!w.isEmpty()) ws.add(width(w, false));
        for (int s : ws) {
            if (px > 0 && px + s > 112) {
                px = 0;
                y += 13;
            }
            px += s + 4;
        }
        y += 15;
        px = 0;
        for (String o : q.opts) {
            int tw = width(o, false) + 12;
            if (px > 0 && px + tw > 112) {
                px = 0;
                y += 18;
            }
            px += tw + 4;
        }
        return y + 15;
    }

    /** Для проверок: анимации закончились. */
    void settle() {
        taskAt = stateAt = doneAt = -9;
    }

    private void body(GuiGraphics g, int x, int y, int cw, int end) {
        Task q = task;
        boolean s = u.small;
        String kick = q.kind == Kind.LINE ? unit.storyName : q.kind == Kind.RULE ? unit.ruleName : ASKS[q.kind.ordinal()];
        if (q.kind == Kind.RULE) y = u.title(g, kick, x, y, cw, Theme.TEXT, false);
        else if (!s || q.kind != Kind.BUILD && q.kind != Kind.HEAR_BUILD && q.kind != Kind.BUILD_RU && q.kind != Kind.PICTURE && q.kind != Kind.PAIRS && q.kind != Kind.LINE) {
if (s && q.kind == Kind.PICK_EN) kick = "По-английски:";
            text(g, q.again ? s ? "Ещё разок!" : "Ещё разок: " + Character.toLowerCase(kick.charAt(0)) + kick.substring(1) : kick, x, y, Theme.TEXT2, false, cw + 8);
            y += s ? 11 : 15;
        }
        switch (q.kind) {
            case INTRO -> intro(g, x, y, cw, end);
            case RULE -> rule(g, x, y, cw, end);
            case PICK_RU, PICK_EN, HEAR, ASK -> choose(g, x, y, cw, end);
            case PICTURE -> pictures(g, x, y, cw, end);
            case TYPE -> type(g, x, y, cw);
            case SPELL -> spell(g, x, y, cw);
            case PAIRS -> pairs(g, x, y, cw, end);
            case BUILD, HEAR_BUILD, BUILD_RU -> build(g, x, y, cw, end);
            case GAP -> gap(g, x, y, cw, end);
            case LINE -> story(g, x, y, cw, end);
        }
    }

    private void say(boolean slow) {
        String v = task.voice() != null ? task.voice() : task.after();
        if (v != null) Voice.play(task.word != null ? task.word.unit() : task.unit, v, slow);
    }

    private void intro(GuiGraphics g, int x, int y, int cw, int end) {
        Course.Word w = task.word;
        boolean s = u.small, pic = Pics.has(w);
        int cx = x + cw / 2, ph = pic ? s ? 36 : 46 : 0, th = Ui.titleH(w.en(), cw - 12), rl = Ui.lines(w.ru(), cw - 14, false);
        boolean ex = !task.en.isEmpty();
        int eh = ex ? Ui.lines(task.en, cw - 16, false) * 10 + Ui.lines(task.ru, cw - 16, false) * 9 + 2 : 0;
        int need = 8 + ph + th + 11 + rl * 9 + 20 + (ex ? eh + 5 : 0) + 4;
        if (ex && need > end - y) {                                        // на телефоне пример покажем, только если есть место
            ex = false;
            need -= eh + 5;
        }
        if (pic && need > end - y) {
            pic = false;
            need -= ph;
        }
        int h = Math.min(end - y, need), cy = y + 6;
        rect(g, x, y, cw, h, 6, Theme.dark ? Theme.CARD : 0xFFF3F6FC);
        if (pic) {
            Pics.draw(g, w, cx, cy + ph / 2 - 1, s ? 32 : 40);
            cy += ph;
        }
        cy = u.title(g, w.en(), cx, cy + 1, cw - 12, Theme.TEXT, true) - 1;
        String say = "[" + w.say() + "]";
        if (width(say, false) <= cw - 6 && !w.say().isEmpty()) textCentered(g, say, cx, cy, Theme.TEXT2, false, cw);
        else cy -= 4;
        cy += 11;
        cy = u.paraC(g, w.ru(), cx, cy, cw - 14, Theme.ACCENT, false) + 2;
        u.speaker(g, cx - 18, cy, 15, Theme.ACCENT, () -> say(false));
        slow(g, cx + 3, cy, 15);
        cy += 18;
        if (ex) {
            fill(g, x + 10, cy, cw - 20, 1, Theme.SEP);
            cy = u.english(g, task.en, cx, cy + 5, cw - 16, Theme.TEXT, true);
            u.paraC(g, task.ru, cx, cy, cw - 16, Theme.TEXT2, false);
        }
    }

    private void slow(GuiGraphics g, int x, int y, int d) {
        Ui.pill(g, x, y, d, d, u.over(x, y, d, d) ? Theme.CONTROL2 : Theme.CONTROL);
        Glyphs.draw(g, Glyphs.SLOW, x + (d - 9) / 2, y + (d - 6) / 2, Theme.TEXT2);
        u.hit(x, y, d, d, () -> say(true));
        if (!u.small && u.over(x, y, d, d)) u.tooltip("Помедленнее", x + d / 2, y);
    }

    private void rule(GuiGraphics g, int x, int y, int cw, int end) {
        scrollAt = u.glide(scrollAt, scroll);
        scrollMax = Pages.rule(u, g, unit, x, y, cw, end, scrollAt);
    }

    private void choose(GuiGraphics g, int x, int y, int cw, int end) {
        Task q = task;
        boolean s = u.small;
        if (q.kind == Kind.HEAR) {
            int d = s ? 20 : 30;
            Ui.pill(g, x, y, d, d, u.over(x, y, d, d) ? Theme.mix(Theme.ACCENT, 0xFFFFFFFF, 0.15F) : Theme.ACCENT);
            Glyphs.mid(g, Glyphs.SPEAKER, x + d / 2, y + d / 2, 0xFFFFFFFF, s ? 1 : 2);
            u.hit(x, y, d, d, () -> say(false));
            slow(g, x + d + 6, y + (d - 15) / 2, 15);
            y += d + (s ? 4 : 8);
        } else {
            String head = q.kind == Kind.PICK_RU ? q.word.en() : q.kind == Kind.PICK_EN ? q.word.ru() : q.ru;
            if (q.kind == Kind.PICK_RU) u.speaker(g, x + cw - 14, y - 2, 14, Theme.ACCENT, () -> say(false));
            if (s || q.kind == Kind.ASK) y = u.para(g, head, x, y, s ? 98 : cw, Theme.TEXT, true) + 5;
            else y = u.title(g, head, x, y, cw - 18, Theme.TEXT, false) + 4;
        }
        for (int i = 0; i < q.opts.length; i++) {
            String o = q.opts[i];
            int tw = cw - (s ? 12 : 30), n = Ui.lines(o, s ? 100 : tw, false), oh = s ? optionH(o) : Math.max(23, n * 9 + 12);
            int k = i, m = mark(i);
            u.option(g, x, y, cw, oh, m);
            if (!s) text(g, String.valueOf(i + 1), x + 8, y + (oh - 8) / 2, m == 0 ? Theme.TEXT3 : m);
            int ty = y + (oh - n * 9) / 2 + 1;
            for (String l : Ui.wrap(o, s ? 100 : tw, false)) {
                text(g, l, x + (s ? 6 : 20), ty, m == 0 ? Theme.TEXT : Theme.mix(m, Theme.TEXT, 0.35F), false, tw + 6);
                ty += 9;
            }
            if (state == 0) u.hit(x, y, cw, oh, () -> choosePick(k));
            y += oh + (s ? 2 : 5);
        }
    }

    /** Цвет рамки варианта: выбран, верный, ошибочный. */
    private int mark(int i) {
        if (state == 0) return i == pick ? Theme.ACCENT : 0;
        if (i == task.answer) return Theme.OK;
        return i == pick ? Theme.BAD : 0;
    }

    private void choosePick(int i) {
        if (state != 0 || i >= Math.max(task.opts.length, task.kind == Kind.PICTURE ? 4 : 0)) return;
        pick = i;
        Snd.tap();
        if (!Progress.on("voice")) return;
        if (task.kind == Kind.PICK_EN) Voice.play(task.unit, task.opts[i], false);
    }

    private void pictures(GuiGraphics g, int x, int y, int cw, int end) {
        boolean s = u.small;
        String name = task.word.en();
        int nx = x + (s ? 18 : 22);
        u.speaker(g, x, y - 1, s ? 13 : 16, Theme.ACCENT, () -> say(false));
        text(g, name, nx, y + (s ? 2 : 4), Theme.TEXT, Ui.bold(name), cw - 24);
        y += s ? 16 : 24;
        int cols = s ? 2 : 4, gap = s ? 4 : 6, tw = (cw - gap * (cols - 1)) / cols, th = s ? 44 : 78;
        for (int i = 0; i < 4; i++) {
            int px = x + i % cols * (tw + gap), py = y + i / cols * (th + gap), k = i;
            u.option(g, px, py, tw, th, mark(i));
            Pics.draw(g, task.pairs[i], px + tw / 2, py + (s ? th / 2 : 33), s ? 32 : 40);
            if (!s) textCentered(g, String.valueOf(i + 1), px + tw / 2, py + th - 13, Theme.TEXT3, false, tw);
            if (state == 0) u.hit(px, py, tw, th, () -> choosePick(k));
        }
    }

    // ------------------------------------------------------------------ печатаем и собираем
    private void type(GuiGraphics g, int x, int y, int cw) {
        y = u.title(g, task.word.ru(), x, y, cw, Theme.TEXT, false) + 6;
        int c = state == 0 ? Theme.ACCENT : state == 2 ? Theme.BAD : Theme.OK;
        rect(g, x, y, cw, 26, 6, c);
        rect(g, x + 1, y + 1, cw - 2, 24, 5, Theme.CARD);
        String v = input.toString();
        int tw = text(g, v, x + 10, y + 9, Theme.TEXT, false, cw - 24);
        if (state == 0 && u.t % 1 < 0.55F) fill(g, x + 10 + tw + (tw > 0 ? 1 : 0), y + 7, 1, 11, Theme.ACCENT);
        if (v.isEmpty()) text(g, "печатай на клавиатуре", x + 14, y + 9, Theme.TEXT3, false, cw - 24);
        y += 34;
        // подсказка: первая буква и сколько букв всего
        String en = task.word.en();
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < en.length(); i++) b.append(i == 0 ? en.charAt(i) : Character.isLetter(en.charAt(i)) ? '_' : en.charAt(i)).append(' ');
        text(g, "Подсказка:", x, y, Theme.TEXT3);
        text(g, b.toString().trim(), x + 62, y, Theme.TEXT2, false, cw - 60);
    }

    private void spell(GuiGraphics g, int x, int y, int cw) {
        boolean s = u.small;
        y = s ? u.para(g, task.word.ru(), x, y, cw, Theme.TEXT, true) + 4 : u.title(g, task.word.ru(), x, y, cw, Theme.TEXT, false) + 6;
        int n = task.target.length, z = s ? Math.min(14, (cw + 2) / n - 2) : 20, sx = s ? x + (cw - n * (z + 2) + 2) / 2 : x;
        for (int i = 0; i < n; i++) {
            int px = sx + i * (z + 2);
            boolean on = i < placed.size();
            int c = state == 0 ? on ? Theme.ACCENT : Theme.CONTROL2 : state == 2 ? Theme.BAD : Theme.OK;
            fill(g, px, y + z + 1, z, 2, c);
            if (on) {
                textCentered(g, task.tiles[placed.get(i)], px + z / 2 + 1, y + (z - 6) / 2, Theme.TEXT, false, z + 4);
                int k = i;
                if (state == 0) u.hit(px, y, z, z + 4, () -> take(k));
            }
        }
        y += z + (s ? 10 : 16);
        int k = s ? 17 : 22, per = Math.min(n, (cw + 3) / (k + 3)), rows = (n + per - 1) / per;
        for (int i = 0; i < n; i++) {
            int row = i / per, in = row == rows - 1 ? n - row * per : per, px = (s ? x + (cw - in * (k + 3) + 3) / 2 : x) + i % per * (k + 3), py = y + row * (k + 3), j = i;
            if (placed.contains(i)) {
                rect(g, px, py, k, k, 4, Theme.BG2);
                continue;
            }
            u.option(g, px, py, k, k, 0);
            textCentered(g, task.tiles[i], px + k / 2 + 1, py + (k - 8) / 2, Theme.TEXT, false, k);
            if (state == 0) u.hit(px, py, k, k, () -> place(j));
        }
    }

    private void place(int i) {
        if (state != 0 || placed.contains(i)) return;
        placed.add(i);
        Snd.tap();
        if (Progress.on("voice") && (task.kind == Kind.BUILD || task.kind == Kind.HEAR_BUILD)) {
            Course.Word w = Ui.lookup(task.tiles[i]);
            if (w != null && w.en().equalsIgnoreCase(task.tiles[i])) Voice.play(w.unit(), w.en(), false);
        }
    }

    private void take(int at) {
        if (state != 0 || at >= placed.size()) return;
        placed.remove(at);
        Snd.tap();
    }

    private void build(GuiGraphics g, int x, int y, int cw, int end) {
        Task q = task;
        boolean s = u.small, hear = q.kind == Kind.HEAR_BUILD;
        if (hear) {
            int d = s ? 18 : 26;
            Ui.pill(g, x, y, d, d, Theme.ACCENT);
            Glyphs.mid(g, Glyphs.SPEAKER, x + d / 2, y + d / 2, 0xFFFFFFFF, s ? 1 : 2);
            u.hit(x, y, d, d, () -> say(false));
            slow(g, x + d + 5, y + (d - 15) / 2, 15);
            y += d + (s ? 4 : 8);
        } else if (q.kind == Kind.BUILD_RU) {
            u.speaker(g, x + cw - 14, y - 2, 14, Theme.ACCENT, () -> say(false));
            y = u.english(g, q.en, x, y, cw - 18, Theme.TEXT, false) + (s ? 2 : 6);
        } else y = u.para(g, q.ru, x, y, cw, Theme.TEXT, !s && Ui.lines(q.ru, cw, true) < 3) + (s ? 3 : 7);
        int c = state == 0 ? Theme.CONTROL2 : state == 2 ? Theme.BAD : Theme.OK;
        if (s) {                                                            // телефон: собранное — просто текстом, касание убирает последнее слово
            int rows = Math.max(1, Ui.lines(String.join(" ", q.target), 108, false));
            rect(g, x, y, cw, rows * 10 + 5, 4, Theme.CARD);
            fill(g, x + 3, y + rows * 10 + 4, cw - 6, 1, c);
            String got = String.join(" ", built());
            List<String> l = Ui.wrap(got, 106, false);
            for (int i = 0; i < Math.min(l.size(), rows); i++) text(g, l.get(l.size() - Math.min(l.size(), rows) + i), x + 3, y + 3 + i * 10, Theme.TEXT, false, 110);
            if (state == 0 && !placed.isEmpty()) u.hit(x, y, cw, rows * 10 + 5, () -> take(placed.size() - 1));
            y += rows * 10 + 9;
        } else {
            int rows = flow(sizes(q.target), cw);
            int px = x, row = 0;
            for (int i = 0; i < placed.size(); i++) {
                String w = q.tiles[placed.get(i)];
                int tw = width(w, false) + 14;
                if (px > x && px + tw > x + cw) {
                    px = x;
                    row++;
                }
                if (row > rows) break;
                int k = i;
                tile(g, w, px, y + row * 22, tw, 19, state == 0 ? 0 : c);
                if (state == 0) u.hit(px, y + row * 22, tw, 19, () -> take(k));
                px += tw + 4;
            }
            for (int i = 0; i <= Math.max(rows, row); i++) fill(g, x, y + i * 22 + 20, cw, 1, i > rows ? Theme.SEP : c == Theme.CONTROL2 ? Theme.SEP : c);
            y += (Math.max(rows, row) + 1) * 22 + 5;
        }
        int px = x, th = s ? 13 : 19, step = th + 2 + (s ? 0 : 1);
        for (int i = 0; i < q.tiles.length; i++) {
            int tw = width(q.tiles[i], false) + (s ? 8 : 14), k = i;
            if (px > x && px + tw > x + cw) {
                px = x;
                y += step;
            }
            if (placed.contains(i)) rect(g, px, y, tw, th, 4, Theme.BG2);
            else {
                tile(g, q.tiles[i], px, y, tw, th, 0);
                if (state == 0) u.hit(px, y, tw + 1, th + 1, () -> place(k));
            }
            px += tw + (s ? 2 : 4);
        }
        low = y + th;
    }

    /** Нижний край плиток — для проверок. */
    int low;

    private static int[] sizes(String[] w) {
        int[] r = new int[w.length];
        for (int i = 0; i < w.length; i++) r[i] = width(w[i], false) + 14;
        return r;
    }

    private static int flow(int[] ws, int cw) {
        int px = 0, rows = 0;
        for (int s : ws) {
            if (px > 0 && px + s > cw) {
                px = 0;
                rows++;
            }
            px += s + 4;
        }
        return rows;
    }

    private void tile(GuiGraphics g, String s, int x, int y, int tw, int th, int mark) {
        u.option(g, x, y, tw, th, mark);
        textCentered(g, s, x + tw / 2, y + (th - 8) / 2, mark == 0 ? Theme.TEXT : Theme.mix(mark, Theme.TEXT, 0.35F), false, tw);
    }

    private void gap(GuiGraphics g, int x, int y, int cw, int end) {
        Task q = task;
        boolean s = u.small;
        String fill = pick < 0 ? "" : q.opts[pick];
        if (state != 0) fill = q.opts[q.answer];
        int blank = 0;
        for (String o : q.opts) blank = Math.max(blank, width(o, false));
        blank += 8;
        // текст с окошком внутри: слова до, окошко, слова после (вместе с приклеенным к окошку знаком)
        int px = x, step = s ? 13 : 16, c = state == 0 ? Theme.ACCENT : state == 2 ? Theme.BAD : Theme.OK;
        for (String w : q.before.trim().split(" ")) {
            if (w.isEmpty()) continue;
            int tw = width(w, false);
            if (px > x && px + tw > x + cw) {
                px = x;
                y += step;
            }
            text(g, w, px, y + 2, Theme.TEXT);
            px += tw + 4;
        }
        String rest = q.after;
        int glue = 0;
        while (glue < rest.length() && rest.charAt(glue) != ' ') glue++;
        String stuck = rest.substring(0, glue);
        if (px > x && px + blank + width(stuck, false) > x + cw) {
            px = x;
            y += step;
        }
        rect(g, px, y - 2, blank, 13, 3, Theme.mix(c, Theme.BG, 0.85F));
        fill(g, px + 2, y + 11, blank - 4, 1, c);
        if (!fill.isEmpty()) textCentered(g, fill, px + blank / 2, y + 2, state == 2 ? Theme.OK : c, false, blank);
        px += blank + 1;
        if (!stuck.isEmpty()) {
            text(g, stuck, px, y + 2, Theme.TEXT);
            px += width(stuck, false);
        }
        px += 4;
        for (String w : rest.substring(glue).trim().split(" ")) {
            if (w.isEmpty()) continue;
            int tw = width(w, false);
            if (px > x && px + tw > x + cw) {
                px = x;
                y += step;
            }
            text(g, w, px, y + 2, Theme.TEXT);
            px += tw + 4;
        }
        y += s ? 15 : 20;
        // варианты плитками; сколько они займут — столько не отдаём переводу
        int th = s ? 15 : 20, rows = 1, qx = 0;
        for (String o : q.opts) {
            int tw = width(o, false) + (s ? 12 : 18);
            if (qx > 0 && qx + tw > cw) {
                rows++;
                qx = 0;
            }
            qx += tw + 4;
        }
        int trh = Ui.lines(q.ru, cw, false) * 9 + (s ? 3 : 8);
        if (y + trh + rows * (th + 3) <= end) y = u.para(g, q.ru, x, y, cw, Theme.TEXT2, false) + (s ? 3 : 8);
        qx = x;
        for (int i = 0; i < q.opts.length; i++) {
            int tw = width(q.opts[i], false) + (s ? 12 : 18), k = i;
            if (qx > x && qx + tw > x + cw) {
                qx = x;
                y += th + 3;
            }
            tile(g, q.opts[i], qx, y, tw, th, mark(i));
            if (state == 0) u.hit(qx, y, tw, th, () -> choosePick(k));
            qx += tw + 4;
        }
        low = y + th;
    }

    // ------------------------------------------------------------------ пары
    private void pairs(GuiGraphics g, int x, int y, int cw, int end) {
        Task q = task;
        boolean s = u.small;
        if (s) text(g, "Найди пары", x, y, Theme.TEXT2);
        if (s) y += 12;
        int n = q.pairs.length, gap = s ? 4 : 26, tw = (cw - gap) / 2, th = s ? 20 : 27, step = th + (s ? 3 : 6);
        for (int i = 0; i < n; i++) {
            int py = y + i * step, k = i, r = q.order[i];
            int a = matched[i] ? Theme.OK : i == left ? Theme.ACCENT : i == wrongL && u.t - wrongAt < 0.5F ? Theme.BAD : 0;
            int b = matched[r] ? Theme.OK : i == right ? Theme.ACCENT : i == wrongR && u.t - wrongAt < 0.5F ? Theme.BAD : 0;
            side(g, q.pairs[i].en(), x, py, tw, th, a, matched[i], () -> touch(k, true));
            side(g, q.pairs[r].ru(), x + tw + gap, py, tw, th, b, matched[r], () -> touch(k, false));
        }
        if (s) return;
        for (int i = 0; i < n; i++) {
            if (!matched[i]) continue;
            int to = 0;
            while (q.order[to] != i) to++;
            int ax = x + tw + 1, ay = y + i * step + th / 2, by = y + to * step + th / 2, px = ax, py = ay;
            for (int j = 0; j <= gap - 2; j++) {
                float f = j / (float) (gap - 2);
                int ny = Math.round(ay + (by - ay) * f * f * (3 - 2 * f));
                fill(g, ax + j, Math.min(py, ny), 1, Math.abs(ny - py) + 1, Theme.mix(Theme.OK, Theme.BG, 0.35F));
                py = ny;
            }
        }
    }

    private void side(GuiGraphics g, String t, int x, int y, int w, int h, int mark, boolean off, Runnable run) {
        u.option(g, x, y, w, h, mark);
        List<String> l = Ui.wrap(t, w - 8, false);
        int n = Math.min(2, l.size()), ty = y + (h - n * 9) / 2 + 1;
        for (int i = 0; i < n; i++) textCentered(g, l.get(i), x + w / 2, ty + i * 9, off ? Theme.TEXT3 : Theme.TEXT, false, w - 4);
        if (!off && state == 0) u.hit(x, y, w, h, run);
    }

    private void touch(int i, boolean en) {
        Snd.tap();
        if (en) {
            left = left == i ? -1 : i;
            if (left >= 0 && Progress.on("voice")) Voice.play(task.pairs[i].unit(), task.pairs[i].en(), false);
        } else right = right == i ? -1 : i;
        if (left < 0 || right < 0) return;
        if (task.order[right] == left) {
            matched[left] = true;
            Progress.answer(task.pairs[left], true);
            Snd.note(count());
            left = right = -1;
            if (count() == matched.length) grade(2);
        } else {
            Progress.answer(task.pairs[left], false);
            wrongL = left;
            wrongR = right;
            wrongAt = Ui.now();
            left = right = -1;
            Snd.wrong();
        }
    }

    private int count() {
        int n = 0;
        for (boolean b : matched) if (b) n++;
        return n;
    }

    // ------------------------------------------------------------------ история
    private void story(GuiGraphics g, int x, int y, int cw, int end) {
        Pages.talk(u, g, unit, task.lineNo, x, y, cw, end, u.t - taskAt);
    }

    // ------------------------------------------------------------------ низ: кнопка и разбор
    private String mainLabel() {
        return state != 0 || !task.graded() ? "Дальше" : "Проверить";
    }

    private void mainAction() {
        if (task.kind == Kind.RULE && scroll < scrollMax) {
            scroll = Math.min(scrollMax, scroll + 6);
            return;
        }
        if (state != 0 || !task.graded()) next();
        else if (ready()) check(false);
    }

    private void foot(GuiGraphics g) {
        boolean s = u.small;
        int c = state == 2 ? Theme.BAD : Theme.OK;
        String more = "";
        if (state == 2) more = task.right();
        else if (state == 3) more = "Опечатка: " + task.word.en();
        else if (state == 1) more = switch (task.kind) {
            case BUILD_RU, PICK_RU, ASK, PAIRS -> "";
            case BUILD -> task.en;
            case GAP, HEAR_BUILD -> task.ru;
            default -> task.word == null ? "" : task.word.en() + " — " + task.word.ru();
        };
        boolean on = state != 0 || !task.graded() || ready();
        int blue = state == 0 ? Theme.ACCENT : c;
        if (s) {
            if (state != 0) {
                int n = more.isEmpty() ? 0 : Ui.lines(more, 110, false), fh = (n == 0 ? 38 : 40) + n * 9, slide = Math.round(fh * (1 - Anim.easeOut(Math.min(1, (u.t - stateAt) / 0.18F))));
                int y = u.h - fh + slide;
                rect(g, 0, y, u.w, fh + 6, 5, Theme.mix(c, Theme.BG, Theme.dark ? 0.75F : 0.84F));
                u.hit(0, y, u.w, fh, () -> { });
                Glyphs.draw(g, state == 2 ? Glyphs.CROSS : Glyphs.TICK, 7, y + 6, c);
                text(g, praise, 18, y + 5, c, Ui.bold(praise), 100);
                u.para(g, more, 7, y + 16, 110, Theme.TEXT, false);
                if (slide > 2) return;
            } else fill(g, 0, 134, u.w, 26, Theme.BG);
            u.button(g, 6, 137, 112, 15, mainLabel(), blue, on, this::mainAction);
            return;
        }
        int fh = 38;
        if (state != 0) {
            int n = more.isEmpty() ? 0 : Ui.lines(more, u.w - 160, false);
            fh = Math.max(44, 26 + n * 9);
            int full = fh, slide = Math.round((fh - 38) * (1 - Anim.easeOut(Math.min(1, (u.t - stateAt) / 0.18F))));
            int y = u.h - full + slide;
            fill(g, 0, y, u.w, full, Theme.mix(c, Theme.BG, Theme.dark ? 0.75F : 0.86F));
            u.hit(0, y, u.w, full, () -> { });
            Ui.pill(g, 16, y + 10, 21, 21, c);
            Glyphs.mid(g, state == 2 ? Glyphs.CROSS : Glyphs.TICK, 16 + 10, y + 21, 0xFFFFFFFF, state == 2 ? 2 : 1);
            text(g, praise, 46, y + 9, c, Ui.bold(praise), u.w - 170);
            u.para(g, more, 46, y + 21, u.w - 160, Theme.TEXT, false);
        } else {
            fill(g, 0, u.h - 38, u.w, 1, Theme.SEP);
            if (task.graded() && task.kind != Kind.PAIRS) {
                boolean ov = u.over(14, u.h - 30, 64, 22);
                text(g, "Не знаю", 18, u.h - 23, ov ? Theme.TEXT : Theme.TEXT2);
                u.hit(14, u.h - 30, 64, 22, () -> check(true));
            } else if (task.kind == Kind.RULE && scrollMax > 0) text(g, "колёсико — листать", 18, u.h - 23, Theme.TEXT3);
        }
        if (task.kind == Kind.PAIRS && state == 0) return;
        u.button(g, u.w - 114, u.h - 30, 98, 22, mainLabel(), blue, on, this::mainAction);
    }

    private void askQuit() {
        Snd.click();
        if (at == 0 && state == 0) leave = true;
        else quitAsk = true;
    }

    boolean leave;

    private void quit(GuiGraphics g) {
        fill(g, 0, 0, u.w, u.h, 0x70000000);
        u.hit(0, 0, u.w, u.h, () -> quitAsk = false);
        int w = u.small ? 112 : 210, h = u.small ? 82 : 92, x = (u.w - w) / 2, y = (u.h - h) / 2;
        rect(g, x, y, w, h, 7, Theme.CARD);
        u.hit(x, y, w, h, () -> { });
        int ty = u.paraC(g, "Закончить урок?", x + w / 2, y + 10, w - 12, Theme.TEXT, true);
        u.paraC(g, "Этот урок придётся начать заново.", x + w / 2, ty + 2, w - 12, Theme.TEXT2, false);
        int bw = (w - 18) / 2, by = y + h - 24;
        u.button(g, x + 6, by, bw, 17, "Выйти", Theme.CONTROL, true, () -> leave = true);
        u.button(g, x + 12 + bw, by, bw, 17, u.small ? "Назад" : "Остаться", Theme.ACCENT, true, () -> quitAsk = false);
    }

    // ------------------------------------------------------------------ итог
    private void result(GuiGraphics g) {
        boolean s = u.small;
        float q = u.t - doneAt;
        int cx = u.w / 2;
        String head = failed ? "Сердечки кончились" : switch (mode) {
            case PROBE -> "Твой уровень: " + Course.get().levels.get(probeResult).id;
            case EXAM -> "Экзамен сдан!";
            case REVIEW -> "Слова освежили!";
            case LESSON -> test() ? "Тема пройдена!" : "Урок пройден!";
        };
        String sub = failed ? "Ничего страшного: повтори урок и попробуй снова." : switch (mode) {
            case PROBE -> "«" + Course.get().levels.get(probeResult).name + "». Всё, что раньше, тоже открыто.";
            case EXAM -> unit.level.index < 5 ? "Уровень " + unit.level.id + " твой. Дальше — " + Course.get().levels.get(unit.level.index + 1).id + "!" : "Ты прошёл весь путь. Мурр гордится тобой!";
            case REVIEW -> "Вспомнил " + rights + " из " + (rights + mistakes);
            case LESSON -> unit.name;
        };
        int y;
        if (s) {
            u.cat(g, 2, failed ? EnglishArt.SAD : EnglishArt.YAY, q, cx, 80);
            y = u.paraC(g, head, cx, 88, 114, Theme.TEXT, true);
            if (failed || mode != Mode.LESSON) y = u.paraC(g, sub, cx, y, 114, Theme.TEXT2, false);
        } else {
            u.cat(g, 0, failed ? EnglishArt.SAD : EnglishArt.YAY, q, 112, u.h - 66);
            cx = 212 + (u.w - 212) / 2;
            y = u.title(g, head, cx, 40, u.w - 222, Theme.TEXT, true);
            y = u.paraC(g, sub, cx, y + 2, u.w - 240, Theme.TEXT2, false) + 10;
        }
        if (!failed) {
            if (mode == Mode.LESSON && !s) {
                for (int i = 0; i < 3; i++) Glyphs.mid(g, Glyphs.STAR, cx - 30 + i * 30, y + 9, i < stars && q > 0.25F + i * 0.25F ? 0xFFFFC23A : Theme.CONTROL2, 3);
                y += 30;
            }
            String[][] c = {{"+" + gotXp, "опыта"}, {"+" + gotFish, "рыбок"}, {String.valueOf(Progress.streak()), days(Progress.streak())}};
            int n = 3, cw = s ? 36 : 62, gap = s ? 2 : 6, x = cx - (n * cw + (n - 1) * gap) / 2, ch = s ? 23 : 42;
            if (s) y = Math.max(y + 1, 109);
            for (int i = 0; i < n; i++) {
                int px = x + i * (cw + gap);
                rect(g, px, y, cw, ch, 5, Theme.dark ? Theme.CARD : Theme.BG2);
                int tx = px + cw / 2;
                if (!s) {
                    if (i == 0) Glyphs.draw(g, Glyphs.BOLT, px + 9, y + 9, Theme.ACCENT);
                    else {
                        var im = i == 1 ? EnglishArt.FISH : EnglishArt.YARN;
                        Ui.pic(g, im, px + (i == 1 ? 5 : 2), y + (i == 1 ? 7 : 2));
                    }
                    tx += 9;
                }
                textCentered(g, c[i][0], tx, y + (s ? 3 : 9), Theme.TEXT, !s, cw);
                textCentered(g, c[i][1], px + cw / 2, y + (s ? 13 : 28), Theme.TEXT2, false, cw + 2);
            }
            y += ch + 8;
            if (!s && !gift.isEmpty()) textCentered(g, "Новый наряд: " + Looks.name(gift), cx, y, Ui.WARM, true, u.w - 220);
            else if (!s && grew) textCentered(g, "Клубок катится!", cx, y, Ui.WARM, true, u.w - 220);
        }
        if (q < 0.4F) return;
        if (s) u.button(g, 6, 137, 112, 15, "Дальше", Theme.ACCENT, true, () -> leave = true);
        else {
            fill(g, 0, u.h - 38, u.w, 1, Theme.SEP);
            u.button(g, u.w - 114, u.h - 30, 98, 22, "Дальше", Theme.ACCENT, true, () -> leave = true);
        }
    }

    static String days(int n) {
        int a = n % 100, b = n % 10;
        return a > 10 && a < 20 ? "дней" : b == 1 ? "день" : b > 1 && b < 5 ? "дня" : "дней";
    }

    // ------------------------------------------------------------------ клавиатура
    boolean typing() {
        return !finished && task.kind == Kind.TYPE && state == 0;
    }

    boolean typed(char c) {
        if (!typing() || quitAsk) return false;
        if (c == ' ' && input.isEmpty() || Character.isISOControl(c) || input.length() > 26) return true;
        if (Character.isLetterOrDigit(c) || c == ' ' || c == '\'' || c == '-') input.append(c);
        return true;
    }

    boolean key(int key) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            if (finished) leave = u.t - doneAt > 0.4F;
            else if (quitAsk) quitAsk = false;
            else mainAction();
            return true;
        }
        if (finished || quitAsk) return false;
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (typing()) {
                if (!input.isEmpty()) input.setLength(input.length() - 1);
            } else if (!placed.isEmpty()) take(placed.size() - 1);
            return true;
        }
        if (typing()) return false;
        if (key == GLFW.GLFW_KEY_SPACE) {
            say(false);
            return true;
        }
        if (key >= GLFW.GLFW_KEY_1 && key <= GLFW.GLFW_KEY_9 && state == 0) {
            int i = key - GLFW.GLFW_KEY_1;
            if (task.kind == Kind.PICTURE && i < 4 || i < task.opts.length) choosePick(i);
            else if (i < task.tiles.length) place(i);
            return true;
        }
        if (task.kind == Kind.SPELL && key >= GLFW.GLFW_KEY_A && key <= GLFW.GLFW_KEY_Z) {
            String c = String.valueOf((char) ('a' + key - GLFW.GLFW_KEY_A));
            for (int i = 0; i < task.tiles.length; i++) if (task.tiles[i].equals(c) && !placed.contains(i)) {
                place(i);
                break;
            }
            return true;
        }
        return false;
    }

    void scroll(double d) {
        scroll = Math.max(0, Math.min(scrollMax, scroll - (int) Math.signum(d) * (u.small ? 2 : 3)));
    }

    // ------------------------------------------------------------------ для проверок
    Task task() {
        return task;
    }

    /** Ответить верно или нарочно ошибиться и пойти дальше. */
    void auto(boolean ok) {
        if (finished) return;
        Task q = task;
        if (state == 0 && q.graded()) {
            switch (q.kind) {
                case PICK_RU, PICK_EN, PICTURE, HEAR, GAP, ASK -> pick = ok ? q.answer : (q.answer + 1) % Math.max(q.opts.length, q.kind == Kind.PICTURE ? 4 : 0);
                case TYPE -> input.append(ok ? q.word.en() : "zzz");
                case SPELL, BUILD, HEAR_BUILD, BUILD_RU -> {
                    List<String> l = new ArrayList<>(Arrays.asList(q.tiles));
                    for (String w : q.target) {
                        int i = l.indexOf(w);
                        l.set(i, null);
                        placed.add(i);
                    }
                    if (!ok) java.util.Collections.reverse(placed);
                }
                case PAIRS -> Arrays.fill(matched, true);
                default -> { }
            }
            if (q.kind == Kind.PAIRS) grade(2);
            else check(false);
        } else next();
    }
}
