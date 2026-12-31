package com.retrotech.client.places;

import com.mojang.logging.LogUtils;
import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.places.Place;
import com.retrotech.places.PlaceNet;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Музыкальные места у игрока: список с сервера, правки (уходят сами, когда палец отпустил ползунок), файлы песен.
 * Скачанная песня остаётся в папке paranoid/places, поэтому качается один раз.
 */
public final class ClientPlaces {
    private static final long MAX_CACHE = 600L << 20;

    private static final Map<Integer, Place> ALL = new LinkedHashMap<>();
    private static boolean can, boss, known;
    private static List<PlaceNet.Friend> allowed = List.of();
    /** Часы сервера минус наши, мс. */
    private static long skew;
    private static long pausedAt;

    public static Collection<Place> all() { return ALL.values(); }
    public static Place get(int id) { return ALL.get(id); }
    public static boolean can() { return can; }
    public static boolean boss() { return boss; }
    /** Сервер знает про места (мод там есть и список пришёл). */
    public static boolean known() { return known; }
    public static List<PlaceNet.Friend> allowed() { return allowed; }
    public static boolean mine(Place p) { return boss || can && Minecraft.getInstance().player != null && p.owner.equals(Minecraft.getInstance().player.getUUID()); }

    public static long clock() { return Util.getMillis() + skew; }

    // ---------------------------------------------------------------- с сервера
    public static void on(CustomPacketPayload v) {
        if (v instanceof PlaceNet.All a) {
            skew = a.clock() - Util.getMillis();
            can = a.can();
            boss = a.boss();
            allowed = List.copyOf(a.allowed());
            known = true;
            ALL.clear();
            for (Place p : a.places()) ALL.put(p.id, p.copy());
            EDITS.clear();
        } else if (v instanceof PlaceNet.One o) {
            skew = o.clock() - Util.getMillis();
            Place p = o.place().copy(), now = ALL.get(p.id);
            if (now != null && EDITS.containsKey(p.id)) {                      // мы ещё двигаем ползунок: берём только то, что решает сервер
                now.base = p.base;
                Set<String> ready = new HashSet<>();
                for (Place.Song s : p.songs) if (s.ready()) ready.add(s.key());
                now.songs = now.songs.stream().map(s -> s.ready(ready.contains(s.key()))).toList();
            } else ALL.put(p.id, p);
        } else if (v instanceof PlaceNet.Gone g) {
            ALL.remove(g.place());
            EDITS.remove(g.place());
        } else if (v instanceof PlaceNet.Oops o) {
            oops = o.why();
            oopsAt = Util.getMillis();
        } else if (v instanceof PlaceNet.Want w) want(w);
        else if (v instanceof PlaceNet.Down d) down(d);
    }

    private static String oops;
    private static long oopsAt;
    /** Почему не вышло, пока это ещё к месту показывать; null — всё хорошо. */
    public static String oops() { return oops != null && Util.getMillis() - oopsAt < 9000 ? oops : null; }

    // ---------------------------------------------------------------- правки
    /** Место — когда его последний раз трогали. */
    private static final Map<Integer, Long> EDITS = new HashMap<>();

    /** Новое место вокруг игрока. */
    public static Place create(String name) {
        Minecraft mc = Minecraft.getInstance();
        Place p = new Place();
        do p.id = ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE); while (ALL.containsKey(p.id));
        p.name = name;
        p.dim = mc.level.dimension().location();
        here(p);
        if (RoomFinder.find(mc.level, mc.player.blockPosition(), p)) p.soft = 0;      // стоим в помещении — сразу оно и есть
        p.owner = mc.player.getUUID();
        p.ownerName = mc.player.getGameProfile().getName();
        p.color = COLORS[ALL.size() % COLORS.length];
        p.base = clock();
        ALL.put(p.id, p);
        touch(p);
        return p;
    }

    public static final int[] COLORS = {0xFFFA2D48, 0xFFFF9F0A, 0xFF30B0C7, 0xFF5E5CE6, 0xFF34C759, 0xFFFF6482, 0xFFAF52DE, 0xFF0A84FF};

    /** Середина круга — там, где стоит игрок. */
    public static void here(Place p) {
        var at = Minecraft.getInstance().player.blockPosition();
        p.dim = Minecraft.getInstance().level.dimension().location();
        p.x = at.getX();
        p.y = at.getY() + 1;
        p.z = at.getZ();
    }

    /** Место поменяли: на сервер уйдёт, когда на мгновение остановятся. */
    public static void touch(Place p) { EDITS.put(p.id, Util.getMillis()); }

    private static void flush(boolean now) {
        if (EDITS.isEmpty()) return;
        long t = Util.getMillis();
        for (var i = EDITS.entrySet().iterator(); i.hasNext(); ) {
            var e = i.next();
            if (!now && t - e.getValue() < 350) continue;
            Place p = ALL.get(e.getKey());
            i.remove();
            if (p != null) PacketDistributor.sendToServer(new PlaceNet.Save(p.copy()));
        }
    }

    public static void delete(Place p) {
        ALL.remove(p.id);
        EDITS.remove(p.id);
        PacketDistributor.sendToServer(new PlaceNet.Act(p.id, PlaceNet.Act.DELETE));
    }

    public static void skip(Place p, boolean next) {
        flush(true);
        PacketDistributor.sendToServer(new PlaceNet.Act(p.id, next ? PlaceNet.Act.NEXT : PlaceNet.Act.PREV));
    }

    public static void allow(PlaceNet.Friend f, boolean yes) { PacketDistributor.sendToServer(new PlaceNet.Allow(f, yes)); }

    // ---------------------------------------------------------------- выбор музыки
    /** Отпечаток — файл у нас: пригодится, когда сервер попросит песню. */
    private static final Map<String, Path> OWN = new HashMap<>();
    private static final Map<Path, String> KEYS = new HashMap<>();
    private static int picking;

    public static boolean busy(Place p) { return picking == p.id; }

    private static String sign(Path f) throws IOException {
        byte[] d = Files.readAllBytes(f);
        CRC32 c = new CRC32();
        c.update(d);
        return Integer.toHexString(d.length) + "-" + Long.toHexString(c.getValue());
    }

    /** Поставить песни: файлы читаются в фоне. Песни из сети и слишком большие пропускаются. */
    public static void pick(Place p, List<Track> tracks) {
        List<Track> l = new ArrayList<>();
        for (Track t : tracks) if (!t.stream() && !t.missing() && t.seconds() > 0 && l.size() < Place.MAX_SONGS) l.add(t);
        if (l.isEmpty()) {
            oops = "web";
            oopsAt = Util.getMillis();
            return;
        }
        picking = p.id;
        int id = p.id;
        Map<Path, String> had = new HashMap<>(KEYS);
        CompletableFuture.supplyAsync(() -> {
            List<Object[]> o = new ArrayList<>();
            for (Track t : l) try {
                long size = Files.size(t.path());
                if (size <= 0 || size > PlaceNet.MAX_FILE) continue;
                String k = had.get(t.path());
                o.add(new Object[] {t, k != null ? k : sign(t.path()), (int) size});
            } catch (IOException e) {
                LogUtils.getLogger().warn("Music places: cannot read {}", t.path());
            }
            return o;
        }, Util.ioPool()).thenAcceptAsync(o -> {
            if (picking == id) picking = 0;
            Place q = ALL.get(id);
            if (q == null) return;
            if (o.isEmpty()) {
                oops = "big";
                oopsAt = Util.getMillis();
                return;
            }
            Set<String> ready = new HashSet<>();
            for (Place.Song s : q.songs) if (s.ready()) ready.add(s.key());
            List<Place.Song> songs = new ArrayList<>();
            for (Object[] e : o) {
                Track t = (Track) e[0];
                String k = (String) e[1];
                OWN.put(k, t.path());
                KEYS.put(t.path(), k);
                if (songs.stream().noneMatch(s -> s.key().equals(k))) songs.add(new Place.Song(k, (int) e[2], cut(t.title()), cut(t.artist()), t.seconds(), ready.contains(k)));
            }
            q.songs = songs;
            touch(q);
        }, Minecraft.getInstance());
    }

    private static String cut(String s) { return s == null ? "" : s.length() > 90 ? s.substring(0, 90) : s; }

    /** Обложка песни, если она есть в нашей медиатеке. */
    public static String cover(Place.Song s) {
        for (Track t : Library.get().tracks) if (t.seconds() == s.seconds() && cut(t.title()).equals(s.title()) && cut(t.artist()).equals(s.artist())) return t.cover();
        return null;
    }

    // ---------------------------------------------------------------- отдаём песню серверу
    private static String upKey = "", upTitle = "";
    private static byte[] upData;
    private static int upOff;

    /** Что сейчас уходит на сервер: 0..1; -1 — ничего. */
    public static float uploading() { return upKey.isEmpty() ? -1 : upData == null ? 0 : upOff / (float) upData.length; }
    public static String uploadTitle() { return upTitle; }

    private static void want(PlaceNet.Want w) {
        upKey = w.key();
        upTitle = w.title();
        upData = null;
        upOff = 0;
        if (upKey.isEmpty()) return;
        Path known = OWN.get(upKey);
        List<Path> maybe = new ArrayList<>();
        if (known != null) maybe.add(known);
        else for (Track t : Library.get().tracks) if (!t.stream() && !t.missing() && cut(t.title()).equals(w.title())) maybe.add(t.path());
        String key = upKey;
        CompletableFuture.supplyAsync(() -> {
            for (Path f : maybe) try {
                if (Files.size(f) != w.size()) continue;
                byte[] d = Files.readAllBytes(f);
                CRC32 c = new CRC32();
                c.update(d);
                if (key.equals(Integer.toHexString(d.length) + "-" + Long.toHexString(c.getValue()))) return d;
            } catch (IOException ignored) {
                // файл убрали — ищем дальше
            }
            return null;
        }, Util.ioPool()).thenAcceptAsync(d -> {
            if (!key.equals(upKey) || Minecraft.getInstance().getConnection() == null) return;
            if (d == null) {
                PacketDistributor.sendToServer(new PlaceNet.Up(key, -1, new byte[0]));
                upKey = "";
            } else upData = d;
        }, Minecraft.getInstance());
    }

    private static void upload(Minecraft mc) {
        if (upData == null) return;
        for (int k = mc.hasSingleplayerServer() ? 16 : 1; k > 0 && upOff < upData.length; k--) {
            int n = Math.min(PlaceNet.CHUNK, upData.length - upOff);
            PacketDistributor.sendToServer(new PlaceNet.Up(upKey, upOff, Arrays.copyOfRange(upData, upOff, upOff + n)));
            upOff += n;
        }
        if (upOff >= upData.length) {
            upData = null;
            upKey = "";
        }
    }

    // ---------------------------------------------------------------- качаем песни
    private static final Map<String, Path> HAVE = new HashMap<>();
    /** Уже искали на диске и у себя в медиатеке: качать. */
    private static final Set<String> LOOKED = new HashSet<>(), LOOKING = new HashSet<>();
    private static String downKey;
    private static byte[] downData;
    private static int downHave;
    private static long downAt;

    private static Path folder() { return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid/places"); }

    /** Файл песни; null — его ещё нет (тогда он уже ищется или качается). */
    static Path file(Place.Song s) {
        Path f = HAVE.get(s.key());
        if (f != null) return f;
        if (!LOOKED.contains(s.key())) {
            look(s);
            return null;
        }
        long now = Util.getMillis();
        if (downKey != null && now - downAt < 8000) return null;               // по одной за раз
        downKey = s.key();
        downData = null;
        downHave = 0;
        downAt = now;
        PacketDistributor.sendToServer(new PlaceNet.Need(s.key()));
        return null;
    }

    static boolean has(Place.Song s) { return HAVE.containsKey(s.key()); }

    private static void look(Place.Song s) {
        if (!LOOKING.add(s.key())) return;
        Path saved = folder().resolve(s.key() + ".ogg"), own = OWN.get(s.key());
        List<Path> maybe = new ArrayList<>();
        if (own != null) maybe.add(own);
        maybe.add(saved);
        for (Track t : Library.get().tracks) if (!t.stream() && !t.missing() && t.seconds() == s.seconds() && cut(t.title()).equals(s.title())) maybe.add(t.path());
        CompletableFuture.supplyAsync(() -> {
            for (Path f : maybe) try {
                if (Files.isRegularFile(f) && Files.size(f) == s.size()) {
                    if (f == saved) Files.setLastModifiedTime(f, FileTime.fromMillis(System.currentTimeMillis()));
                    return f;
                }
            } catch (IOException ignored) {
                // нет — значит, скачаем
            }
            return null;
        }, Util.ioPool()).thenAcceptAsync(f -> {
            LOOKING.remove(s.key());
            LOOKED.add(s.key());
            if (f != null) HAVE.put(s.key(), f);
        }, Minecraft.getInstance());
    }

    /** Файл пропал или не играет: в следующий раз искать заново. */
    static void forget(Place.Song s) {
        HAVE.remove(s.key());
        LOOKED.remove(s.key());
    }

    private static void down(PlaceNet.Down c) {
        if (!c.key().equals(downKey) || c.size() <= 0 || c.size() > PlaceNet.MAX_FILE) return;
        if (c.off() == 0) {
            downData = new byte[c.size()];
            downHave = 0;
        }
        if (downData == null || c.off() != downHave || c.size() != downData.length || c.data().length > downData.length - downHave) return;
        System.arraycopy(c.data(), 0, downData, downHave, c.data().length);
        downHave += c.data().length;
        downAt = Util.getMillis();
        if (downHave < downData.length) return;
        String key = downKey;
        byte[] d = downData;
        downKey = null;
        downData = null;
        Path dir = folder();
        CompletableFuture.supplyAsync(() -> {
            try {
                CRC32 crc = new CRC32();
                crc.update(d);
                if (!key.endsWith("-" + Long.toHexString(crc.getValue()))) return null;
                Files.createDirectories(dir);
                Path t = dir.resolve(key + ".tmp"), f = dir.resolve(key + ".ogg");
                Files.write(t, d);
                Files.move(t, f, StandardCopyOption.REPLACE_EXISTING);
                trim(dir);
                return f;
            } catch (IOException e) {
                LogUtils.getLogger().warn("Music places: cannot keep a song: {}", e.toString());
                return null;
            }
        }, Util.ioPool()).thenAcceptAsync(f -> { if (f != null) HAVE.put(key, f); }, Minecraft.getInstance());
    }

    /** Самые давние песни уходят, когда их набралось много. */
    private static void trim(Path dir) throws IOException {
        List<Path> l;
        try (Stream<Path> s = Files.list(dir)) {
            l = new ArrayList<>(s.toList());
        }
        long sum = 0;
        Map<Path, Long> size = new HashMap<>(), used = new HashMap<>();
        for (Path f : l) {
            size.put(f, Files.size(f));
            used.put(f, Files.getLastModifiedTime(f).toMillis());
            sum += size.get(f);
        }
        l.sort(Comparator.comparingLong(used::get));
        for (Path f : l) {
            if (sum <= MAX_CACHE) return;
            sum -= size.get(f);
            Files.deleteIfExists(f);
        }
    }

    // ---------------------------------------------------------------- такт
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
        if (mc.isPaused()) {                                                   // пауза в своём мире: звук стоит — стоят и часы
            if (pausedAt == 0) pausedAt = Util.getMillis();
            return;
        }
        if (pausedAt != 0) {
            skew -= Util.getMillis() - pausedAt;
            pausedAt = 0;
        }
        flush(false);
        upload(mc);
        PlaceRadio.tick(mc);
        PlaceMarker.tick(mc);
    }

    public static void reset() {
        PlaceRadio.reset();
        PlaceMarker.cancel();
        PlaceBorder.clear();
        ALL.clear();
        EDITS.clear();
        HAVE.clear();
        LOOKED.clear();
        LOOKING.clear();
        can = boss = known = false;
        allowed = List.of();
        picking = 0;
        upKey = "";
        upData = null;
        downKey = null;
        downData = null;
        pausedAt = 0;
        oops = null;
    }

    private ClientPlaces() {}
}
