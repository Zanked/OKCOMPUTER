package com.retrotech.web;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;

/**
 * Страница для «Компаса»: HTML превращается в простой список блоков (заголовки, абзацы, списки, картинки, таблицы,
 * цитаты, код, видео). Скрипты не выполняются; навигация, реклама и прочий «обвес» выкидываются, основной текст
 * выбирается как в режиме чтения. Без классов Minecraft — разбирается в фоне и проверяется тестом на CI.
 */
public final class WebPage {
    /** Кусок текста одного стиля. href — ссылка (абсолютная) или null. */
    public record Run(String text, int style, String href) {
        public static final int BOLD = 1, ITALIC = 2, CODE = 4;
    }

    public enum Kind { H1, H2, H3, P, LI, QUOTE, CODE, CAPTION, IMG, HR, TABLE, VIDEO, RESULT }

    public static final class Block {
        public final Kind kind;
        public final List<Run> runs;
        public int depth;
        /** Маркер списка («•» или «3.»). */
        public String marker;
        /** Картинка: адрес, подпись, размеры из атрибутов (0 — неизвестно). Видео: id. Результат поиска: адрес. */
        public String src, alt;
        public int w, h;
        /** Таблица: строки → ячейки → куски текста; первая строка заголовка — header. */
        public List<List<List<Run>>> rows;
        public boolean header;
        /** id заголовка (для якорей #…). */
        public String anchor;
        /** Результат поиска: показываемый адрес и описание. */
        public String shownUrl, snippet;

        Block(Kind kind, List<Run> runs) {
            this.kind = kind;
            this.runs = runs;
        }

        public String text() {
            StringBuilder b = new StringBuilder();
            if (runs != null) for (Run r : runs) b.append(r.text());
            return b.toString();
        }
    }

    public final String url, title, site;
    public final List<Block> blocks;
    public final int bytes;
    public long loadMs;
    /** Это страница результатов поиска (рисуется по-своему). */
    public boolean results;

    public WebPage(String url, String title, List<Block> blocks, int bytes) {
        this.url = url;
        this.title = title;
        this.site = host(url);
        this.blocks = blocks;
        this.bytes = bytes;
    }

    public static String host(String url) {
        try {
            String h = java.net.URI.create(url).getHost();
            if (h == null) return "";
            return h.startsWith("www.") ? h.substring(4) : h;
        } catch (Exception e) {
            return "";
        }
    }

    // ------------------------------------------------------------------ разбор
    static final int MAX_BLOCKS = 3000, MAX_CHARS = 180_000, MAX_IMAGES = 120, MAX_ROWS = 60, MAX_COLS = 8;

    private final static String JUNK = "script,style,noscript,template,svg,canvas,form,input,button,select,textarea,nav,"
            + "[role=navigation],[role=banner],[role=contentinfo],[role=search],[hidden],[aria-hidden=true],"
            + ".mw-editsection,.reference,sup.reference,.navbox,.vertical-navbox,.noprint,.mw-jump-link,.catlinks,"
            + ".mw-cite-backlink,.sistersitebox,.metadata,.ambox,.mbox-small,.printfooter,.mw-authority-control,"
            + ".toc,#toc,.navbar,.hatnote,.shortdescription,.mw-empty-elt,"
            + ".ad,.ads,.advert,.advertisement,.banner,.cookie,.cookies,.consent,.popup,.modal,.share,.social,.newsletter,.sidebar,.related";

    /** HTML → страница. */
    public static WebPage parse(String html, String url, int bytes) {
        return parse(Jsoup.parse(html, url), url, bytes);
    }

    public static WebPage parse(Document doc, String url, int bytes) {
        String title = clean(doc.title());
        doc.select(JUNK).remove();
        Element root = mainContent(doc);
        Parser p = new Parser();
        if (root.tagName().equals("body")) {                       // без основного блока — уберём шапки и подвалы
            root.select("header,footer,aside").remove();
        }
        p.walk(root, 0);
        p.flush();
        if (title.isEmpty()) {
            for (Block b : p.out) if (b.kind == Kind.H1) {
                title = b.text();
                break;
            }
        }
        if (title.isEmpty()) title = host(url);
        // первый заголовок, совпадающий с названием страницы, оставляем; пустые абзацы выкидываем
        p.out.removeIf(b -> (b.kind == Kind.P || b.kind == Kind.LI || b.kind == Kind.QUOTE || b.kind == Kind.CAPTION) && b.text().isBlank());
        return new WebPage(url, title, p.out, bytes);
    }

    /** Основное содержимое: вики (MediaWiki), article/main, иначе блок с наибольшим количеством текста в абзацах. */
    static Element mainContent(Document doc) {
        // MediaWiki (Википедия, Minecraft Wiki): текст статьи — самый большой .mw-parser-output (бывают мелкие в значках)
        Element mw = doc.selectFirst("#mw-content-text > .mw-parser-output");
        if (mw == null) {
            int best = 0;
            for (Element e : doc.select(".mw-parser-output")) {
                int n = e.text().length();
                if (n > best) {
                    best = n;
                    mw = e;
                }
            }
        }
        if (mw != null) {
            Element h = doc.selectFirst("#firstHeading");
            if (h != null) mw.prependChild(new Element("h1").text(h.text()));
            return mw;
        }
        for (String sel : new String[] {"article", "main", "[role=main]", "#content", ".post-content", ".entry-content", ".article-body", "#main"}) {
            Element e = doc.selectFirst(sel);
            if (e != null && e.text().length() > 400) return e;
        }
        Element best = doc.body() != null ? doc.body() : doc;
        int bestScore = 0;
        for (Element e : doc.select("div,section,td")) {
            int score = 0;
            for (Element c : e.children()) if (c.tagName().equals("p")) score += c.text().length();
            if (score > bestScore) {
                bestScore = score;
                best = e;
            }
        }
        return bestScore > 300 ? best : (doc.body() != null ? doc.body() : doc);
    }

    /** Текст без управляющих символов, кодов §, мягких переносов и невидимых пробелов. */
    public static String clean(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder(s.length());
        boolean space = false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == ' ' || c == ' ' || c == ' ') c = ' ';
            if (c == '­' || c == '§' || (c >= '​' && c <= '‏') || (c >= '‪' && c <= '‮') || c == '﻿') continue;
            if (c < ' ' || c == 127) continue;
            if (c == ' ') {
                if (space) continue;
                space = true;
            } else space = false;
            b.append(c);
        }
        return b.toString();
    }

    private static final class Parser {
        final List<Block> out = new ArrayList<>();
        List<Run> runs = new ArrayList<>();
        int chars, images;

        boolean full() {
            return out.size() >= MAX_BLOCKS || chars >= MAX_CHARS;
        }

        void add(Block b) {
            if (full()) return;
            out.add(b);
        }

        /** Накопленный текст — в абзац. */
        void flush() {
            flushAs(Kind.P, 0, null);
        }

        void flushAs(Kind kind, int depth, String marker) {
            List<Run> r = trim(runs);
            runs = new ArrayList<>();
            if (r.isEmpty()) return;
            Block b = new Block(kind, r);
            b.depth = depth;
            b.marker = marker;
            for (Run x : r) chars += x.text().length();
            add(b);
        }

        void walk(Element e, int depth) {
            for (Node n : e.childNodes()) {
                if (full()) return;
                if (n instanceof TextNode t) {
                    text(t.getWholeText(), 0, null);
                    continue;
                }
                if (!(n instanceof Element c)) continue;
                block(c, depth);
            }
        }

        void block(Element c, int depth) {
            String tag = c.tagName().toLowerCase(Locale.ROOT);
            switch (tag) {
                case "h1", "h2", "h3", "h4", "h5", "h6" -> {
                    flush();
                    List<Run> r = new ArrayList<>();
                    inline(c, 0, null, r);
                    r = trim(r);
                    if (r.isEmpty()) return;
                    Kind k = tag.equals("h1") ? Kind.H1 : tag.equals("h2") ? Kind.H2 : Kind.H3;
                    Block b = new Block(k, r);
                    String id = c.id();
                    if (id.isEmpty()) {
                        Element span = c.selectFirst("[id]");
                        if (span != null) id = span.id();
                    }
                    b.anchor = id.isEmpty() ? null : id;
                    add(b);
                }
                case "p" -> {
                    flush();
                    inlineInto(c);
                    flush();
                }
                case "ul", "ol", "dl" -> {
                    flush();
                    list(c, depth, tag.equals("ol"));
                }
                case "blockquote" -> {
                    flush();
                    List<Run> r = new ArrayList<>();
                    inline(c, 0, null, r);
                    r = trim(r);
                    if (!r.isEmpty()) add(new Block(Kind.QUOTE, r));
                }
                case "pre" -> {
                    flush();
                    String code = c.wholeText();
                    if (code.length() > 6000) code = code.substring(0, 6000);
                    StringBuilder sb = new StringBuilder();
                    for (char ch : code.toCharArray()) {
                        if (ch == '\t') sb.append("    ");
                        else if (ch == '\n' || (ch >= ' ' && ch != 127 && ch != '§')) sb.append(ch);
                    }
                    String s = sb.toString().stripTrailing();
                    if (!s.isBlank()) {
                        add(new Block(Kind.CODE, List.of(new Run(s, Run.CODE, null))));
                        chars += s.length();
                    }
                }
                case "img" -> {
                    flush();
                    image(c);
                }
                case "figure", "picture" -> {
                    flush();
                    walk(c, depth);
                    flush();
                }
                case "figcaption" -> {
                    flush();
                    inlineInto(c);
                    flushAs(Kind.CAPTION, 0, null);
                }
                case "hr" -> {
                    flush();
                    add(new Block(Kind.HR, List.of()));
                }
                case "br" -> runs.add(new Run("\n", 0, null));
                case "table" -> {
                    flush();
                    table(c, depth);
                }
                case "iframe", "video", "embed" -> {
                    flush();
                    String id = youtubeId(c.absUrl("src"));
                    if (id != null) {
                        Block b = new Block(Kind.VIDEO, List.of());
                        b.src = id;
                        b.alt = clean(c.attr("title"));
                        add(b);
                    }
                }
                case "header", "footer", "aside" -> {
                    // внутри основного текста шапки статей бывают полезны (заголовок, дата) — оставим их текст
                    walk(c, depth);
                    flush();
                }
                case "div", "section", "article", "main", "center", "details", "summary", "dd", "dt", "body", "html", "span", "font" -> {
                    if (hasBlock(c)) {
                        if (!tag.equals("span") && !tag.equals("font")) flush();
                        walk(c, depth);
                        if (!tag.equals("span") && !tag.equals("font")) flush();
                    } else if (tag.equals("span") || tag.equals("font")) {
                        inline(c, 0, null, runs);
                    } else {
                        flush();
                        inlineInto(c);
                        flush();
                    }
                }
                default -> {
                    if (hasBlock(c)) walk(c, depth);
                    else inline(c, 0, null, runs);
                }
            }
        }

        private static final java.util.Set<String> BLOCKS = java.util.Set.of("p", "div", "section", "article", "ul", "ol", "dl",
                "table", "h1", "h2", "h3", "h4", "h5", "h6", "pre", "blockquote", "figure", "img", "hr", "iframe", "main", "header", "footer", "aside", "li");

        static boolean hasBlock(Element e) {
            for (Element c : e.getAllElements()) {
                if (c != e && BLOCKS.contains(c.tagName().toLowerCase(Locale.ROOT))) return true;
            }
            return false;
        }

        void inlineInto(Element c) {
            if (hasBlock(c)) {
                walk(c, 0);
                return;
            }
            inline(c, 0, null, runs);
        }

        void list(Element list, int depth, boolean ordered) {
            int n = 0;
            for (Element li : list.children()) {
                if (full()) return;
                String t = li.tagName().toLowerCase(Locale.ROOT);
                if (!t.equals("li") && !t.equals("dt") && !t.equals("dd")) continue;
                n++;
                String marker = ordered ? n + "." : t.equals("dt") ? "" : "•";
                // текст пункта до вложенного списка, вложенный — глубже
                List<Run> mine = new ArrayList<>();
                List<Element> nested = new ArrayList<>();
                for (Node node : li.childNodes()) {
                    if (node instanceof Element ce) {
                        String ct = ce.tagName().toLowerCase(Locale.ROOT);
                        if (ct.equals("ul") || ct.equals("ol")) {
                            nested.add(ce);
                            continue;
                        }
                        if (ct.equals("img")) continue;
                        if (hasBlock(ce) && !ct.equals("span") && !ct.equals("a")) {
                            // абзацы внутри пункта: их текст — в сам пункт
                            inline(ce, 0, null, mine);
                            mine.add(new Run(" ", 0, null));
                            continue;
                        }
                        inline(ce, t.equals("dt") ? Run.BOLD : 0, null, mine);
                    } else if (node instanceof TextNode tn) {
                        addText(mine, tn.getWholeText(), t.equals("dt") ? Run.BOLD : 0, null);
                    }
                }
                runs = mine;
                flushAs(Kind.LI, Math.min(depth, 4), marker);
                for (Element ne : nested) list(ne, depth + 1, ne.tagName().equalsIgnoreCase("ol"));
            }
        }

        void image(Element img) {
            if (images >= MAX_IMAGES) return;
            String src = bestSrc(img);
            if (src == null || src.startsWith("data:") || src.toLowerCase(Locale.ROOT).contains(".svg")) return;
            int w = num(img.attr("width")), h = num(img.attr("height"));
            if (w > 0 && h > 0 && w < 48 && h < 48) return;        // значки, смайлы, счётчики
            Block b = new Block(Kind.IMG, List.of());
            b.src = src;
            b.alt = clean(img.attr("alt"));
            b.w = w;
            b.h = h;
            images++;
            add(b);
        }

        static String bestSrc(Element img) {
            String srcset = img.attr("srcset");
            String best = null;
            int bestW = 0;
            if (!srcset.isEmpty()) {
                for (String part : srcset.split(",")) {
                    String[] bits = part.trim().split("\\s+");
                    if (bits.length == 0 || bits[0].isEmpty()) continue;
                    int w = bits.length > 1 && bits[1].endsWith("w") ? num(bits[1].substring(0, bits[1].length() - 1)) : bits.length > 1 && bits[1].endsWith("x") ? (int) (parseD(bits[1]) * 400) : 400;
                    if (w <= 900 && w > bestW) {
                        bestW = w;
                        best = bits[0];
                    }
                }
            }
            if (best != null) return img.absUrl("srcset").isEmpty() ? resolve(img, best) : resolve(img, best);
            for (String a : new String[] {"src", "data-src", "data-original", "data-lazy-src"}) {
                String u = img.absUrl(a);
                if (!u.isEmpty()) return u;
            }
            return null;
        }

        static String resolve(Element base, String rel) {
            try {
                return java.net.URI.create(base.baseUri()).resolve(rel.replace(" ", "%20")).toString();
            } catch (Exception e) {
                return null;
            }
        }

        static double parseD(String s) {
            try {
                return Double.parseDouble(s.replaceAll("[^0-9.]", ""));
            } catch (Exception e) {
                return 1;
            }
        }

        static int num(String s) {
            try {
                String d = s.replaceAll("[^0-9]", "");
                return d.isEmpty() ? 0 : Math.min(10000, Integer.parseInt(d.length() > 5 ? d.substring(0, 5) : d));
            } catch (Exception e) {
                return 0;
            }
        }

        void table(Element t, int depth) {
            List<List<List<Run>>> rows = new ArrayList<>();
            boolean header = false;
            int cols = 0;
            for (Element tr : t.select("tr")) {
                if (tr.parents().stream().filter(x -> x.tagName().equals("table")).findFirst().orElse(null) != t) continue;    // вложенные таблицы — позже
                List<List<Run>> row = new ArrayList<>();
                boolean allTh = true;
                for (Element cell : tr.children()) {
                    String ct = cell.tagName().toLowerCase(Locale.ROOT);
                    if (!ct.equals("td") && !ct.equals("th")) continue;
                    if (!ct.equals("th")) allTh = false;
                    List<Run> r = new ArrayList<>();
                    inline(cell, ct.equals("th") ? Run.BOLD : 0, null, r);
                    row.add(trim(r));
                    if (row.size() >= MAX_COLS) break;
                }
                if (row.isEmpty()) continue;
                if (rows.isEmpty() && allTh) header = true;
                cols = Math.max(cols, row.size());
                rows.add(row);
                if (rows.size() >= MAX_ROWS) break;
            }
            // таблица-«вёрстка» (одна колонка) — это просто содержимое
            if (cols <= 1) {
                walk(t, depth);
                flush();
                return;
            }
            Block b = new Block(Kind.TABLE, List.of());
            b.rows = rows;
            b.header = header;
            for (List<List<Run>> r : rows) for (List<Run> c : r) for (Run x : c) chars += x.text().length();
            add(b);
            // картинки из ячеек (инфобоксы вики) — отдельно, под таблицей
            for (Element img : t.select("img")) {
                int w = num(img.attr("width"));
                if (w >= 100) image(img);
                if (images > 3 && w < 200) break;
            }
        }

        /** Текст элемента с учётом жирного, курсива, кода и ссылок. Картинки внутри строки пропускаются. */
        void inline(Element e, int style, String href, List<Run> into) {
            String tag = e.tagName().toLowerCase(Locale.ROOT);
            int st = style;
            String link = href;
            switch (tag) {
                case "b", "strong", "th" -> st |= Run.BOLD;
                case "i", "em", "cite", "var", "dfn" -> st |= Run.ITALIC;
                case "code", "kbd", "tt", "samp" -> st |= Run.CODE;
                case "a" -> {
                    String u = e.absUrl("href");
                    if (u.startsWith("http://") || u.startsWith("https://")) link = u;
                }
                case "br" -> {
                    into.add(new Run("\n", 0, null));
                    return;
                }
                case "img", "sup" -> {
                    if (tag.equals("sup")) addText(into, e.text(), st, link);
                    return;
                }
                default -> {}
            }
            for (Node n : e.childNodes()) {
                if (n instanceof TextNode t) addText(into, t.getWholeText(), st, link);
                else if (n instanceof Element c) {
                    String ct = c.tagName().toLowerCase(Locale.ROOT);
                    if (ct.equals("ul") || ct.equals("ol") || ct.equals("table")) continue;
                    if (ct.equals("p") || ct.equals("div") || ct.equals("li")) {
                        if (!into.isEmpty()) into.add(new Run(" ", 0, null));
                    }
                    inline(c, st, link, into);
                }
            }
        }

        void text(String s, int style, String href) {
            addText(runs, s, style, href);
        }

        static void addText(List<Run> into, String s, int style, String href) {
            String t = clean(s);
            if (t.isEmpty()) return;
            // склеиваем с предыдущим куском того же стиля — меньше объектов
            if (!into.isEmpty()) {
                Run last = into.get(into.size() - 1);
                if (last.style() == style && java.util.Objects.equals(last.href(), href) && !last.text().equals("\n")) {
                    String joined = last.text() + t;
                    if (joined.contains("  ")) joined = joined.replace("  ", " ");
                    into.set(into.size() - 1, new Run(joined, style, href));
                    return;
                }
                if (last.text().endsWith(" ") && t.startsWith(" ")) t = t.substring(1);
                if (t.isEmpty()) return;
            }
            into.add(new Run(t, style, href));
        }

        /** Без пробелов и переводов строк по краям. */
        static List<Run> trim(List<Run> r) {
            List<Run> out = new ArrayList<>(r);
            while (!out.isEmpty() && (out.get(0).text().isBlank())) out.remove(0);
            while (!out.isEmpty() && (out.get(out.size() - 1).text().isBlank())) out.remove(out.size() - 1);
            if (out.isEmpty()) return out;
            Run a = out.get(0);
            out.set(0, new Run(a.text().stripLeading(), a.style(), a.href()));
            Run z = out.get(out.size() - 1);
            out.set(out.size() - 1, new Run(z.text().stripTrailing(), z.style(), z.href()));
            return out;
        }
    }

    /** id ролика YouTube из ссылки (watch, youtu.be, embed, shorts) или null. */
    public static String youtubeId(String url) {
        if (url == null || url.isEmpty()) return null;
        String host = host(url);
        if (!(host.endsWith("youtube.com") || host.equals("youtu.be") || host.endsWith("youtube-nocookie.com"))) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?:v=|youtu\\.be/|/embed/|/shorts/|/live/)([A-Za-z0-9_-]{11})").matcher(url);
        return m.find() ? m.group(1) : null;
    }
}
