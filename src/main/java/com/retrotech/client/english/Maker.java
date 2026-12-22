package com.retrotech.client.english;

import com.retrotech.client.english.Course.Gap;
import com.retrotech.client.english.Course.Line;
import com.retrotech.client.english.Course.Phrase;
import com.retrotech.client.english.Course.Unit;
import com.retrotech.client.english.Course.Word;
import com.retrotech.client.english.Task.Kind;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/** Составляет уроки: из слов, фраз, правил и историй курса получаются задания полутора десятков видов. */
final class Maker {
    final Random r;
    /** Телефон: фразы покороче, слова собирают из букв, а не печатают. */
    final boolean small;

    Maker(boolean small, long seed) {
        this.small = small;
        r = new Random(seed);
    }

    // ------------------------------------------------------------------ слова, которые в курсе встречаются со строчной
    private static Set<String> common;

    static boolean common(String low) {
        if (common == null) {
            common = new HashSet<>();
            Course c = Course.get();
            for (Unit u : c.units) {
                for (Phrase p : u.phrases) collect(p.en(), p.ru());
                for (Line l : u.lines) collect(l.en(), l.ru());
                for (Gap g : u.gaps) collect(g.full(), g.ru());
                for (Word w : u.words) collect("x " + w.en(), "x " + w.ru());
            }
            for (String s : ("the a an is are am do does did can could would will should what where when who why how my your his her our their this that these those there it he she we they you not no yes let don't"
                    + " have has had if in on at by to for with from and but or so as go come look take turn put try stop open close never always sometimes every all some any nobody nothing everybody один одна").split(" ")) common.add(s);
        }
        return common.contains(low) || low.matches("[а-яё-]+") && !NAMES.contains(low);
    }

    private static final Set<String> NAMES = Set.of("мурр", "дымок", "том", "тома", "анна", "анны", "анну", "лондоне", "марсе", "луне", "луну", "англии", "италии", "риме", "рим", "париже", "сша", "альпы", "африке", "тайване", "корее", "токио", "марс", "нил", "юпитер", "ван", "гог",
            "леонардо", "бетховен", "лондон", "бостон", "нью-йорке", "техасе", "мария", "рождество");

    private static void collect(String en, String ru) {
        for (String s : new String[] {en, ru}) {
            String[] q = s.split(" ");
            for (int i = 1; i < q.length; i++) {
                String w = q[i].replaceAll("^[\"«(]+|[\"».,!?;:…)]+$", "");
                if (!w.isEmpty() && w.equals(w.toLowerCase(Locale.ROOT))) common.add(w);
            }
        }
    }

    // ------------------------------------------------------------------ помощники
    private <T> List<T> mixed(List<T> l) {
        List<T> m = new ArrayList<>(l);
        Collections.shuffle(m, r);
        return m;
    }

    private static String core(String ru) {
        return ru.replaceAll("\\([^)]*\\)", "").replace('ё', 'е').trim().toLowerCase(Locale.ROOT);
    }

    /** Значения не пересекаются: иначе верных ответов было бы два. */
    static boolean differ(Word a, Word b) {
        if (a.en().equalsIgnoreCase(b.en())) return false;
        String x = core(a.ru()), y = core(b.ru());
        if (x.equals(y)) return false;
        for (String p : x.split(", ")) for (String q : y.split(", ")) if (p.equals(q) || p.length() > 4 && q.contains(p) || q.length() > 4 && p.contains(q)) return false;
        return true;
    }

    /** Ещё n слов для обманок: сначала из той же темы, потом из соседних. */
    List<Word> others(Word w, int n, boolean pictures) {
        List<Word> out = new ArrayList<>();
        Course c = Course.get();
        List<Word> pool = mixed(w.unit().words);
        for (int d = 1; d < 96 && pool.size() < (pictures ? 400 : 80); d++) {
            int i = w.unit().index;
            if (i - d >= 0) pool.addAll(mixed(c.units.get(i - d).words));
            if (i + d < c.units.size() && !pictures) pool.addAll(mixed(c.units.get(i + d).words));
        }
        for (Word q : pool) {
            if (out.size() == n) break;
            if (pictures && !Pics.has(q)) continue;
            boolean ok = differ(w, q) && !(pictures && PicList.alike(w.en(), q.en()));
            for (Word z : out) ok &= differ(z, q) && !(pictures && PicList.alike(z.en(), q.en()));
            if (ok) out.add(q);
        }
        return out;
    }

    private void options(Task t, List<String> wrong, String right) {
        List<String> l = new ArrayList<>(wrong);
        t.answer = r.nextInt(l.size() + 1);
        l.add(t.answer, right);
        t.opts = l.toArray(new String[0]);
    }

    // ------------------------------------------------------------------ задания со словом
    Task intro(Word w) {
        Task t = new Task(Kind.INTRO, w.unit());
        t.word = w;
        for (Phrase p : w.unit().phrases)
            if ((" " + Task.plain(p.en()) + " ").contains(" " + Task.plain(w.en()) + " ")) {
                t.en = p.en();
                t.ru = p.ru();
                if (r.nextInt(3) > 0) break;
            }
        return t;
    }

    Task word(Word w, Kind k) {
        if (k == Kind.PICTURE && !Pics.has(w)) k = Kind.PICK_RU;
        String plain = Task.plain(w.en());
        if (k == Kind.SPELL && plain.indexOf(' ') >= 0) k = small ? Kind.PICK_EN : Kind.TYPE;
        if (k == Kind.SPELL && (plain.length() > (small ? 10 : 12) || plain.length() < 3)) k = plain.length() < 3 || small ? Kind.PICK_EN : Kind.TYPE;
        if (k == Kind.TYPE && (small || plain.length() > 16)) k = small && plain.length() <= 10 && plain.length() > 2 && plain.indexOf(' ') < 0 ? Kind.SPELL : Kind.PICK_EN;
        if (k == Kind.HEAR && !Progress.on("voice")) k = Kind.PICK_RU;
        Task t = new Task(k, w.unit());
        t.word = w;
        switch (k) {
            case PICK_RU -> {
                List<String> l = new ArrayList<>();
                for (Word q : others(w, 3, false)) l.add(q.ru());
                options(t, l, w.ru());
            }
            case PICK_EN, HEAR -> {
                List<String> l = new ArrayList<>();
                for (Word q : others(w, 3, false)) l.add(q.en());
                options(t, l, w.en());
            }
            case PICTURE -> {
                List<Word> l = new ArrayList<>(others(w, 3, true));
                if (l.size() < 3) return word(w, Kind.PICK_RU);
                t.answer = r.nextInt(4);
                l.add(t.answer, w);
                t.pairs = l.toArray(new Word[0]);
            }
            case SPELL -> {
                List<String> l = new ArrayList<>();
                for (char c : plain.toCharArray()) if (c != ' ') l.add(String.valueOf(c));
                t.target = l.toArray(new String[0]);
                do Collections.shuffle(l, r); while (l.size() > 2 && Arrays.equals(l.toArray(), t.target));
                t.tiles = l.toArray(new String[0]);
            }
            default -> { }
        }
        return t;
    }

    /** Подпись помещается в плитку пары: не больше двух строк и без переноса внутри слова. */
    private boolean tight(String s) {
        int max = small ? 46 : 111;
        for (String q : s.split(" ")) if (com.retrotech.client.os.OsDraw.width(q, false) > max) return false;
        return Ui.lines(s, max, false) <= 2;
    }

    private void addPairs(List<Task> l, Unit u, List<Word> from) {
        Task t = pairs(u, from);
        if (t.pairs.length >= 3) l.add(t);
    }

    Task pairs(Unit u, List<Word> from) {
        Task t = new Task(Kind.PAIRS, u);
        List<Word> l = new ArrayList<>();
        int n = small ? 4 : 5;
        for (Word w : mixed(from)) {
            boolean ok = tight(w.ru()) && tight(w.en());
            for (Word q : l) ok &= differ(q, w);
            if (ok && l.size() < n) l.add(w);
        }
        t.pairs = l.toArray(new Word[0]);
        List<Integer> o = new ArrayList<>();
        for (int i = 0; i < l.size(); i++) o.add(i);
        Collections.shuffle(o, r);
        t.order = o.stream().mapToInt(Integer::intValue).toArray();
        return t;
    }

    // ------------------------------------------------------------------ задания с фразой
    boolean fits(String en, String ru) {
        int n = en.split(" ").length;
        return n >= 3 && (small ? en.length() <= 36 && n <= 8 && Lesson.phoneFits(en, ru) : n <= 14);
    }

    Task build(Unit u, String en, String ru, Kind k) {
        if (k == Kind.HEAR_BUILD && !Progress.on("voice")) k = Kind.BUILD;
        Task t = new Task(k, u);
        t.en = en;
        t.ru = ru;
        boolean toRu = k == Kind.BUILD_RU;
        t.target = Task.words(toRu ? ru : en);
        Set<String> used = new HashSet<>();
        for (String s : t.target) used.add(Task.plain(s));
        List<String> l = new ArrayList<>(Arrays.asList(t.target));
        List<Phrase> src = mixed(u.phrases);
        int extra = Math.max(1, Math.min(small ? 2 : 4, (small ? 9 : 14) - l.size()));
        for (int i = 0; i < src.size() && extra > 0; i++) {
            List<String> q = mixed(Arrays.asList(Task.words(toRu ? src.get(i).ru() : src.get(i).en())));
            for (String s : q) {
                String p = Task.plain(s);
                // служебные слова в обманки не берём: с ними часто получается ещё одна верная фраза
                if (p.length() < 3 || p.length() > 12 || SMALL_WORDS.contains(p) || !used.add(p)) continue;
                l.add(s);
                extra--;
                break;
            }
        }
        Collections.shuffle(l, r);
        t.tiles = l.toArray(new String[0]);
        if (small && Lesson.phoneBuild(t) > 134) {                         // не помещается — без обманок
            List<String> own = mixed(Arrays.asList(t.target));
            t.tiles = own.toArray(new String[0]);
        }
        return t;
    }

    /** Сборка, если она помещается на экран. */
    private boolean addBuild(List<Task> l, Unit u, String en, String ru, Kind k) {
        if (!fits(en, ru)) return false;
        Task t = build(u, en, ru, k);
        if (small && Lesson.phoneBuild(t) > 134) return false;
        return l.add(t);
    }

    /** Упражнения на правило, которые помещаются на экран. */
    private List<Gap> gaps(Unit u) {
        List<Gap> l = new ArrayList<>();
        for (Gap g : mixed(u.gaps)) if (!small || Lesson.phoneGap(gap(u, g)) <= 134) l.add(g);
        return l;
    }

    private static final Set<String> SMALL_WORDS = Set.of("the", "and", "very", "you", "she", "they", "this", "that", "here", "please", "now", "really", "just", "too", "also", "our", "his", "her", "its", "it's", "i'm", "these", "those", "было", "очень", "это", "эта", "этот",
            "уже", "вот", "ещё", "еще", "тоже", "просто", "она", "оно", "они", "the ", "для", "всё", "все", "так", "мой", "моя", "твой", "тебе", "мне", "нам", "вам", "его", "меня", "тебя", "был", "была", "были", "пожалуйста", "сейчас", "today", "some", "any", "would", "will", "can", "could", "are", "was", "has", "have", "had", "not", "one");

    Task gap(Unit u, Gap g) {
        Task t = new Task(Kind.GAP, u);
        t.before = g.before();
        t.after = g.after();
        t.en = g.full();
        t.ru = g.ru();
        t.note = u.ruleName;
        List<String> l = new ArrayList<>(List.of(g.opts()[1], g.opts()[2]));
        Collections.shuffle(l, r);
        options(t, l, g.opts()[0]);
        return t;
    }

    /** Пропуск на месте слова темы в обычной фразе; null — в этой фразе таких слов нет. */
    Task hole(Unit u, Phrase p) {
        String low = " " + p.en().toLowerCase(Locale.ROOT) + " ";
        for (Word w : mixed(u.words)) {
            String q = w.en().toLowerCase(Locale.ROOT);
            if (q.length() < 3) continue;
            int i = low.indexOf(" " + q);
            if (i < 0) continue;
            int e = i + 1 + q.length();
            if (Character.isLetter(low.charAt(e)) || low.charAt(e) == '\'' || low.charAt(e) == '-') continue;
            Task t = new Task(Kind.GAP, u);
            t.word = w;
            t.before = p.en().substring(0, i);
            t.after = p.en().substring(i + q.length());
            t.en = p.en();
            t.ru = p.ru();
            List<String> l = new ArrayList<>();
            for (Word o : others(w, 9, false)) if (l.size() < 3 && !low.contains(" " + o.en().toLowerCase(Locale.ROOT)) && o.en().length() <= 16) l.add(i == 0 ? cap(o.en()) : o.en());
            if (l.size() < 3) continue;
            options(t, l, p.en().substring(i, i + q.length()));
            while (small && t.opts.length > 2 && Lesson.phoneGap(t) > 134) {
                List<String> o = new ArrayList<>(Arrays.asList(t.opts));
                String right = o.remove(t.answer);
                o.remove(0);
                options(t, o, right);
            }
            if (small && Lesson.phoneGap(t) > 134) continue;
            return t;
        }
        return null;
    }

    private static String cap(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Все фразы темы: примеры, упражнения и реплики. */
    List<Phrase> phrases(Unit u, boolean talk) {
        List<Phrase> l = new ArrayList<>(u.phrases);
        if (talk) {
            for (Gap g : u.gaps) if (!g.full().contains("—")) l.add(new Phrase(g.full(), g.ru()));
            for (Line q : u.lines) l.add(new Phrase(q.en(), q.ru()));
        }
        return l;
    }

    // ------------------------------------------------------------------ уроки
    List<Task> lesson(Unit u, int part) {
        List<Task> l = new ArrayList<>();
        switch (part) {
            case 0, 1 -> words(u, part, l);
            case 2 -> rule(u, l);
            case 3 -> talk(u, l);
            case 4 -> story(u, l);
            default -> test(u, l);
        }
        return l;
    }

    private void words(Unit u, int part, List<Task> l) {
        int half = (u.words.size() + 1) / 2;
        List<Word> ws = part == 0 ? u.words.subList(0, half) : u.words.subList(half, u.words.size());
        Kind[] first = {Kind.PICK_RU, Kind.PICTURE, Kind.HEAR, Kind.PICK_EN};
        for (int i = 0; i < ws.size(); i += 4) {
            List<Word> g = ws.subList(i, Math.min(ws.size(), i + 4));
            for (Word w : g) l.add(intro(w));
            List<Word> m = mixed(g);
            for (int j = 0; j < m.size(); j++) l.add(word(m.get(j), Pics.has(m.get(j)) && r.nextInt(5) < 3 ? Kind.PICTURE : first[(j + i / 4) % first.length]));
            if (i + 4 >= ws.size() / 2 && i < ws.size() / 2 || i + 4 >= ws.size()) addPairs(l, u, ws.subList(0, Math.min(ws.size(), i + 4)));
        }
        List<Word> m = mixed(ws);
        l.add(word(m.get(0), Kind.SPELL));
        l.add(word(m.get(1), Kind.TYPE));
        l.add(word(m.get(2), Kind.HEAR));
        int n = 0;
        for (Phrase p : mixed(u.phrases)) {
            if (n == 2) break;
            Task t = small && p.en().length() > 60 ? null : hole(u, p);
            if (t == null || !ws.contains(t.word)) continue;
            l.add(t);
            n++;
        }
    }

    private void rule(Unit u, List<Task> l) {
        l.add(new Task(Kind.RULE, u));
        List<Gap> g = gaps(u);
        for (int i = 0; i < g.size(); i++) l.add(gap(u, g.get(i)));
        int n = 0;
        List<Phrase> own = new ArrayList<>();
        for (Gap q : g) if (!q.full().contains("—") && ".?!".indexOf(q.full().charAt(q.full().length() - 1)) >= 0) own.add(new Phrase(q.full(), q.ru()));
        own.addAll(mixed(u.phrases));
        for (Phrase p : own) {
            if (n == 5) break;
            if (!p.en().contains("—") && addBuild(l, u, p.en(), p.ru(), n % 3 == 2 ? Kind.HEAR_BUILD : Kind.BUILD)) n++;
        }
        if (!g.isEmpty()) l.add(gap(u, g.get(r.nextInt(g.size()))));
    }

    private void talk(Unit u, List<Task> l) {
        Kind[] k = {Kind.BUILD_RU, Kind.BUILD, Kind.HEAR_BUILD, Kind.BUILD, Kind.BUILD_RU, Kind.HEAR_BUILD, Kind.BUILD, Kind.BUILD};
        int n = 0, holes = 0;
        List<Phrase> all = mixed(u.phrases);
        if (small) all.addAll(mixed(phrases(u, true)));
        Set<String> seen = new HashSet<>();
        for (Phrase p : all) {
            if (!seen.add(p.en())) continue;
            if (n < k.length && addBuild(l, u, p.en(), p.ru(), k[n])) n++;
            else if (holes < 4) {
                Task t = hole(u, p);
                if (t != null) {
                    l.add(t);
                    holes++;
                }
            }
        }
        addPairs(l, u, u.words);
    }

    private void story(Unit u, List<Task> l) {
        for (int i = 0; i < u.lines.size(); i++) {
            Line q = u.lines.get(i);
            Task t = new Task(Kind.LINE, u);
            t.line = q;
            t.lineNo = i;
            t.en = q.en();
            t.ru = q.ru();
            l.add(t);
        }
        for (Course.Question q : u.questions) {
            Task t = new Task(Kind.ASK, u);
            t.ru = q.text();
            List<String> o = new ArrayList<>(List.of(q.opts()[1], q.opts()[2]));
            Collections.shuffle(o, r);
            options(t, o, q.opts()[0]);
            l.add(t);
        }
        int n = 0;
        for (Line q : mixed(u.lines)) if (n < 3 && addBuild(l, u, q.en(), q.ru(), n % 2 == 0 ? Kind.HEAR_BUILD : Kind.BUILD)) n++;
    }

    private void test(Unit u, List<Task> l) {
        Kind[] k = {Kind.PICK_EN, Kind.HEAR, Kind.TYPE, Kind.PICK_RU, Kind.SPELL, Kind.PICTURE, Kind.TYPE};
        List<Word> ws = mixed(u.words);
        for (int i = 0; i < k.length; i++) l.add(word(ws.get(i), k[i]));
        List<Gap> g = gaps(u);
        for (int i = 0; i < Math.min(3, g.size()); i++) l.add(gap(u, g.get(i)));
        int n = 0;
        for (Phrase p : mixed(phrases(u, small))) if (n < 5 && !p.en().contains("—") && addBuild(l, u, p.en(), p.ru(), n % 3 == 1 ? Kind.HEAR_BUILD : Kind.BUILD)) n++;
        addPairs(l, u, u.words);
        Collections.shuffle(l, r);
    }

    /** Повторение: слабые слова, каждое по-своему. */
    List<Task> review(List<Word> weak) {
        List<Task> l = new ArrayList<>();
        Kind[] k = {Kind.PICK_RU, Kind.PICK_EN, Kind.HEAR, Kind.TYPE, Kind.PICTURE, Kind.SPELL};
        List<Word> ws = mixed(weak.subList(0, Math.min(small ? 10 : 14, weak.size())));
        for (int i = 0; i < ws.size(); i++) l.add(word(ws.get(i), k[(i + ws.get(i).id()) % k.length]));
        if (ws.size() >= 5) {
            Task p = pairs(ws.get(0).unit(), ws);
            if (p.pairs.length >= 3) l.add(p);
        }
        return l;
    }

    /** Экзамен уровня: понемногу из всех его тем. */
    List<Task> exam(Course.Level v) {
        List<Task> l = new ArrayList<>();
        List<Unit> us = mixed(v.units);
        Kind[] k = {Kind.PICK_EN, Kind.TYPE, Kind.HEAR, Kind.SPELL};
        for (int i = 0; i < us.size(); i++) {
            Unit u = us.get(i);
            if (i % 2 == 0) l.add(word(u.words.get(r.nextInt(u.words.size())), k[i / 2 % k.length]));
            else if (!gaps(u).isEmpty()) l.add(gap(u, gaps(u).get(0)));
            if (i % 2 == 0) for (Phrase p : mixed(u.phrases)) if (addBuild(l, u, p.en(), p.ru(), i % 4 == 0 ? Kind.BUILD : Kind.HEAR_BUILD)) break;
        }
        return l;
    }

    /** Входной тест: пять заданий на уровень. */
    List<Task> probe(Course.Level v) {
        List<Task> l = new ArrayList<>();
        List<Unit> us = mixed(v.units);
        l.add(word(pick(us.get(0)), Kind.PICK_RU));
        l.add(gap(us.get(1), (gaps(us.get(1)).isEmpty() ? us.get(1).gaps : gaps(us.get(1))).get(0)));
        l.add(word(pick(us.get(2)), Kind.PICK_EN));
        l.add(gap(us.get(3), (gaps(us.get(3)).isEmpty() ? us.get(3).gaps : gaps(us.get(3))).get(0)));
        for (Phrase p : mixed(us.get(4).phrases)) if (addBuild(l, us.get(4), p.en(), p.ru(), Kind.BUILD)) break;
        return l;
    }

    private Word pick(Unit u) {
        return u.words.get(r.nextInt(u.words.size()));
    }
}
