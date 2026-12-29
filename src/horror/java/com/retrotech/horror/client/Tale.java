package com.retrotech.horror.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.client.Profile;
import com.retrotech.client.SaveIo;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Чья-то история: докуда пройдена игра, что уже прислали и сказали. Свой файл в каждом мире, лежит у игрока. */
final class Tale {
    /** Следующий запуск (0..7) и пройдена ли игра до конца. */
    int run;
    boolean done;
    float volume = 0.8F, sense = 1;
    boolean jumps = true;
    /** Как часто пугать вне игры: 0 — никогда, 1 — редко, 2 — обычно, 3 — часто. */
    int haunt = 2;

    /** Сколько тиков до следующей странности; что было в прошлый раз. */
    int wait = 4000;
    String before = "";
    int calls, talks, letters, photos, plain;
    List<Say> chat = new ArrayList<>();
    List<Letter> mail = new ArrayList<>();
    int unread;
    long nextId = 1;

    /** Строка переписки: 0 — он, 1 — игрок. Вид и поля — как у сообщений «Чирика». */
    static final class Say {
        long id, time;
        boolean mine;
        int kind;
        String text = "";
        int[] ints = {};
        String[] strs = {};
        int react = -1;
    }

    static final class Letter {
        long id, time, day;
        int n, tod, box;
        boolean read, star;
        String name = "";
    }

    private static final Gson GSON = new GsonBuilder().create();
    private static Tale now;
    private static int version = -1;
    private transient Path file;

    static Tale get() {
        if (now != null && version == Profile.version) return now;
        Path f = Profile.file("horror.json");
        if (now != null && !f.equals(now.file)) now.save();          // тот же файл — его только что привезли из мира, старым не затираем
        version = Profile.version;
        Tale t = null;
        try {
            if (Files.exists(f)) t = GSON.fromJson(Files.readString(f), Tale.class);
        } catch (Exception ignored) {
            // файл испорчен — история начнётся сначала
        }
        if (t == null) t = new Tale();
        if (t.chat == null) t.chat = new ArrayList<>();
        if (t.mail == null) t.mail = new ArrayList<>();
        t.chat.removeIf(s -> s == null || s.text == null || s.ints == null || s.strs == null);
        t.mail.removeIf(s -> s == null || s.name == null);
        t.run = Math.max(0, Math.min(Game.RUNS, t.run));
        t.haunt = Math.max(0, Math.min(3, t.haunt));
        t.file = f;
        return now = t;
    }

    /** Вышли из мира: дописать и забыть. */
    static void forget() {
        if (now != null) now.save();
        now = null;
        version = -1;
    }

    /** Запуск закончен: первая странность — уже скоро. */
    void played() {
        wait = Math.min(wait, 1500);
    }

    /** Началось ли всё это. */
    boolean awake() {
        return run > 0 && haunt > 0;
    }

    void save() {
        if (file == null) return;
        String s = GSON.toJson(this);
        SaveIo.write(file, s);
    }
}
