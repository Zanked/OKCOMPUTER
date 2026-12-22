package com.retrotech.games.engine;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Компьютер понарошку: тексты из файла перевода, звуки — в список, рекорды — в памяти. */
public class FakeHost implements Host {
    private static final String UI = "retrotech_games.ui.";
    private final Map<String, String> lang = new HashMap<>();
    private final Map<String, Boolean> flags = new HashMap<>();
    public final Map<String, Integer> numbers = new HashMap<>();
    public final List<Score> scores = new ArrayList<>();
    public final Map<Snd, Integer> heard = new HashMap<>();
    public final List<String> log = new ArrayList<>();
    public Track track;
    private final boolean ru;
    public double now;
    private final String game;

    public FakeHost(File langDir, String game, boolean ru) throws Exception {
        this.game = "retrotech_games." + game + ".";
        res = langDir.getParentFile();
        this.ru = ru;
        String s = Files.readString(new File(langDir, ru ? "ru_ru.json" : "en_us.json").toPath());
        Matcher m = Pattern.compile("\"((?:[^\"\\\\]|\\\\.)*)\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(s);
        while (m.find()) if ((m.group(1).startsWith(this.game) || m.group(1).startsWith(UI)) && !m.group(1).endsWith("." + game + ".name") && !m.group(1).endsWith("." + game + ".info"))
            lang.put(m.group(1), m.group(2).replace("\\n", "\n").replace("\\\"", "\"").replace("\\\\", "\\"));
    }

    /** Все ключи без приставок: свои у игры и общие. */
    public java.util.Set<String> keys() {
        java.util.Set<String> o = new java.util.TreeSet<>();
        for (String k : lang.keySet()) o.add(k.startsWith(game) ? k.substring(game.length()) : k.substring(UI.length()));
        return o;
    }

    @Override
    public String tr(String key, Object... args) {
        String t = lang.getOrDefault(game + key, lang.get(UI + key));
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

    private float hum, tone;

    @Override
    public void motor(float volume, float pitch) {
        if (Math.abs(volume - hum) < 0.004F && Math.abs(pitch - tone) < 0.01F) return;
        hum = volume;
        tone = pitch;
        log.add(String.format(java.util.Locale.ROOT, "%.3f MOTOR %.3f %.3f", now, volume, pitch));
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
    public int number(String name, int def) {
        return numbers.getOrDefault(name, def);
    }

    @Override
    public void number(String name, int def, int value) {
        numbers.put(name, value);
    }

    /** Сервер понарошку: куда уходят сообщения игры (null — связи нет) и что пришло в ответ. */
    public java.util.function.Consumer<byte[]> server;
    public final java.util.ArrayDeque<byte[]> inbox = new java.util.ArrayDeque<>();

    @Override
    public boolean online() {
        return server != null;
    }

    @Override
    public void send(byte[] m) {
        if (server != null) server.accept(m);
    }

    @Override
    public byte[] receive() {
        return inbox.poll();
    }

    private final File res;
    public final Map<String, byte[]> notes = new HashMap<>();

    @Override
    public java.io.InputStream open(String path) throws java.io.IOException {
        return new java.io.FileInputStream(new File(res, path));
    }

    @Override
    public byte[] note(String name) {
        return notes.get(name);
    }

    @Override
    public void note(String name, byte[] data) {
        notes.put(name, data);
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
