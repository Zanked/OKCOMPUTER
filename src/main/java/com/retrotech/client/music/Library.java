package com.retrotech.client.music;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * Музыкальная библиотека из папки {@code .minecraft/paranoid/music}: .ogg в корне и в подпапках (подпапка = плейлист).
 * Сканирование и декодирование обложек идут в фоне; текстуры создаются на потоке рендера.
 */
public final class Library {
    private static final Logger LOG = LogUtils.getLogger();
    public static final int COVER = 128;
    private static final int MAX_TRACKS = 2000;

    /** url — песня из YouTube (играет из сети), у локальных null. */
    /** disc — номер диска в альбоме (0 — не указан). */
    public record Track(Path path, String title, String artist, String album, String year, int number, int seconds,
                        String playlist, String cover, String url, int disc) {
        public Track(Path path, String title, String artist, String album, String year, int number, int seconds, String playlist, String cover) {
            this(path, title, artist, album, year, number, seconds, playlist, cover, null, 0);
        }

        public Track(Path path, String title, String artist, String album, String year, int number, int seconds, String playlist, String cover, String url) {
            this(path, title, artist, album, year, number, seconds, playlist, cover, url, 0);
        }

        public boolean stream() {
            return url != null;
        }

        /** Песня из плейлиста, файла которой на этом компьютере нет. */
        public boolean missing() {
            return url == null && !path.isAbsolute() && path.startsWith(GONE);
        }
    }

    /** «Имя - Topic» (авто-каналы YouTube Music) → «Имя». Тут, а не в Tube, чтобы не грузить библиотеку видео. */
    private static String topicless(String name) {
        if (name == null) return null;
        return name.endsWith(" - Topic") ? name.substring(0, name.length() - 8) : name;
    }

    private static final Path GONE = Path.of("missing");

    static Track missing(String title, String artist, int seconds) {
        return new Track(GONE.resolve(Integer.toHexString((title + "\n" + artist).hashCode())), title, artist, null, null, 0, seconds, null, null);
    }

    /** Песня из YouTube как трек медиатеки: обложка грузится из сети при первом показе. */
    public static Track stream(com.retrotech.tube.Tube.Vid v) {
        return new Track(Path.of("youtube", v.id()), v.title(), topicless(v.channel()), null, null, 0,
                (int) Math.max(0, Math.min(v.seconds(), 359999)), null, v.thumb() != null ? WEB + v.thumb() : null, v.url());
    }

    // ------------------------------------------------------------------ обложки из сети
    private static final String WEB = "web:";
    private static final int WEB_MAX = 160;
    /** Обложки из сети: свой кэш, чтобы пересканирование папки их не сбрасывало. Самые старые отдаются. */
    private static final LinkedHashMap<String, ResourceLocation> WEB_COVERS = new LinkedHashMap<>(64, 0.75F, true);
    private static final Map<String, int[]> WEB_PALETTES = new HashMap<>();
    private static final java.util.Set<String> WEB_LOADING = new java.util.HashSet<>(), WEB_FAILED = new java.util.HashSet<>();

    private static ResourceLocation webCover(String key) {
        ResourceLocation rl = WEB_COVERS.get(key);
        if (rl != null || WEB_LOADING.contains(key) || WEB_FAILED.contains(key)) return rl;
        WEB_LOADING.add(key);
        String url = key.substring(WEB.length());
        CompletableFuture.supplyAsync(() -> {
            try {
                byte[] data = com.retrotech.tube.Http.bytes(url, com.retrotech.tube.Http.BROWSER_UA, 15);
                Map<String, int[]> one = new HashMap<>();
                String k = decodeCover(data, one);
                return k != null ? one.get(k) : null;
            } catch (Exception e) {
                return null;
            }
        }, Util.backgroundExecutor()).whenComplete((px, err) -> Minecraft.getInstance().execute(() -> {
            WEB_LOADING.remove(key);
            if (px == null) {
                WEB_FAILED.add(key);
                return;
            }
            try {
                NativeImage ni = new NativeImage(COVER, COVER, false);
                for (int y = 0; y < COVER; y++) for (int x = 0; x < COVER; x++) ni.setPixelRGBA(x, y, px[y * COVER + x]);
                DynamicTexture tex = new DynamicTexture(ni);
                tex.setFilter(true, false);
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_cover/" + (coverSerial++));
                var tm = Minecraft.getInstance().getTextureManager();
                tm.register(id, tex);
                WEB_COVERS.put(key, id);
                WEB_PALETTES.put(key, extractPalette(px));
                while (WEB_COVERS.size() > WEB_MAX) {
                    var it = WEB_COVERS.entrySet().iterator();
                    var old = it.next();
                    it.remove();
                    WEB_PALETTES.remove(old.getKey());
                    tm.release(old.getValue());
                }
            } catch (Throwable t) {
                WEB_FAILED.add(key);
            }
        }));
        return null;
    }
    public record Album(String title, String artist, String year, List<Track> tracks, String cover) {
        /** В альбоме несколько дисков (по тегу DISCNUMBER) — тогда треки делятся на «Диск 1», «Диск 2»… */
        public boolean multiDisc() {
            int first = -1;
            for (Track t : tracks) {
                int d = Math.max(1, t.disc());
                if (first < 0) first = d;
                else if (d != first) return true;
            }
            return false;
        }
    }
    public record Artist(String name, List<Album> albums, List<Track> tracks, String cover) {}
    /** id: liked — любимые, own:N — свой плейлист, dir:имя — подпапка. */
    public record Playlist(String name, List<Track> tracks, String cover, String id) {}

    public final List<Track> tracks;
    public final List<Album> albums;
    public final List<Artist> artists;
    public final List<Playlist> playlists;

    private Library(List<Track> tracks, List<Album> albums, List<Artist> artists, List<Playlist> playlists) {
        this.tracks = tracks;
        this.albums = albums;
        this.artists = artists;
        this.playlists = playlists;
    }

    public static final Library EMPTY = new Library(List.of(), List.of(), List.of(), List.of());

    private static volatile Library current = EMPTY;
    private static volatile boolean scanning;
    private static final Map<String, ResourceLocation> COVERS = new HashMap<>();
    private static final Map<String, int[]> PALETTES = new HashMap<>();
    /** Цвета обложки по умолчанию (фиолетовый, розовый, оранжевый). */
    public static final int[] DEFAULT_PALETTE = {0xFF7C4DFF, 0xFFFF4F8B, 0xFFFF9A3C};
    private static int coverSerial;

    public static Library get() {
        return current;
    }

    public static boolean scanning() {
        return scanning;
    }

    public static Path folder() {
        Path game = Minecraft.getInstance().gameDirectory.toPath();
        Path now = game.resolve("paranoid").resolve("music"), old = game.resolve("lagoon").resolve("music");
        if (!java.nio.file.Files.exists(now) && java.nio.file.Files.isDirectory(old)) {   // ОС переименовали: переносим музыку
            try {
                java.nio.file.Files.createDirectories(now.getParent());
                java.nio.file.Files.move(old, now);
            } catch (java.io.IOException e) {
                return old;
            }
        }
        return now;
    }

    /** Текстура обложки или null (тогда рисуется обложка по умолчанию). */
    public static ResourceLocation cover(String key) {
        if (key == null) return null;
        if (key.startsWith(WEB)) return webCover(key);
        return COVERS.get(key);
    }

    /** Три характерных цвета обложки (ARGB) — для переливающегося фона «Сейчас играет». */
    public static int[] palette(String key) {
        int[] p = key == null ? null : key.startsWith(WEB) ? WEB_PALETTES.get(key) : PALETTES.get(key);
        return p != null ? p : DEFAULT_PALETTE;
    }

    /**
     * Самые «заметные» цвета картинки: цвета грубо квантуются, у каждого — вес (сколько пикселей × насыщенность),
     * берутся три непохожих друг на друга. Слишком тёмные и слишком светлые подтягиваются к середине.
     */
    static int[] extractPalette(int[] abgr) {
        Map<Integer, float[]> buckets = new HashMap<>();
        for (int c : abgr) {
            if ((c >>> 24) < 128) continue;
            int r = c & 0xFF, g = c >> 8 & 0xFF, b = c >> 16 & 0xFF;
            int key = (r >> 5) << 6 | (g >> 5) << 3 | (b >> 5);
            float max = Math.max(r, Math.max(g, b)) / 255F, min = Math.min(r, Math.min(g, b)) / 255F;
            float sat = max <= 0 ? 0 : (max - min) / max;
            float[] acc = buckets.computeIfAbsent(key, k -> new float[5]);
            acc[0] += r;
            acc[1] += g;
            acc[2] += b;
            acc[3] += 1;
            acc[4] += 0.15F + sat * (0.4F + max);
        }
        java.util.List<float[]> list = new java.util.ArrayList<>(buckets.values());
        list.sort((a, b2) -> Float.compare(b2[4], a[4]));
        int[] out = new int[3];
        int n = 0;
        for (float[] a : list) {
            int r = (int) (a[0] / a[3]), g = (int) (a[1] / a[3]), b = (int) (a[2] / a[3]);
            boolean distinct = true;
            for (int i = 0; i < n; i++) {
                int o = out[i];
                int dr = (o >> 16 & 0xFF) - r, dg = (o >> 8 & 0xFF) - g, db = (o & 0xFF) - b;
                if (dr * dr + dg * dg + db * db < 70 * 70) distinct = false;
            }
            if (!distinct) continue;
            out[n++] = balance(r, g, b);
            if (n == 3) break;
        }
        for (int i = n; i < 3; i++) out[i] = n == 0 ? DEFAULT_PALETTE[i] : shift(out[i - 1], i);
        return out;
    }

    private static int balance(int r, int g, int b) {
        float l = (0.3F * r + 0.59F * g + 0.11F * b) / 255F;
        float t = l < 0.22F ? (0.22F - l) * 1.6F : l > 0.82F ? -(l - 0.82F) * 1.6F : 0;
        int target = t > 0 ? 255 : 0;
        float k = Math.abs(t);
        return 0xFF000000 | (int) (r + (target - r) * k) << 16 | (int) (g + (target - g) * k) << 8 | (int) (b + (target - b) * k);
    }

    /** Ещё один цвет, если на обложке их мало: соседний по оттенку. */
    private static int shift(int c, int i) {
        int r = c >> 16 & 0xFF, g = c >> 8 & 0xFF, b = c & 0xFF;
        return i == 1 ? 0xFF000000 | b << 16 | r << 8 | g : 0xFF000000 | (255 - r) / 2 + r / 3 << 16 | g / 2 << 8 | Math.min(255, b + 60);
    }

    public static void rescan() {
        if (scanning) return;
        scanning = true;
        CompletableFuture.supplyAsync(Library::scan, Util.backgroundExecutor())
                .whenComplete((res, err) -> Minecraft.getInstance().execute(() -> {
                    scanning = false;
                    if (err != null) {
                        LOG.warn("ParanoidOS: music scan failed", err);
                        return;
                    }
                    apply(res);
                }));
    }

    private record ScanResult(Library library, Map<String, int[]> images) {}

    private static ScanResult scan() {
        Path root = folder();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            LOG.warn("ParanoidOS: cannot create {}", root, e);
        }
        List<Path> files;
        try (Stream<Path> s = Files.walk(root, 2)) {
            files = s.filter(p -> Files.isRegularFile(p) && p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg"))
                    .sorted().limit(MAX_TRACKS).toList();
        } catch (IOException e) {
            files = List.of();
        }
        Songbook.preload();
        Map<String, int[]> images = new HashMap<>();
        Map<Path, String> folderCovers = new HashMap<>();
        List<Track> tracks = new ArrayList<>();
        for (Path f : files) {
            OggMeta m;
            try {
                m = OggMeta.read(f);
            } catch (Exception e) {
                LOG.warn("ParanoidOS: skipping {}: {}", f.getFileName(), e.getMessage());
                continue;
            }
            String cover = null;
            if (m.picture != null) cover = decodeCover(m.picture, images);
            if (cover == null) cover = folderCovers.computeIfAbsent(f.getParent(), dir -> folderCover(dir, images));
            String name = f.getFileName().toString();
            String title = m.title != null ? m.title : name.substring(0, name.length() - 4).replace('_', ' ');
            String playlist = f.getParent().equals(root) ? null : f.getParent().getFileName().toString();
            tracks.add(new Track(f, title, m.artist, m.album, m.year, m.number, (int) Math.min(m.seconds, 359999), playlist, cover, null, m.disc));
        }
        return new ScanResult(build(tracks), images);
    }

    private static String folderCover(Path dir, Map<String, int[]> images) {
        if (dir == null) return null;
        for (String n : new String[] {"cover.png", "cover.jpg", "cover.jpeg", "folder.jpg", "folder.png", "front.jpg", "front.png"}) {
            Path p = dir.resolve(n);
            if (Files.isRegularFile(p)) {
                try {
                    if (Files.size(p) > (16 << 20)) continue;
                    String key = decodeCover(Files.readAllBytes(p), images);
                    if (key != null) return key;
                } catch (IOException ignored) {
                }
            }
        }
        return "";                                       // кэш «обложки нет»
    }

    private static final Comparator<String> CI = Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER);

    private static Library build(List<Track> raw) {
        List<Track> tracks = new ArrayList<>();
        for (Track t : raw) tracks.add(t.cover() != null && t.cover().isEmpty()
                ? new Track(t.path(), t.title(), t.artist(), t.album(), t.year(), t.number(), t.seconds(), t.playlist(), null, t.url(), t.disc()) : t);
        List<Track> sorted = new ArrayList<>(tracks);
        sorted.sort(Comparator.comparing(Track::artist, CI).thenComparing(Track::album, CI)
                .thenComparingInt(t -> Math.max(1, t.disc())).thenComparingInt(Track::number).thenComparing(Track::title, CI));

        Map<String, List<Track>> byAlbum = new LinkedHashMap<>();
        for (Track t : sorted) byAlbum.computeIfAbsent(key(t.artist()) + "\u0000" + key(t.album()), k -> new ArrayList<>()).add(t);
        List<Album> albums = new ArrayList<>();
        for (List<Track> l : byAlbum.values()) {
            Track f = l.get(0);
            String year = l.stream().map(Track::year).filter(y -> y != null).findFirst().orElse(null);
            String cover = l.stream().map(Track::cover).filter(c -> c != null).findFirst().orElse(null);
            albums.add(new Album(f.album(), f.artist(), year, List.copyOf(l), cover));
        }
        albums.sort(Comparator.comparing(Album::artist, CI).thenComparing(Album::year, CI).thenComparing(Album::title, CI));

        Map<String, List<Album>> byArtist = new LinkedHashMap<>();
        for (Album a : albums) byArtist.computeIfAbsent(key(a.artist()), k -> new ArrayList<>()).add(a);
        List<Artist> artists = new ArrayList<>();
        for (List<Album> l : byArtist.values()) {
            List<Track> at = new ArrayList<>();
            for (Album a : l) at.addAll(a.tracks());
            String cover = l.stream().map(Album::cover).filter(c -> c != null).findFirst().orElse(null);
            artists.add(new Artist(l.get(0).artist(), List.copyOf(l), List.copyOf(at), cover));
        }

        Map<String, List<Track>> byFolder = new LinkedHashMap<>();
        for (Track t : tracks) if (t.playlist() != null) byFolder.computeIfAbsent(t.playlist(), k -> new ArrayList<>()).add(t);
        List<Playlist> playlists = new ArrayList<>();
        byFolder.forEach((n, l) -> playlists.add(new Playlist(n, List.copyOf(l),
                l.stream().map(Track::cover).filter(c -> c != null).findFirst().orElse(null), "dir:" + n)));
        playlists.sort(Comparator.comparing(Playlist::name, CI));
        return new Library(List.copyOf(sorted), List.copyOf(albums), List.copyOf(artists), List.copyOf(playlists));
    }

    private static String key(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    /** Декодирует JPEG/PNG через stb_image, уменьшает до 128x128 (по центру), скругляет углы. Ключ = хэш байтов. */
    private static String decodeCover(byte[] data, Map<String, int[]> images) {
        String key = Integer.toHexString(Arrays.hashCode(data)) + "_" + data.length;
        if (images.containsKey(key)) return key;
        ByteBuffer src = MemoryUtil.memAlloc(data.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            src.put(data).flip();
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), c = stack.mallocInt(1);
            ByteBuffer img = STBImage.stbi_load_from_memory(src, w, h, c, 4);
            if (img == null) return null;
            try {
                images.put(key, scale(img, w.get(0), h.get(0)));
            } finally {
                STBImage.stbi_image_free(img);
            }
            return key;
        } catch (Throwable t) {
            return null;
        } finally {
            MemoryUtil.memFree(src);
        }
    }

    /** Усреднение по площади до COVERxCOVER (квадратная середина), результат ABGR как у NativeImage. */
    private static int[] scale(ByteBuffer img, int w, int h) {
        int side = Math.min(w, h), ox = (w - side) / 2, oy = (h - side) / 2;
        int[] out = new int[COVER * COVER];
        double step = side / (double) COVER;
        float r = COVER * 0.09F;
        for (int y = 0; y < COVER; y++) {
            int y0 = oy + (int) (y * step), y1 = Math.max(y0 + 1, oy + (int) ((y + 1) * step));
            for (int x = 0; x < COVER; x++) {
                int x0 = ox + (int) (x * step), x1 = Math.max(x0 + 1, ox + (int) ((x + 1) * step));
                long sr = 0, sg = 0, sb = 0, n = 0;
                for (int yy = y0; yy < y1; yy += Math.max(1, (y1 - y0) / 4)) {
                    for (int xx = x0; xx < x1; xx += Math.max(1, (x1 - x0) / 4)) {
                        int i = (yy * w + xx) * 4;
                        sr += img.get(i) & 0xFF;
                        sg += img.get(i + 1) & 0xFF;
                        sb += img.get(i + 2) & 0xFF;
                        n++;
                    }
                }
                int a = (int) (255 * cornerAlpha(x, y, r));
                out[y * COVER + x] = a << 24 | (int) (sb / n) << 16 | (int) (sg / n) << 8 | (int) (sr / n);
            }
        }
        return out;
    }

    private static float cornerAlpha(int x, int y, float r) {
        float cx = x + 0.5F < r ? r : x + 0.5F > COVER - r ? COVER - r : x + 0.5F;
        float cy = y + 0.5F < r ? r : y + 0.5F > COVER - r ? COVER - r : y + 0.5F;
        float d = (float) Math.hypot(x + 0.5F - cx, y + 0.5F - cy);
        return Math.max(0, Math.min(1, r - d + 0.5F));
    }

    private static void apply(ScanResult res) {
        var tm = Minecraft.getInstance().getTextureManager();
        Map<String, ResourceLocation> keep = new HashMap<>();
        for (Map.Entry<String, int[]> e : res.images().entrySet()) {
            PALETTES.computeIfAbsent(e.getKey(), k -> extractPalette(e.getValue()));
            ResourceLocation old = COVERS.remove(e.getKey());
            if (old != null) {
                keep.put(e.getKey(), old);
                continue;
            }
            NativeImage ni = new NativeImage(COVER, COVER, false);
            int[] px = e.getValue();
            for (int y = 0; y < COVER; y++) for (int x = 0; x < COVER; x++) ni.setPixelRGBA(x, y, px[y * COVER + x]);
            DynamicTexture tex = new DynamicTexture(ni);
            tex.setFilter(true, false);
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_cover/" + (coverSerial++));
            tm.register(rl, tex);
            keep.put(e.getKey(), rl);
        }
        for (ResourceLocation unused : COVERS.values()) tm.release(unused);
        COVERS.clear();
        COVERS.putAll(keep);
        PALETTES.keySet().retainAll(keep.keySet());
        current = res.library();
        MusicPlayer.libraryChanged(res.library());
        Songbook.library();
    }

    public static String time(int seconds) {
        int s = Math.max(0, seconds);
        return s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                : String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
    }
}
