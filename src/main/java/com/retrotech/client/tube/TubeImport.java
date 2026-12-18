package com.retrotech.client.tube;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.tube.Tube;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Перенос своего YouTube без входа в аккаунт: архив Google Takeout (подписки, плейлисты, «Смотреть позже»,
 * история просмотра) или экспорт подписок из NewPipe. Файлы кладут в .minecraft/paranoid/import — архивом .zip
 * или распакованными. Takeout приходит на языке аккаунта (имена папок и столбцов разные), поэтому файлы узнаются
 * по содержимому: ID каналов UC…, ID видео из 11 символов, ссылки watch?v=.
 * Разбор — в фоновом потоке, результат вливается в {@link TubeStore} из потока игры.
 */
public final class TubeImport {
    public record Result(List<TubeStore.Sub> subs, Map<String, List<Tube.Vid>> playlists, List<Tube.Vid> later,
                         List<TubeStore.Seen> history, int files) {
        public boolean empty() {
            return subs.isEmpty() && playlists.isEmpty() && later.isEmpty() && history.isEmpty();
        }
    }

    private static final long MAX_FILE = 200L << 20;
    private static final int MAX_HISTORY = 200;
    private static final Pattern CHANNEL_ID = Pattern.compile("UC[0-9A-Za-z_-]{22}");
    private static final Pattern VIDEO_ID = Pattern.compile("[0-9A-Za-z_-]{11}");
    private static final Pattern HTML_WATCH = Pattern.compile(
            "<a href=\"https?://(?:www\\.|music\\.)?youtube\\.com/watch\\?v=([0-9A-Za-z_-]{11})\">([^<]*)</a>"
                    + "(?:\\s*<br>\\s*<a href=\"(https?://www\\.youtube\\.com/channel/[0-9A-Za-z_-]+)\">([^<]*)</a>)?");
    private static final Pattern WATCHED_PREFIX = Pattern.compile(
            "^(?:Watched|Просмотрено(?: видео)?:?|Вы посмотрели:?|Переглянуто:?|Visto|Vu|Angesehen)\\s+");
    private static final List<String> LATER_NAMES = List.of("watch later", "смотреть позже", "переглянути пізніше");

    private final List<TubeStore.Sub> subs = new ArrayList<>();
    private final Map<String, List<Tube.Vid>> lists = new LinkedHashMap<>();
    private final List<Tube.Vid> later = new ArrayList<>();
    private final List<TubeStore.Seen> history = new ArrayList<>();
    private final java.util.Set<String> subUrls = new java.util.HashSet<>(), seenIds = new java.util.HashSet<>(),
            laterIds = new java.util.HashSet<>();
    private int files;

    private TubeImport() {}

    /** Папка, куда класть архив. */
    public static Path dir(Path gameDir) {
        return gameDir.resolve("paranoid").resolve("import");
    }

    /** Сколько подходящих файлов лежит в папке (для подсказки на экране; быстро, без чтения). */
    public static int count(Path dir) {
        if (!Files.isDirectory(dir)) return 0;
        try (Stream<Path> s = Files.walk(dir, 6)) {
            return (int) s.filter(Files::isRegularFile).filter(p -> kind(p.getFileName().toString()) != null).count();
        } catch (IOException | RuntimeException e) {
            return 0;
        }
    }

    public static CompletableFuture<Result> run(Path dir) {
        return CompletableFuture.supplyAsync(() -> {
            TubeImport im = new TubeImport();
            try {
                Files.createDirectories(dir);
            } catch (IOException ignored) {
                // нет папки — значит, и файлов нет
            }
            List<Path> paths;
            try (Stream<Path> s = Files.walk(dir, 6)) {
                paths = s.filter(Files::isRegularFile).sorted().toList();
            } catch (IOException e) {
                throw new java.util.concurrent.CompletionException(e);
            }
            for (Path p : paths) {
                String name = p.getFileName().toString();
                String kind = kind(name);
                if (kind == null) continue;
                try {
                    if (Files.size(p) > MAX_FILE && !kind.equals("zip")) continue;
                    if (kind.equals("zip")) im.zip(p);
                    else im.file(name, Files.readAllBytes(p));
                } catch (IOException | RuntimeException ignored) {
                    // битый файл — пропускаем, остальные импортируем
                }
            }
            return im.result();
        }, r -> {
            Thread t = new Thread(r, "PearTube-import");
            t.setDaemon(true);
            t.start();
        });
    }

    /** Разбор одного файла (для проверки и для файлов внутри архива). */
    static Result parse(String name, byte[] data) {
        TubeImport im = new TubeImport();
        im.file(name, data);
        return im.result();
    }

    private Result result() {
        history.sort((a, b) -> Long.compare(b.at(), a.at()));
        List<TubeStore.Seen> h = history.size() > MAX_HISTORY ? new ArrayList<>(history.subList(0, MAX_HISTORY)) : history;
        lists.values().removeIf(List::isEmpty);
        return new Result(subs, lists, later, h, files);
    }

    private static String kind(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        if (n.endsWith(".zip")) return "zip";
        if (n.endsWith(".csv")) return "csv";
        if (n.endsWith(".json")) return "json";
        if (n.endsWith(".html") || n.endsWith(".htm")) return "html";
        return null;
    }

    private void zip(Path p) throws IOException {
        try (ZipFile z = new ZipFile(p.toFile(), StandardCharsets.UTF_8)) {
            Enumeration<? extends ZipEntry> en = z.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (e.isDirectory()) continue;
                String full = e.getName();
                String name = full.substring(full.lastIndexOf('/') + 1);
                String kind = kind(name);
                if (kind == null || kind.equals("zip") || e.getSize() > MAX_FILE) continue;
                try (InputStream in = z.getInputStream(e)) {
                    file(name, read(in));
                } catch (IOException | RuntimeException ignored) {
                    // пропускаем один файл
                }
            }
        }
    }

    private static byte[] read(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_FILE) throw new IOException("too big");
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private void file(String name, byte[] data) {
        String kind = kind(name);
        if (kind == null) return;
        String text = new String(data, StandardCharsets.UTF_8);
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        boolean used = switch (kind) {
            case "csv" -> csv(name, text);
            case "json" -> json(text);
            case "html" -> html(text);
            default -> false;
        };
        if (used) files++;
    }

    // ------------------------------------------------------------------ CSV: подписки и плейлисты
    private boolean csv(String name, String text) {
        List<List<String>> rows = csvRows(text);
        if (rows.isEmpty()) return false;
        // подписки: в строке и ID канала, и ссылка на тот же канал (у комментариев и прочего ссылки нет)
        int subRows = 0;
        for (List<String> r : rows) {
            String id = null, url = null, title = null;
            for (String f : r) {
                String t = f.trim();
                if (id == null && t.length() == 24 && CHANNEL_ID.matcher(t).matches()) id = t;
                else if (url == null && t.contains("youtube.com/channel/")) url = t;
                else if (!t.isEmpty() && !t.startsWith("http")) title = t;
            }
            if (id == null || url == null || !url.endsWith(id)) continue;
            subRows++;
            addSub("https://www.youtube.com/channel/" + id, title != null ? title : id, null);
        }
        if (subRows > 0) return true;
        // плейлист: первая колонка — ID видео (заголовки и метаданные пропускаются сами)
        List<Tube.Vid> vids = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (List<String> r : rows) {
            if (r.isEmpty()) continue;
            String id = r.get(0).trim();
            if (!VIDEO_ID.matcher(id).matches() || !ids.add(id)) continue;
            vids.add(vid(id, "", null, null));
        }
        if (vids.isEmpty()) return false;
        String listName = listName(name);
        if (LATER_NAMES.contains(listName.toLowerCase(Locale.ROOT))) {
            for (Tube.Vid v : vids) if (laterIds.add(v.id())) later.add(v);
        } else {
            List<Tube.Vid> l = lists.computeIfAbsent(listName, k -> new ArrayList<>());
            for (Tube.Vid v : vids) if (l.stream().noneMatch(x -> x.id().equals(v.id()))) l.add(v);
        }
        return true;
    }

    /** «Мой плейлист-videos.csv» → «Мой плейлист». */
    private static String listName(String file) {
        String n = file;
        int dot = n.lastIndexOf('.');
        if (dot > 0) n = n.substring(0, dot);
        int dash = n.lastIndexOf('-');
        if (dash > 0) {
            String tail = n.substring(dash + 1);
            if (!tail.isEmpty() && tail.chars().allMatch(Character::isLetter)) n = n.substring(0, dash);
        }
        n = n.trim();
        if (n.isEmpty()) n = "Takeout";
        return n.length() > 40 ? n.substring(0, 40) : n;
    }

    /** CSV по RFC 4180: кавычки, запятые и переводы строк внутри полей. */
    static List<List<String>> csvRows(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (q) {
                if (c == '"') {
                    if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                        f.append('"');
                        i++;
                    } else q = false;
                } else f.append(c);
            } else if (c == '"') {
                q = true;
            } else if (c == ',') {
                row.add(f.toString());
                f.setLength(0);
            } else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(f.toString());
                f.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) rows.add(row);
                row = new ArrayList<>();
            } else f.append(c);
        }
        if (f.length() > 0 || !row.isEmpty()) {
            row.add(f.toString());
            rows.add(row);
        }
        return rows;
    }

    // ------------------------------------------------------------------ JSON: NewPipe и история Takeout
    private boolean json(String text) {
        JsonElement root;
        try {
            root = JsonParser.parseString(text);
        } catch (RuntimeException e) {
            return false;
        }
        if (root.isJsonObject() && root.getAsJsonObject().has("subscriptions")) {      // экспорт подписок NewPipe
            JsonElement arr = root.getAsJsonObject().get("subscriptions");
            if (!arr.isJsonArray()) return false;
            int n = 0;
            for (JsonElement e : arr.getAsJsonArray()) {
                if (!e.isJsonObject()) continue;
                JsonObject o = e.getAsJsonObject();
                if (o.has("service_id") && o.get("service_id").getAsInt() != 0) continue;      // 0 — YouTube
                String url = str(o, "url");
                if (url == null) continue;
                Matcher m = CHANNEL_ID.matcher(url);
                if (!m.find()) continue;
                addSub("https://www.youtube.com/channel/" + m.group(), str(o, "name"), null);
                n++;
            }
            return n > 0;
        }
        if (!root.isJsonArray()) return false;
        JsonArray arr = root.getAsJsonArray();
        int n = 0;
        for (JsonElement e : arr) {                    // история просмотра Takeout (в JSON)
            if (!e.isJsonObject()) continue;
            JsonObject o = e.getAsJsonObject();
            String id = Tube.videoId(str(o, "titleUrl"));
            if (id == null || !VIDEO_ID.matcher(id).matches()) continue;
            String title = str(o, "title");
            if (title != null) title = WATCHED_PREFIX.matcher(title).replaceFirst("");
            if (title != null && title.startsWith("https://")) title = "";        // удалённые видео: вместо названия ссылка
            String channel = null, channelUrl = null;
            if (o.has("subtitles") && o.get("subtitles").isJsonArray() && !o.getAsJsonArray("subtitles").isEmpty()) {
                JsonElement s0 = o.getAsJsonArray("subtitles").get(0);
                if (s0.isJsonObject()) {
                    channel = str(s0.getAsJsonObject(), "name");
                    channelUrl = str(s0.getAsJsonObject(), "url");
                }
            }
            long at = time(str(o, "time"), n);
            addSeen(vid(id, title != null ? title : "", channel, channelUrl), at);
            n++;
        }
        return n > 0;
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e != null && e.isJsonPrimitive() ? e.getAsString() : null;
    }

    private static long time(String iso, int index) {
        if (iso != null) {
            try {
                return Instant.parse(iso).toEpochMilli();
            } catch (RuntimeException ignored) {
                // формат не тот — по порядку
            }
        }
        return System.currentTimeMillis() - 60_000L * (index + 1);
    }

    // ------------------------------------------------------------------ HTML: история просмотра Takeout
    private boolean html(String text) {
        if (!text.contains("watch?v=")) return false;
        Matcher m = HTML_WATCH.matcher(text);
        int n = 0;
        long now = System.currentTimeMillis();
        while (m.find() && n < MAX_HISTORY * 4) {
            String id = m.group(1), title = unescape(m.group(2));
            if (title.startsWith("https://")) title = "";
            addSeen(vid(id, title, m.group(4) != null ? unescape(m.group(4)) : null, m.group(3)), now - 60_000L * (n + 1));
            n++;
        }
        return n > 0;
    }

    private static String unescape(String s) {
        return s.replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
                .replace("&nbsp;", " ").trim();
    }

    // ------------------------------------------------------------------ общее
    private void addSub(String url, String name, String avatar) {
        if (!subUrls.add(url)) return;
        subs.add(new TubeStore.Sub(url, name != null && !name.isBlank() ? name.trim() : "YouTube", avatar));
    }

    private void addSeen(Tube.Vid v, long at) {
        if (!seenIds.add(v.id())) return;
        history.add(new TubeStore.Seen(v, 0, at));
    }

    private static Tube.Vid vid(String id, String title, String channel, String channelUrl) {
        return new Tube.Vid(id, "https://www.youtube.com/watch?v=" + id, title, channel, channelUrl, 0, -1, null,
                "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg", false, null, false);
    }
}
