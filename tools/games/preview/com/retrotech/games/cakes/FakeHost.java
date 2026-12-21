package com.retrotech.games.cakes;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Компьютер понарошку: тексты из файла перевода, звуки — в список, рекорды — в памяти. */
class FakeHost implements Host {
    private final Map<String, String> lang = new HashMap<>();
    private final Map<String, Boolean> flags = new HashMap<>();
    final List<Score> scores = new ArrayList<>();
    final Map<Snd, Integer> heard = new HashMap<>();
    final List<String> log = new ArrayList<>();
    Track track;
    private final boolean ru;
    double now;

    FakeHost(File langDir, boolean ru) throws Exception {
        this.ru = ru;
        String s = Files.readString(new File(langDir, ru ? "ru_ru.json" : "en_us.json").toPath());
        Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(s);
        while (m.find()) if (m.group(1).startsWith("retrotech_games.cakes.") && !m.group(1).endsWith(".cakes.name") && !m.group(1).endsWith(".cakes.info")) lang.put(m.group(1), m.group(2).replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\"));
    }

    java.util.Set<String> keys() {
        return lang.keySet();
    }

    @Override
    public String tr(String key, Object... args) {
        String t = lang.get("retrotech_games.cakes." + key);
        if (t == null) throw new IllegalStateException("нет перевода " + key);
        return args.length == 0 ? t : String.format(t, args);
    }

    @Override
    public boolean russian() {
        return ru;
    }

    @Override
    public void sound(Snd s, float volume, float pitch) {
        heard.merge(s, 1, Integer::sum);
        log.add(String.format(java.util.Locale.ROOT, "%.3f %s %.2f %.2f", now, s, volume, pitch));
    }

    @Override
    public void music(Track t) {
        if (t != track) log.add(String.format(java.util.Locale.ROOT, "%.3f MUSIC %s", now, t));
        track = t;
    }

    @Override
    public List<Score> records() {
        return scores;
    }

    @Override
    public void submit(int coins, int shift) {
        scores.add(new Score(player(), coins, shift));
        scores.sort((a, b) -> b.coins() - a.coins());
        while (scores.size() > 5) scores.remove(5);
    }

    @Override
    public String player() {
        return "Zanked";
    }

    @Override
    public boolean flag(String name, boolean def) {
        return flags.getOrDefault(name, def);
    }

    @Override
    public void flag(String name, boolean def, boolean value) {
        flags.put(name, value);
    }
}
