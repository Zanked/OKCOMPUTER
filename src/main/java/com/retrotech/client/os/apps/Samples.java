package com.retrotech.client.os.apps;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.client.os.OsDraw;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * Заметки и события для примера хранятся текстом, поэтому после смены языка оставались на прежнем. Пока игрок их не
 * менял (галочки не в счёт), показываем их на языке игры.
 */
final class Samples {
    private static final String[] LANGS = {"ru_ru", "en_us"};
    private static final Map<String, JsonObject> FILES = new HashMap<>();

    static String language() {
        String s = Minecraft.getInstance().options.languageCode;
        return s == null ? "" : s;
    }

    /** Текст примера на нынешнем языке или null: это не пример, игрок его переписал или он уже на нужном языке. */
    static String localized(String text, String... keys) {
        String bare = bare(text);
        for (String key : keys) for (String lang : LANGS) {
            if (!bare(string(lang, key)).equals(bare)) continue;
            String now = marks(OsDraw.tr(key), text);
            return now.equals(text) ? null : now;
        }
        return null;
    }

    private static String bare(String s) {
        return s.replace("[x] ", "[ ] ");
    }

    /** Галочки — как у прежнего текста. */
    private static String marks(String to, String from) {
        String[] a = to.split("\n", -1), b = from.split("\n", -1);
        if (a.length != b.length) return to;
        for (int i = 0; i < a.length; i++) if (b[i].length() > 4 && a[i].length() > 4 && bare(b[i]).startsWith("[ ] ") && bare(a[i]).startsWith("[ ] ")) a[i] = b[i].substring(0, 4) + a[i].substring(4);
        return String.join("\n", a);
    }

    private static String string(String lang, String key) {
        JsonObject o = FILES.computeIfAbsent(lang, l -> {
            try (InputStream in = Samples.class.getResourceAsStream("/assets/retrotech/lang/" + l + ".json")) {
                return in == null ? new JsonObject() : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                return new JsonObject();
            }
        });
        return o.has(key) ? o.get(key).getAsString() : key;
    }

    static void forget() {
        FILES.clear();
    }

    private Samples() {}
}
