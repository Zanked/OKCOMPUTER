package com.retrotech.client.english;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Одно задание урока: что спросить, из чего выбирать и что считать верным. */
final class Task {
    enum Kind {
        /** Карточка нового слова. */ INTRO,
        /** Карточка правила. */ RULE,
        /** Английское слово → выбрать перевод. */ PICK_RU,
        /** Русское слово → выбрать английское. */ PICK_EN,
        /** Английское слово → выбрать картинку. */ PICTURE,
        /** Послушать → выбрать, что прозвучало. */ HEAR,
        /** Напечатать слово. */ TYPE,
        /** Собрать слово из букв. */ SPELL,
        /** Найти пары. */ PAIRS,
        /** Русская фраза → собрать английскую из слов. */ BUILD,
        /** Послушать → собрать. */ HEAR_BUILD,
        /** Английская фраза → собрать русскую. */ BUILD_RU,
        /** Вставить слово в пропуск. */ GAP,
        /** Реплика истории. */ LINE,
        /** Вопрос по истории. */ ASK
    }

    final Kind kind;
    final Course.Unit unit;
    Course.Word word;
    /** Полные фразы (для ответа и озвучки) и что показать до и после пропуска. */
    String en = "", ru = "", before = "", after = "", note = "";
    String[] opts = {};
    int answer;
    /** Плитки: все вперемешку; верный порядок — слова target. */
    String[] tiles = {}, target = {};
    Course.Word[] pairs = {};
    int[] order = {};
    Course.Line line;
    int lineNo;
    /** Задание вернулось после ошибки. */
    boolean again;

    Task(Kind kind, Course.Unit unit) {
        this.kind = kind;
        this.unit = unit;
    }

    boolean graded() {
        return kind != Kind.INTRO && kind != Kind.RULE && kind != Kind.LINE;
    }

    /** Что произнести, когда задание открылось (null — ничего: ответ бы подсказали). */
    String voice() {
        return switch (kind) {
            case INTRO, PICK_RU, PICTURE, HEAR -> word.en();
            case HEAR_BUILD, BUILD_RU, LINE -> en;
            default -> null;
        };
    }

    /** Что произнести после верного ответа. */
    String after() {
        return switch (kind) {
            case PICK_EN, TYPE, SPELL -> word.en();
            case BUILD, GAP -> en;
            default -> null;
        };
    }

    /** Правильный ответ одной строкой. */
    String right() {
        return switch (kind) {
            case PICK_RU -> word.ru();
            case PICK_EN, HEAR, TYPE, SPELL, PICTURE -> word.en() + " — " + word.ru();
            case BUILD, HEAR_BUILD, GAP -> en;
            case BUILD_RU -> ru;
            case ASK -> opts[answer];
            default -> "";
        };
    }

    // ------------------------------------------------------------------ сравнение ответов
    static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е').replaceAll("\\([^)]*\\)", " ").replaceAll("[^a-zа-я0-9' ]", " ").replaceAll("\\s+", " ").trim();
    }

    /** Собранное совпало с верным; «please», «now» и «today» могут стоять и в начале, и в конце. */
    static boolean same(List<String> got, String[] want) {
        String a = open(plain(String.join(" ", got))), b = open(plain(String.join(" ", want)));
        if (a.equals(b)) return true;
        for (String m : new String[] {"please", "now", "today", "tomorrow", "yesterday", "tonight", "сегодня", "завтра", "вчера", "сейчас", "пожалуйста"})
            if (rotate(a, m).equals(rotate(b, m)) && (" " + b + " ").contains(" " + m + " ")) return true;
        return false;
    }

    /** I'd = I would, don't = do not: краткая и полная форма — один и тот же ответ. */
    private static String open(String s) {
        return s.replace("won't", "will not").replace("can't", "can not").replace("cannot", "can not").replace("n't", " not").replace("i'm", "i am").replace("let's", "let us")
                .replace("'re", " are").replace("'ve", " have").replace("'ll", " will").replace("'d ", " would ").replace("it's", "it is").replace("that's", "that is").replace("he's", "he is")
                .replace("what's", "what is").replace("there's", "there is").replace("where's", "where is");
    }

    private static String rotate(String s, String m) {
        if (s.startsWith(m + " ")) return s.substring(m.length() + 1) + " " + m;
        return s;
    }

    /** 2 — точно, 1 — одна опечатка, 0 — не то. */
    static int typed(String got, String want) {
        String a = plain(got), b = plain(want);
        if (a.equals(b)) return 2;
        if (b.length() < 5 || a.isEmpty()) return 0;
        return distance(a, b) <= 1 ? 1 : 0;
    }

    static int distance(String a, String b) {
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diag = d[0];
            d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int up = d[j];
                d[j] = Math.min(Math.min(d[j], d[j - 1]) + 1, diag + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diag = up;
            }
        }
        return d[b.length()];
    }

    // ------------------------------------------------------------------ слова фразы
    /** Фраза по словам: без знаков препинания по краям, первое слово — со строчной, если это не имя и не I. */
    static String[] words(String s) {
        List<String> l = new ArrayList<>();
        for (String q : s.split(" ")) {
            String w = q.replaceAll("^[\"«“(]+|[\"»”.,!?;:…)]+$", "");
            if (q.matches(".*[ap]\\.m\\.?.*")) w = q;
            if (!w.isEmpty() && !w.equals("—") && !w.equals("-")) l.add(l.isEmpty() || ends(s, q) ? lower(w) : w);
        }
        return l.toArray(new String[0]);
    }

    /** Слово стоит сразу после точки — его большая буква тоже не настоящая. */
    private static boolean ends(String s, String q) {
        int i = s.indexOf(q);
        return i >= 2 && ".!?".indexOf(s.charAt(i - 2)) >= 0;
    }

    private static String lower(String w) {
        String l = w.toLowerCase(Locale.ROOT);
        return Maker.common(l) ? l : w;
    }
}
