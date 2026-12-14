package com.retrotech.client.web;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Закладки и история «Компаса»: .minecraft/paranoid/compass.json. */
public final class WebStore {
    public record Link(String url, String title) {}
    public record Visit(String url, String title, long at) {}

    private static final class Data {
        List<Link> bookmarks = new ArrayList<>();
        List<Visit> history = new ArrayList<>();
        boolean seeded;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static boolean dirty;
    private static long savedAt;

    private static Path file() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("paranoid").resolve("compass.json");
    }

    private static Data d() {
        if (data == null) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                data = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.bookmarks == null) data.bookmarks = new ArrayList<>();
            if (data.history == null) data.history = new ArrayList<>();
            data.bookmarks.removeIf(b -> b == null || b.url() == null);
            data.history.removeIf(v -> v == null || v.url() == null);
            if (!data.seeded) {                      // избранное по умолчанию
                data.seeded = true;
                data.bookmarks.add(new Link("https://ru.minecraft.wiki/", "Minecraft Wiki"));
                data.bookmarks.add(new Link("https://ru.wikipedia.org/", "Википедия"));
                data.bookmarks.add(new Link("https://ru.minecraft.wiki/w/Крафт", "Рецепты крафта"));
                data.bookmarks.add(new Link("https://text.npr.org/", "NPR Text"));
                dirty = true;
            }
        }
        return data;
    }

    public static List<Link> bookmarks() {
        return d().bookmarks;
    }

    public static boolean bookmarked(String url) {
        for (Link l : d().bookmarks) if (l.url().equals(url)) return true;
        return false;
    }

    public static void toggleBookmark(String url, String title) {
        if (!d().bookmarks.removeIf(l -> l.url().equals(url))) d().bookmarks.add(new Link(url, title));
        dirty = true;
    }

    public static void removeBookmark(String url) {
        d().bookmarks.removeIf(l -> l.url().equals(url));
        dirty = true;
    }

    public static List<Visit> history() {
        return d().history;
    }

    public static void visited(String url, String title) {
        List<Visit> h = d().history;
        h.removeIf(v -> v.url().equals(url));
        h.add(0, new Visit(url, title, System.currentTimeMillis()));
        while (h.size() > 300) h.remove(h.size() - 1);
        dirty = true;
    }

    public static void clearHistory() {
        d().history.clear();
        dirty = true;
    }

    /** Сохранить, если есть изменения (не чаще раза в 3 секунды, если не force). */
    public static void flush(boolean force) {
        if (!dirty || data == null) return;
        long now = System.currentTimeMillis();
        if (!force && now - savedAt < 3000) return;
        savedAt = now;
        dirty = false;
        try {
            Path f = file();
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling("compass.json.tmp");
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, w);
            }
            Files.move(tmp, f, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) {
            // не записалось — попробуем в следующий раз
        }
    }

    private WebStore() {}
}
