package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.net.Net;
import com.citygarage.radio.Clips;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/** Реклама игрока: папка paranoid/radio-ads рядом с музыкой. При первом запуске мод кладёт туда свои записи; их можно удалить и положить другие. */
final class Ads {
    /** clip — номер записи мода, если это она, иначе пусто. */
    record Ad(Path path, String title, int ms, int size, String key, String clip) {
        Net.Item item() { return clip.isEmpty() ? new Net.Item(3, key, title, "", ms, size) : new Net.Item(1, clip, title, "", ms, 0); }
    }

    private static List<Ad> all = List.of();
    private static Map<String, Ad> byKey = Map.of();
    /** Записи мода узнаём по содержимому: друзьям их слать не нужно, и у них есть перевод с кошачьего. */
    private static volatile Map<String, String> own;
    private static final List<Ad> BAG = new ArrayList<>();
    private static final Random RND = new Random();
    private static final List<Runnable> AFTER = new ArrayList<>();
    private static boolean scanning;
    private static long at = -100_000;

    static Path folder() { return Songs.folder().resolveSibling("radio-ads"); }
    static Ad get(String key) { return byKey.get(key); }
    static int count() { return all.size(); }

    static void open() { fresh(() -> Util.getPlatform().openPath(folder())); }

    /** Просмотреть папку, если давно не смотрели, и продолжить. */
    static void fresh(Runnable then) {
        if (!scanning && Util.getMillis() - at < 10_000) {
            then.run();
            return;
        }
        AFTER.add(then);
        if (scanning) return;
        scanning = true;
        Path dir = folder();
        CompletableFuture.supplyAsync(() -> scan(dir), Util.ioPool()).whenComplete((l, err) -> Minecraft.getInstance().execute(() -> {
            scanning = false;
            at = Util.getMillis();
            if (l != null) {
                all = l;
                Map<String, Ad> m = new HashMap<>();
                for (Ad a : l) m.put(a.key, a);
                byKey = m;
                BAG.retainAll(l);
            }
            List<Runnable> run = List.copyOf(AFTER);
            AFTER.clear();
            run.forEach(Runnable::run);
        }));
    }

    /** Случайная реклама: пока не прозвучат все, повторов нет. Прогноз погоды — только подходящий. */
    static void next(int limit, Consumer<Net.Item> to) {
        fresh(() -> {
            if (BAG.isEmpty()) {
                BAG.addAll(all);
                Collections.shuffle(BAG, RND);
            }
            for (int pass = 0; pass < 2; pass++) {
                for (int i = BAG.size() - 1; i >= 0; i--) {
                    Ad a = BAG.get(i);
                    if (a.size > limit || a.clip.startsWith("w_") && !a.clip.equals(weather())) continue;
                    BAG.remove(i);
                    to.accept(a.item());
                    return;
                }
                BAG.clear();
                BAG.addAll(all);
                Collections.shuffle(BAG, RND);
            }
            to.accept(Net.Item.NONE);
        });
    }

    private static String weather() {
        Level l = Minecraft.getInstance().level;
        if (l == null) return "";
        long t = l.getDayTime() % 24000;
        return l.isThundering() ? "w_thunder" : l.isRaining() ? "w_rain" : t > 13000 && t < 23000 ? "w_night" : "w_clear";
    }

    // ---------------------------------------------------------------- папка
    private static byte[] clip(String id) throws IOException {
        try (InputStream in = Ads.class.getResourceAsStream("/assets/" + CityGarage.ID + "/radio/" + id + ".ogg")) {
            if (in == null) throw new IOException("no clip " + id);
            return in.readAllBytes();
        }
    }

    private static List<Ad> scan(Path dir) {
        List<Ad> out = new ArrayList<>();
        try {
            boolean first = !Files.exists(dir);
            if (own == null || first) {
                Map<String, String> m = new HashMap<>();
                if (first) Files.createDirectories(dir);
                for (Clips.Clip c : Clips.ALL.values()) {
                    if (c.music()) continue;
                    byte[] b = clip(c.id());
                    m.put(Songs.key(b.length, b, Math.min(b.length, 1 << 16)), c.id());
                    if (first && c.on(Clips.CITY)) Files.write(name(dir, c), b);
                }
                own = m;
                if (!first) renew(dir);
            }
            List<Path> files;
            try (Stream<Path> s = Files.walk(dir, 3)) {
                files = s.filter(p -> p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ogg") && Files.isRegularFile(p)).limit(500).toList();
            }
            for (Path p : files) {
                try {
                    long size = Files.size(p);
                    if (size < 200 || size > 512L << 20) continue;
                    OggMeta m = OggMeta.read(p);
                    if (m.ms < 1000) continue;
                    byte[] head;
                    try (InputStream in = Files.newInputStream(p)) {
                        head = in.readNBytes(1 << 16);
                    }
                    String key = Songs.key(size, head, head.length), id = own.getOrDefault(key, ""), name = p.getFileName().toString();
                    Clips.Clip c = Clips.ALL.get(id);
                    out.add(new Ad(p, c != null ? c.title() : Songs.cut(m.title != null ? m.title : name.substring(0, name.length() - 4)), c != null ? c.ms() : (int) Math.min(m.ms, Integer.MAX_VALUE), (int) size, key, id));
                } catch (Exception e) {
                    LogUtils.getLogger().warn("City Garage: skipped {}: {}", p.getFileName(), e.toString());
                }
            }
        } catch (Exception e) {
            LogUtils.getLogger().warn("City Garage: cannot read {}: {}", dir, e.toString());
        }
        return out;
    }

    /** Записи мода прошлых версий в папке игрока меняем на нынешние; удалённые не возвращаем. */
    private static void renew(Path dir) {
        Map<String, String> was = new HashMap<>();
        try (InputStream in = Ads.class.getResourceAsStream("/assets/" + CityGarage.ID + "/radio/retired.json")) {
            com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().entrySet().forEach(e -> was.put(e.getKey(), e.getValue().getAsString()));
            List<Path> files;
            try (Stream<Path> s = Files.list(dir)) { files = s.filter(p -> p.toString().endsWith(".ogg")).limit(500).toList(); }
            for (Path p : files) {
                long size = Files.size(p);
                if (size > 1 << 20) continue;                                // наши короче
                byte[] head;
                try (InputStream f = Files.newInputStream(p)) { head = f.readNBytes(1 << 16); }
                Clips.Clip c = Clips.ALL.get(was.getOrDefault(Songs.key(size, head, head.length), ""));
                if (c == null) continue;
                byte[] b = clip(c.id());
                Files.delete(p);
                Files.write(name(dir, c), b);
            }
        } catch (Exception e) {
            LogUtils.getLogger().warn("City Garage: old ads stay as they are", e);
        }
    }

    private static Path name(Path dir, Clips.Clip c) {
        String kind = c.kind().substring(0, 1).toUpperCase(Locale.ROOT) + c.kind().substring(1), base = kind + " - " + c.title().replaceAll("[\"\\\\/:*?<>|]", "");
        Path p = dir.resolve(base + ".ogg");
        for (int i = 2; Files.exists(p); i++) p = dir.resolve(base + " " + i + ".ogg");
        return p;
    }

    private Ads() {}
}
