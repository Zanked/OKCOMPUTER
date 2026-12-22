package com.retrotech.client.puzzle;

import com.retrotech.client.Profile;
import com.retrotech.client.SaveIo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import java.util.TreeMap;

/**
 * Рекорды, начатые партии и настройки «Сапёра», «Судоку», «2048», «Сладкого ряда» и «Котынки» — одни на компьютер и телефон, свои в каждом мире:
 * paranoid/worlds/&lt;мир&gt;/puzzles.txt, строки «ключ=значение». Запись — в фоне и не чаще раза в пару секунд.
 */
public final class PuzzleStore {
    private static Map<String, String> data;
    private static boolean dirty;
    private static long dirtyAt;
    /** Меняется при смене мира: открытые партии надо перечитать. */
    public static int epoch;

    private static Path file() {
        return Profile.file("puzzles.txt");
    }

    private static Map<String, String> d() {
        if (data == null) {
            data = new TreeMap<>();
            try {
                for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                    int i = line.indexOf('=');
                    if (i > 0) data.put(line.substring(0, i), line.substring(i + 1));
                }
            } catch (Exception ignored) {
                // файла ещё нет или он испорчен — начинаем с чистого
            }
        }
        return data;
    }

    static String get(String key) {
        return d().getOrDefault(key, "");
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

    static void put(String key, String value) {
        String was = value.isEmpty() ? d().remove(key) : d().put(key, value);
        if (value.equals(was == null ? "" : was)) return;
        if (!dirty) dirtyAt = System.nanoTime();
        dirty = true;
    }

    static void put(String key, long value) {
        put(key, Long.toString(value));
    }

    static void flip(String key, boolean def) {
        put(key, on(key, def) ? 0 : 1);
    }

    /** Каждый кадр игры: записать, если изменения ждут больше двух секунд. */
    static void tick() {
        if (dirty && System.nanoTime() - dirtyAt > 2_000_000_000L) flush();
    }

    /** Записать сейчас (в фоне): окно закрыли, телефон убрали. */
    public static void flush() {
        if (!dirty) return;
        dirty = false;
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, String> e : d().entrySet()) b.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        SaveIo.write(file(), b.toString());
    }

    /** Ушли от компьютера, убрали телефон, сменили мир: дописать начатые партии вместе с их временем. */
    public static void saveAll() {
        MineTable.saveOpen();
        SudokuTable.saveOpen();
        Tiles.saveOpen();
        Sweets.saveOpen();
        Cards.saveOpen();
        flush();
    }

    /** Другой мир — свои рекорды и партии. */
    public static void reload() {
        data = null;
        dirty = false;
        epoch++;
    }

    // ------------------------------------------------------------------ рекорды: ключи вида mines.easy.best
    static final class Stats {
        private final String p;

        Stats(String game, String level) {
            p = game + "." + level + ".";
        }

        /** Лучшее время, мс; 0 — ещё нет. */
        long best() {
            return num(p + "best", 0);
        }

        int won() {
            return (int) num(p + "won", 0);
        }

        int played() {
            return (int) num(p + "played", 0);
        }

        int streak() {
            return (int) num(p + "streak", 0);
        }

        /** Партия кончилась; clean — без подсказок (только такие идут в рекорд). Возвращает, рекорд ли это. */
        boolean finish(boolean win, long ms, boolean clean) {
            put(p + "played", played() + 1);
            put(p + "streak", win ? streak() + 1 : 0);
            if (!win) return false;
            put(p + "won", won() + 1);
            if (!clean || best() != 0 && ms >= best()) return false;
            put(p + "best", Math.max(1, ms));
            return true;
        }
    }

    // ------------------------------------------------------------------ задания дня
    static long today() {
        return LocalDate.now().toEpochDay();
    }

    /** Время, за которое решено задание дня, или 0. */
    static long daily(String game, long day) {
        return num(game + ".day." + day, 0);
    }

    static void dailyDone(String game, long day, long ms) {
        if (daily(game, day) == 0) put(game + ".day." + day, Math.max(1, ms));
        for (String k : d().keySet().toArray(new String[0])) {     // старше 400 дней не храним
            if (!k.startsWith(game + ".day.")) continue;
            try {
                if (Long.parseLong(k.substring(game.length() + 5)) < day - 400) put(k, "");
            } catch (NumberFormatException e) {
                put(k, "");
            }
        }
    }

    /** Сколько дней подряд решено (сегодня ещё не решено — считаем до вчера). */
    static int dailyStreak(String game) {
        long day = today();
        if (daily(game, day) == 0) day--;
        int n = 0;
        while (n < 400 && daily(game, day - n) != 0) n++;
        return n;
    }

    static int theme(String game) {
        return (int) Math.floorMod(num(game + ".theme", game.equals("mines") ? 0 : 2), (long) com.retrotech.client.os.gen.PuzzleAtlas.THEMES.length);
    }

    private PuzzleStore() {}
}
