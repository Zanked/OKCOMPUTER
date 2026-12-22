package com.retrotech.client.jigsaw;

import com.retrotech.client.Profile;
import com.retrotech.client.SaveIo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Начатые пазлы, рекорды и коллекция — одни на компьютер, телефон и все миры: paranoid/jigsaw.txt, строки «ключ=значение».
 * g.картинка.размер — начатый; best.… — лучшее время; done.картинка — когда собран в последний раз; day.N — пазл дня;
 * mine.картинка — название своего снимка.
 */
public final class JigSave {
    /** Начатая сборка. */
    record Game(long seed, long ms, long at, int placed, String board) {}

    private static final int MAX_GAMES = 60;
    private static Map<String, String> data;
    private static boolean dirty;
    private static long dirtyAt;
    static int version;

    private static Map<String, String> d() {
        if (data == null) {
            data = new TreeMap<>();
            try {
                for (String line : Files.readAllLines(Profile.shared("jigsaw.txt"), StandardCharsets.UTF_8)) {
                    int i = line.indexOf('=');
                    if (i > 0) data.put(line.substring(0, i), line.substring(i + 1));
                }
            } catch (Exception ignored) {
                // файла ещё нет — начинаем с чистого
            }
        }
        return data;
    }

    static long num(String key, long def) {
        try {
            String s = d().get(key);
            return s == null ? def : Long.parseLong(s);
        } catch (NumberFormatException e) {
            return def;
        }
    }

    static boolean on(String key, boolean def) {
        return num(key, def ? 1 : 0) != 0;
    }

    static void put(String key, String v) {
        if (v == null ? d().remove(key) == null : v.equals(d().put(key, v))) return;
        if (!dirty) dirtyAt = System.nanoTime();
        dirty = true;
        version++;
    }

    static void put(String key, long v) {
        put(key, Long.toString(v));
    }

    static void tick() {
        if (dirty && System.nanoTime() - dirtyAt > 2_000_000_000L) flush();
    }

    public static void flush() {
        if (!dirty || data == null) return;
        dirty = false;
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : data.entrySet()) b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        SaveIo.write(Profile.shared("jigsaw.txt"), b.toString());
    }

    // ------------------------------------------------------------------ начатые
    private static String g(String pic, int size) {
        return "g." + pic + "." + size;
    }

    static Game game(String pic, int size) {
        return parse(d().get(g(pic, size)));
    }

    private static Game parse(String s) {
        if (s == null) return null;
        String[] q = s.split("\\|", 5);
        if (q.length < 5) return null;
        try {
            return new Game(Long.parseLong(q[0]), Long.parseLong(q[1]), Long.parseLong(q[2]), Integer.parseInt(q[3]), q[4]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    static void keep(String pic, int size, long seed, long ms, int placed, String board) {
        put(g(pic, size), seed + "|" + ms + "|" + System.currentTimeMillis() + "|" + placed + "|" + board);
        int n = 0;
        String old = null;
        long at = Long.MAX_VALUE;
        for (Map.Entry<String, String> e : d().entrySet()) {
            if (!e.getKey().startsWith("g.")) continue;
            n++;
            Game q = parse(e.getValue());
            long when = q == null ? 0 : q.at;
            if (when < at) {
                at = when;
                old = e.getKey();
            }
        }
        if (n > MAX_GAMES) put(old, null);                                  // самую давнюю забываем
    }

    static void forget(String pic, int size) {
        put(g(pic, size), null);
    }

    /** Начатые, свежие первыми: {картинка, размер}. */
    static List<String[]> started() {
        List<String[]> l = new ArrayList<>();
        Map<String, Long> at = new TreeMap<>();
        for (Map.Entry<String, String> e : d().entrySet()) {
            String k = e.getKey();
            Game q = k.startsWith("g.") && !k.startsWith("g.day:") ? parse(e.getValue()) : null;
            if (q == null || q.placed == 0 && q.ms < 20_000) continue;
            int i = k.lastIndexOf('.');
            l.add(new String[] {k.substring(2, i), k.substring(i + 1)});
            at.put(k.substring(2), q.at);
        }
        l.sort((a, b) -> Long.compare(at.get(b[0] + "." + b[1]), at.get(a[0] + "." + a[1])));
        return l;
    }

    // ------------------------------------------------------------------ собранные
    static long best(String pic, int size) {
        return num("best." + pic + "." + size, 0);
    }

    /** Собран: возвращает, рекорд ли это. */
    static boolean done(String pic, int size, long ms) {
        forget(pic, size);
        together(pic, size);
        long b = best(pic, size);
        if (b != 0 && ms >= b) return false;
        put("best." + pic + "." + size, Math.max(1, ms));
        return true;
    }

    /** В коллекцию, но без личного рекорда. */
    static void together(String pic, int size) {
        put("done." + pic, System.currentTimeMillis() + "|" + size);
    }

    static boolean collected(String pic) {
        return d().containsKey("done." + pic);
    }

    /** Собранные картинки, новые первыми: {картинка, размер последней сборки}. */
    static List<String[]> collection() {
        List<String[]> l = new ArrayList<>();
        Map<String, Long> at = new TreeMap<>();
        for (Map.Entry<String, String> e : d().entrySet()) {
            if (!e.getKey().startsWith("done.")) continue;
            int i = e.getValue().indexOf('|');
            if (i < 0) continue;
            try {
                String p = e.getKey().substring(5);
                at.put(p, Long.parseLong(e.getValue().substring(0, i)));
                l.add(new String[] {p, e.getValue().substring(i + 1)});
            } catch (NumberFormatException x) {
                // испорченная строка — пропускаем
            }
        }
        l.sort((a, b) -> Long.compare(at.get(b[0]), at.get(a[0])));
        return l;
    }

    // ------------------------------------------------------------------ пазл дня
    static long today() {
        return LocalDate.now().toEpochDay();
    }

    static long day(long d) {
        return num("day." + d, 0);
    }

    static void dayDone(long d, long ms) {
        if (day(d) == 0 || ms < day(d)) put("day." + d, Math.max(1, ms));
    }

    /** Сколько дней подряд собран пазл дня. */
    static int streak() {
        long d = today();
        if (day(d) == 0) d--;
        int n = 0;
        while (n < 999 && day(d - n) != 0) n++;
        return n;
    }

    // ------------------------------------------------------------------ свои снимки
    static String title(String pic) {
        Shelf.Pic p = Shelf.get(pic);
        if (p != null) return p.name();
        String s = d().get("mine." + pic);
        return s == null || s.isEmpty() ? Kit.tr("Моё фото", "My photo") : s;
    }

    static void mine(String pic, String name) {
        put("mine." + pic, name.replace('\n', ' '));
    }

    private JigSave() {}
}
