package com.retrotech.client.tube;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.tube.Tube;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Свои данные «Груши.Видео» без аккаунта YouTube: подписки, «Смотреть позже», история (с местом, где
 * остановились). Хранится в .minecraft/paranoid/tube.json.
 */
public final class TubeStore {
    public record Sub(String url, String name, String avatar) {}

    public record Seen(Tube.Vid vid, long posMs, long at) {}

    private static final class Data {
        List<Sub> subs = new ArrayList<>();
        List<Tube.Vid> later = new ArrayList<>();
        List<Seen> history = new ArrayList<>();
        int quality = 720;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static boolean dirty;
    private static long dirtyAt;

    private TubeStore() {}

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid").resolve("tube.json");
    }

    private static Data d() {
        if (data == null) {
            try {
                Path f = file();
                data = Files.exists(f) ? GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), Data.class) : null;
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.subs == null) data.subs = new ArrayList<>();
            if (data.later == null) data.later = new ArrayList<>();
            if (data.history == null) data.history = new ArrayList<>();
            data.history.removeIf(s -> s == null || s.vid() == null);
            data.later.removeIf(v -> v == null);
        }
        return data;
    }

    private static void changed() {
        dirty = true;
        dirtyAt = System.currentTimeMillis();
    }

    /** Сохранить, если что-то поменялось (не чаще раза в пару секунд; и при закрытии ОС). */
    public static void flush(boolean force) {
        if (!dirty || (!force && System.currentTimeMillis() - dirtyAt < 2000)) return;
        dirty = false;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Files.writeString(f, GSON.toJson(d()), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
            // не записалось — попробуем в следующий раз
        }
    }

    // ------------------------------------------------------------------ подписки
    public static List<Sub> subs() {
        return d().subs;
    }

    public static boolean subscribed(String url) {
        if (url == null) return false;
        for (Sub s : d().subs) if (s.url().equals(url)) return true;
        return false;
    }

    public static void toggleSub(String url, String name, String avatar) {
        if (url == null) return;
        if (!d().subs.removeIf(s -> s.url().equals(url))) d().subs.add(0, new Sub(url, name, avatar));
        changed();
    }

    // ------------------------------------------------------------------ смотреть позже
    public static List<Tube.Vid> later() {
        return d().later;
    }

    public static boolean inLater(String id) {
        for (Tube.Vid v : d().later) if (v.id().equals(id)) return true;
        return false;
    }

    public static void toggleLater(Tube.Vid v) {
        if (!d().later.removeIf(x -> x.id().equals(v.id()))) d().later.add(0, v);
        changed();
    }

    // ------------------------------------------------------------------ история
    public static List<Seen> history() {
        return d().history;
    }

    /** Отметить просмотр (и место, где остановились). */
    public static void watched(Tube.Vid v, long posMs) {
        d().history.removeIf(s -> s.vid().id().equals(v.id()));
        d().history.add(0, new Seen(v, posMs, System.currentTimeMillis()));
        while (d().history.size() > 200) d().history.remove(d().history.size() - 1);
        changed();
    }

    public static long resumeMs(String id) {
        for (Seen s : d().history) {
            if (s.vid().id().equals(id)) {
                long total = s.vid().seconds() * 1000;
                // почти досмотрели (или в самом начале) — начинаем сначала
                return total > 0 && (s.posMs() > total - 15_000 || s.posMs() < 10_000) ? 0 : s.posMs();
            }
        }
        return 0;
    }

    public static void forget(String id) {
        d().history.removeIf(s -> s.vid().id().equals(id));
        changed();
    }

    public static void clearHistory() {
        d().history.clear();
        changed();
    }

    // ------------------------------------------------------------------ качество
    public static int quality() {
        return d().quality <= 0 ? 720 : d().quality;
    }

    public static void quality(int q) {
        d().quality = q;
        changed();
    }
}
