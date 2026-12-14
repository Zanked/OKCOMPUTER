package com.retrotech.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.tube.TubeHttp;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

/**
 * Сеть «Компаса»: загрузка страниц (только http/https, с ограничением размера и времени), поиск (DuckDuckGo,
 * а если он не отвечает — Википедия) и подсказки к поиску. Всё в фоновых потоках.
 */
public final class Web {
    static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .connectTimeout(Duration.ofSeconds(10))
            .version(HttpClient.Version.HTTP_1_1)
            .build();
    private static final ExecutorService POOL = Executors.newFixedThreadPool(3, r -> {
        Thread t = new Thread(r, "Compass-net");
        t.setDaemon(true);
        return t;
    });

    /** Ошибка загрузки с понятной причиной: net, 404, type, empty, url. */
    public static final class WebError extends IOException {
        public final String reason;

        public WebError(String reason, String msg) {
            super(msg);
            this.reason = reason;
        }
    }

    private Web() {}

    // ------------------------------------------------------------------ адрес
    /** Что ввели в адресную строку: адрес сайта или поисковый запрос. */
    public static String resolveInput(String in) {
        String s = in.trim();
        if (s.isEmpty()) return null;
        String low = s.toLowerCase(Locale.ROOT);
        if (low.startsWith("http://") || low.startsWith("https://")) return s;
        if (!s.contains(" ") && s.matches("(?i)[\\p{L}0-9.-]+\\.[\\p{L}]{2,}(:[0-9]+)?(/.*)?")) return "https://" + s;
        return searchUrl(s);
    }

    public static String searchUrl(String q) {
        return "compass:search?q=" + URLEncoder.encode(q.trim(), StandardCharsets.UTF_8);
    }

    public static String searchQuery(String url) {
        if (url == null || !url.startsWith("compass:search?q=")) return null;
        return URLDecoder.decode(url.substring("compass:search?q=".length()), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ загрузка
    public static CompletableFuture<WebPage> load(String url) {
        return CompletableFuture.supplyAsync(() -> {
            long t0 = System.nanoTime();
            try {
                String q = searchQuery(url);
                WebPage p = q != null ? search(q) : fetch(url);
                p.loadMs = (System.nanoTime() - t0) / 1_000_000;
                return p;
            } catch (WebError e) {
                throw new java.util.concurrent.CompletionException(e);
            } catch (IOException e) {
                throw new java.util.concurrent.CompletionException(new WebError("net", String.valueOf(e.getMessage())));
            } catch (Exception e) {
                throw new java.util.concurrent.CompletionException(new WebError("parse", String.valueOf(e)));
            }
        }, POOL);
    }

    static WebPage fetch(String url) throws IOException {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new WebError("url", url);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) throw new WebError("url", url);
        HttpRequest req = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", TubeHttp.BROWSER_UA)
                .header("Accept", "text/html,application/xhtml+xml,text/plain;q=0.9,*/*;q=0.5")
                .header("Accept-Language", "ru,en;q=0.8")
                .GET().build();
        HttpResponse<InputStream> r;
        try {
            r = CLIENT.send(req, HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new WebError("net", "interrupted");
        } catch (IllegalArgumentException e) {
            throw new WebError("url", url);
        }
        String finalUrl = r.uri().toString();
        int code = r.statusCode();
        String type = r.headers().firstValue("content-type").orElse("text/html").toLowerCase(Locale.ROOT);
        byte[] body;
        try (InputStream in = r.body()) {
            body = readCapped(in);
        }
        if (code == 404 || code == 410) throw new WebError("404", "HTTP " + code);
        // защита от ботов (Cloudflare и т. п.): сайт требует настоящий браузер со скриптами
        if (code == 403 || code == 429 || code == 503) {
            boolean shield = r.headers().firstValue("server").orElse("").toLowerCase(Locale.ROOT).contains("cloudflare")
                    || r.headers().firstValue("cf-ray").isPresent() || code == 429;
            throw new WebError(shield ? "blocked" : "http", "HTTP " + code);
        }
        if (code >= 400) throw new WebError("http", "HTTP " + code);
        if (type.startsWith("image/")) {
            WebPage.Block b = new WebPage.Block(WebPage.Kind.IMG, List.of());
            b.src = finalUrl;
            b.alt = "";
            return new WebPage(finalUrl, WebPage.host(finalUrl), new ArrayList<>(List.of(b)), body.length);
        }
        Charset cs = charset(type);
        if (type.startsWith("text/plain")) {
            String text = new String(body, cs != null ? cs : StandardCharsets.UTF_8);
            List<WebPage.Block> blocks = new ArrayList<>();
            for (String para : text.split("\\n\\s*\\n")) {
                String t = WebPage.clean(para);
                if (!t.isBlank()) blocks.add(new WebPage.Block(WebPage.Kind.P, List.of(new WebPage.Run(t, 0, null))));
                if (blocks.size() > WebPage.MAX_BLOCKS) break;
            }
            return new WebPage(finalUrl, WebPage.host(finalUrl), blocks, body.length);
        }
        if (!type.contains("html") && !type.contains("xml")) throw new WebError("type", type);
        Document doc = Jsoup.parse(new java.io.ByteArrayInputStream(body), cs != null ? cs.name() : null, finalUrl);
        WebPage p = WebPage.parse(doc, finalUrl, body.length);
        if (p.blocks.isEmpty()) throw new WebError("empty", finalUrl);
        return p;
    }

    private static Charset charset(String type) {
        int i = type.indexOf("charset=");
        if (i < 0) return null;
        String name = type.substring(i + 8).replace("\"", "").split("[;\\s]")[0];
        try {
            return Charset.forName(name);
        } catch (Exception e) {
            return null;
        }
    }

    static byte[] readCapped(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(64 * 1024);
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
            if (out.size() > MAX_BYTES) break;           // огромные страницы обрезаем
        }
        return out.toByteArray();
    }

    /** Картинка по адресу (не больше 8 МБ). */
    public static byte[] image(String url) throws IOException {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("User-Agent", TubeHttp.BROWSER_UA)
                .header("Accept", "image/png,image/jpeg,image/gif,image/webp,image/*;q=0.8")
                .GET().build();
        try {
            HttpResponse<InputStream> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() / 100 != 2) throw new IOException("HTTP " + r.statusCode());
            try (InputStream in = r.body()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(32 * 1024);
                byte[] buf = new byte[16 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 8 * 1024 * 1024) throw new IOException("too big");
                }
                return out.toByteArray();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("interrupted");
        }
    }

    // ------------------------------------------------------------------ поиск
    /** Результаты поиска как страница: DuckDuckGo, если не вышло — Википедия. */
    static WebPage search(String q) throws IOException {
        List<WebPage.Block> res;
        try {
            res = duck(q);
        } catch (IOException e) {
            res = List.of();
        }
        if (res.isEmpty()) res = wiki(q);
        if (res.isEmpty()) throw new WebError("nothing", q);
        WebPage p = new WebPage(searchUrl(q), q, new ArrayList<>(res), 0);
        p.results = true;
        return p;
    }

    static List<WebPage.Block> duck(String q) throws IOException {
        String url = "https://html.duckduckgo.com/html/?q=" + URLEncoder.encode(q, StandardCharsets.UTF_8) + "&kl=ru-ru";
        String html = new String(TubeHttp.bytes(url, TubeHttp.BROWSER_UA, 15), StandardCharsets.UTF_8);
        Document doc = Jsoup.parse(html, url);
        List<WebPage.Block> out = new ArrayList<>();
        for (Element r : doc.select(".result")) {
            if (r.hasClass("result--ad") || r.selectFirst(".badge--ad") != null) continue;
            Element a = r.selectFirst("a.result__a");
            if (a == null) continue;
            String href = a.absUrl("href");
            String real = unwrapDuck(href);
            if (real == null) continue;
            Element sn = r.selectFirst(".result__snippet");
            out.add(result(WebPage.clean(a.text()), real, sn != null ? WebPage.clean(sn.text()) : ""));
            if (out.size() >= 20) break;
        }
        return out;
    }

    /** У DuckDuckGo ссылки через переадресацию //duckduckgo.com/l/?uddg=… */
    static String unwrapDuck(String href) {
        if (href == null || href.isEmpty()) return null;
        int i = href.indexOf("uddg=");
        if (i >= 0) {
            String enc = href.substring(i + 5);
            int amp = enc.indexOf('&');
            if (amp >= 0) enc = enc.substring(0, amp);
            href = URLDecoder.decode(enc, StandardCharsets.UTF_8);
        }
        return href.startsWith("http://") || href.startsWith("https://") ? href : null;
    }

    static List<WebPage.Block> wiki(String q) throws IOException {
        boolean ru = q.chars().anyMatch(c -> Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CYRILLIC);
        String host = ru ? "ru.wikipedia.org" : "en.wikipedia.org";
        String url = "https://" + host + "/w/api.php?action=query&list=search&format=json&srlimit=15&srsearch="
                + URLEncoder.encode(q, StandardCharsets.UTF_8);
        List<WebPage.Block> out = new ArrayList<>();
        try {
            JsonObject o = JsonParser.parseString(new String(TubeHttp.bytes(url, TubeHttp.BROWSER_UA, 15), StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray arr = o.getAsJsonObject("query").getAsJsonArray("search");
            for (JsonElement el : arr) {
                JsonObject r = el.getAsJsonObject();
                String title = r.has("title") ? r.get("title").getAsString() : "";
                String snippet = WebPage.clean(Jsoup.parse(r.has("snippet") ? r.get("snippet").getAsString() : "").text());
                out.add(result(title, "https://" + host + "/wiki/" + URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8).replace("%2F", "/"), snippet));
            }
        } catch (RuntimeException e) {
            throw new WebError("net", "wiki search");
        }
        return out;
    }

    private static WebPage.Block result(String title, String url, String snippet) {
        WebPage.Block b = new WebPage.Block(WebPage.Kind.RESULT, List.of(new WebPage.Run(title, WebPage.Run.BOLD, url)));
        b.src = url;
        b.shownUrl = shown(url);
        b.snippet = snippet;
        return b;
    }

    /** Адрес для показа: без https:// и www., с расшифрованными русскими буквами. */
    public static String shown(String url) {
        String s = url;
        try {
            s = URLDecoder.decode(url.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
        }
        s = s.replaceFirst("^https?://", "").replaceFirst("^www\\.", "");
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        return WebPage.clean(s);
    }

    /** Подсказки к запросу (DuckDuckGo). */
    public static CompletableFuture<List<String>> suggest(String q) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                String url = "https://duckduckgo.com/ac/?type=list&q=" + URLEncoder.encode(q, StandardCharsets.UTF_8);
                JsonArray arr = JsonParser.parseString(new String(TubeHttp.bytes(url, TubeHttp.BROWSER_UA, 8), StandardCharsets.UTF_8)).getAsJsonArray();
                JsonArray list = arr.get(1).getAsJsonArray();
                List<String> out = new ArrayList<>();
                for (int i = 0; i < list.size() && out.size() < 6; i++) {
                    String s = WebPage.clean(list.get(i).getAsString());
                    if (!s.isBlank()) out.add(s);
                }
                return out;
            } catch (Exception e) {
                return List.<String>of();
            }
        }, POOL);
    }
}
