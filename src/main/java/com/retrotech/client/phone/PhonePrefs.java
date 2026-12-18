package com.retrotech.client.phone;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.retrotech.client.os.gen.OsAtlas;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/** Настройки телефона на этом компьютере игрока: обои для каждой расцветки (paranoid/phone.json). */
final class PhonePrefs {
    private static final Gson GSON = new Gson();
    private static Map<String, String> walls;

    /** Обои по умолчанию — в тон корпусу. */
    private static String byColor(String color) {
        return switch (color) {
            case "sky" -> "g_ice";
            case "honey" -> "g_amber";
            case "cream" -> "g_rose";
            default -> "g_amethyst";
        };
    }

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid").resolve("phone.json");
    }

    private static Map<String, String> walls() {
        if (walls != null) return walls;
        walls = new HashMap<>();
        try {
            Path f = file();
            if (Files.exists(f)) {
                Map<String, String> m = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), new TypeToken<Map<String, String>>() {}.getType());
                if (m != null) walls.putAll(m);
            }
        } catch (Exception ignored) {
            // испорченный файл — начнём с умолчаний
        }
        return walls;
    }

    static String wallpaper(String color) {
        String w = walls().get(color);
        for (String n : OsAtlas.WALLPAPERS) if (n.equals(w)) return w;
        return byColor(color);
    }

    static void setWallpaper(String color, String wall) {
        walls().put(color, wall);
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(walls), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            // не записалось — останутся в памяти до выхода
        }
    }

    private PhonePrefs() {}
}
