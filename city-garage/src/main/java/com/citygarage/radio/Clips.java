package com.citygarage.radio;

import com.citygarage.CityGarage;
import com.citygarage.net.Net;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Записи самого мода: мелодии, ведущие, реклама, новости и прогноз погоды. */
public final class Clips {
    /** Название здесь английское; на языке игрока название, речь диктора и её перевод — в файлах перевода, ключ radio.city_garage.&lt;id&gt;. on — буквы станций, где запись звучит. */
    public record Clip(String id, String kind, String title, String artist, int ms, String on) {
        public boolean music() { return kind.equals(MUSIC); }
        public boolean on(char station) { return on.indexOf(station) >= 0; }
    }
    /** Мелодии; всё остальное — реклама, новости и прочие разговоры. */
    public static final String MUSIC = "music";
    /** Буква главной станции: её мелодии и реклама звучат, и когда играет музыка игрока. */
    public static final char CITY = 'c';

    public static final Map<String, Clip> ALL = load();

    private static Map<String, Clip> load() {
        Map<String, Clip> m = new LinkedHashMap<>();
        try (InputStream in = Clips.class.getResourceAsStream("/assets/" + CityGarage.ID + "/radio/radio.json")) {
            JsonArray a = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement e : a) {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("id").getAsString();
                m.put(id, new Clip(id, o.get("kind").getAsString(), o.get("title").getAsString(), o.has("artist") ? o.get("artist").getAsString() : "", o.get("ms").getAsInt(), o.get("on").getAsString()));
            }
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().error("City Garage: radio clips are missing", e);
        }
        return m;
    }

    static List<String> melodies() { return ALL.values().stream().filter(c -> c.music() && c.on(CITY)).map(Clip::id).toList(); }

    static Net.Item item(Clip c) { return new Net.Item(1, c.id(), c.title(), c.artist(), c.ms(), 0); }

    private Clips() {}
}
