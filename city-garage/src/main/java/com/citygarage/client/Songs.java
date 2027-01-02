package com.citygarage.client;

import com.citygarage.net.Net;
import com.citygarage.radio.Air;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** Музыка игрока: та же папка paranoid/music, что у компьютеров и телефонов. Подпапка — отдельная станция. */
final class Songs {
    record Track(Path path, String station, String title, String artist, String album, int number, int ms, int size, String key) {
        Net.Item item() { return new Net.Item(2, key, cut(title), cut(artist), ms, size); }
        private static String cut(String s) { return s.length() > 90 ? s.substring(0, 90) : s; }
    }

    static List<Track> all = List.of();
    /** Станции правой ручки: всё подряд, папки, альбомы. */
    static List<String> stations = dial();
    static boolean scanning;
    /** Растёт, когда список обновился: окна пересобирают свои строки. */
    static int version;
    static final String ALBUM = "al:", ARTIST = "ar:", ROOT = "dir:";
    private static boolean scanned;

    private static List<String> dial() {
        List<String> l = new ArrayList<>(List.of(""));
        l.addAll(Air.STATIONS);
        return l;
    }

    private static Map<String, Track> byKey = Map.of();
    private static final Map<String, List<Track>> BAGS = new HashMap<>();
    private static final Random RND = new Random();
    private static final int MAX = 2000;

    static Path folder() {
        Path game = Minecraft.getInstance().gameDirectory.toPath(), now = game.resolve("paranoid").resolve("music"), old = game.resolve("lagoon").resolve("music");
        return !Files.exists(now) && Files.isDirectory(old) ? old : now;
    }

    static void open() {
        try {
            Files.createDirectories(folder());
        } catch (IOException ignored) {
        }
        Util.getPlatform().openPath(folder());
    }

    private static long looked;
    static void load() { if (!scanned) rescan(null); }
    /** Открыли список: вдруг песни только что положили. */
    static void look() { if (!scanning && (!scanned || Util.getMillis() - looked > 5000)) rescan(null); }

    private static final List<Runnable> AFTER = new ArrayList<>();
    static void rescanThen(Runnable r) { AFTER.add(r); }

    static void rescan(Runnable after) {
        if (scanning) return;
        scanning = scanned = true;
        Path dir = folder();
        CompletableFuture.supplyAsync(() -> scan(dir), Util.ioPool()).whenComplete((l, err) -> Minecraft.getInstance().execute(() -> {
            scanning = false;
            looked = Util.getMillis();
            Covers.refresh();
            if (l != null && !l.equals(all)) {
                all = l;
                version++;
                Map<String, Track> m = new HashMap<>();
                List<String> st = dial();
                for (Track t : l) {
                    m.putIfAbsent(t.key, t);
                    if (!t.station.isEmpty() && !st.contains(t.station)) st.add(t.station);
                }
                byKey = m;
                for (Track t : l) if (!t.album.isEmpty() && !st.contains(ALBUM + t.album)) st.add(ALBUM + t.album);
                stations = st;
                BAGS.clear();
            }
            if (after != null) after.run();
            List<Runnable> run = List.copyOf(AFTER);
            AFTER.clear();
            run.forEach(Runnable::run);
        }));
    }

    private static List<Track> scan(Path dir) {
        List<Track> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        List<Path> files;
        try (Stream<Path> s = Files.walk(dir, 5)) {
            files = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg") && Files.isRegularFile(p)).limit(MAX).toList();
        } catch (Exception e) {
            LogUtils.getLogger().warn("City Garage: cannot read {}", dir, e);
            return out;
        }
        for (Path p : files) {
            try {
                long size = Files.size(p);
                if (size < 200 || size > 512L << 20) continue;
                OggMeta m = OggMeta.read(p);
                if (m.ms < 1500) continue;
                Path rel = dir.relativize(p);
                String name = p.getFileName().toString(), title = m.title, artist = m.artist == null ? "" : m.artist;
                name = name.substring(0, name.length() - 4);
                if (title == null) {
                    int d = name.indexOf(" - ");
                    title = d > 0 ? name.substring(d + 3).strip() : name;
                    if (d > 0 && artist.isEmpty()) artist = name.substring(0, d).strip();
                }
                byte[] head;
                try (InputStream in = Files.newInputStream(p)) {
                    head = in.readNBytes(1 << 16);
                }
                out.add(new Track(p, rel.getNameCount() > 1 ? cut(rel.getName(0).toString()) : "", cut(title), cut(artist), m.album == null ? "" : cut(m.album), m.disc * 1000 + m.number, (int) Math.min(m.ms, Integer.MAX_VALUE), (int) size, key(size, head, head.length)));
            } catch (Exception e) {
                LogUtils.getLogger().warn("City Garage: skipped {}: {}", p.getFileName(), e.toString());
            }
        }
        out.sort(Comparator.comparing((Track t) -> t.station.toLowerCase(Locale.ROOT)).thenComparing(t -> t.artist.toLowerCase(Locale.ROOT)).thenComparing(t -> t.title.toLowerCase(Locale.ROOT)));
        return out;
    }

    static String cut(String s) { return s.length() > 90 ? s.substring(0, 90) : s; }

    /** Номер файла по размеру и началу: одинаковый у всех, у кого тот же файл. */
    static String key(long size, byte[] head, int n) {
        CRC32 crc = new CRC32();
        crc.update(head, 0, n);
        return Long.toHexString(size) + "-" + Long.toHexString(crc.getValue());
    }

    /** Файл с этим звуком на нашем компьютере: песня или своя реклама. */
    static Path file(String key) {
        Track t = byKey.get(key);
        Ads.Ad a = t == null ? Ads.get(key) : null;
        return t != null ? t.path : a != null ? a.path() : null;
    }

    /** Песни станции: всё подряд, папка, альбом (по порядку дорожек) или исполнитель. */
    static List<Track> of(String station) {
        if (station.isEmpty()) return all;
        if (station.startsWith(ALBUM)) {
            String a = station.substring(ALBUM.length());
            return all.stream().filter(t -> t.album.equals(a)).sorted(Comparator.comparingInt(Track::number).thenComparing(t -> t.title.toLowerCase(Locale.ROOT))).toList();
        }
        if (station.startsWith(ARTIST)) {
            String a = station.substring(ARTIST.length());
            return all.stream().filter(t -> t.artist.equals(a)).toList();
        }
        String dir = station.equals(ROOT) ? "" : station;
        return all.stream().filter(t -> t.station.equals(dir)).toList();
    }

    /** Как назвать станцию на шкале. */
    static String label(String station) {
        if (Air.is(station)) return Ui.tr("radio.city_garage.station." + station.substring(Air.FM.length()));
        String s = station.startsWith(ALBUM) ? station.substring(ALBUM.length()) : station.startsWith(ARTIST) ? station.substring(ARTIST.length()) : station;
        return station.isEmpty() ? Ui.tr("gui.city_garage.all") : station.equals(ROOT) ? Ui.tr("gui.city_garage.root") : !s.isEmpty() ? s : Ui.tr(station.startsWith(ALBUM) ? "gui.city_garage.no_album" : "gui.city_garage.no_artist");
    }
    static Track get(String key) { return byKey.get(key); }

    /** Следующая песня станции: все по разу, потом заново. */
    static Track next(String station, String last, int limit) {
        List<Track> pool = of(station).stream().filter(t -> t.size <= limit).toList();
        if (pool.isEmpty()) pool = all.stream().filter(t -> t.size <= limit).toList();
        if (pool.isEmpty()) return null;
        if (station.startsWith(ALBUM)) {                                      // альбом играет по порядку
            for (int i = 0; i < pool.size(); i++) if (pool.get(i).key.equals(last)) return pool.get((i + 1) % pool.size());
            return pool.get(0);
        }
        List<Track> bag = BAGS.computeIfAbsent(station, k -> new ArrayList<>());
        bag.retainAll(pool);
        if (bag.isEmpty()) {
            bag.addAll(pool);
            java.util.Collections.shuffle(bag, RND);
            if (bag.size() > 1 && bag.get(bag.size() - 1).key.equals(last)) bag.add(0, bag.remove(bag.size() - 1));
        }
        return bag.remove(bag.size() - 1);
    }

    /** Песню выбрали сами: в этот раз она уже не выпадет. */
    static void played(Track t) { for (List<Track> b : BAGS.values()) b.remove(t); }

    // ---------------------------------------------------------------- песни друзей (только в памяти)
    static final class Blob {
        final byte[] data;
        volatile int have;
        long used = Util.getMillis();
        Blob(int size) { data = new byte[size]; }
        boolean full() { return have >= data.length; }
    }

    private static final int KEEP = 48 << 20;
    private static final Map<String, Blob> BLOBS = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<String, Long> ASKED = new HashMap<>();

    static Blob blob(String key) { return BLOBS.get(key); }

    /** Попросить файл у сервера; повтор — если долго ничего не приходит. */
    static void need(Net.Item s) {
        if (s.size() > Net.MAX_SONG) return;
        Blob b = BLOBS.get(s.key());
        if (b != null && b.full()) return;
        long t = Util.getMillis();
        Long at = ASKED.get(s.key());
        if (at != null && t - Math.max(at, b == null ? 0 : b.used) < 6000) return;
        for (Map.Entry<String, Blob> e : BLOBS.entrySet()) if (!e.getValue().full() && !e.getKey().equals(s.key()) && t - e.getValue().used < 3000) return;      // сначала докачаем ту, что уже идёт
        ASKED.put(s.key(), t);
        BLOBS.remove(s.key());
        PacketDistributor.sendToServer(new Net.Need(s.key()));
    }

    static void chunk(Net.Down c) {
        if (c.size() <= 0 || c.size() > Net.MAX_SONG) return;
        Blob b = BLOBS.get(c.key());
        if (b == null || c.off() == 0 && b.data.length != c.size()) {
            if (c.off() != 0) return;
            BLOBS.put(c.key(), b = new Blob(c.size()));
            long sum = 0;
            for (Blob o : BLOBS.values()) sum += o.data.length;
            for (var i = BLOBS.entrySet().iterator(); sum > KEEP && BLOBS.size() > 2 && i.hasNext(); ) {
                var o = i.next();
                if (o.getValue() == b) continue;
                sum -= o.getValue().data.length;
                i.remove();
            }
        }
        if (c.off() != b.have || c.data().length > b.data.length - b.have) return;
        System.arraycopy(c.data(), 0, b.data, b.have, c.data().length);
        b.have += c.data().length;
        b.used = Util.getMillis();
    }

    // ---------------------------------------------------------------- отдаём свои песни
    private static final class Out {
        final String key;
        byte[] data;
        int off;
        Out(String key) { this.key = key; }
    }

    private static final ArrayDeque<Out> OUT = new ArrayDeque<>();

    static void give(String key) {
        Path file = file(key);
        if (file == null || OUT.stream().anyMatch(o -> o.key.equals(key))) return;
        Out o = new Out(key);
        OUT.add(o);
        CompletableFuture.supplyAsync(() -> {
            try {
                return Files.size(file) > Net.MAX_SONG ? new byte[0] : Files.readAllBytes(file);
            } catch (IOException e) {
                return new byte[0];
            }
        }, Util.ioPool()).thenAcceptAsync(b -> {
            if (b.length == 0) OUT.remove(o);
            else o.data = b;
        }, Minecraft.getInstance());
    }

    static void tick() {
        Out o = OUT.peek();
        if (o == null || o.data == null) return;
        int n = Math.min(Net.UP, o.data.length - o.off);
        PacketDistributor.sendToServer(new Net.Chunk(o.key, o.data.length, o.off, java.util.Arrays.copyOfRange(o.data, o.off, o.off + n)));
        o.off += n;
        if (o.off >= o.data.length) OUT.poll();
    }

    /** Вышли из мира. */
    static void clear() {
        OUT.clear();
        BLOBS.clear();
        ASKED.clear();
    }

    private Songs() {}
}
