package com.retrotech.client.english;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.gui.GuiGraphics;

/** Общее для урока и справочника: текст правила и разговор котов. */
final class Pages {
    /** Строка правила: сам текст, жирный ли (пример), отступ. */
    private record Row(String s, int kind) {}

    private static final Map<Course.Unit, Object[]> ROWS = new WeakHashMap<>();

    /** Правило по строкам с листанием; возвращает, на сколько строк можно пролистать. */
    static int rule(Ui u, GuiGraphics g, Course.Unit unit, int x, int y, int cw, int end, float from) {
        int max = cw - 14;
        Object[] c = ROWS.get(unit);
        if (c == null || (Integer) c[0] != max) {
            List<Row> l = new ArrayList<>();
            for (String p : unit.rule) {
                boolean first = true;
                for (String s : Ui.wrap(p, max, false)) {
                    l.add(new Row(s, first ? 1 : 0));
                    first = false;
                }
                l.add(new Row("", 2));
            }
            ROWS.put(unit, c = new Object[] {max, l});
        }
        @SuppressWarnings("unchecked") List<Row> l = (List<Row>) c[1];
        int total = 0;
        for (Row r : l) total += r.kind == 2 ? 4 : 10;
        int over = 0;
        if (total - 4 > end - y) {                                         // сколько строк придётся пролистать, чтобы увидеть конец
            int sum = 0, i = l.size() - 1;
            while (i >= 0 && sum + (l.get(i).kind == 2 ? 4 : 10) <= end - y + 4) sum += l.get(i--).kind == 2 ? 4 : 10;
            over = i + 1;
        }
        from = Math.min(from, over);
        float off = 0;                                                     // from — дробный номер верхней строки
        for (int i = 0; i < l.size() && i < from; i++) off += Math.min(1, from - i) * (l.get(i).kind == 2 ? 4 : 10);
        int ty = y - Math.round(off);
        if (over > 0) u.window(g, x, y - 1, cw, end - y + 1);
        for (int i = 0; i < l.size() && ty < end; i++) {
            Row r = l.get(i);
            if (r.kind == 2) {
                ty += 4;
                continue;
            }
            if (ty + 10 <= y) {
                ty += 10;
                continue;
            }
            if (r.kind == 1) rect(g, x + 1, ty + 2, 4, 4, 1, Theme.ACCENT);
            text(g, r.s, x + 12, ty, Theme.TEXT, false, max + 6);
            ty += 10;
        }
        if (over > 0) u.windowEnd(g);
        Ui.rail(g, x + cw - 1, y, end - y, Math.round(from), Math.max(1, l.size() - over), l.size());
        return over;
    }

    /** Высота правила целиком. */
    static int height(Course.Unit unit, int cw) {
        int n = 0;
        for (String p : unit.rule) n += Ui.lines(p, cw - 14, false) * 10 + 4;
        return n;
    }

    /** Разговор: последняя реплика внизу, прошлые — над ней, сколько поместится. */
    static void talk(Ui u, GuiGraphics g, Course.Unit unit, int upto, int x, int y, int cw, int end, float since) {
        boolean s = u.small;
        int bw = cw - (s ? 22 : 44), pad = s ? 5 : 8, bottom = end;
        // высота каждой реплики
        int first = upto, room = end - y;
        while (first >= 0) {
            int h = height(unit.lines.get(first), bw - pad * 2, s) + (s ? 3 : 6);
            if (h > room) break;
            room -= h;
            first--;
        }
        first = Math.min(upto, first + 1);
        int ty = y;
        int friend = 1 + unit.index % 3;
        for (int i = first; i <= upto; i++) {
            Course.Line l = unit.lines.get(i);
            boolean now = i == upto;
            int h = height(l, bw - pad * 2, s), in = now ? Math.round(8 * (1 - Anim.easeOut(Math.min(1, since / 0.25F)))) : 0;
            int tw = 0;
            for (String q : Ui.wrap(l.en(), bw - pad * 2, false)) tw = Math.max(tw, width(q, false));
            for (String q : Ui.wrap(l.ru(), bw - pad * 2, false)) tw = Math.max(tw, width(q, false));
            int w = tw + pad * 2, bx = l.second() ? x + cw - (s ? 20 : 40) - w : x + (s ? 20 : 40), by = ty + in;
            int face = l.second() ? friend : 0, mood = now && since < 0.4F + l.en().length() * 0.06F ? (int) (since * 8) % 2 : i == unit.lines.size() - 1 ? 2 : 0;
            EnglishArt.Fr f = EnglishArt.HEADS[face][mood];
            int hx = l.second() ? x + cw - (s ? 9 : 18) : x + (s ? 9 : 18);
            if (s) small(g, face, mood, hx, by + 9);
            else Ui.cat(g, f, hx, by + 27);
            int c = l.second() ? Theme.dark ? 0xFF2F4A6E : 0xFFDCEBFF : Theme.dark ? Theme.CONTROL : 0xFFEFEFF3;
            rect(g, bx, by, w, h, s ? 4 : 6, c);
            for (int k = 0; k < 4; k++) fill(g, l.second() ? bx + w : bx - 4 + k, by + 8 + (l.second() ? k : k), l.second() ? 4 - k : 4 - k, 1, c);
            int yy = u.english(g, l.en(), bx + pad, by + (s ? 4 : 6), bw - pad * 2, now ? Theme.TEXT : Theme.mix(Theme.TEXT, c, 0.25F), false);
            u.para(g, l.ru(), bx + pad, yy, bw - pad * 2, Theme.mix(Theme.TEXT, c, now ? 0.38F : 0.5F), false);
            u.hit(bx, by, w, h, () -> Voice.play(unit, l.en(), false));
            ty += h + (s ? 3 : 6);
        }
    }

    static int height(Course.Line l, int max, boolean s) {
        return Ui.lines(l.en(), max, false) * 10 + Ui.lines(l.ru(), max, false) * 9 + (s ? 6 : 10);
    }

    /** Мордочка 15x13 для телефона. */
    static void small(GuiGraphics g, int face, int mood, int cx, int cy) {
        int[][] c = {{0xFFF2953F, 0xFFD2712A, 0xFFFFF1DC}, {0xFF98A4BE, 0xFF727E9C, 0xFFF2F4FC}, {0xFFFBE8CC, 0xFFE9C89C, 0xFFFFFFFF}, {0xFF4A4470, 0xFF36305A, 0xFFFFFFFF}};
        int a = c[face][0], b = c[face][1], w = c[face][2], ink = face == 3 ? 0xFFFFE27A : 0xFF2A1710, x = cx - 7, y = cy - 6;
        fill(g, x + 1, y - 1, 3, 3, b);
        fill(g, x + 11, y - 1, 3, 3, b);
        fill(g, x + 2, y, 1, 2, 0xFFFF9DB8);
        fill(g, x + 12, y, 1, 2, 0xFFFF9DB8);
        rect(g, x, y + 1, 15, 11, 3, a);
        fill(g, x + 6, y + 1, 1, 2, b);
        fill(g, x + 8, y + 1, 1, 2, b);
        rect(g, x + 4, y + 7, 7, 4, 1, w);
        fill(g, x + 7, y + 7, 1, 1, 0xFFE8607E);
        if (mood == 2) {
            fill(g, x + 3, y + 5, 2, 1, ink);
            fill(g, x + 10, y + 5, 2, 1, ink);
        } else {
            fill(g, x + 3, y + 4, 2, 3, ink);
            fill(g, x + 10, y + 4, 2, 3, ink);
        }
        if (mood == 1) fill(g, x + 6, y + 9, 3, 2, 0xFF8A2F3E);
    }

    private Pages() {}
}
