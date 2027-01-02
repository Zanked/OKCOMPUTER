package com.npclive.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.npclive.NpcLive;
import com.npclive.entity.Resident;
import com.npclive.look.Look;
import com.npclive.look.Parts;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

/**
 * Скины 128х собираются из слоёв один раз и живут одной картинкой: сто одинаково одетых жителей — одна картинка.
 * Для дальних есть «плоская»: второй слой скина уже нарисован на первом, поэтому коробок вдвое меньше.
 */
public final class Skins {
    private static final int S = 128, FAR = Parts.EYES.isEmpty() ? 0 : Parts.FACES.size(), SLEEP = Parts.FACES.indexOf("sleep");

    private static final class Wear {
        final ResourceLocation[] pic = new ResourceLocation[FAR + 1];
        long used;
    }

    private static final Map<String, Wear> ALL = new HashMap<>();
    private static final Map<String, int[]> LAYERS = new HashMap<>();
    private static final Map<String, Boolean> FILES = new HashMap<>();
    private static int budget;
    private static long swept;

    /** Новый кадр: можно собрать ещё несколько картинок. */
    public static void frame() {
        budget = 5;
        long now = Util.getMillis();
        if (now - swept < 20000) return;
        swept = now;
        for (Iterator<Wear> i = ALL.values().iterator(); i.hasNext(); ) {
            Wear w = i.next();
            if (now - w.used < (ALL.size() > 500 ? 4000 : 60000)) continue;
            for (ResourceLocation r : w.pic) if (r != null) Minecraft.getInstance().getTextureManager().release(r);
            i.remove();
        }
    }

    public static void clear() {
        for (Wear w : ALL.values()) for (ResourceLocation r : w.pic) if (r != null) Minecraft.getInstance().getTextureManager().release(r);
        ALL.clear();
        LAYERS.clear();
        FILES.clear();
    }

    /** Картинка жителя: лицо, моргание, дальняя. */
    public static ResourceLocation of(Resident e, boolean far) {
        int f = e.face(), t = Math.floorMod(e.tickCount + e.getId() * 13, 100000);
        if (far) f = FAR;
        else if (e.anim() == com.npclive.entity.Anim.SLEEP || e.anim() == com.npclive.entity.Anim.DOZE) f = SLEEP;
        else if (!e.show.doll && e.flag(Resident.BLINK) && f != 1 && (t % 83 < 3 || t % 271 < 3)) f = SLEEP;
        return get(e.look(), f);
    }

    /** Есть ли картинка или успеет ли собраться в этом кадре: окно с десятками фигурок заполняется постепенно, без рывка. */
    public static boolean ready(Look k, int face) {
        Wear w = ALL.get(k.key());
        return budget > 0 || w != null && w.pic[Math.max(0, Math.min(FAR, face))] != null;
    }

    public static ResourceLocation get(Look k, int face) {
        Wear w = ALL.computeIfAbsent(k.key(), n -> new Wear());
        w.used = Util.getMillis();
        face = Math.max(0, Math.min(FAR, face));
        if (!k.file.isEmpty() && file(k.file) != null) face = 0;
        if (w.pic[face] == null) {
            if (budget <= 0 && w.pic[0] != null) return w.pic[0];
            budget--;
            NativeImage im = null;
            if (!k.file.isEmpty()) im = own(k.file);
            if (im == null) im = paint(k, face);
            w.pic[face] = Minecraft.getInstance().getTextureManager().register("npc_live_skin", new DynamicTexture(im));
        }
        return w.pic[face];
    }

    // ---------------------------------------------------------------- свои скины из папки
    public static Path folder() { return FMLPaths.CONFIGDIR.get().resolve("npc_live").resolve("skins"); }

    @Nullable
    private static Path file(String name) {
        if (!name.matches("[\\p{L}\\p{N} _.-]{1,60}") || name.contains("..")) return null;
        Path p = folder().resolve(name + ".png");
        return FILES.computeIfAbsent(name, n -> Files.isRegularFile(p)) ? p : null;
    }

    /** Названия скинов в папке. */
    public static List<String> files() {
        FILES.clear();
        try {
            Files.createDirectories(folder());
            try (var s = Files.list(folder())) {
                return s.map(p -> p.getFileName().toString()).filter(n -> n.toLowerCase(java.util.Locale.ROOT).endsWith(".png")).map(n -> n.substring(0, n.length() - 4)).filter(n -> file(n) != null).sorted().limit(200).toList();
            }
        } catch (IOException e) {
            NpcLive.LOG.warn("NpcLive: cannot read {}", folder(), e);
            return List.of();
        }
    }

    @Nullable
    private static NativeImage own(String name) {
        Path p = file(name);
        if (p == null) return null;
        try (InputStream in = Files.newInputStream(p)) {
            NativeImage im = NativeImage.read(in);
            if (im.getWidth() == im.getHeight() && (im.getWidth() == 64 || im.getWidth() == 128 || im.getWidth() == 256)) return im;
            im.close();
            NpcLive.LOG.warn("NpcLive: {} is not a 64, 128 or 256 skin", p);
        } catch (IOException e) {
            NpcLive.LOG.warn("NpcLive: cannot read {}", p, e);
        }
        FILES.put(name, false);
        return null;
    }

    // ---------------------------------------------------------------- сборка
    private static int[] layer(String n) {
        return LAYERS.computeIfAbsent(n, k -> {
            int[] a = new int[S * S];
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(NpcLive.id("skins/" + k + ".png")); NativeImage im = NativeImage.read(in)) {
                for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
                    int c = im.getPixelRGBA(x, y);
                    a[y * S + x] = c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
                }
            } catch (IOException e) {
                NpcLive.LOG.error("NpcLive: no skin layer {}", k, e);
            }
            return a;
        });
    }

    private static int clamp(double v) { return v < 0 ? 0 : v > 255 ? 255 : (int) v; }

    /** Тени гуще и теплее, свет мягче; 128 — сам цвет. */
    private static int ramp(int col, double v) {
        double t = (v - 128) / 128;
        int o = 0;
        for (int i = 0; i < 3; i++) {
            double c = col >> 16 - i * 8 & 255, dk = c * (i == 0 ? .62 : i == 1 ? .52 : .58), lt = 255 - (255 - c) * (i == 0 ? .42 : i == 1 ? .46 : .52);
            o = o << 8 | clamp(t < 0 ? c + (dk - c) * -t * 1.25 : c + (lt - c) * t * 1.1);
        }
        return 0xFF000000 | o;
    }

    private static int[] ramp(int col) {
        int[] r = new int[256];
        for (int i = 0; i < 256; i++) r[i] = ramp(col, i);
        return r;
    }

    private static void put(int[] o, String name, int c1, int c2) {
        int[] l = layer(name), a = ramp(c1), b = ramp(c2);
        for (int i = 0; i < o.length; i++) {
            int c = l[i], al = c >>> 24;
            if (al == 0) continue;
            int v = c & 255;
            if ((c >> 8 & 255) != v || (c >> 16 & 255) != v) o[i] = 0xFF000000 | c;
            else o[i] = al == 254 ? b[v] : a[v];
        }
    }

    private static int mix(int a, double ka, int b, double kb, int r, int g, int bl) {
        return 0xFF000000 | clamp((a >> 16 & 255) * ka + (b >> 16 & 255) * kb + r) << 16 | clamp((a >> 8 & 255) * ka + (b >> 8 & 255) * kb + g) << 8 | clamp((a & 255) * ka + (b & 255) * kb + bl);
    }

    private static NativeImage paint(Look k, int face) {
        int[] o = new int[S * S];
        int skin = k.c[Look.SKIN], hair = k.c[Look.HAIR], whisker = mix(hair, .94, 0, 0, 0, 0, 0);
        put(o, "base", skin, skin);
        eyes(o, k, face == FAR ? 0 : face, skin, hair);
        if (k.ext.contains("freckles")) put(o, "ext/freckles", 0, 0);
        put(o, "bot/" + k.bot, k.c[Look.BOT], k.c[Look.BOT + 1]);
        put(o, "shoe/" + k.shoe, k.c[Look.SHOE], k.c[Look.SHOE + 1]);
        put(o, "top/" + k.top, k.c[Look.TOP], k.c[Look.TOP + 1]);
        for (String e : k.ext) if (e.equals("beard") || e.equals("mustache")) put(o, "ext/" + e, whisker, whisker);
        if (!k.hair.isEmpty()) put(o, "hair/" + k.hair, hair, hair);
        for (String e : k.ext) if (!e.equals("beard") && !e.equals("mustache") && !e.equals("freckles")) put(o, "ext/" + e, k.c[Look.EXT], k.c[Look.EXT + 1]);
        if (!k.hat.isEmpty()) put(o, "hat/" + k.hat, k.c[Look.HAT], k.c[Look.HAT + 1]);
        if (face == FAR) flatten(o);
        if (k.slim) for (int[] a : new int[][]{{40, 16}, {40, 32}, {32, 48}, {48, 48}}) slim(o, a[0] * 2, a[1] * 2);
        NativeImage im = new NativeImage(S, S, true);
        for (int y = 0; y < S; y++) for (int x = 0; x < S; x++) {
            int c = o[y * S + x];
            im.setPixelRGBA(x, y, c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF);
        }
        return im;
    }

    /** Второй слой скина переносится на первый. */
    private static void flatten(int[] o) {
        int[][] p = {{32, 0, 0, 0, 32, 16}, {16, 32, 16, 16, 24, 16}, {40, 32, 40, 16, 16, 16}, {48, 48, 32, 48, 16, 16}, {0, 32, 0, 16, 16, 16}, {0, 48, 16, 48, 16, 16}};
        for (int[] b : p) for (int y = 0; y < b[5] * 2; y++) for (int x = 0; x < b[4] * 2; x++) {
            int c = o[(b[1] * 2 + y) * S + b[0] * 2 + x];
            if (c >>> 24 > 128) o[(b[3] * 2 + y) * S + b[2] * 2 + x] = c;
        }
    }

    /** Тонкая рука: из восьми столбиков остаётся шесть. */
    private static void slim(int[] o, int u, int v) {
        int[] keep = {0, 1, 3, 4, 6, 7};
        int[] row = new int[32];
        for (int y = 0; y < 32; y++) {
            int at = (v + y) * S + u;
            System.arraycopy(o, at, row, 0, 32);
            Arrays.fill(o, at, at + 32, 0);
            if (y < 8) for (int i = 0; i < 6; i++) {
                o[at + 8 + i] = row[8 + keep[i]];
                o[at + 14 + i] = row[16 + keep[i]];
            }
            else {
                System.arraycopy(row, 0, o, at, 8);
                System.arraycopy(row, 16, o, at + 14, 8);
                for (int i = 0; i < 6; i++) {
                    o[at + 8 + i] = row[8 + keep[i]];
                    o[at + 22 + i] = row[24 + keep[i]];
                }
            }
        }
    }

    // ---------------------------------------------------------------- лицо
    private static final int[][] THIN = {{6, 2, 3, 4}}, THICK = {{6, 1, 2, 3, 4}, {5, 2, 3, 4}}, HIGH = {{5, 2, 3, 4}, {6, 1}}, FLAT = {{6, 1, 2, 3, 4}}, NONE = {};

    private static void dot(int[] o, int x, int y, int c) {
        for (int s = 0; s < 2; s++) o[(16 + y) * S + 16 + (s == 0 ? x : 15 - x)] = c;
    }

    private static void eyes(int[] o, Look k, int face, int skin, int hair) {
        String[] t = Parts.eye(k.eye, face);
        int ir = k.c[Look.IRIS], brow = mix(hair, .52, skin, .36, 0, 0, 0);
        for (int j = 0; j < 7; j++) for (int i = 0; i < 6; i++) {
            int c = switch (t[j].charAt(i)) {
                case 'w' -> 0xFFFAF8F4;
                case 'h' -> 0xFFFFFFFF;
                case 'd' -> mix(brow, .42, 0, 0, 30, 14, 18);
                case 'i' -> ramp(ir, 60);
                case 'm' -> ramp(ir, 120);
                case 'l' -> ramp(ir, 205);
                case 'p' -> mix(ir, .22, 0, 0, 22, 16, 26);
                case 's' -> ramp(skin, 84);
                case 'r' -> mix(skin, .72, 0xFF7878, .28, 0, 0, 0);
                default -> 0;
            };
            if (c != 0) dot(o, i, 6 + j, c);
        }
        String f = Parts.FACES.get(face);
        if (f.equals("angry")) for (int[] p : new int[][]{{2, 6}, {3, 6}, {4, 7}, {5, 7}}) dot(o, p[0], p[1], brow);
        else if (f.equals("sad")) for (int[] p : new int[][]{{2, 6}, {3, 5}, {4, 5}, {5, 4}}) dot(o, p[0], p[1], brow);
        else for (int[] r : switch (k.brow) {
            case "thin" -> THIN;
            case "thick" -> THICK;
            case "high" -> HIGH;
            case "flat" -> FLAT;
            default -> NONE;
        }) for (int i = 1; i < r.length; i++) dot(o, r[i], r[0] - 1 - (f.equals("wow") || f.equals("joy") ? 1 : 0), brow);
        int mouth = mix(ramp(skin, 40), .6, 0x963C3C, .4, 0, 0, 0);
        switch (f) {
            case "joy" -> {
                dot(o, 7, 13, mouth);
                dot(o, 6, 12, mouth);
            }
            case "wow" -> {
                dot(o, 7, 13, mouth);
                dot(o, 7, 12, mouth);
            }
            case "sad", "angry" -> dot(o, 7, 13, mouth);
            default -> {}
        }
    }

    private Skins() {}
}
