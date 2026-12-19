package com.retrotech.client.os.apps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.client.os.OsDraw;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;

/** Заметки и папки игрока: .minecraft/paranoid/notes.json. Сохраняются с задержкой и при закрытии. */
final class Notes {
    static final class Note {
        long id;
        String folder = "";
        String text = "";
        boolean pinned;
        long created, modified;
        /** Удалена (лежит в «Недавно удалённых»); 0 — нет. */
        long deleted;

        String title() {
            int nl = text.indexOf('\n');
            String t = (nl < 0 ? text : text.substring(0, nl)).strip();
            if (t.startsWith("[ ] ") || t.startsWith("[x] ")) t = t.substring(4);
            return t;
        }

        /** Первая непустая строка после заголовка. */
        String preview() {
            String[] ls = text.split("\n");
            for (int i = 1; i < ls.length; i++) {
                String l = ls[i].strip();
                if (l.startsWith("[ ] ")) l = "○ " + l.substring(4);
                else if (l.startsWith("[x] ")) l = "● " + l.substring(4);
                if (!l.isEmpty()) return l;
            }
            return "";
        }

        int[] checks() {
            int all = 0, done = 0;
            for (String l : text.split("\n")) {
                if (l.startsWith("[ ] ")) all++;
                else if (l.startsWith("[x] ")) {
                    all++;
                    done++;
                }
            }
            return new int[] {done, all};
        }
    }

    private static final class Data {
        List<Note> notes = new ArrayList<>();
        List<String> folders = new ArrayList<>();
        long nextId = 1;
        boolean seeded;
    }

    static final String DEFAULT = "";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Pattern TAG = Pattern.compile("(?<![\\p{L}\\p{N}_])#([\\p{L}\\p{N}_]{1,24})");
    private static final long MONTH = 30L * 24 * 3600 * 1000;
    private static Data data;
    private static boolean dirty;
    private static long dirtyAt;
    static int version;

    private static Path file() {
        return com.retrotech.client.Profile.file("notes.json");
    }

    static Data d() {
        if (data == null) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                data = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.notes == null) data.notes = new ArrayList<>();
            if (data.folders == null) data.folders = new ArrayList<>();
            data.notes.removeIf(n -> n == null);
            for (Note n : data.notes) {
                if (n.text == null) n.text = "";
                if (n.folder == null) n.folder = DEFAULT;
                if (n.text.length() > NotesApp.MAX) n.text = n.text.substring(0, NotesApp.MAX);
                data.nextId = Math.max(data.nextId, n.id + 1);
            }
            long now = System.currentTimeMillis();
            data.notes.removeIf(n -> n.deleted > 0 && now - n.deleted > MONTH);
            if (!data.seeded) seed();
        }
        return data;
    }

    private static void seed() {
        data.seeded = true;
        long now = System.currentTimeMillis();
        Note a = add(DEFAULT, OsDraw.tr("os.retrotech.notes.seed1"));
        a.pinned = true;
        a.modified = a.created = now;
        Note b = add(DEFAULT, OsDraw.tr("os.retrotech.notes.seed2"));
        b.modified = b.created = now - 3600_000L * 26;
        Note c = add(DEFAULT, OsDraw.tr("os.retrotech.notes.seed3"));
        c.modified = c.created = now - 3600_000L * 24 * 4;
        touch();
    }

    static List<Note> all() {
        return d().notes;
    }

    static List<String> folders() {
        return d().folders;
    }

    static Note add(String folder, String text) {
        Note n = new Note();
        n.id = d().nextId++;
        n.folder = folder;
        n.text = text;
        n.created = n.modified = System.currentTimeMillis();
        d().notes.add(n);
        touch();
        return n;
    }

    static void touch() {
        dirty = true;
        dirtyAt = System.nanoTime();
        version++;
    }

    static void flushNow() {
        if (dirty) save();
    }

    static void reload() {
        data = null;
        dirty = false;
        version++;
    }

    /** Сохранить, если что-то поменялось больше секунды назад (вызывается каждый кадр). */
    static void tick() {
        if (dirty && System.nanoTime() - dirtyAt > 1_000_000_000L) save();
    }

    static void save() {
        if (data == null) return;
        dirty = false;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("notes.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Exception e) {
            try {
                GSON.toJson(data, Files.newBufferedWriter(file(), StandardCharsets.UTF_8));
            } catch (Exception ignored) {
            }
        }
    }

    /** Теги (#слово) по всем живым заметкам, по частоте. */
    static List<String> tags() {
        Map<String, Integer> count = new LinkedHashMap<>();
        for (Note n : d().notes) {
            if (n.deleted > 0) continue;
            for (String t : tagsOf(n.text)) count.merge(t, 1, Integer::sum);
        }
        List<String> out = new ArrayList<>(count.keySet());
        out.sort((x, y) -> count.get(y) - count.get(x));
        return out;
    }

    static List<String> tagsOf(String text) {
        List<String> out = new ArrayList<>();
        Matcher m = TAG.matcher(text);
        while (m.find()) {
            String t = m.group(1).toLowerCase(Locale.ROOT);
            if (!out.contains(t)) out.add(t);
        }
        return out;
    }

    static boolean isTagStart(String s, int i) {
        if (s.charAt(i) != '#' || i + 1 >= s.length()) return false;
        if (i > 0) {
            char p = s.charAt(i - 1);
            if (Character.isLetterOrDigit(p) || p == '_') return false;
        }
        char c = s.charAt(i + 1);
        return Character.isLetterOrDigit(c) || c == '_';
    }

    private Notes() {}
}
