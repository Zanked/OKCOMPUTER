package com.retrotech.client.tube;

import com.mojang.blaze3d.platform.NativeImage;
import com.retrotech.RetroTech;
import com.retrotech.tube.Http;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Обложки и аватарки: качаются и декодируются в фоне, на экран попадают текстурами. В памяти — последние
 * ~120 штук, остальные освобождаются. Аватарки обрезаются кругом прямо в картинке.
 */
public final class Thumbs {
    private static final int MAX = 120;
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4, r -> {
        Thread t = new Thread(r, "PearTube-thumbs");
        t.setDaemon(true);
        return t;
    });

    private static final class Entry {
        volatile ResourceLocation id;
        volatile boolean failed;
        long readyAt;
    }

    private static final Map<String, Entry> CACHE = new LinkedHashMap<>(64, 0.75F, true);
    private static int serial;
    /** Готовые картинки ждут отправки в видеокарту: по чуть-чуть за кадр, чтобы лента не дёргалась. */
    private record Ready(String url, Entry e, NativeImage img) {}
    private static final java.util.concurrent.ConcurrentLinkedQueue<Ready> READY = new java.util.concurrent.ConcurrentLinkedQueue<>();
    private static long lastUpload;

    private Thumbs() {}

    /** Текстура для адреса (или null, пока грузится / если не вышло). */
    public static ResourceLocation get(String url, boolean circle) {
        upload();
        if (url == null) return null;
        Entry e;
        synchronized (CACHE) {
            e = CACHE.get(url);
            if (e == null) {
                Entry fresh = new Entry();
                CACHE.put(url, fresh);
                trim();
                load(url, circle, fresh);
                return null;
            }
        }
        return e.id;
    }

    /** Когда обложка появилась (для плавного проявления); 0 — ещё нет. */
    public static long readyAt(String url) {
        synchronized (CACHE) {
            Entry e = CACHE.get(url);
            return e == null ? 0 : e.readyAt;
        }
    }

    private static void trim() {
        while (CACHE.size() > MAX) {
            var it = CACHE.entrySet().iterator();
            Entry old = it.next().getValue();
            it.remove();
            ResourceLocation id = old.id;
            if (id != null) Minecraft.getInstance().execute(() -> Minecraft.getInstance().getTextureManager().release(id));
        }
    }

    private static void load(String url, boolean circle, Entry e) {
        CompletableFuture.runAsync(() -> {
            try {
                byte[] bytes = Http.bytes(url, null, 15);
                BufferedImage img = ImageIO.read(new ByteArrayInputStream(bytes));
                if (img == null) throw new IllegalStateException("unsupported image");
                READY.add(new Ready(url, e, toNative(img, circle)));
            } catch (Throwable t) {
                e.failed = true;
            }
        }, POOL);
    }

    /** Не больше двух текстур раз в ~4 мс (вызывается из потока отрисовки при каждом get). */
    private static void upload() {
        if (READY.isEmpty()) return;
        long now = System.nanoTime();
        if (now - lastUpload < 4_000_000L) return;
        lastUpload = now;
        for (int i = 0; i < 2; i++) {
            Ready r = READY.poll();
            if (r == null) return;
            try {
                register(r.url(), r.e(), r.img());
            } catch (Throwable t) {
                r.e().failed = true;
                r.img().close();
            }
        }
    }

    private static void register(String url, Entry e, NativeImage ni) {
                    {
                    synchronized (CACHE) {
                        if (CACHE.get(url) != e) {          // уже выкинули из кеша
                            ni.close();
                            return;
                        }
                    }
                    DynamicTexture tex = new DynamicTexture(ni);
                    tex.setFilter(true, false);
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "tube_thumb/" + serial++);
                    Minecraft.getInstance().getTextureManager().register(id, tex);
                    e.id = id;
                    e.readyAt = System.nanoTime();
                    }
    }

    /** BufferedImage → NativeImage (ABGR); у аватарок — круглая маска с мягким краем. */
    private static NativeImage toNative(BufferedImage img, boolean circle) {
        int w = img.getWidth(), h = img.getHeight();
        int cap = circle ? 96 : 480;       // аватарки на экране крошечные; обложки — до 480 по ширине
        if (w > cap) {                     // крупные картинки уменьшаем заранее (меньше памяти видеокарты)
            int nw = cap, nh = Math.max(1, h * cap / w);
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
        float cx = w / 2F, cy = h / 2F, r = Math.min(w, h) / 2F;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int argb = img.getRGB(x, y);
                int a = argb >>> 24;
                if (circle) {
                    float d = (float) Math.hypot(x + 0.5F - cx, y + 0.5F - cy);
                    float k = Math.max(0, Math.min(1, r - d + 0.5F));
                    a = (int) (a * k);
                }
                int r8 = argb >> 16 & 0xFF, g8 = argb >> 8 & 0xFF, b8 = argb & 0xFF;
                out.setPixelRGBA(x, y, a << 24 | b8 << 16 | g8 << 8 | r8);
            }
        }
        return out;
    }
}
