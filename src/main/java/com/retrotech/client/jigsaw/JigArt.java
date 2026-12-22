package com.retrotech.client.jigsaw;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.client.Profile;
import com.retrotech.client.camera.PhotoDraw;
import com.retrotech.client.camera.Photos;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Sprite;
import com.retrotech.jigsaw.JigBoard;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Картинки «Пазлов»: чтение, нарезка в фоне и текстуры. Ключ «b:имя» — готовая из мода, «m:отпечаток» — свой снимок
 * или присланный другом (лежит в paranoid/jigsaw, поэтому не пропадёт, даже если само фото удалить).
 */
final class JigArt {
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RetroTech-jigsaw");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY + 1);
        return t;
    });
    private static int serial;
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();

    // ------------------------------------------------------------------ язык и файлы
    private static int lang = -1;
    private static long langAt;

    static boolean ru() {
        long now = System.nanoTime();
        if (lang < 0 || now - langAt > 1_000_000_000L) {
            langAt = now;
            var o = Minecraft.getInstance().options;
            String c = o == null || o.languageCode == null ? "ru" : o.languageCode;
            lang = c.startsWith("ru") || c.startsWith("uk") || c.startsWith("be") ? 1 : 0;
        }
        return lang == 1;
    }

    static List<String> text(String name) {
        List<String> l = new ArrayList<>();
        try (InputStream in = JigArt.class.getResourceAsStream("/assets/" + RetroTech.MODID + "/jigsaw/" + name);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String s; (s = r.readLine()) != null; ) if (!s.isEmpty()) l.add(s);
        } catch (Exception e) {
            throw new IllegalStateException(name, e);
        }
        return l;
    }

    private static void main(Runnable r) {
        Minecraft.getInstance().tell(r);
    }

    /** Посчитать в фоне, забрать в игровом потоке. */
    static <T> void run(Supplier<T> work, Consumer<T> then) {
        POOL.execute(() -> {
            T v;
            try {
                v = work.get();
            } catch (Throwable e) {
                LOG.error("jigsaw picture failed", e);
                return;
            }
            main(() -> then.accept(v));
        });
    }

    static void pump() {}

    static Path file(String hash) {
        return Profile.shared("jigsaw").resolve(hash + ".png");
    }

    /** Байты своей картинки или null. */
    static byte[] bytes(String hash) {
        try {
            return Files.readAllBytes(file(hash));
        } catch (Exception e) {
            return null;
        }
    }

    /** Картинка 264 x 176 в ARGB; null — нет такой. Чужую, которой ещё нет, просим у сервера. */
    static void load(String key, Consumer<int[]> then) {
        run(() -> new Object[] {read(key)}, o -> {
            if (o[0] != null || !key.startsWith("m:") || !JigNet.online()) then.accept((int[]) o[0]);
            else JigNet.want(key.substring(2), data -> {
                if (data == null) then.accept(null);
                else run(() -> {
                    store(key.substring(2), data);
                    return new Object[] {read(key)};
                }, q -> then.accept((int[]) q[0]));
            });
        });
    }

    private static int[] read(String key) {
        try (InputStream in = key.startsWith("b:") ? JigArt.class.getResourceAsStream("/assets/" + RetroTech.MODID + "/jigsaw/" + key.substring(2) + ".png")
                : Files.exists(file(key.substring(2))) ? Files.newInputStream(file(key.substring(2))) : null) {
            return in == null ? null : decode(in);
        } catch (Exception e) {
            return null;
        }
    }

    static int[] decode(InputStream in) throws java.io.IOException {
        try (NativeImage m = NativeImage.read(in)) {
            int w = JigBoard.W, h = JigBoard.H;
            if (m.getWidth() != w || m.getHeight() != h) return null;
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                int v = m.getPixelRGBA(x, y);
                px[y * w + x] = 0xFF000000 | (v & 0xFF) << 16 | v & 0xFF00 | v >> 16 & 0xFF;
            }
            return px;
        }
    }

    private static void store(String hash, byte[] data) {
        try {
            if (!JigBoard.good(data) || !JigBoard.hash(data).equals(hash)) return;
            Files.createDirectories(file(hash).getParent());
            Files.write(file(hash), data);
        } catch (Exception e) {
            LOG.warn("jigsaw picture not saved: {}", e.toString());
        }
    }

    // ------------------------------------------------------------------ текстуры
    /** Лист в памяти видеокарты готовим заранее, в фоне; остаётся только отправить. */
    static Object image(int[] px, int size) {
        return image(px, size, size, size);
    }

    static NativeImage image(int[] px, int w, int h, int size) {
        NativeImage m = new NativeImage(NativeImage.Format.RGBA, size, size, true);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) m.setPixelRGBA(x, y, abgr(px[y * w + x]));
        return m;
    }

    static NativeImage image(int[] px, int w, int h) {
        NativeImage m = new NativeImage(NativeImage.Format.RGBA, w, h, false);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) m.setPixelRGBA(x, y, abgr(px[y * w + x]));
        return m;
    }

    private static int abgr(int c) {
        return c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
    }

    static final class Tex {
        final ResourceLocation id;
        final int size;
        private final DynamicTexture t;
        private boolean closed;

        Tex(Object image, int size) {
            this.size = size;
            t = new DynamicTexture((NativeImage) image);
            t.setFilter(false, false);
            id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "jigsaw/" + serial++);
            Minecraft.getInstance().getTextureManager().register(id, t);
        }

        Sprite at(int u, int v, int w, int h) {
            return new Sprite(u, v, w, h, id, size);
        }

        /** Обновить кусок листа. */
        void region(int[] sheet, int x, int y, int w, int h) {
            NativeImage m = t.getPixels();
            if (closed || m == null) return;
            for (int j = y; j < y + h; j++) for (int i = x; i < x + w; i++) m.setPixelRGBA(i, j, abgr(sheet[j * size + i]));
            t.bind();
            m.upload(0, x, y, x, y, w, h, false, false);
        }

        /** Освободить — после кадра: в очереди рисования ещё могут лежать кусочки с этого листа. */
        void close() {
            if (closed) return;
            closed = true;
            main(() -> Minecraft.getInstance().getTextureManager().release(id));
        }
    }

    // ------------------------------------------------------------------ миниатюры
    private static final ResourceLocation SHEET = OsDraw.tex("jigsaw");
    private static final Map<String, Tex[]> THUMBS = new LinkedHashMap<>(64, 0.75F, true);

    static Sprite thumb(String key, boolean small) {
        Shelf.Pic p = Shelf.get(key);
        if (p != null) return small ? new Sprite(p.n() % 9 * 53, 300 + p.n() / 9 * 36, 52, 35, SHEET, 512) : new Sprite(p.n() % 6 * 75, p.n() / 6 * 50, 74, 49, SHEET, 512);
        Tex[] t = THUMBS.get(key);
        if (t == null) {
            Tex[] n = t = new Tex[1];
            THUMBS.put(key, n);
            if (THUMBS.size() > 60) {
                var it = THUMBS.entrySet().iterator();
                Tex old = it.next().getValue()[0];
                it.remove();
                if (old != null) old.close();
            }
            load(key, px -> {
                if (px == null) return;
                run(() -> image(PieceSet.shrink(px, JigBoard.W, JigBoard.H, 74, 49), 74, 49, 128), m -> {
                    if (THUMBS.get(key) != n) m.close();
                    else n[0] = new Tex(m, 128);
                });
            });
        }
        return t[0] == null ? null : t[0].at(0, 0, 74, 49);
    }

    // ------------------------------------------------------------------ снимки
    record Photo(Photos.Item item, String name) {}

    private static List<Photos.Item> seen;
    private static List<Photo> photos = List.of();
    private static long photosAt;

    static List<Photo> photos() {
        long now = System.currentTimeMillis();
        if (now - photosAt < 700) return photos;
        photosAt = now;
        List<Photos.Item> l = Photos.album(Photos.Album.ALL);
        if (l.equals(seen)) return photos;
        seen = l;
        var f = new java.text.SimpleDateFormat("d.MM HH:mm");
        photos = l.stream().limit(400).map(i -> new Photo(i, f.format(new java.util.Date(i.time())))).toList();
        return photos;
    }

    static boolean drawPhoto(GuiGraphics g, Photo p, int x, int y, int w, int h) {
        Photos.Tex t = Photos.thumb(p.item);
        if (t.id == null) return false;
        PhotoDraw.cover(g, t, x, y, w, h, 1, 0, 0, 1);
        return true;
    }

    /** Снимок — в пазл: обрезать, запомнить копию, вернуть ключ (null — не открылся). */
    static void keep(Photo p, Consumer<String> then) {
        Photos.pixels(p.item, JigBoard.W, JigBoard.H, px -> {
            String key = null;
            if (px != null) try (NativeImage m = new NativeImage(NativeImage.Format.RGBA, JigBoard.W, JigBoard.H, false)) {
                // пестрый снимок огрубляем, пока файл не станет достаточно лёгким, чтобы послать друзьям
                byte[] data = null;
                for (int bits = 0; bits <= 5; bits++) {
                    int mask = 0xFF << bits & 0xFF, half = bits == 0 ? 0 : 1 << bits - 1;
                    mask = 0xFF000000 | mask << 16 | mask << 8 | mask;
                    int add = half << 16 | half << 8 | half;
                    for (int i = 0; i < px.length; i++) m.setPixelRGBA(i % JigBoard.W, i / JigBoard.W, abgr(bits == 0 ? px[i] : px[i] & mask | add));
                    data = m.asByteArray();
                    if (JigBoard.good(data)) break;
                }
                String hash = JigBoard.hash(data);
                store(hash, data);
                if (Files.exists(file(hash))) key = "m:" + hash;
            } catch (Throwable e) {
                LOG.warn("jigsaw photo: {}", e.toString());
            }
            String k = key;
            main(() -> then.accept(k));
        });
    }

    static int[] decode(byte[] data) {
        try {
            return decode(new ByteArrayInputStream(data));
        } catch (Exception e) {
            return null;
        }
    }

    private JigArt() {}
}
