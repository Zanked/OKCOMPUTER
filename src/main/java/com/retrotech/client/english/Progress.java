package com.retrotech.client.english;

import com.retrotech.client.Profile;
import com.retrotech.client.SaveIo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Успехи в учёбе: пройденные уроки, сила слов, клубок (дни подряд), рыбки и наряды. Одни на компьютер и телефон и — в отличие
 * от игр — на все миры сразу: язык учат не в одном мире. Файл paranoid/english.txt, строки «ключ=значение».
 */
public final class Progress {
    static final int LESSONS = 6;
    /** Через сколько дней повторить слово, если оно вспомнилось: чем крепче, тем реже. */
    private static final int[] WAIT = {0, 1, 3, 7, 16, 40, 90};
    private static Map<String, String> data;
    private static boolean dirty;
    private static long dirtyAt;
    /** Сила слов по их номеру: ступень 0..6 (0 — ещё не учили) и день повтора. */
    private static byte[] box;
    private static int[] due;
    private static byte[][] stars;
    static int known, version;

    private static void load() {
        if (data != null) return;
        data = new TreeMap<>();
        try {
            for (String line : Files.readAllLines(Profile.shared("english.txt"), StandardCharsets.UTF_8)) {
                int i = line.indexOf('=');
                if (i > 0) data.put(line.substring(0, i), line.substring(i + 1));
            }
        } catch (Exception ignored) {
            // файла ещё нет — начинаем с нуля
        }
        Course c = Course.get();
        box = new byte[c.words.size()];
        due = new int[c.words.size()];
        stars = new byte[c.units.size()][LESSONS];
        known = 0;
        for (Course.Word w : c.words) {
            String s = data.get("w." + w.en());
            if (s == null) continue;
            try {
                int i = s.indexOf(',');
                box[w.id()] = (byte) Math.max(0, Math.min(6, Integer.parseInt(s.substring(0, i))));
                due[w.id()] = Integer.parseInt(s.substring(i + 1));
                if (box[w.id()] > 0) known++;
            } catch (RuntimeException ignored) {
                // испорченная строка — слово просто начнём заново
            }
        }
        for (Course.Unit u : c.units) {
            String s = data.getOrDefault("u." + u.id, "");
            for (int i = 0; i < LESSONS && i < s.length(); i++) stars[u.index][i] = (byte) Math.max(0, Math.min(3, s.charAt(i) - '0'));
        }
        version++;
    }

    static long num(String key, long def) {
        load();
        try {
            String s = data.get(key);
            return s == null ? def : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static String get(String key) {
        load();
        return data.getOrDefault(key, "");
    }

    static void put(String key, String v) {
        load();
        String was = v.isEmpty() ? data.remove(key) : data.put(key, v);
        if (v.equals(was == null ? "" : was)) return;
        if (!dirty) dirtyAt = System.nanoTime();
        dirty = true;
        version++;
    }

    static void put(String key, long v) {
        put(key, Long.toString(v));
    }

    static boolean on(String key) {
        return num(key, 1) != 0;
    }

    static void flip(String key) {
        put(key, on(key) ? 0 : 1);
    }

    static void tick() {
        if (dirty && System.nanoTime() - dirtyAt > 2_000_000_000L) flush();
    }

    public static void flush() {
        if (!dirty) return;
        dirty = false;
        StringBuilder b = new StringBuilder(data.size() * 20);
        for (Map.Entry<String, String> e : data.entrySet()) b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        SaveIo.write(Profile.shared("english.txt"), b.toString());
    }

    /** Для проверок: начать с чистого листа. */
    static void forget() {
        data = null;
        dirty = false;
    }

    // ------------------------------------------------------------------ день, клубок, рыбки
    static int today() {
        return (int) java.time.LocalDate.now().toEpochDay();
    }

    static int fish() {
        return (int) num("fish", 0);
    }

    static boolean spend(int n) {
        if (fish() < n) return false;
        put("fish", fish() - n);
        return true;
    }

    /** Дней подряд; клубок жив, если занимались сегодня или вчера (или выручила заморозка). */
    static int streak() {
        int gap = today() - (int) num("day", 0);
        if (gap <= 1) return (int) num("streak", 0);
        return gap - 1 <= num("ice", 0) ? (int) num("streak", 0) : 0;
    }

    static boolean studiedToday() {
        return num("day", 0) == today();
    }

    static int xp() {
        return (int) num("xp", 0);
    }

    static int xpOn(int day) {
        return (int) num("d." + day, 0);
    }

    static int goal() {
        return (int) num("goal", 40);
    }

    /** Засчитать урок: опыт, рыбки, день в клубке. Возвращает true, если клубок сегодня подрос. */
    static boolean earn(int xp, int fish) {
        int day = today(), last = (int) num("day", 0);
        boolean grew = last != day;
        if (grew) {
            int missed = Math.max(0, day - last - 1), ice = (int) num("ice", 0), s = (int) num("streak", 0);
            if (last > 0 && missed > 0 && missed <= ice) put("ice", ice - missed);
            else if (missed > 0) s = 0;
            put("streak", s + 1);
            put("best", Math.max(num("best", 0), s + 1));
            put("day", day);
            List<String> old = new ArrayList<>();
            for (String k : data.keySet()) if (k.startsWith("d.") && Integer.parseInt(k.substring(2)) < day - 20) old.add(k);
            for (String k : old) put(k, "");
        }
        put("xp", xp() + xp);
        put("d." + day, xpOn(day) + xp);
        put("fish", fish() + fish);
        return grew;
    }

    // ------------------------------------------------------------------ слова
    static int box(Course.Word w) {
        load();
        return box[w.id()];
    }

    /** Пора ли повторить. */
    static boolean weak(Course.Word w) {
        load();
        return box[w.id()] > 0 && due[w.id()] <= today();
    }

    /** Сколько точек силы показать (0..4): просроченное слово слабеет. */
    static int strength(Course.Word w) {
        load();
        int b = box[w.id()];
        if (b == 0) return 0;
        int s = b >= 5 ? 4 : b >= 3 ? 3 : b;
        return due[w.id()] <= today() ? Math.max(1, s - 1) : s;
    }

    static void answer(Course.Word w, boolean right) {
        load();
        int i = w.id(), b = box[i];
        if (b == 0) known++;
        if (right) {
            if (b == 0 || due[i] <= today()) b = Math.min(6, b + 1);          // вспомнил сразу после урока — это ещё не память
        } else b = Math.max(1, b - 2);
        box[i] = (byte) b;
        due[i] = today() + (right ? WAIT[b] : 0);
        put("w." + w.en(), b + "," + due[i]);
    }

    static List<Course.Word> weakWords() {
        load();
        List<Course.Word> l = new ArrayList<>();
        for (Course.Word w : Course.get().words) if (weak(w)) l.add(w);
        l.sort((a, b) -> due[a.id()] != due[b.id()] ? due[a.id()] - due[b.id()] : box[a.id()] - box[b.id()]);
        return l;
    }

    // ------------------------------------------------------------------ уроки
    static int stars(Course.Unit u, int lesson) {
        load();
        return stars[u.index][lesson];
    }

    static int done(Course.Unit u) {
        load();
        int n = 0;
        for (byte b : stars[u.index]) if (b > 0) n++;
        return n;
    }

    static boolean finished(Course.Unit u) {
        load();
        return stars[u.index][LESSONS - 1] > 0;
    }

    static int unitsDone() {
        int n = 0;
        for (Course.Unit u : Course.get().units) if (finished(u)) n++;
        return n;
    }

    static int lessonsDone() {
        int n = 0;
        for (Course.Unit u : Course.get().units) n += done(u);
        return n;
    }

    static void pass(Course.Unit u, int lesson, int st) {
        load();
        if (stars[u.index][lesson] >= st) return;
        stars[u.index][lesson] = (byte) st;
        StringBuilder b = new StringBuilder();
        for (byte s : stars[u.index]) b.append(s);
        put("u." + u.id, b.toString());
    }

    /** До какого уровня курс открыт сразу (входной тест, экзамены или свой выбор). */
    static int openLevel() {
        return (int) num("open", 0);
    }

    static void openLevel(int l) {
        if (l > openLevel()) put("open", Math.min(5, l));
    }

    static boolean open(Course.Unit u) {
        return u.level.index < openLevel() || u.index == u.level.first && u.level.index <= openLevel() || u.index == 0
                || u.index > 0 && finished(Course.get().units.get(u.index - 1)) || done(u) > 0;
    }

    static boolean open(Course.Unit u, int lesson) {
        return open(u) && (lesson == 0 || stars(u, lesson) > 0 || stars(u, lesson - 1) > 0);
    }

    static boolean exam(int level) {
        return num("exam." + level, 0) > 0;
    }

    /** Следующий урок по порядку: первая открытая незаконченная тема не ниже выбранного уровня. */
    static Course.Unit current() {
        Course c = Course.get();
        String s = get("unit");
        if (!s.isEmpty()) for (Course.Unit u : c.units) if (u.id.equals(s) && open(u) && !finished(u)) return u;
        for (int i = c.levels.get(openLevel()).first; i < c.units.size(); i++) if (!finished(c.units.get(i)) && open(c.units.get(i))) return c.units.get(i);
        for (Course.Unit u : c.units) if (!finished(u) && open(u)) return u;
        return c.units.get(c.units.size() - 1);
    }

    static int nextLesson(Course.Unit u) {
        for (int i = 0; i < LESSONS; i++) if (stars(u, i) == 0) return i;
        return 0;
    }

    // ------------------------------------------------------------------ наряды
    static Set<String> looks() {
        return new HashSet<>(Arrays.asList(("bow," + get("looks")).split(",")));
    }

    static boolean gain(String look) {
        Set<String> l = looks();
        if (l.contains(look)) return false;
        String s = get("looks");
        put("looks", s.isEmpty() ? look : s + "," + look);
        return true;
    }

    private Progress() {}
}
