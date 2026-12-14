package com.retrotech.client.os.apps;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.web.WebImages;
import com.retrotech.web.WebPage;
import com.retrotech.web.WebPage.Block;
import com.retrotech.web.WebPage.Kind;
import com.retrotech.web.WebPage.Run;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Раскладка страницы «Компаса» по ширине: слова переносятся по строкам (слишком длинные — по буквам), заголовки,
 * списки, цитаты, код, картинки, таблицы. Делается один раз на ширину и при появлении картинок; рисуются только
 * видимые элементы (они отсортированы по y).
 */
final class PageLayout {
    static final int LINE = 10;
    static final int T_TEXT = 0, T_RECT = 1, T_IMG = 2, T_VIDEO = 3, T_BULLET = 4;

    /** Кусок строки одного стиля. */
    static final class Seg {
        String text;
        int x, w, style;
        String href;
    }

    static final class El {
        int type, x, y, w, h;
        List<Seg> segs;
        int scale = 1, color, radius;
        /** Роль текста: обычный, заголовок, подпись, ссылка-адрес (зелёный), описание. */
        int role;
        String src, alt;
    }

    record Toc(String title, int y, int level) {}

    static final int R_BODY = 0, R_HEAD = 1, R_MUTED = 2, R_URL = 3, R_CODE = 4, R_QUOTE = 5;

    final List<El> els = new ArrayList<>();
    final List<Toc> toc = new ArrayList<>();
    final Map<String, Integer> anchors = new HashMap<>();
    int height;
    final int width;

    private static final Map<String, Integer> WIDTHS = new HashMap<>();

    static int width(String s, boolean bold) {
        String key = (bold ? "\u0001" : "") + s;
        Integer w = WIDTHS.get(key);
        if (w != null) return w;
        int v = OsDraw.width(s, bold);
        if (WIDTHS.size() > 30_000) WIDTHS.clear();
        WIDTHS.put(key, v);
        return v;
    }

    PageLayout(WebPage page, int w) {
        this.width = w;
        int y = 6;
        List<Block> bs = page.blocks;
        for (int i = 0; i < bs.size(); i++) {
            Block b = bs.get(i);
            Kind next = i + 1 < bs.size() ? bs.get(i + 1).kind : null;
            y = block(b, y, next, i == 0);
        }
        height = y + 10;
    }

    private int block(Block b, int y, Kind next, boolean first) {
        switch (b.kind) {
            case H1 -> {
                if (!first) y += 8;
                int top = y;
                y = text(b.runs, 0, y, width, 2, Run.BOLD, R_HEAD, 18);
                if (b.anchor != null) anchors.put(b.anchor, top);
                return y + 6;
            }
            case H2 -> {
                y += first ? 0 : 10;
                int top = y;
                y = text(b.runs, 0, y, width, 1, Run.BOLD, R_HEAD, 11);
                rect(0, y + 1, width, 1, 0, 0x1F000000);
                toc.add(new Toc(b.text(), top, 2));
                if (b.anchor != null) anchors.put(b.anchor, top);
                return y + 6;
            }
            case H3 -> {
                y += first ? 0 : 6;
                int top = y;
                y = text(b.runs, 0, y, width, 1, Run.BOLD, R_HEAD, 11);
                toc.add(new Toc(b.text(), top, 3));
                if (b.anchor != null) anchors.put(b.anchor, top);
                return y + 3;
            }
            case P -> {
                return text(b.runs, 0, y, width, 1, 0, R_BODY, LINE) + 6;
            }
            case CAPTION -> {
                return text(b.runs, 0, y, width, 1, Run.ITALIC, R_MUTED, LINE) + 6;
            }
            case LI -> {
                int indent = 10 + Math.min(4, b.depth) * 10;
                if (b.marker != null && !b.marker.isEmpty()) {
                    if (b.marker.equals("•")) {
                        El e = new El();
                        e.type = T_BULLET;
                        e.x = indent - 7;
                        e.y = y + 3;
                        e.w = e.h = 2;
                        els.add(e);
                    } else {
                        List<Run> m = List.of(new Run(b.marker, 0, null));
                        int mw = width(b.marker, false);
                        text(m, Math.max(0, indent - 3 - mw), y, mw + 2, 1, 0, R_MUTED, LINE);
                    }
                }
                y = text(b.runs, indent, y, width - indent, 1, 0, R_BODY, LINE);
                return y + (next == Kind.LI ? 3 : 7);
            }
            case QUOTE -> {
                int start = els.size();
                int top = y;
                y = text(b.runs, 9, y, width - 9, 1, Run.ITALIC, R_QUOTE, LINE);
                // полоса слева — по кусочку на строку (невысокие элементы: видимые ищутся быстро)
                for (int ly = top; ly < y; ly += LINE) rect(1, ly - 1, 2, Math.min(LINE, y - ly) + 1, 0, 0xFF8FB8E8);
                sortFrom(start);
                return y + 7;
            }
            case CODE -> {
                rect(0, y, width, 4, 0, 0x0F000000);
                y += 4;
                String code = b.runs.isEmpty() ? "" : b.runs.get(0).text();
                String[] lines = code.split("\n", -1);
                int shown = 0;
                for (String line : lines) {
                    if (shown++ > 200) break;
                    // код не переносим по словам — режем по буквам; фон — по строке
                    List<String> parts = chars(line.isEmpty() ? " " : line, width - 10, false);
                    for (String part : parts) {
                        rect(0, y, width, 9, 0, 0x0F000000);
                        textLine(List.of(seg(part, 5, 0, Run.CODE, null)), y, 1, R_CODE);
                        y += 9;
                    }
                }
                rect(0, y, width, 4, 0, 0x0F000000);
                return y + 13;
            }
            case HR -> {
                rect(0, y + 3, width, 1, 0, 0x1F000000);
                return y + 10;
            }
            case IMG -> {
                return image(b, y);
            }
            case VIDEO -> {
                El e = new El();
                e.type = T_VIDEO;
                e.x = 0;
                e.y = y;
                e.w = Math.min(width, 220);
                e.h = 40;
                e.src = b.src;
                e.alt = b.alt;
                els.add(e);
                return y + 47;
            }
            case TABLE -> {
                return table(b, y);
            }
            case RESULT -> {
                int top = y;
                y = textClamp(b.runs, 0, y, width, 1, Run.BOLD, R_BODY, LINE, 2);
                if (b.shownUrl != null) y = textClamp(List.of(new Run(b.shownUrl, 0, b.src)), 0, y, width, 1, 0, R_URL, LINE, 1);
                if (b.snippet != null && !b.snippet.isEmpty()) y = textClamp(List.of(new Run(b.snippet, 0, null)), 0, y, width, 1, 0, R_MUTED, LINE, 3);
                return Math.max(y, top + 10) + 9;
            }
            default -> {
                return y;
            }
        }
    }

    private void sortFrom(int start) {
        List<El> added = new ArrayList<>(els.subList(start, els.size()));
        added.sort((a, c) -> Integer.compare(a.y, c.y));
        for (int i = 0; i < added.size(); i++) els.set(start + i, added.get(i));
    }

    private int image(Block b, int y) {
        WebImages.Img img = WebImages.get(b.src);
        if (img == null && WebImages.failed(b.src)) {
            if (b.alt == null || b.alt.isBlank()) return y;
            return text(List.of(new Run("[" + b.alt + "]", Run.ITALIC, null)), 0, y, width, 1, 0, R_MUTED, LINE) + 6;
        }
        // размер: из атрибутов страницы (CSS-пиксели ≈ 2 пикселя экрана ОС), иначе из самой картинки
        int cssW = b.w > 0 ? b.w : img != null ? img.w() : 0;
        int cssH = b.h > 0 && b.w > 0 ? b.h : 0;
        float aspect = img != null ? img.h() / (float) img.w() : cssW > 0 && cssH > 0 ? cssH / (float) cssW : 0.6F;
        int dw = cssW > 0 ? Math.round(cssW * 0.5F) : width;
        dw = Math.max(24, Math.min(width, dw));
        int dh = Math.max(8, Math.round(dw * aspect));
        if (dh > 200) {                                   // высокие картинки — по высоте
            dh = 200;
            dw = Math.max(16, Math.round(200 / aspect));
        }
        El e = new El();
        e.type = T_IMG;
        e.x = 0;
        e.y = y;
        e.w = dw;
        e.h = dh;
        e.src = b.src;
        e.alt = b.alt;
        els.add(e);
        return y + dh + 6;
    }

    private int table(Block b, int y) {
        int cols = 0;
        for (List<List<Run>> r : b.rows) cols = Math.max(cols, r.size());
        if (cols == 0) return y;
        cols = Math.min(cols, Math.max(1, (width - 1) / 30));
        int cw = (width - 1) / cols;
        int top = y;
        int start = els.size();
        for (int ri = 0; ri < b.rows.size(); ri++) {
            List<List<Run>> row = b.rows.get(ri);
            boolean head = ri == 0 && b.header;
            int rowTop = y, rowH = LINE + 4;
            int mark = els.size();
            for (int ci = 0; ci < Math.min(cols, row.size()); ci++) {
                int end = text(row.get(ci), ci * cw + 4, y + 3, cw - 7, 1, head ? Run.BOLD : 0, R_BODY, LINE);
                rowH = Math.max(rowH, end - y + 3);
            }
            if (head) {
                El bg = rect(1, rowTop + 1, cw * cols - 1, rowH - 1, 0, 0x0D000000);
                els.remove(bg);
                els.add(mark, bg);
            }
            rect(0, rowTop, cw * cols + 1, 1, 0, 0x26000000);
            for (int c = 0; c <= cols; c++) rect(c * cw, rowTop, 1, rowH + 1, 0, 0x26000000);
            y += rowH;
        }
        rect(0, y, cw * cols + 1, 1, 0, 0x26000000);
        sortFrom(start);                     // порядок по y (линии добавлены после текста строки)
        return y + 8;
    }

    private El rect(int x, int y, int w, int h, int r, int color) {
        El e = new El();
        e.type = T_RECT;
        e.x = x;
        e.y = y;
        e.w = w;
        e.h = h;
        e.radius = r;
        e.color = color;
        els.add(e);
        return e;
    }

    private static Seg seg(String text, int x, int w, int style, String href) {
        Seg s = new Seg();
        s.text = text;
        s.x = x;
        s.w = w;
        s.style = style;
        s.href = href;
        return s;
    }

    private void textLine(List<Seg> segs, int y, int scale, int role) {
        El e = new El();
        e.type = T_TEXT;
        e.y = y;
        e.h = LINE * scale;
        e.segs = segs;
        e.scale = scale;
        e.role = role;
        els.add(e);
    }

    private int textClamp(List<Run> runs, int x0, int y, int w, int scale, int extra, int role, int lh, int maxLines) {
        List<List<Seg>> lines = wrap(runs, w / scale, extra);
        if (lines.size() > maxLines) {
            lines = new ArrayList<>(lines.subList(0, maxLines));
            List<Seg> last = lines.get(maxLines - 1);
            if (!last.isEmpty()) {                      // «…» в конце обрезанного
                Seg s = last.get(last.size() - 1);
                boolean bold = (s.style & Run.BOLD) != 0;
                String t = s.text;
                int room = w / scale - s.x;
                while (!t.isEmpty() && width(t + "…", bold) > room) t = t.substring(0, t.length() - 1);
                s.text = t.stripTrailing() + "…";
                s.w = width(s.text, bold);
            }
        }
        for (List<Seg> l : lines) {
            for (Seg s : l) s.x += x0 / scale;
            textLine(l, y, scale, role);
            y += lh;
        }
        return y;
    }

    /** Переносит куски текста по ширине w и добавляет строки; возвращает y под последней. */
    private int text(List<Run> runs, int x0, int y, int w, int scale, int extra, int role, int lh) {
        return textClamp(runs, x0, y, w, scale, extra, role, lh, Integer.MAX_VALUE);
    }

    /** Перенос по словам с учётом стилей; слово длиннее строки режется по буквам; «\n» — новая строка. */
    static List<List<Seg>> wrap(List<Run> runs, int w, int extra) {
        List<List<Seg>> lines = new ArrayList<>();
        List<Seg> line = new ArrayList<>();
        int x = 0;
        w = Math.max(20, w);
        for (Run r : runs) {
            int style = r.style() | extra;
            boolean bold = (style & Run.BOLD) != 0;
            String t = r.text();
            if (t.equals("\n")) {
                lines.add(line);
                line = new ArrayList<>();
                x = 0;
                continue;
            }
            int i = 0;
            while (i < t.length()) {
                // слово вместе с пробелом после него
                int j = i;
                while (j < t.length() && t.charAt(j) != ' ') j++;
                while (j < t.length() && t.charAt(j) == ' ') j++;
                String word = t.substring(i, j);
                i = j;
                String bare = word.stripTrailing();
                int bw = width(bare, bold);
                if (x > 0 && x + bw > w) {
                    lines.add(line);
                    line = new ArrayList<>();
                    x = 0;
                    if (bare.isEmpty()) continue;            // пробел в начале строки не нужен
                }
                if (bw > w) {                                // не влезает и в пустую строку — по буквам
                    List<String> parts = chars(bare, w, bold);
                    for (int k = 0; k < parts.size(); k++) {
                        String p = parts.get(k);
                        add(line, p, x, width(p, bold), style, r.href());
                        if (k < parts.size() - 1) {
                            lines.add(line);
                            line = new ArrayList<>();
                            x = 0;
                        } else x += width(p, bold);
                    }
                    if (word.length() > bare.length()) {
                        int sw = width(" ", bold);
                        if (x + sw <= w) x += sw;
                    }
                    continue;
                }
                int ww = width(word, bold);
                add(line, word, x, ww, style, r.href());
                x += ww;
            }
        }
        if (!line.isEmpty() || lines.isEmpty()) lines.add(line);
        // хвостовые пробелы строк не рисуем (и не подчёркиваем у ссылок)
        for (List<Seg> l : lines) {
            if (l.isEmpty()) continue;
            Seg last = l.get(l.size() - 1);
            String s = last.text.stripTrailing();
            if (s.length() != last.text.length()) {
                last.text = s;
                last.w = width(s, (last.style & Run.BOLD) != 0);
            }
        }
        return lines;
    }

    /** К строке: склеиваем с предыдущим куском того же стиля. */
    private static void add(List<Seg> line, String text, int x, int w, int style, String href) {
        if (!line.isEmpty()) {
            Seg p = line.get(line.size() - 1);
            if (p.style == style && java.util.Objects.equals(p.href, href) && p.x + p.w == x) {
                p.text += text;
                p.w += w;
                return;
            }
        }
        line.add(seg(text, x, w, style, href));
    }

    /** Слово по буквам на части не шире w (суррогатные пары не разрываются). */
    static List<String> chars(String s, int w, boolean bold) {
        List<String> out = new ArrayList<>();
        int i = 0;
        while (i < s.length()) {
            int j = i;
            while (j < s.length()) {
                int next = s.offsetByCodePoints(j, 1);
                if (j > i && OsDraw.width(s.substring(i, next), bold) > w) break;
                j = next;
            }
            out.add(s.substring(i, j));
            i = j;
        }
        if (out.isEmpty()) out.add("");
        return out;
    }

    /** Первый элемент, который может быть виден при прокрутке top (элементы идут по y). */
    int firstVisible(int top) {
        int lo = 0, hi = els.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            El e = els.get(mid);
            if (e.y + e.h + 220 < top) lo = mid + 1;            // запас: высокие элементы (картинки, рамки таблиц)
            else hi = mid;
        }
        return lo;
    }
}
