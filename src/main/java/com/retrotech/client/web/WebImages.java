package com.retrotech.client.web;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.web.Web;
import java.awt.image.BufferedImage;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Картинки страниц «Компаса»: качаются и декодируются в фоне (PNG, JPEG, GIF, WebP), уменьшаются до 640 px и
 * живут в кэше на 48 штук — старые текстуры освобождаются.
 */
public final class WebImages {
    public record Img(ResourceLocation id, int w, int h, long readyAt) {}

    private static final int MAX = 48, MAX_SIDE = 640;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "Compass-images");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private static final class Entry {
        volatile Img img;
        volatile boolean failed;
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(64, 0.75F, true);
    private static int serial;
    /** Сколько картинок готово (интерфейс по нему понимает, что пора пересобрать раскладку). */
    public static volatile int version;

    private WebImages() {}

    /** Готовая картинка или null (грузится / не вышло). Начинает загрузку при первом вызове. */
    public static Img get(String url) {
        if (url == null) return null;
        synchronized (CACHE) {
            Entry e = CACHE.get(url);
            if (e == null) {
                e = new Entry();
                CACHE.put(url, e);
                trim();
                load(url, e);
                return null;
            }
            return e.img;
        }
    }

    public static boolean failed(String url) {
        synchronized (CACHE) {
            Entry e = CACHE.get(url);
            return e != null && e.failed;
        }
    }

    private static void trim() {
        while (CACHE.size() > MAX) {
            var it = CACHE.entrySet().iterator();
            Entry old = it.next().getValue();
            it.remove();
            Img img = old.img;
            if (img != null) Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(img.id()));
        }
    }

    private static void load(String url, Entry e) {
        CompletableFuture.runAsync(() -> {
            try {
                byte[] bytes = Web.image(url);
                BufferedImage img = decode(bytes);
                if (img == null) throw new IllegalStateException("unsupported");
                NativeImage ni = toNative(img);
                int w = ni.getWidth(), h = ni.getHeight();
                Minecraft.getInstance().execute(() -> {
                    synchronized (CACHE) {
                        if (CACHE.get(url) != e) {
                            ni.close();
                            return;
                        }
                    }
                    try {
                        DynamicTexture tex = new DynamicTexture(ni);
                        tex.setFilter(true, false);
                        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "web_img/" + serial++);
                        Minecraft.getInstance().getTextureManager().register(id, tex);
                        e.img = new Img(id, w, h, System.nanoTime());
                        version++;
                    } catch (Throwable t) {
                        e.failed = true;
                        version++;
                    }
                });
            } catch (Throwable t) {
                e.failed = true;
                version++;
            }
        }, POOL);
    }

    static BufferedImage decode(byte[] b) throws Exception {
        return com.retrotech.web.ImageDecode.decode(b);
    }

    private static NativeImage toNative(BufferedImage img) {
        int w = img.getWidth(), h = img.getHeight();
        if (w > MAX_SIDE || h > MAX_SIDE) {
            float k = Math.min(MAX_SIDE / (float) w, MAX_SIDE / (float) h);
            int nw = Math.max(1, Math.round(w * k)), nh = Math.max(1, Math.round(h * k));
            BufferedImage small = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_ARGB);
            var g = small.createGraphics();
            g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(img, 0, 0, nw, nh, null);
            g.dispose();
            img = small;
            w = nw;
            h = nh;
        }
        NativeImage out = new NativeImage(w, h, false);
        int[] row = new int[w];
        for (int y = 0; y < h; y++) {
            img.getRGB(0, y, w, 1, row, 0, w);
            for (int x = 0; x < w; x++) {
                int argb = row[x];
                out.setPixelRGBA(x, y, (argb & 0xFF00FF00) | (argb >> 16 & 0xFF) | (argb & 0xFF) << 16);
            }
        }
        return out;
    }
}
