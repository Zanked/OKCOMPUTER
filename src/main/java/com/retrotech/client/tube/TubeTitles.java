package com.retrotech.client.tube;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.tube.Http;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Названия импортированных видео (в Takeout у плейлистов только ID). Берутся из лёгкого oEmbed YouTube —
 * по одному, с паузой, в фоновом потоке; в списки попадают из потока игры через {@link #apply}.
 */
public final class TubeTitles {
    private record Got(String id, String title, String channel, String channelUrl) {}

    private static final ConcurrentLinkedQueue<Got> DONE = new ConcurrentLinkedQueue<>();
    private static final java.util.Set<String> ASKED = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile Thread worker;
    private static volatile String unavailable = "—";

    private TubeTitles() {}

    /** Подтянуть названия тех, у кого их нет (не чаще одного обхода за раз). */
    public static void fill(String unavailableLabel) {
        unavailable = unavailableLabel;
        if (worker != null) return;
        List<String> ids = TubeStore.untitled(400);
        ids = ids.stream().filter(ASKED::add).toList();
        if (ids.isEmpty()) return;
        List<String> todo = ids;
        Thread t = new Thread(() -> {
            try {
                for (String id : todo) {
                    Got g = fetch(id);
                    if (g != null) DONE.add(g);
                    Thread.sleep(120);
                }
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            } finally {
                worker = null;
            }
        }, "PearTube-titles");
        t.setDaemon(true);
        worker = t;
        t.start();
    }

    private static Got fetch(String id) {
        String url = "https://www.youtube.com/oembed?format=json&url="
                + URLEncoder.encode("https://www.youtube.com/watch?v=" + id, StandardCharsets.UTF_8);
        try {
            byte[] b = Http.bytes(url, Http.BROWSER_UA, 10);
            JsonObject o = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
            String title = o.has("title") ? o.get("title").getAsString() : null;
            String author = o.has("author_name") ? o.get("author_name").getAsString() : null;
            String authorUrl = o.has("author_url") ? o.get("author_url").getAsString() : null;
            return new Got(id, title != null && !title.isBlank() ? title : unavailable, author, authorUrl);
        } catch (Http.HttpStatus e) {
            if (e.code == 400 || e.code == 401 || e.code == 403 || e.code == 404) return new Got(id, unavailable, null, null); // удалено или скрыто
            ASKED.remove(id);                                             // YouTube занят — в другой раз
            return null;
        } catch (Exception e) {
            ASKED.remove(id);                                             // нет сети — попробуем в другой раз
            return null;
        }
    }

    /** Вызывать каждый кадр из потока игры: вписать пришедшие названия. */
    public static void apply() {
        for (int i = 0; i < 20; i++) {
            Got g = DONE.poll();
            if (g == null) return;
            if (g.title() != null) TubeStore.retitle(g.id(), g.title(), g.channel(), g.channelUrl());
        }
    }
}
