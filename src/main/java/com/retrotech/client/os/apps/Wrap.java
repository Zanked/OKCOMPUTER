package com.retrotech.client.os.apps;

import com.retrotech.client.os.OsDraw;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Перенос текста по словам (длинные слова режутся посимвольно) с кэшем — для отзывов, описаний и заметок. */
public final class Wrap {
    private static final Map<String, List<String>> CACHE = new java.util.LinkedHashMap<>(128, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, List<String>> e) {
            return size() > 1200;
        }
    };

    public static List<String> lines(String s, int maxPx, boolean bold) {
        String key = maxPx + (bold ? "B|" : "|") + s;
        List<String> c = CACHE.get(key);
        if (c != null) return c;
        List<String> out = new ArrayList<>();
        for (String para : s.split("\n", -1)) {
            int[] starts = breaks(para, maxPx, bold);
            for (int i = 0; i < starts.length; i++) {
                int a = starts[i], b = i + 1 < starts.length ? starts[i + 1] : para.length();
                out.add(para.substring(a, b).stripTrailing());
            }
        }
        CACHE.put(key, out);
        return out;
    }

    /** Не больше max строк; последняя — с «…», если текст не уместился. */
    public static List<String> clamp(String s, int maxPx, boolean bold, int max) {
        List<String> all = lines(s, maxPx, bold);
        if (all.size() <= max) return all;
        List<String> out = new ArrayList<>(all.subList(0, max));
        String last = out.get(max - 1);
        out.set(max - 1, OsDraw.fit(last + " …………", maxPx, bold).replaceAll("[ .…]*…$", "…"));
        return out;
    }

    /**
     * Начала визуальных строк одной логической строки (без '\n'): по словам, а слово шире строки — по символам.
     * Пробелы остаются в конце строки, поэтому каждый символ принадлежит ровно одной визуальной строке
     * (нужно редактору для курсора).
     */
    static int[] breaks(String s, int maxPx, boolean bold) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        int lineStart = 0, i = 0, n = s.length();
        while (i < n) {
            // следующее слово вместе с пробелами после него
            int j = i;
            while (j < n && s.charAt(j) != ' ') j++;
            int wordEnd = j;
            while (j < n && s.charAt(j) == ' ') j++;
            if (OsDraw.width(s.substring(lineStart, wordEnd), bold) <= maxPx) {
                i = j;
                continue;
            }
            if (i > lineStart) {                     // слово на новую строку
                lineStart = i;
                starts.add(lineStart);
                if (OsDraw.width(s.substring(lineStart, wordEnd), bold) <= maxPx) {
                    i = j;
                    continue;
                }
            }
            // слово само шире строки — режем по символам
            int k = lineStart;
            while (k < wordEnd) {
                int next = s.offsetByCodePoints(k, 1);
                if (OsDraw.width(s.substring(lineStart, next), bold) > maxPx && k > lineStart) {
                    lineStart = k;
                    starts.add(lineStart);
                }
                k = next;
            }
            i = j;
        }
        int[] r = new int[starts.size()];
        for (int k = 0; k < r.length; k++) r[k] = starts.get(k);
        return r;
    }

    private Wrap() {}
}
