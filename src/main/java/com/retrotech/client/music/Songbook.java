package com.retrotech.client.music;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.retrotech.client.SaveIo;
import com.retrotech.client.music.Library.Playlist;
import com.retrotech.client.music.Library.Track;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Любимые песни, свои плейлисты и место, на котором остановились. Лежит рядом с песнями (paranoid/music/playlists.json)
 * и общее для всех миров, компьютеров и телефонов. Песня узнаётся по названию и исполнителю: файл можно переложить
 * в другую папку; пропавшая песня остаётся в списке серой и оживает, когда файл вернётся.
 */
public final class Songbook {
    private static final class Song {
        String title = "", artist = "";
        int seconds;

        Song() {}

        Song(Track t) {
            title = t.title();
            artist = t.artist() == null ? "" : t.artist();
            seconds = t.seconds();
        }

        String key() {
            return Songbook.key(title, artist);
        }
    }

    private static final class Own {
        int id;
        String name = "";
        List<Song> songs = new ArrayList<>();
    }

    private static final class Last {
        List<Song> queue = new ArrayList<>();
        int index;
        long ms;
        boolean shuffle, repeat;
    }

    private static final class Data {
        List<Song> liked = new ArrayList<>();
        List<Own> lists = new ArrayList<>();
        Last last;
    }

    public static final String LIKED = "liked";
    public static final int MAX_NAME = 28;
    private static final int MAX_SONGS = 2000, MAX_LISTS = 60, MAX_QUEUE = 300;
    private static final String OWN = "own:";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static Data data;
    private static boolean dirty;
    private static long dirtyAt;
    private static final java.util.Set<String> LIKES = new java.util.HashSet<>();

    // ---- готовые списки: пересобираются, когда меняется медиатека или сам список
    private static Library builtFrom;
    private static List<Playlist> built = List.of();
    private static Map<String, Track> byKey = Map.of();
    private static boolean stale = true;

    private static Path file() {
        return Library.folder().resolve("playlists.json");
    }

    private static String key(String title, String artist) {
        return (title == null ? "" : title.strip().toLowerCase(Locale.ROOT)) + "\n" + (artist == null ? "" : artist.strip().toLowerCase(Locale.ROOT));
    }

    /** Прочитано заранее вместе с медиатекой. */
    private static volatile Data ready;

    /** Фоновый поток: занятый или спящий диск отвечает и секунду — игра этого ждать не должна. */
    static void preload() {
        if (data == null && ready == null) ready = read();
    }

    private static Data read() {
        Path f = file();
        Data d = null;
        try {
            if (Files.exists(f)) d = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class);
        } catch (Exception e) {
            LogUtils.getLogger().warn("ParanoidOS: playlists.json is damaged, keeping it as playlists.broken.json");
            try {
                Files.copy(f, f.resolveSibling("playlists.broken.json"), StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
                // не скопировалось — что поделать
            }
        }
        return d == null ? new Data() : d;
    }

    private static Data d() {
        if (data != null) return data;
        data = ready != null ? ready : read();
        ready = null;
        if (data.liked == null) data.liked = new ArrayList<>();
        if (data.lists == null) data.lists = new ArrayList<>();
        data.lists.removeIf(o -> o == null);
        clean(data.liked);
        for (Own o : data.lists) {
            if (o.name == null) o.name = "";
            if (o.songs == null) o.songs = new ArrayList<>();
            clean(o.songs);
        }
        if (data.last != null) {
            if (data.last.queue == null) data.last.queue = new ArrayList<>();
            clean(data.last.queue);
        }
        LIKES.clear();
        for (Song s : data.liked) LIKES.add(s.key());
        stale = true;
        return data;
    }

    private static void clean(List<Song> l) {
        l.removeIf(s -> s == null || s.title == null);
        for (Song s : l) if (s.artist == null) s.artist = "";
    }

    private static void changed() {
        stale = true;
        save();
    }

    private static void save() {
        if (!dirty) dirtyAt = System.nanoTime();
        dirty = true;
    }

    // ------------------------------------------------------------------ списки
    /** «Любимые», свои плейлисты, потом подпапки. */
    public static List<Playlist> playlists() {
        Library lib = Library.get();
        Data d = d();
        if (!stale && lib == builtFrom) return built;
        stale = false;
        builtFrom = lib;
        Map<String, Track> m = new HashMap<>();
        for (Track t : lib.tracks) m.putIfAbsent(key(t.title(), t.artist()), t);
        byKey = m;
        List<Playlist> l = new ArrayList<>();
        l.add(list(com.retrotech.client.os.OsDraw.tr("os.retrotech.music.liked"), d.liked, LIKED));
        for (Own o : d.lists) l.add(list(o.name, o.songs, OWN + o.id));
        l.addAll(lib.playlists);
        return built = List.copyOf(l);
    }

    private static Playlist list(String name, List<Song> songs, String id) {
        List<Track> l = new ArrayList<>(songs.size());
        String cover = null;
        for (Song s : songs) {
            Track t = byKey.get(s.key());
            if (t == null) t = Library.missing(s.title, s.artist.isEmpty() ? null : s.artist, s.seconds);
            else if (cover == null) cover = t.cover();
            l.add(t);
        }
        return new Playlist(name, List.copyOf(l), cover, id);
    }

    public static Playlist find(String id) {
        for (Playlist p : playlists()) if (p.id().equals(id)) return p;
        return null;
    }

    /** Свой плейлист, который можно переименовать и удалить. */
    public static boolean own(Playlist p) {
        return p != null && p.id().startsWith(OWN);
    }

    private static Own own(String id) {
        for (Own o : d().lists) if ((OWN + o.id).equals(id)) return o;
        return null;
    }

    public static boolean liked(Track t) {
        d();
        return t != null && !t.stream() && LIKES.contains(key(t.title(), t.artist()));
    }

    public static void like(Track t) {
        if (t == null || t.stream()) return;
        String k = key(t.title(), t.artist());
        if (!d().liked.removeIf(s -> s.key().equals(k))) {
            if (d().liked.size() >= MAX_SONGS) return;
            d().liked.add(0, new Song(t));
            LIKES.add(k);
        } else LIKES.remove(k);
        changed();
    }

    /** Новый пустой плейлист; возвращает его id или null, если их уже слишком много. */
    public static String create(String name) {
        Data d = d();
        if (d.lists.size() >= MAX_LISTS) return null;
        Own o = new Own();
        for (Own x : d.lists) o.id = Math.max(o.id, x.id);
        o.id++;
        o.name = name;
        d.lists.add(o);
        changed();
        return OWN + o.id;
    }

    /** Свободное имя вида «Плейлист 2». */
    public static String freeName() {
        for (int i = 1; ; i++) {
            String n = com.retrotech.client.os.OsDraw.tr("os.retrotech.music.new_name", i);
            boolean busy = false;
            for (Own o : d().lists) busy |= o.name.equalsIgnoreCase(n);
            if (!busy) return n;
        }
    }

    public static void rename(String id, String name) {
        Own o = own(id);
        String n = name.strip();
        if (o == null || n.isEmpty()) return;
        o.name = n.length() > MAX_NAME ? n.substring(0, MAX_NAME) : n;
        changed();
    }

    public static void delete(String id) {
        Own o = own(id);
        if (o == null) return;
        d().lists.remove(o);
        changed();
    }

    public static void add(String id, Track t) {
        Own o = own(id);
        if (o == null || t == null || t.stream() || o.songs.size() >= MAX_SONGS) return;
        String k = key(t.title(), t.artist());
        for (Song s : o.songs) if (s.key().equals(k)) return;            // уже там
        o.songs.add(new Song(t));
        changed();
    }

    /** Убрать песню из «Любимых» или своего плейлиста. */
    public static void remove(String id, Track t) {
        if (t == null) return;
        if (LIKED.equals(id)) {
            if (liked(t)) like(t);
            return;
        }
        Own o = own(id);
        String k = key(t.title(), t.artist());
        if (o != null && o.songs.removeIf(s -> s.key().equals(k))) changed();
    }

    // ------------------------------------------------------------------ место, на котором остановились
    private static boolean restored;

    /** Медиатеку прочитали: если ещё ничего не играло — вернуть прошлую песню на паузе. */
    static void library() {
        if (restored) return;
        Data d = d();
        if (Library.get().tracks.isEmpty()) return;
        restored = true;
        Last l = d.last;
        if (l == null || l.queue.isEmpty() || MusicPlayer.current() != null) return;
        playlists();
        List<Track> q = new ArrayList<>();
        int index = -1;
        for (int i = 0; i < l.queue.size(); i++) {
            Track t = byKey.get(l.queue.get(i).key());
            if (t == null) continue;
            if (i == l.index) index = q.size();
            q.add(t);
        }
        if (index >= 0) MusicPlayer.restore(q, index, l.ms, l.shuffle, l.repeat);
    }

    private static String seen = "";
    private static long seenAt;

    /** Каждый тик: запомнить место (на паузе — сразу, во время песни — раз в 15 секунд) и дописать файл. */
    public static void tick() {
        long now = System.nanoTime();
        Track t = MusicPlayer.current();
        if (t != null && !t.stream()) {
            boolean play = MusicPlayer.playing();
            if (play ? now - seenAt > 15_000_000_000L : now - seenAt > 1_000_000_000L) {
                seenAt = now;
                remember();
            }
        }
        if (dirty && now - dirtyAt > 2_000_000_000L) flush();
    }

    private static void remember() {
        if (!restored && MusicPlayer.current() == null) return;
        List<Track> q = MusicPlayer.queue();
        int index = MusicPlayer.index();
        if (index < 0 || index >= q.size()) return;
        long ms = MusicPlayer.positionMs(0);
        String sign = System.identityHashCode(q) + ":" + index + ":" + ms + MusicPlayer.shuffle() + MusicPlayer.repeat();
        if (sign.equals(seen)) return;
        seen = sign;
        Last l = new Last();
        int from = Math.max(0, Math.min(index - 50, q.size() - MAX_QUEUE)), to = Math.min(q.size(), from + MAX_QUEUE);
        for (int i = from; i < to; i++) {
            Track t = q.get(i);
            if (t.stream()) continue;
            if (i == index) l.index = l.queue.size();
            l.queue.add(new Song(t));
        }
        l.ms = ms;
        l.shuffle = MusicPlayer.shuffle();
        l.repeat = MusicPlayer.repeat();
        d().last = l;
        save();
    }

    public static void flush() {
        Track t = MusicPlayer.current();
        if (t != null && !t.stream()) remember();
        if (!dirty || data == null) return;
        dirty = false;
        SaveIo.write(file(), GSON.toJson(data));
    }

    /** Для проверок. */
    public static String lastSong() {
        return d().last == null || d().last.queue.isEmpty() ? "none" : d().last.queue.get(d().last.index).title + " at " + d().last.ms;
    }

    private Songbook() {}
}
