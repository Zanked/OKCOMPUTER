package com.neonandwood.studio;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Картинка → слой «свой рисунок»: ужать до размера вывески и свести к 32 цветам. */
public final class Quantizer {
    /** argb — пиксели картинки; результат по центру холста canvasW x canvasH. null — картинка пустая. */
    public static Design.Pixels toPixels(int[] argb, int w, int h, int canvasW, int canvasH) {
        if (w <= 0 || h <= 0 || argb.length < w * h) return null;
        double k = Math.min(1, Math.min(canvasW / (double) w, canvasH / (double) h));
        int tw = Math.max(1, (int) Math.round(w * k)), th = Math.max(1, (int) Math.round(h * k));
        int[] small = new int[tw * th];                                              // −1 — прозрачно
        List<int[]> all = new ArrayList<>();
        for (int y = 0; y < th; y++) for (int x = 0; x < tw; x++) {
            int x0 = (int) ((long) x * w / tw), x1 = Math.max(x0 + 1, (int) ((long) (x + 1) * w / tw));
            int y0 = (int) ((long) y * h / th), y1 = Math.max(y0 + 1, (int) ((long) (y + 1) * h / th));
            long r = 0, g = 0, b = 0, a = 0, n = 0;
            for (int j = y0; j < y1; j++) for (int i = x0; i < x1; i++) {
                int c = argb[j * w + i], al = c >>> 24;
                a += al; n++;
                r += (long) (c >> 16 & 255) * al; g += (long) (c >> 8 & 255) * al; b += (long) (c & 255) * al;
            }
            if (a * 2 < n * 255) {
                small[y * tw + x] = -1;
                continue;
            }
            int c = (int) (r / a) << 16 | (int) (g / a) << 8 | (int) (b / a);
            small[y * tw + x] = c;
            all.add(new int[] {c >> 16, c >> 8 & 255, c & 255});
        }
        if (all.isEmpty()) return null;
        int[] pal = palette(all, 32);
        byte[] data = new byte[tw * th];
        for (int i = 0; i < data.length; i++) if (small[i] >= 0) data[i] = (byte) (nearest(pal, small[i]) + 1);
        return new Design.Pixels((canvasW - tw) / 2, (canvasH - th) / 2, tw, th, pal, data, 1, false);
    }

    /** Медианное сечение: делим самую широкую коробку цветов, пока их меньше max. */
    private static int[] palette(List<int[]> all, int max) {
        List<List<int[]>> boxes = new ArrayList<>();
        boxes.add(all);
        while (boxes.size() < max) {
            List<int[]> best = null;
            int axis = 0, span = 0;
            for (List<int[]> b : boxes) for (int k = 0; k < 3; k++) {
                int lo = 255, hi = 0;
                for (int[] c : b) {
                    lo = Math.min(lo, c[k]);
                    hi = Math.max(hi, c[k]);
                }
                if (hi - lo > span) {
                    span = hi - lo;
                    best = b;
                    axis = k;
                }
            }
            if (best == null) break;
            int ax = axis;
            List<int[]> sorted = new ArrayList<>(best);
            sorted.sort(Comparator.comparingInt(c -> c[ax]));
            int cut = sorted.size() / 2, v = sorted.get(cut)[ax];
            while (cut > 0 && sorted.get(cut - 1)[ax] == v) cut--;                   // одинаковые цвета не разрываем
            if (cut == 0) while (cut < sorted.size() && sorted.get(cut)[ax] == v) cut++;
            boxes.remove(best);
            boxes.add(new ArrayList<>(sorted.subList(0, cut)));
            boxes.add(new ArrayList<>(sorted.subList(cut, sorted.size())));
        }
        int[] pal = new int[boxes.size()];
        for (int i = 0; i < pal.length; i++) {
            long r = 0, g = 0, b = 0;
            for (int[] c : boxes.get(i)) {
                r += c[0]; g += c[1]; b += c[2];
            }
            int n = boxes.get(i).size();
            pal[i] = (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
        }
        return pal;
    }

    public static int nearest(int[] pal, int rgb) {
        int best = 0, d = Integer.MAX_VALUE;
        for (int i = 0; i < pal.length; i++) {
            int r = (pal[i] >> 16 & 255) - (rgb >> 16 & 255), g = (pal[i] >> 8 & 255) - (rgb >> 8 & 255), b = (pal[i] & 255) - (rgb & 255);
            int q = 2 * r * r + 4 * g * g + 3 * b * b;
            if (q < d) {
                d = q;
                best = i;
            }
        }
        return best;
    }

    private Quantizer() {}
}
