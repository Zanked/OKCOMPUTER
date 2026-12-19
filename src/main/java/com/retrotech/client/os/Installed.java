package com.retrotech.client.os;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * Какие приложения стоят на компьютере (общий для игрока список), что сейчас «скачивается», свои отзывы
 * и «напомнить, когда выйдет». Хранится в .minecraft/paranoid/apps.json.
 */
public final class Installed {
    /** Отзыв, оставленный игроком. */
    public record MyReview(int stars, String title, String text, long at) {}

    private static final class Data {
        Set<String> installed = new LinkedHashSet<>();
        Map<String, MyReview> reviews = new LinkedHashMap<>();
        Set<String> remind = new LinkedHashSet<>();
        boolean seeded;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    /** Идёт загрузка: id → {начало (нс), длительность (нс)}. Не сохраняется: закрыли — начнётся заново. */
    private static final Map<String, long[]> downloads = new HashMap<>();
    /** Меняется при каждой установке/удалении — ОС по нему пересобирает док. */
    public static int version;

    private static Path file() {
        return com.retrotech.client.Profile.file("apps.json");
    }

    private static Data d() {
        if (data == null) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                data = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.installed == null) data.installed = new LinkedHashSet<>();
            if (data.reviews == null) data.reviews = new LinkedHashMap<>();
            if (data.remind == null) data.remind = new LinkedHashSet<>();
            if (!data.seeded) {                         // новый компьютер: только встроенное, остальное — из PearStore
                data.seeded = true;
                save();
            }
        }
        return data;
    }

    /** Другой мир — свой список приложений. */
    public static void reload() {
        data = null;
        downloads.clear();
        version++;
    }

    public static boolean has(String id) {
        return d().installed.contains(id);
    }

    /** 0..1 — как далеко загрузка; −1 — не качается. */
    public static float progress(String id) {
        long[] dl = downloads.get(id);
        if (dl == null) return -1;
        float f = (System.nanoTime() - dl[0]) / (float) dl[1];
        return Math.max(0, Math.min(1, f));
    }

    public static boolean downloading(String id) {
        return downloads.containsKey(id);
    }

    /** Начать «скачивание»: чем больше приложение, тем дольше (2–5 с). */
    public static void download(String id, float sizeMb) {
        if (has(id) || downloading(id)) return;
        long dur = (long) ((1.6 + Math.min(3.4, sizeMb * 0.45)) * 1e9);
        downloads.put(id, new long[] {System.nanoTime(), dur});
        version++;
    }

    public static void cancel(String id) {
        if (downloads.remove(id) != null) version++;
    }

    /** Докачанные — в установленные. Возвращает id только что установленного (или null). */
    public static String tick() {
        String done = null;
        var it = downloads.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            if (System.nanoTime() - e.getValue()[0] >= e.getValue()[1]) {
                it.remove();
                d().installed.add(e.getKey());
                done = e.getKey();
                version++;
                save();
            }
        }
        return done;
    }

    /** Вернуть из корзины — сразу, без скачивания. */
    public static void restore(String id) {
        if (!has(id)) {
            d().installed.add(id);
            version++;
            save();
        }
    }

    public static void remove(String id) {
        if (d().installed.remove(id)) {
            version++;
            save();
        }
    }

    public static List<String> downloadingIds() {
        return new ArrayList<>(downloads.keySet());
    }

    public static MyReview review(String id) {
        return d().reviews.get(id);
    }

    public static void review(String id, MyReview r) {
        if (r == null) d().reviews.remove(id);
        else d().reviews.put(id, r);
        save();
    }

    public static boolean remind(String id) {
        return d().remind.contains(id);
    }

    public static void toggleRemind(String id) {
        if (!d().remind.remove(id)) d().remind.add(id);
        save();
    }

    private static void save() {
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("apps.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
            // не записалось — останется до следующего изменения
        }
    }

    private Installed() {}
}
