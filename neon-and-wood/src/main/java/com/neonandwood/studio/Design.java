package com.neonandwood.studio;

import java.util.List;

/**
 * Дизайн вывески: размер в блоках и слои снизу вверх. Это всё, что хранится в мире и передаётся другим.
 * Конструкторы сами приводят значения к допустимым, поэтому данные из сети или файла не могут ничего сломать.
 */
public record Design(int w, int h, List<Layer> layers) {
    public static final int MAX_W = 8, MAX_H = 6, MAX_LAYERS = 16, MAX_TEXT = 32;

    public Design {
        w = clamp(w, 1, MAX_W);
        h = clamp(h, 1, MAX_H);
        layers = List.copyOf(layers.size() > MAX_LAYERS ? layers.subList(0, MAX_LAYERS) : layers);
    }

    public enum Shape { RECT, ROUND, OVAL, PLAQUE, ARCH, RIBBON }

    /** PAINT — краска, RAISED — объёмные, GOLD — золочёные, NEON — трубка, LIT — светящиеся объёмные. */
    public enum Look { PAINT, RAISED, GOLD, NEON, LIT }

    public enum Edge { NONE, THIN, WIDE, GOLD, BULBS }

    public sealed interface Layer permits Board, Text, Icon, Pixels {}

    /** Подложка: прямоугольник x, y, ширина, высота в пикселях холста. */
    public record Board(Shape shape, int x, int y, int bw, int bh, Sprite sprite, int color, Edge edge, int edgeColor) implements Layer {
        public Board {
            x = clamp(x, 0, 255); y = clamp(y, 0, 255);
            bw = clamp(bw, 4, 256); bh = clamp(bh, 4, 192);
            if (sprite == Sprite.ICONS || sprite == Sprite.TUBE) sprite = Sprite.PAINT;
            color &= 0xFFFFFF; edgeColor &= 0xFFFFFF;
        }
    }

    /** Надпись: середина (x, y), высота заглавной size; длиннее maxW — сама уменьшится (0 — до края вывески). outline &lt; 0 — без обводки. rainbow — буквы по кругу цветов. */
    public record Text(String font, String text, int x, int y, int size, Look look, int color, int outline, int arc,
                       int spacing, int maxW, boolean vertical, boolean rainbow) implements Layer {
        public Text {
            StringBuilder b = new StringBuilder();
            for (char c : (text == null ? "" : text).toCharArray()) if (b.length() < MAX_TEXT && SignFonts.has(c)) b.append(c);
            text = b.toString();
            font = SignFonts.face(font).name();
            x = clamp(x, 0, 256); y = clamp(y, 0, 192);
            size = clamp(size, 6, 96); arc = clamp(arc, -24, 24); spacing = clamp(spacing, -4, 16); maxW = clamp(maxW, 0, 256);
            color &= 0xFFFFFF;
            outline = outline < 0 ? -1 : outline & 0xFFFFFF;
        }
    }

    public record Icon(String icon, int x, int y, int scale) implements Layer {
        public Icon {
            if (!SignIcons.names().contains(icon)) icon = SignIcons.names().getFirst();
            x = clamp(x, 0, 256); y = clamp(y, 0, 192); scale = clamp(scale, 1, 4);
        }
    }

    /** Свой рисунок: палитра до 32 цветов, 0 — прозрачно. raise — сколько пикселей выступает. */
    public record Pixels(int x, int y, int pw, int ph, int[] palette, byte[] data, int raise, boolean glow) implements Layer {
        public Pixels {
            x = clamp(x, 0, 255); y = clamp(y, 0, 191);
            pw = clamp(pw, 1, 256); ph = clamp(ph, 1, 192);
            palette = java.util.Arrays.copyOf(palette, Math.min(palette.length, 32));
            data = java.util.Arrays.copyOf(data, pw * ph);
            for (int i = 0; i < data.length; i++) if (data[i] < 0 || data[i] > palette.length) data[i] = 0;
            raise = clamp(raise, 1, 3);
        }

        @Override public boolean equals(Object o) {
            return o instanceof Pixels p && x == p.x && y == p.y && pw == p.pw && ph == p.ph && raise == p.raise && glow == p.glow
                    && java.util.Arrays.equals(palette, p.palette) && java.util.Arrays.equals(data, p.data);
        }

        @Override public int hashCode() {
            return java.util.Objects.hash(x, y, pw, ph, raise, glow, java.util.Arrays.hashCode(palette), java.util.Arrays.hashCode(data));
        }
    }

    static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
