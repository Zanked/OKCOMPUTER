package com.retrotech.client.english;

import com.retrotech.RetroTech;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Курс «Котоглиша»: 6 уровней по 16 тем. В теме — слова, фразы, правило с упражнениями и история.
 * Собирается из tools/english/course скриптом tools/english/build.py, здесь только чтение.
 */
final class Course {
    record Word(String en, String ru, String say, int id, Unit unit) {}

    record Phrase(String en, String ru) {}

    /** Пропуск: до и после, варианты (первый верный), перевод. */
    record Gap(String before, String after, String[] opts, String ru) {
        String full() {
            return (before + (opts[0].equals("—") ? "" : opts[0]) + after).replace("  ", " ").trim();
        }
    }

    record Line(boolean second, String en, String ru) {}

    record Question(String text, String[] opts) {}

    static final class Unit {
        final String id, name, sub, look;
        final int index;
        final Level level;
        final List<Word> words = new ArrayList<>();
        final List<Phrase> phrases = new ArrayList<>();
        final List<Gap> gaps = new ArrayList<>();
        final List<Line> lines = new ArrayList<>();
        final List<Question> questions = new ArrayList<>();
        String ruleName = "", storyName = "";
        String[] rule = {};

        Unit(String[] a, int index, Level level) {
            id = a[0];
            name = a[1];
            sub = a[2];
            look = a[3];
            this.index = index;
            this.level = level;
        }

        /** Номер внутри уровня, с единицы. */
        int number() {
            return index - level.first + 1;
        }
    }

    static final class Level {
        final String id, name, sub;
        final int index, first;
        final List<Unit> units = new ArrayList<>();

        Level(String[] a, int index, int first) {
            id = a[0].toUpperCase(Locale.ROOT);
            name = a[1];
            sub = a[2];
            this.index = index;
            this.first = first;
        }
    }

    final List<Level> levels = new ArrayList<>();
    final List<Unit> units = new ArrayList<>();
    final List<Word> words = new ArrayList<>();
    /** Слово по английскому написанию — для подсказок и сохранений. */
    final Map<String, Word> byName = new HashMap<>();
    int phraseCount;

    private static Course it;

    static Course get() {
        if (it == null) it = load();
        return it;
    }

    private static Course load() {
        Course c = new Course();
        try (InputStream in = Course.class.getResourceAsStream("/assets/" + RetroTech.MODID + "/english/course.txt");
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            Level lev = null;
            Unit u = null;
            for (String s; (s = r.readLine()) != null; ) {
                if (s.isEmpty()) continue;
                String[] a = s.substring(1).split("\\|", -1);
                switch (s.charAt(0)) {
                    case 'L' -> c.levels.add(lev = new Level(a, c.levels.size(), c.units.size()));
                    case 'U' -> {
                        lev.units.add(u = new Unit(a, c.units.size(), lev));
                        c.units.add(u);
                    }
                    case 'W' -> {
                        Word w = new Word(a[0], a[1], a[2], c.words.size(), u);
                        u.words.add(w);
                        c.words.add(w);
                        c.byName.put(a[0].toLowerCase(Locale.ROOT), w);
                    }
                    case 'S' -> u.phrases.add(new Phrase(a[0], a[1]));
                    case 'R' -> {
                        u.ruleName = a[0];
                        u.rule = java.util.Arrays.copyOfRange(a, 1, a.length);
                    }
                    case 'G' -> {
                        int i = a[0].indexOf('{'), j = a[0].indexOf('}');
                        u.gaps.add(new Gap(a[0].substring(0, i), a[0].substring(j + 1), a[0].substring(i + 1, j).split("/"), a[1]));
                    }
                    case 'T' -> u.storyName = a[0];
                    case 'A', 'B' -> u.lines.add(new Line(s.charAt(0) == 'B', a[0], a[1]));
                    case 'Q' -> u.questions.add(new Question(a[0], java.util.Arrays.copyOfRange(a, 1, 4)));
                    default -> { }
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException("Kotoglish course", e);
        }
        for (Unit u : c.units) c.phraseCount += u.phrases.size() + u.gaps.size() + u.lines.size();
        return c;
    }
}
