package com.neonandwood.studio;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.InflaterInputStream;

/** Шрифты вывесок: крупные чёрно-белые знаки, из которых получается любой размер. Файл пишет tools/gen_studio.py. */
public final class SignFonts {
    public record Glyph(int advance, int w, int h, int left, int top, byte[] bits) {
        boolean get(int x, int y) {
            int i = y * w + x;
            return (bits[i >> 3] >> (i & 7) & 1) != 0;
        }
    }

    public record Face(String name, int cap, Map<Character, Glyph> glyphs) {}

    private static final Map<String, Face> FACES = new LinkedHashMap<>();

    static {
        try (InputStream raw = SignFonts.class.getResourceAsStream("/assets/neon_and_wood/studio/fonts.bin");
             DataInputStream in = new DataInputStream(new InflaterInputStream(java.util.Objects.requireNonNull(raw, "fonts.bin")))) {
            int faces = in.readUnsignedByte();
            for (int f = 0; f < faces; f++) {
                String name = in.readUTF();
                int cap = in.readUnsignedShort(), n = in.readUnsignedShort();
                Map<Character, Glyph> g = new HashMap<>();
                for (int i = 0; i < n; i++) {
                    char c = in.readChar();
                    int adv = in.readShort(), w = in.readUnsignedShort(), h = in.readUnsignedShort(), l = in.readShort(), t = in.readShort();
                    byte[] bits = new byte[(w * h + 7) / 8];
                    in.readFully(bits);
                    g.put(c, new Glyph(adv, w, h, l, t, bits));
                }
                FACES.put(name, new Face(name, cap, Map.copyOf(g)));
            }
        } catch (IOException e) {
            throw new IllegalStateException("fonts.bin", e);
        }
    }

    public static java.util.Set<String> names() {
        return java.util.Collections.unmodifiableSet(FACES.keySet());
    }

    public static Face face(String name) {
        Face f = FACES.get(name);
        return f != null ? f : FACES.values().iterator().next();
    }

    /** Есть ли знак хотя бы в одном шрифте (для поля ввода). */
    public static boolean has(char c) {
        return c == ' ' || FACES.values().stream().anyMatch(f -> f.glyphs().containsKey(c));
    }

    /** Ширина строки в пикселях холста при высоте заглавной cap. */
    public static double width(Face f, String s, double cap, double spacing) {
        double k = cap / f.cap(), x = 0;
        int n = 0;
        for (char c : s.toCharArray()) {
            Glyph g = f.glyphs().get(c);
            if (g == null) continue;
            x += g.advance() * k + spacing;
            n++;
        }
        return n == 0 ? 0 : x - spacing;
    }

    /**
     * Строка по центру (cx, cy — середина заглавных). arc &gt; 0 — края опущены (дуга вверх). vertical — буквы столбиком.
     * Слишком длинное слово само уменьшается до maxW (в столбике — до maxH).
     */
    public static Mask draw(Canvas c, String name, String s, double cx, double cy, double cap, double spacing, double arc,
                            boolean vertical, double maxW, double maxH) {
        Face f = face(name);
        int len = s.length();
        if (vertical) {
            double need = len * cap + (len - 1) * (2 + spacing);
            if (need > maxH && len > 0) cap = Math.max(6, (maxH - (len - 1) * (2 + spacing)) / len);
        } else {
            double need = width(f, s, cap, spacing);
            if (need > maxW && need > 0) cap = Math.max(6, cap * maxW / need);
        }
        double k = cap / f.cap();
        float[] cover = new float[c.w * c.h];
        double total = width(f, s, cap, spacing), x = cx - total / 2;
        for (int i = 0; i < len; i++) {
            Glyph g = f.glyphs().get(s.charAt(i));
            if (g == null) continue;
            double gx = x, base = cy + cap / 2;
            if (vertical) {
                double step = cap + 2 + spacing;
                gx = cx - (g.left() + g.w() / 2.0) * k;
                base = cy - ((len - 1) / 2.0 - i) * step + cap / 2;
            } else if (arc != 0 && total > 0) {
                double t = (x + g.advance() * k / 2 - cx) / (total / 2);
                base += arc * t * t - arc / 2;
            }
            stamp(c, cover, g, gx + g.left() * k, Math.round(base) - g.top() * k, k);
            x += g.advance() * k + spacing;
        }
        Mask m = new Mask(c.w, c.h);
        for (int i = 0; i < cover.length; i++) m.a[i] = cover[i] > 0.46F;
        return m;
    }

    /** Доля закрашенной площади каждого пикселя (точное усреднение крупного знака). */
    private static void stamp(Canvas c, float[] cover, Glyph g, double x0, double y0, double k) {
        int xa = Math.max(0, (int) Math.floor(x0)), xb = Math.min(c.w - 1, (int) Math.ceil(x0 + g.w() * k));
        int ya = Math.max(0, (int) Math.floor(y0)), yb = Math.min(c.h - 1, (int) Math.ceil(y0 + g.h() * k));
        final int ss = 8;
        if (xb < xa || yb < ya) return;
        int[] gx = steps(xa, xb, ss, x0, k, g.w()), gy = steps(ya, yb, ss, y0, k, g.h());
        for (int y = ya; y <= yb; y++) for (int x = xa; x <= xb; x++) {
            int hit = 0;
            for (int j = 0; j < ss; j++) {
                int v = gy[(y - ya) * ss + j];
                if (v < 0) continue;
                for (int i = 0, o = (x - xa) * ss; i < ss; i++) if (gx[o + i] >= 0 && g.get(gx[o + i], v)) hit++;
            }
            int o = y * c.w + x;
            cover[o] = Math.min(1F, cover[o] + hit / (float) (ss * ss));
        }
    }

    /** Куда в знаке попадает каждая проба вдоль одной стороны; мимо знака — -1. */
    private static int[] steps(int from, int to, int ss, double zero, double k, int size) {
        int[] r = new int[(to - from + 1) * ss];
        for (int i = 0; i < r.length; i++) {
            int v = (int) Math.floor((from + i / ss + (i % ss + 0.5) / ss - zero) / k);
            r[i] = v >= 0 && v < size ? v : -1;
        }
        return r;
    }

    private SignFonts() {}
}
