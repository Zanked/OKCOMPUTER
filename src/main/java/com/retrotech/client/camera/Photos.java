package com.retrotech.client.camera;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Медиатека «Фото» — общая для компьютера и телефона, поэтому снимки на них всегда одни и те же: папка photos
 * (снимки фотоаппарата), screenshots (снимки экрана по F2) и photos/.trash («Недавно удалённые», 30 дней).
 * Избранное, сведения о месте съёмки и обои с фото — в paranoid/photos.json. Картинки грузятся и уменьшаются
 * в фоне, в видеокарту уходят по две за кадр; в памяти — только то, что недавно было на экране.
 */
public final class Photos {
    public enum Album { ALL, FAV, SHOTS, DELETED }

    /** Снимок: key — «p/имя» (фото), «s/имя» (снимок экрана) или «d/имя» (удалённое). */
    public record Item(String key, File file, long time) {
        public String name() {
            return file.getName();
        }

        public boolean deleted() {
            return key.startsWith("d/");
        }

        public boolean shot() {
            return key.startsWith("s/");
        }
    }

    /** Где и когда снят кадр. */
    public static final class Meta {
        public int x, y, z, tod;
        public long day;
        public String dim, biome, world, weather, filter;
        public boolean selfie;
    }

    private static final class Store {
        Set<String> fav = new LinkedHashSet<>();
        Map<String, Meta> meta = new HashMap<>();
        Map<String, String> trashFrom = new HashMap<>();
        Map<String, Long> trashAt = new HashMap<>();
        Map<String, String> pcWalls = new HashMap<>();
    }

    public static final String[] FILTERS = {"none", "pastel", "film", "mono", "sunset", "cool", "pixel"};
    private static final long DAY_MS = 86_400_000L;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Store store;
    /** Меняется при любом изменении медиатеки — экраны по нему обновляют списки. */
    public static int version;

    // ------------------------------------------------------------------ папки и списки
    public static File photosDir() {
        return new File(Minecraft.getInstance().gameDirectory, "photos");
    }

    private static File shotsDir() {
        return new File(Minecraft.getInstance().gameDirectory, "screenshots");
    }

    private static File trashDir() {
        return new File(photosDir(), ".trash");
    }

    private static final class Listing {
        long stamp = Long.MIN_VALUE, checkedAt;
        List<Item> items = List.of();
    }

    private static final Map<String, Listing> LISTS = new HashMap<>();

    private static List<Item> list(String prefix, File dir) {
        Listing l = LISTS.computeIfAbsent(prefix, k -> new Listing());
        long now = System.currentTimeMillis();
        if (now - l.checkedAt < 600) return l.items;                     // не чаще пары раз в секунду
        l.checkedAt = now;
        long stamp = dir.lastModified() ^ ((long) version << 40);
        if (stamp == l.stamp) return l.items;
        l.stamp = stamp;
        File[] fs = dir.listFiles((d, n) -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".png"));
        List<Item> out = new ArrayList<>();
        if (fs != null) for (File f : fs) if (f.isFile()) out.add(new Item(prefix + f.getName(), f, f.lastModified()));
        out.sort((a, b) -> Long.compare(b.time, a.time));
        l.items = out;
        return out;
    }

    /** Снимки альбома, свежие первыми. */
    public static List<Item> album(Album a) {
        return switch (a) {
            case ALL -> {
                List<Item> all = new ArrayList<>(list("p/", photosDir()));
                all.addAll(list("s/", shotsDir()));
                all.sort((x, y) -> Long.compare(y.time, x.time));
                yield all;
            }
            case FAV -> {
                List<Item> f = new ArrayList<>();
                for (Item i : album(Album.ALL)) if (fav(i)) f.add(i);
                yield f;
            }
            case SHOTS -> list("s/", shotsDir());
            case DELETED -> {
                purgeOld();
                yield list("d/", trashDir());
            }
        };
    }

    /** Сколько снимков сделано фотоаппаратом. */
    public static int cameraCount() {
        return list("p/", photosDir()).size();
    }

    public static int count(Album a) {
        return album(a).size();
    }

    // ------------------------------------------------------------------ избранное, удаление
    public static boolean fav(Item i) {
        return store().fav.contains(i.key());
    }

    public static void toggleFav(Item i) {
        if (i.deleted()) return;
        if (!store().fav.remove(i.key())) store().fav.add(i.key());
        changed();
    }

    /** В «Недавно удалённые» (через 30 дней — насовсем). Возвращает false, если файл не сдвинулся. */
    public static boolean delete(Item i) {
        if (i.deleted()) return false;
        try {
            File dir = trashDir();
            Files.createDirectories(dir.toPath());
            File to = free(dir, i.name());
            Files.move(i.file().toPath(), to.toPath());
            store().fav.remove(i.key());
            store().trashFrom.put(to.getName(), i.shot() ? "s" : "p");
            store().trashAt.put(to.getName(), System.currentTimeMillis());
            Meta m = store().meta.remove(i.name());
            if (m != null) store().meta.put(to.getName(), m);
            changed();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean restore(Item i) {
        if (!i.deleted()) return false;
        try {
            boolean shot = "s".equals(store().trashFrom.get(i.name()));
            File dir = shot ? shotsDir() : photosDir();
            Files.createDirectories(dir.toPath());
            File to = free(dir, i.name());
            Files.move(i.file().toPath(), to.toPath());
            store().trashFrom.remove(i.name());
            store().trashAt.remove(i.name());
            Meta m = store().meta.remove(i.name());
            if (m != null) store().meta.put(to.getName(), m);
            changed();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void purge(Item i) {
        if (!i.deleted()) return;
        try {
            Files.deleteIfExists(i.file().toPath());
        } catch (Exception ignored) {
            // занят — удалится в следующий раз
        }
        store().trashFrom.remove(i.name());
        store().trashAt.remove(i.name());
        store().meta.remove(i.name());
        changed();
    }

    /** Сколько дней осталось до окончательного удаления. */
    public static int daysLeft(Item i) {
        Long at = store().trashAt.get(i.name());
        long t = at == null ? i.time() : at;
        return (int) Math.max(0, 30 - (System.currentTimeMillis() - t) / DAY_MS);
    }

    private static long purgedAt;

    private static void purgeOld() {
        long now = System.currentTimeMillis();
        if (now - purgedAt < 60_000) return;
        purgedAt = now;
        for (Item i : list("d/", trashDir())) if (daysLeft(i) <= 0) purge(i);
    }

    private static File free(File dir, String name) {
        File f = new File(dir, name);
        String base = name.endsWith(".png") ? name.substring(0, name.length() - 4) : name;
        for (int k = 2; f.exists(); k++) f = new File(dir, base + "_" + k + ".png");
        return f;
    }

    static File freeIn(File dir, String base) {
        return free(dir, base + ".png");
    }

    // ------------------------------------------------------------------ сведения о снимке
    public static Meta meta(Item i) {
        return i.shot() ? null : store().meta.get(i.name());
    }

    static void putMeta(String name, Meta m) {
        if (m == null) return;
        store().meta.put(name, m);
        changed();
    }

    /** Сведения о кадре прямо сейчас (на главном потоке, в момент снимка). */
    static Meta here(boolean selfie) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return null;
        Meta m = new Meta();
        var p = mc.player.blockPosition();
        m.x = p.getX();
        m.y = p.getY();
        m.z = p.getZ();
        m.dim = mc.level.dimension().location().toString();
        m.biome = mc.level.getBiome(p).unwrapKey().map(k -> k.location().toString()).orElse("");
        m.day = mc.level.getDayTime() / 24000L + 1;
        m.tod = (int) (mc.level.getDayTime() % 24000L);
        m.weather = mc.level.isThundering() ? "thunder" : mc.level.isRaining() ? "rain" : "clear";
        if (mc.getSingleplayerServer() != null) m.world = mc.getSingleplayerServer().getWorldData().getLevelName();
        else if (mc.getCurrentServer() != null) m.world = mc.getCurrentServer().name;
        m.selfie = selfie;
        return m;
    }

    // ------------------------------------------------------------------ обои с фото
    /** Обои компьютера с этим снимком (ключ «x,y,z» блока) или null. */
    public static String pcWall(net.minecraft.core.BlockPos pos) {
        return store().pcWalls.get(wallKey(pos));
    }

    /** Компьютер в этом мире: «мир|x,y,z» (в разных мирах на тех же координатах — разные компьютеры). */
    private static String wallKey(net.minecraft.core.BlockPos pos) {
        return com.retrotech.client.Profile.key() + "|" + pos.getX() + "," + pos.getY() + "," + pos.getZ();
    }

    public static void setPcWall(net.minecraft.core.BlockPos pos, String key) {
        String k = wallKey(pos);
        if (key == null) {
            if (store().pcWalls.remove(k) == null) return;
        } else store().pcWalls.put(k, key);
        changed();
    }

    /** Файл по ключу (если он ещё на месте). */
    public static File fileOf(String key) {
        if (key == null || key.length() < 3) return null;
        File dir = key.startsWith("s/") ? shotsDir() : key.startsWith("d/") ? trashDir() : photosDir();
        File f = new File(dir, key.substring(2));
        return f.isFile() ? f : null;
    }

    // ------------------------------------------------------------------ хранение
    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid").resolve("photos.json");
    }

    private static Store store() {
        if (store != null) return store;
        try {
            Path f = file();
            if (Files.exists(f)) store = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Store.class);
        } catch (Exception ignored) {
            store = null;
        }
        if (store == null) store = new Store();
        if (store.fav == null) store.fav = new LinkedHashSet<>();
        if (store.meta == null) store.meta = new HashMap<>();
        if (store.trashFrom == null) store.trashFrom = new HashMap<>();
        if (store.trashAt == null) store.trashAt = new HashMap<>();
        if (store.pcWalls == null) store.pcWalls = new HashMap<>();
        return store;
    }

    static void changed() {
        version++;
        for (Listing l : LISTS.values()) l.checkedAt = 0;
        String json = GSON.toJson(store());
        Path f = file();
        POOL.execute(() -> {
            try {
                Files.createDirectories(f.getParent());
                Path tmp = f.resolveSibling("photos.json.tmp");
                Files.writeString(tmp, json, StandardCharsets.UTF_8);
                Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
                // запишется при следующем изменении
            }
        });
    }

    // ------------------------------------------------------------------ картинки
    private static final ExecutorService POOL = Executors.newFixedThreadPool(2, r -> {
        Thread t = new Thread(r, "RetroTech-photos");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });

    /** Загруженная картинка: текстура, её размер, когда появилась (для проявления). */
    public static final class Tex {
        public volatile ResourceLocation id;
        public volatile int w, h;
        volatile boolean failed;
        public volatile long readyAt;
        String tag;
    }

    private record Ready(Tex t, NativeImage img, Map<String, Tex> owner, String key) {}

    private static final ConcurrentLinkedQueue<Ready> READY = new ConcurrentLinkedQueue<>();
    private static final Map<String, Tex> THUMBS = new LinkedHashMap<>(64, 0.75F, true);
    private static final Map<String, Tex> BIG = new LinkedHashMap<>(8, 0.75F, true);
    private static final Map<String, Tex> FX = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<String, Tex> WALLS = new LinkedHashMap<>(8, 0.75F, true);
    private static int serial;
    private static long lastUpload;

    /** Квадратик для сетки (до 192 px по большей стороне). */
    public static Tex thumb(Item i) {
        return get(THUMBS, 160, i.key() + "@" + i.time(), i.file(), 192, -1);
    }

    /** Для просмотра (до 1280 px). */
    public static Tex big(Item i) {
        return get(BIG, 5, i.key() + "@" + i.time(), i.file(), 1280, -1);
    }

    /** Превью фильтра: маленькое для полоски (small) или крупное для просмотра. */
    public static Tex filtered(Item i, int filter, boolean small) {
        if (filter <= 0) return small ? thumb(i) : big(i);
        return get(FX, 24, i.key() + "@" + i.time() + "#" + filter + (small ? "s" : "b"), i.file(), small ? 128 : 960, filter);
    }

    private static Tex get(Map<String, Tex> cache, int max, String key, File file, int size, int filter) {
        upload();
        Tex t = cache.get(key);
        if (t != null) return t;
        Tex fresh = new Tex();
        fresh.tag = key;
        cache.put(key, fresh);
        while (cache.size() > max) {
            var it = cache.entrySet().iterator();
            Tex old = it.next().getValue();
            it.remove();
            if (old.id != null) Minecraft.getInstance().getTextureManager().release(old.id);
        }
        POOL.execute(() -> {
            try {
                NativeImage src = read(file);
                NativeImage img = shrink(src, size);
                if (img != src) src.close();
                if (filter > 0) applyFilter(img, filter);
                READY.add(new Ready(fresh, img, cache, key));
            } catch (Throwable e) {
                fresh.failed = true;
            }
        });
        return fresh;
    }

    private static NativeImage read(File f) throws java.io.IOException {
        try (InputStream in = Files.newInputStream(f.toPath())) {
            return NativeImage.read(in);
        }
    }

    /** Не больше двух текстур за ~3 мс — листание без рывков. */
    private static void upload() {
        if (READY.isEmpty()) return;
        long now = System.nanoTime();
        if (now - lastUpload < 3_000_000L) return;
        lastUpload = now;
        for (int k = 0; k < 2; k++) {
            Ready r = READY.poll();
            if (r == null) return;
            if (r.owner().get(r.key()) != r.t()) {                         // уже вытеснена из кеша
                r.img().close();
                continue;
            }
            try {
                DynamicTexture tex = new DynamicTexture(r.img());
                tex.setFilter(true, false);
                ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "photo/" + serial++);
                Minecraft.getInstance().getTextureManager().register(id, tex);
                r.t().w = r.img().getWidth();
                r.t().h = r.img().getHeight();
                r.t().id = id;
                r.t().readyAt = System.nanoTime();
            } catch (Throwable e) {
                r.t().failed = true;
                r.img().close();
            }
        }
    }

    /** Уменьшение усреднением (целый шаг), потом — до точного размера ближайшим. */
    static NativeImage shrink(NativeImage src, int max) {
        int w = src.getWidth(), h = src.getHeight();
        if (Math.max(w, h) <= max) return src;
        int k = Math.max(1, Math.max(w, h) / max);
        int nw = Math.max(1, w / k), nh = Math.max(1, h / k);
        NativeImage mid = new NativeImage(NativeImage.Format.RGBA, nw, nh, false);
        int n = k * k;
        for (int y = 0; y < nh; y++) {
            for (int x = 0; x < nw; x++) {
                int r = 0, g = 0, b = 0;
                for (int j = 0; j < k; j++) {
                    for (int i = 0; i < k; i++) {
                        int c = src.getPixelRGBA(x * k + i, y * k + j);
                        r += c & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += (c >> 16) & 0xFF;
                    }
                }
                mid.setPixelRGBA(x, y, 0xFF000000 | (b / n) << 16 | (g / n) << 8 | (r / n));
            }
        }
        if (Math.max(nw, nh) <= max) return mid;
        float s = max / (float) Math.max(nw, nh);
        int fw = Math.max(1, Math.round(nw * s)), fh = Math.max(1, Math.round(nh * s));
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, fw, fh, false);
        for (int y = 0; y < fh; y++) for (int x = 0; x < fw; x++) out.setPixelRGBA(x, y, mid.getPixelRGBA(Math.min(nw - 1, (int) (x / s)), Math.min(nh - 1, (int) (y / s))));
        mid.close();
        return out;
    }

    // ------------------------------------------------------------------ фильтры
    /** Пастель, плёнка, ч/б, закат, холод, пиксели — на процессоре, в фоне; на исходный файл не влияют. */
    static void applyFilter(NativeImage img, int f) {
        int w = img.getWidth(), h = img.getHeight();
        if (FILTERS[f].equals("pixel")) {
            pixelate(img, Math.max(2, Math.max(w, h) / 110));
            return;
        }
        float cx = w / 2F, cy = h / 2F, rr = cx * cx + cy * cy;
        for (int y = 0; y < h; y++) {
            float fy = y / (float) Math.max(1, h - 1);
            for (int x = 0; x < w; x++) {
                int c = img.getPixelRGBA(x, y);
                float r = c & 0xFF, g = (c >> 8) & 0xFF, b = (c >> 16) & 0xFF;
                float l = 0.299F * r + 0.587F * g + 0.114F * b;
                switch (FILTERS[f]) {
                    case "pastel" -> {
                        r = (l + (r - l) * 0.7F) * 0.8F + 52;
                        g = (l + (g - l) * 0.7F) * 0.8F + 44;
                        b = (l + (b - l) * 0.7F) * 0.8F + 50;
                    }
                    case "film" -> {
                        float dx = x - cx, dy = y - cy, v = 1 - 0.38F * (dx * dx + dy * dy) / rr;
                        int n = ((x * 73856093) ^ (y * 19349663)) & 15;
                        r = (r * 1.05F * 0.9F + 20) * v + n - 7;
                        g = (g * 0.98F * 0.9F + 16) * v + n - 7;
                        b = (b * 0.86F * 0.9F + 14) * v + n - 7;
                    }
                    case "mono" -> {
                        float m = (l - 128) * 1.18F + 128;
                        r = g = b = m;
                    }
                    case "sunset" -> {
                        float k = 0.24F;
                        float tr = 255, tg = 110 + 60 * fy, tb = 150 - 110 * fy;
                        r = r * (1 - k) + tr * k;
                        g = g * (1 - k) + tg * k;
                        b = b * (1 - k) + tb * k;
                        r = l + (r - l) * 1.15F;
                        g = l + (g - l) * 1.15F;
                        b = l + (b - l) * 1.15F;
                    }
                    case "cool" -> {
                        r = (l + (r - l) * 0.85F) * 0.92F;
                        g = (l + (g - l) * 0.85F) * 0.98F + 6;
                        b = (l + (b - l) * 0.85F) * 1.06F + 16;
                    }
                    default -> {}
                }
                img.setPixelRGBA(x, y, 0xFF000000 | clamp(b) << 16 | clamp(g) << 8 | clamp(r));
            }
        }
    }

    /** «Пиксели»: крупные квадраты и чуть меньше оттенков — как картинка из игры. */
    private static void pixelate(NativeImage img, int k) {
        int w = img.getWidth(), h = img.getHeight();
        for (int by = 0; by < h; by += k) {
            for (int bx = 0; bx < w; bx += k) {
                int r = 0, g = 0, b = 0, n = 0;
                for (int y = by; y < Math.min(h, by + k); y++) {
                    for (int x = bx; x < Math.min(w, bx + k); x++) {
                        int c = img.getPixelRGBA(x, y);
                        r += c & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += (c >> 16) & 0xFF;
                        n++;
                    }
                }
                int pr = post(r / n), pg = post(g / n), pb = post(b / n);
                int col = 0xFF000000 | pb << 16 | pg << 8 | pr;
                for (int y = by; y < Math.min(h, by + k); y++) for (int x = bx; x < Math.min(w, bx + k); x++) img.setPixelRGBA(x, y, col);
            }
        }
    }

    private static int post(int v) {
        return Math.min(255, Math.round(v / 32F) * 32 + 8);
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : (int) v;
    }

    /** Сохранить копию с фильтром в полном размере (оригинал не трогаем). done получает новый снимок (или null). */
    public static void saveFiltered(Item i, int filter, java.util.function.Consumer<Item> done) {
        Meta m = meta(i);
        File dir = photosDir();
        POOL.execute(() -> {
            File out = null;
            try (NativeImage img = read(i.file())) {
                applyFilter(img, filter);
                String base = i.name().replaceAll("\\.png$", "") + "_" + FILTERS[filter];
                Files.createDirectories(dir.toPath());
                out = free(dir, base + ".png");
                img.writeToFile(out);
            } catch (Exception e) {
                out = null;
            }
            File saved = out;
            Minecraft.getInstance().execute(() -> {
                if (saved == null) {
                    done.accept(null);
                    return;
                }
                if (m != null) {
                    Meta c = GSON.fromJson(GSON.toJson(m), Meta.class);
                    c.filter = FILTERS[filter];
                    store().meta.put(saved.getName(), c);
                }
                changed();
                done.accept(new Item("p/" + saved.getName(), saved, saved.lastModified()));
            });
        });
    }

    // ------------------------------------------------------------------ обои
    /** Обои 480x320 из снимка (обрезка «по заполнению») и размытая копия для стекла. {обои, размытые} или null, пока готовятся. */
    private static String wallKeyCached;
    private static File wallFileCached;
    private static long wallCheckedAt;

    public static ResourceLocation[] wall(String key) {
        upload();
        long now = System.currentTimeMillis();
        if (!key.equals(wallKeyCached) || now - wallCheckedAt > 2000) {   // наличие файла — раз в 2 с, не каждый кадр
            wallKeyCached = key;
            wallFileCached = fileOf(key);
            wallCheckedAt = now;
        }
        File f = wallFileCached;
        if (f == null) return null;
        String k = key + "@" + f.lastModified();
        Tex sharp = WALLS.get(k), soft = WALLS.get(k + "#blur");
        if (sharp == null) {
            Tex a = new Tex(), b = new Tex();
            WALLS.put(k, a);
            WALLS.put(k + "#blur", b);
            while (WALLS.size() > 6) {
                var it = WALLS.entrySet().iterator();
                Tex old = it.next().getValue();
                it.remove();
                if (old.id != null) Minecraft.getInstance().getTextureManager().release(old.id);
            }
            POOL.execute(() -> {
                try (NativeImage src = read(f)) {
                    NativeImage w = cover(src, 480, 320);
                    NativeImage bl = blur(w);
                    READY.add(new Ready(a, w, WALLS, k));
                    READY.add(new Ready(b, bl, WALLS, k + "#blur"));
                } catch (Throwable e) {
                    a.failed = b.failed = true;
                }
            });
            return null;
        }
        if (sharp.id == null || soft == null || soft.id == null) return null;
        return new ResourceLocation[] {sharp.id, soft.id};
    }

    private static NativeImage cover(NativeImage src, int w, int h) {
        int sw = src.getWidth(), sh = src.getHeight();
        float s = Math.max(w / (float) sw, h / (float) sh);
        float ox = (sw - w / s) / 2, oy = (sh - h / s) / 2;
        int k = Math.max(1, (int) (1 / s));                                 // усреднение k x k — без «мусора» при сильном уменьшении
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int sx0 = Math.min(sw - k, Math.max(0, (int) (ox + x / s))), sy0 = Math.min(sh - k, Math.max(0, (int) (oy + y / s)));
                int r = 0, g = 0, b = 0;
                for (int j = 0; j < k; j++) {
                    for (int i = 0; i < k; i++) {
                        int c = src.getPixelRGBA(sx0 + i, sy0 + j);
                        r += c & 0xFF;
                        g += (c >> 8) & 0xFF;
                        b += (c >> 16) & 0xFF;
                    }
                }
                int n = k * k;
                out.setPixelRGBA(x, y, 0xFF000000 | (b / n) << 16 | (g / n) << 8 | (r / n));
            }
        }
        return out;
    }

    /** Снимок, обрезанный по центру до w x h, в ARGB (для «Пазлов»); done — в фоновом потоке, null — не открылся. */
    public static void pixels(Item i, int w, int h, java.util.function.Consumer<int[]> done) {
        POOL.execute(() -> {
            int[] px = null;
            try (NativeImage src = read(i.file()); NativeImage c = cover(src, w, h)) {
                px = new int[w * h];
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int v = c.getPixelRGBA(x, y);
                    px[y * w + x] = 0xFF000000 | (v & 0xFF) << 16 | v & 0xFF00 | v >> 16 & 0xFF;
                }
            } catch (Throwable e) {
                px = null;
            }
            done.accept(px);
        });
    }

    /** Размытие для «стекла»: уменьшить в 4 раза, три прохода коробкой, растянуть обратно. */
    private static NativeImage blur(NativeImage src) {
        int w = src.getWidth(), h = src.getHeight(), sw = w / 4, sh = h / 4;
        float[][] c = new float[3][sw * sh];
        for (int y = 0; y < sh; y++) {
            for (int x = 0; x < sw; x++) {
                float r = 0, g = 0, b = 0;
                for (int j = 0; j < 4; j++) {
                    for (int i = 0; i < 4; i++) {
                        int p = src.getPixelRGBA(x * 4 + i, y * 4 + j);
                        r += p & 0xFF;
                        g += (p >> 8) & 0xFF;
                        b += (p >> 16) & 0xFF;
                    }
                }
                c[0][y * sw + x] = r / 16;
                c[1][y * sw + x] = g / 16;
                c[2][y * sw + x] = b / 16;
            }
        }
        for (int pass = 0; pass < 3; pass++) for (float[] ch : c) box(ch, sw, sh, 3);
        NativeImage out = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) {
            float fy = Math.max(0, Math.min(sh - 1.001F, (y + 0.5F) / 4 - 0.5F));
            int y0 = (int) fy;
            float ty = fy - y0;
            for (int x = 0; x < w; x++) {
                float fx = Math.max(0, Math.min(sw - 1.001F, (x + 0.5F) / 4 - 0.5F));
                int x0 = (int) fx;
                float tx = fx - x0;
                int[] v = new int[3];
                for (int k = 0; k < 3; k++) {
                    float[] ch = c[k];
                    float a = ch[y0 * sw + x0] * (1 - tx) + ch[y0 * sw + x0 + 1] * tx;
                    float b = ch[(y0 + 1) * sw + x0] * (1 - tx) + ch[(y0 + 1) * sw + x0 + 1] * tx;
                    v[k] = clamp(a * (1 - ty) + b * ty);
                }
                out.setPixelRGBA(x, y, 0xFF000000 | v[2] << 16 | v[1] << 8 | v[0]);
            }
        }
        return out;
    }

    private static void box(float[] ch, int w, int h, int r) {
        float[] tmp = new float[ch.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float s = 0;
                int n = 0;
                for (int i = -r; i <= r; i++) {
                    int xx = x + i;
                    if (xx < 0 || xx >= w) continue;
                    s += ch[y * w + xx];
                    n++;
                }
                tmp[y * w + x] = s / n;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float s = 0;
                int n = 0;
                for (int j = -r; j <= r; j++) {
                    int yy = y + j;
                    if (yy < 0 || yy >= h) continue;
                    s += tmp[yy * w + x];
                    n++;
                }
                ch[y * w + x] = s / n;
            }
        }
    }

    // ------------------------------------------------------------------ воспоминания
    /** Подборка для «Воспоминаний»: сначала избранное, потом свежие, до 12 кадров. */
    public static List<Item> memories() {
        List<Item> out = new ArrayList<>(album(Album.FAV));
        for (Item i : album(Album.ALL)) {
            if (out.size() >= 12) break;
            if (!out.contains(i)) out.add(i);
        }
        return out.size() > 12 ? out.subList(0, 12) : out;
    }

    private Photos() {}
}
