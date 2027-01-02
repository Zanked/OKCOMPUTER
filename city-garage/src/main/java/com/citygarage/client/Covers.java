package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.net.Net;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.ByteArrayInputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Обложки песен: из самого файла или картинка рядом (cover.png, folder.jpg...). Грузятся в стороне и по одной, держим последние. */
final class Covers {
    private static final int SIZE = 96, KEEP = 64;
    private static final String[] NAMES = {"cover.png", "cover.jpg", "cover.jpeg", "folder.jpg", "folder.png", "front.jpg", "front.png"};
    private static final Map<String, ResourceLocation> READY = new LinkedHashMap<>(16, 0.75F, true);
    /** Песни без обложки: второй раз не ищем. */
    private static final Set<String> NONE = new HashSet<>();
    private static boolean busy;
    private static int serial;

    /** Обложка песни или null, пока её нет. */
    static ResourceLocation of(String key) {
        ResourceLocation id = READY.get(key);
        if (id != null || busy || NONE.contains(key)) return id;
        Songs.Track t = Songs.get(key);
        Songs.Blob b = t == null ? Songs.blob(key) : null;
        if (t == null && (b == null || !b.full())) return null;
        busy = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                return t != null ? load(t.path()) : decode(OggMeta.tags(new ByteArrayInputStream(b.data)).picture);
            } catch (Throwable e) {
                return null;
            }
        }, Util.ioPool()).whenComplete((px, err) -> Minecraft.getInstance().execute(() -> {
            busy = false;
            if (px == null) {
                if (NONE.size() > 4000) NONE.clear();
                NONE.add(key);
            } else put(key, px);
        }));
        return null;
    }

    private static void put(String key, int[] px) {
        NativeImage im = new NativeImage(SIZE, SIZE, false);
        for (int i = 0; i < px.length; i++) im.setPixelRGBA(i % SIZE, i / SIZE, px[i]);
        DynamicTexture tex = new DynamicTexture(im);
        tex.setFilter(true, false);
        ResourceLocation id = CityGarage.id("dynamic/cover" + serial++);
        var tm = Minecraft.getInstance().getTextureManager();
        tm.register(id, tex);
        READY.put(key, id);
        while (READY.size() > KEEP) {
            var i = READY.entrySet().iterator();
            var old = i.next();
            i.remove();
            tm.release(old.getValue());
        }
    }

    /** Папку просмотрели заново: вдруг обложки положили. */
    static void refresh() { NONE.clear(); }

    private static int[] load(Path file) throws Exception {
        int[] px = decode(OggMeta.tags(file).picture);
        Path dir = file.getParent();
        for (int i = 0; px == null && dir != null && i < NAMES.length; i++) {
            Path p = dir.resolve(NAMES[i]);
            if (Files.isRegularFile(p) && Files.size(p) < 16 << 20) px = decode(Files.readAllBytes(p));
        }
        return px;
    }

    /** PNG или JPEG в квадрат SIZE: середина картинки, уменьшенная без ряби. */
    private static int[] decode(byte[] data) {
        if (data == null || data.length < 32) return null;
        ByteBuffer raw = MemoryUtil.memAlloc(data.length);
        try (MemoryStack st = MemoryStack.stackPush()) {
            raw.put(data).flip();
            IntBuffer w = st.mallocInt(1), h = st.mallocInt(1), n = st.mallocInt(1);
            if (!STBImage.stbi_info_from_memory(raw, w, h, n) || w.get(0) < 1 || h.get(0) < 1 || (long) w.get(0) * h.get(0) > 36_000_000L) return null;
            ByteBuffer im = STBImage.stbi_load_from_memory(raw, w, h, n, 4);
            if (im == null) return null;
            try {
                int iw = w.get(0), ih = h.get(0), s = Math.min(iw, ih), ox = (iw - s) / 2, oy = (ih - s) / 2;
                int[] out = new int[SIZE * SIZE];
                for (int y = 0; y < SIZE; y++) for (int x = 0; x < SIZE; x++) {
                    int x0 = x * s / SIZE, x1 = Math.max(x0 + 1, (x + 1) * s / SIZE), y0 = y * s / SIZE, y1 = Math.max(y0 + 1, (y + 1) * s / SIZE), dx = Math.max(1, (x1 - x0) / 8), dy = Math.max(1, (y1 - y0) / 8);
                    long r = 0, g = 0, b = 0, k = 0;
                    for (int v = y0; v < y1; v += dy) for (int u = x0; u < x1; u += dx) {
                        int o = ((oy + v) * iw + ox + u) * 4, a = im.get(o + 3) & 255;
                        r += (im.get(o) & 255) * a / 255;
                        g += (im.get(o + 1) & 255) * a / 255;
                        b += (im.get(o + 2) & 255) * a / 255;
                        k++;
                    }
                    out[y * SIZE + x] = 0xFF000000 | (int) (b / k) << 16 | (int) (g / k) << 8 | (int) (r / k);
                }
                return out;
            } finally {
                STBImage.stbi_image_free(im);
            }
        } finally {
            MemoryUtil.memFree(raw);
        }
    }

    private static final int[][] WARM = {{0xFFB5482E, 0xFF6E2440}, {0xFFD98A2B, 0xFF8A3A2A}, {0xFF3E7C86, 0xFF24415E}, {0xFF7A4E8E, 0xFF3C2C5C}, {0xFF5E8A4A, 0xFF2C5048}, {0xFFC25A6E, 0xFF5E3056}};

    /** Цвета станций, по порядку. */
    private static final int[][] WAVES = {{0xFFD9643A, 0xFF7A2A4C}, {0xFFB02A2A, 0xFF2A1416}, {0xFF3E5A9A, 0xFF1B1E42}, {0xFFC79A3E, 0xFF5C3520}};

    static void wave(GuiGraphics g, String station, int x, int y, int s) { paint(g, WAVES[Math.max(0, com.citygarage.radio.Air.STATIONS.indexOf(station)) % WAVES.length], false, x, y, s); }

    /** Рисует обложку; если её нет — цветной квадрат с нотой, у каждого альбома свой цвет. */
    static void draw(GuiGraphics g, Net.Item item, int x, int y, int s) {
        ResourceLocation id = item.kind() == 2 ? of(item.key()) : null;
        Songs.Track t = item.kind() == 2 ? Songs.get(item.key()) : null;
        draw(g, id, t == null || t.album().isEmpty() ? item.title() : t.album(), item.kind() != 2 && !Dash.melody(item), x, y, s);
    }

    static void draw(GuiGraphics g, ResourceLocation id, String seed, boolean ad, int x, int y, int s) {
        if (id != null) {
            g.blit(id, x, y, s, s, 0, 0, SIZE, SIZE, SIZE, SIZE);
            return;
        }
        paint(g, ad ? new int[]{0xFFFFB648, 0xFFC96F1E} : WARM[Math.floorMod(seed.hashCode(), WARM.length)], ad, x, y, s);
    }

    private static void paint(GuiGraphics g, int[] c, boolean ad, int x, int y, int s) {
        g.fillGradient(x, y, x + s, y + s, c[0], c[1]);
        float k = s / 14F;
        g.pose().pushPose();
        g.pose().translate(x + (s - 8 * k) / 2, y + (s - 8 * k) / 2, 0);
        g.pose().scale(k, k, 1);
        Ui.icon(g, ad ? Ui.HORN : Ui.NOTE, 0, 0, ad ? 0xFF3A2410 : 0xFFFFF0D8);
        g.pose().popPose();
    }

    private Covers() {}
}
