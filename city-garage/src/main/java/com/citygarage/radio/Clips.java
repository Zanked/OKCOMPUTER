package com.citygarage.radio;

import com.citygarage.CityGarage;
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

/** Записи станции «Редстоун ФМ» внутри мода: заставки, ведущий, реклама, новости, погода и свои мелодии. */
public final class Clips {
    public record Clip(String id, String kind, String title, int ms, String cat, String text) {}

    public static final Map<String, Clip> ALL = load();

    private static Map<String, Clip> load() {
        Map<String, Clip> m = new LinkedHashMap<>();
        try (InputStream in = Clips.class.getResourceAsStream("/assets/" + CityGarage.ID + "/radio/radio.json")) {
            JsonArray a = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonArray();
            for (JsonElement e : a) {
                JsonObject o = e.getAsJsonObject();
                String id = o.get("id").getAsString();
                m.put(id, new Clip(id, o.get("kind").getAsString(), o.get("title").getAsString(), o.get("ms").getAsInt(), o.has("cat") ? o.get("cat").getAsString() : "", o.has("text") ? o.get("text").getAsString() : ""));
            }
        } catch (Exception e) {
            com.mojang.logging.LogUtils.getLogger().error("City Garage: radio clips are missing", e);
        }
        return m;
    }

    public static List<String> of(String kind) { return ALL.values().stream().filter(c -> c.kind.equals(kind)).map(Clip::id).toList(); }

    private Clips() {}
}
