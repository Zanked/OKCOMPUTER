package com.citycoins.client.mesh;

/** Цифры и значки для ценников и экранчика автомата: лежат последней полосой общей текстуры (tools/machines/mon3.py, glyphs). */
public final class Signs {
    private static final String ALL = "0123456789$.x-+!\u00a2VXD";
    /** Галочка, крестик, стрелка вниз. */
    public static final char OK = 'V', NO = 'X', DOWN = 'D';

    /** Куда уходят прямоугольники: в запечённые грани или сразу в кадр. uv — в точках текстуры. */
    public interface Sink {
        void rect(float x0, float y0, float x1, float y1, float z, float u0, float v0, float u1, float v1, int rgb);
    }

    static int width(char c) {
        return switch (c) { case '.', '!' -> 1; case OK, DOWN -> 9; case NO -> 7; default -> 3; };
    }

    static int height(char c) {
        return switch (c) { case '$', '\u00a2', OK, NO -> 7; default -> 5; };
    }

    /** Ширина строки в точках. */
    public static int width(String s) {
        int w = -1;
        for (int i = 0; i < s.length(); i++) w += width(s.charAt(i)) + 1;
        return Math.max(0, w);
    }

    /** Одноцветный прямоугольник (в текстуре есть белая точка). */
    public static void fill(Sink out, float x0, float y0, float x1, float y1, float z, int rgb) {
        out.rect(x0, y0, x1, y1, z, 2.5F, 2.5F, 2.5F, 2.5F, rgb);
    }

    /** Строка по центру cx, середина цифр на высоте cy; dot — размер точки, при нехватке места maxW он уменьшается. */
    public static void text(Sink out, String s, float cx, float cy, float z, float dot, float maxW, int rgb) {
        int w = width(s), top = CashMesh.stripY();
        if (w <= 0) return;
        float d = Math.min(dot, maxW / w), x = cx - w * d / 2;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int k = ALL.indexOf(c), cw = width(c), ch = height(c);
            if (k >= 0) out.rect(x, cy - ch * d / 2, x + cw * d, cy + ch * d / 2, z, k * 11 + 1, top + 1 + ch, k * 11 + 1 + cw, top + 1, rgb);
            x += (cw + 1) * d;
        }
    }

    private Signs() {}
}
