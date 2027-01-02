package com.npclive.client;

import com.npclive.client.ui.Ink;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;

/** Живой текст: *важное* красным, ~волна~, #дрожь#. Переносится по словам и появляется по буквам. */
final class Say {
    private record Bit(String s, int style, int x, int row, int from) {}

    private final List<Bit> bits = new ArrayList<>();
    private final String plain;
    final int rows, length;
    /** Когда какая буква появляется, миллисекунды: на точке и запятой голос делает паузу. */
    private final int[] at;

    Say(String text, int width) {
        text = local(text);
        StringBuilder all = new StringBuilder();
        List<int[]> st = new ArrayList<>();
        int style = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            int m = c == '*' ? 1 : c == '~' ? 2 : c == '#' ? 3 : 0;
            if (m > 0 && (style == m || text.indexOf(c, i + 1) > 0)) {
                style = style == m ? 0 : m;
                continue;
            }
            all.append(c);
            st.add(new int[]{style});
        }
        plain = all.toString();
        length = plain.length();
        at = new int[length + 1];
        int t = 0;
        for (int i = 0; i < length; i++) {
            at[i] = t;
            char c = plain.charAt(i);
            boolean end = i + 1 >= length || plain.charAt(i + 1) == ' ' || plain.charAt(i + 1) == '\n';
            t += 27 + (end && ".!?…".indexOf(c) >= 0 ? 260 : end && ",;:—".indexOf(c) >= 0 ? 120 : 0);
        }
        at[length] = t;
        int row = 0, x = 0, i = 0;
        while (i < length) {
            if (plain.charAt(i) == '\n') {
                row++;
                x = 0;
                i++;
                continue;
            }
            int j = i;
            while (j < length && plain.charAt(j) != ' ' && plain.charAt(j) != '\n') j++;
            int w = Ink.width(plain.substring(i, j));
            if (x > 0 && x + w > width) {
                row++;
                x = 0;
            }
            int a = i;
            while (a < j) {                                                  // слово может быть раскрашено частями
                int b = a;
                while (b < j && st.get(b)[0] == st.get(a)[0]) b++;
                bits.add(new Bit(plain.substring(a, b), st.get(a)[0], x, row, a));
                x += Ink.width(plain.substring(a, b));
                a = b;
            }
            while (j < length && plain.charAt(j) == ' ') {
                x += 4;
                j++;
            }
            i = j;
        }
        rows = row + 1;
    }

    /** Строки с @ — ключи перевода: так сервер говорит на языке игрока. */
    static String local(String s) {
        if (!s.startsWith("@")) return s;
        String[] p = s.substring(1).split("\\|");
        Object[] a = new Object[p.length - 1];
        for (int i = 1; i < p.length; i++) a[i - 1] = I18n.exists(p[i]) ? I18n.get(p[i]) : p[i];
        return I18n.get(p[0], a);
    }

    int total() { return at[length]; }
    int shownAt(int i) { return at[Math.min(i, length)]; }

    /** Сколько букв уже сказано. */
    int shown(long ms) {
        int a = 0, b = length;
        while (a < b) {
            int m = (a + b) / 2;
            if (at[m] <= ms) a = m + 1;
            else b = m;
        }
        return a;
    }

    char letter(int i) { return i >= 0 && i < length ? plain.charAt(i) : ' '; }

    /** Нарисовать строки from.. (не больше max); n — сколько букв видно. */
    void draw(GuiGraphics g, float x, float y, int from, int max, int n, int step, float time) {
        for (Bit b : bits) {
            if (b.row < from || b.row >= from + max || b.from >= n) continue;
            String s = b.s.substring(0, Math.min(b.s.length(), n - b.from));
            float yy = y + (b.row - from) * step;
            int c = b.style == 1 ? Ink.RED : Ink.INK;
            if (b.style < 2) {
                Ink.text(g, s, x + b.x, yy, c, 0);
                continue;
            }
            float xx = x + b.x;
            for (int i = 0; i < s.length(); i++) {
                String q = s.substring(i, i + 1);
                float dy = b.style == 2 ? Mth.sin(time * 0.35F + (b.from + i) * 0.7F) * 1.6F : Mth.sin((time * 5 + i * 97) * 1.7F) * 0.8F;
                Ink.text(g, q, xx, yy + dy, c, 0);
                xx += Ink.width(q);
            }
        }
    }

    /** Сколько букв в строках до этой. */
    int before(int row) {
        int n = 0;
        for (Bit b : bits) if (b.row < row) n = Math.max(n, b.from + b.s.length());
        return row >= rows ? length : n;
    }
}
