package com.retrotech.client.phone;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.retrotech.client.os.gen.OsAtlas;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;

/**
 * Настройки телефона — свои, отдельно от компьютера (paranoid/phone.json): у каждой расцветки свои обои, тема,
 * акцент, стекло, звуки, яркость и раскладка экрана «Домой»; громкость музыки телефона — общая.
 */
final class PhonePrefs {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    /** Сетка экрана «Домой»: 4 колонки x 4 ряда. */
    static final int COLS = 4, ROWS = 4, DOCK_MAX = 4, MAX_PAGES = 6;

    /** Всё, что можно поставить на экран: виджеты (w:) и приложения (a:). */
    static final String[] WIDGETS = {"w:weather", "w:calendar", "w:clock", "w:music", "w:analog", "w:bank"};
    static final String[] APPS = apps("a:phone", "a:msgs", "a:music", "a:photos", "a:notes", "a:bank", "a:taxi", "a:cars", "a:english", "a:jigsaw", "a:cat", "a:blocks", "a:bird", "a:snake", "a:mines", "a:sudoku", "a:tiles", "a:sweets", "a:cards", "a:store", "a:settings");

    /** «Такси» есть, только когда стоит мод «Транспорт», а «Машины» — когда стоит «Гараж». */
    private static String[] apps(String... all) {
        return java.util.Arrays.stream(all).filter(a -> (!a.equals("a:taxi") || TaxiLink.on()) && (!a.equals("a:cars") || com.retrotech.client.cars.CarLink.on())).toArray(String[]::new);
    }
    /** Встроены только «Настройки» и PearStore — остальное скачивают в нём. */
    static final List<String> BUILTIN = List.of("a:settings", "a:store");

    static final class Item {
        String id;
        int c, r;
        /** Номер рабочего стола (0 — первый). */
        int p;

        Item() {}

        Item(String id, int c, int r) {
            this(id, c, r, 0);
        }

        Item(String id, int c, int r, int p) {
            this.id = id;
            this.c = c;
            this.r = r;
            this.p = p;
        }
    }

    /** Настройки одного телефона. */
    static final class P {
        String wall;
        int appearance;                 // 0 светлая, 1 тёмная, 2 авто
        int accent;
        boolean glass;
        int tint;
        boolean clicks = true, lockNotes = true, wifi = true;
        /** Включать музыку телефона, пока едешь на такси. */
        boolean taxiRadio;
        int brightness = 100;
        List<Item> home;
        List<String> dock;
        /** Скачанные приложения (кроме встроенных). */
        List<String> installed;
        /** Игра «Рыжик»: сытость и радость (0..100) и когда считали в последний раз. */
        int catFood = 70, catJoy = 70;
        long catAt;
        /** Рекорды игр: id игры → очки. */
        Map<String, Integer> best = new HashMap<>();
        /** Сколько рабочих столов (как страницы в iOS). */
        int pages = 1;
        /** Обои из «Фото» (ключ снимка) — поверх обычных; null — обычные. */
        String photoWall;
    }

    static boolean installed(P p, String id) {
        return !id.startsWith("a:") || BUILTIN.contains(id) || p.installed.contains(id);
    }

    private static final class Root {
        Map<String, P> phones = new HashMap<>();
        int volume = 80;
        /** Последний телефон в руках: с него начнёт новый (потерял — всё вернётся). */
        String last;
    }

    private static Root root;

    /** Размер в клетках: {колонки, ряды}. */
    static int[] size(String id) {
        return switch (id) {
            case "w:weather", "w:calendar", "w:analog", "w:bank" -> new int[] {2, 2};
            case "w:clock", "w:music" -> new int[] {4, 1};
            default -> new int[] {1, 1};
        };
    }

    static boolean known(String id) {
        for (String s : WIDGETS) if (s.equals(id)) return true;
        for (String s : APPS) if (s.equals(id)) return true;
        return false;
    }

    private static String byColor(String color) {
        return switch (color) {
            case "sky" -> "g_ice";
            case "honey" -> "g_amber";
            case "cream" -> "g_rose";
            case "mint" -> "g_mint";
            default -> "g_amethyst";
        };
    }

    private static int accentBy(String color) {
        return switch (color) {
            case "sky" -> 0;
            case "honey" -> 4;
            case "cream" -> 2;
            default -> 2;
        };
    }

    private static Path file() {
        return com.retrotech.client.Profile.file("phone.json");
    }

    private static Root root() {
        if (root != null) return root;
        root = new Root();
        try {
            Path f = file();
            if (Files.exists(f)) {
                JsonElement e = JsonParser.parseString(Files.readString(f, StandardCharsets.UTF_8));
                if (e.isJsonObject()) {
                    JsonObject o = e.getAsJsonObject();
                    if (o.has("phones")) {
                        Root r = GSON.fromJson(o, Root.class);
                        if (r != null && r.phones != null) root = r;
                    } else {                                            // старый файл: только обои по расцветке
                        for (var en : o.entrySet()) {
                            if (!en.getValue().isJsonPrimitive()) continue;
                            P p = new P();
                            p.wall = en.getValue().getAsString();
                            root.phones.put(en.getKey(), p);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            root = new Root();                                          // испорченный файл — с умолчаний
        }
        if (root.phones == null) root.phones = new HashMap<>();
        return root;
    }

    /** Настройки телефона этой расцветки (с умолчаниями и проверкой раскладки). */
    private static final Set<String> CHECKED = new HashSet<>();

    static P get(String key) {
        if (CHECKED.contains(key)) {
            P hit = root().phones.get(key);
            if (hit != null) return hit;
        }
        // ключ — «цвет@номер телефона»; у прежних данных ключом был цвет: первый телефон этого цвета забирает их себе
        String color = key.contains("@") ? key.substring(0, key.indexOf('@')) : key;
        P p = root().phones.get(key);
        if (p == null && !key.equals(color)) {
            p = root().phones.remove(color);
            if (p != null) save();
        }
        if (p == null) {
            P from = root().last == null ? null : root().phones.get(root().last);
            p = from == null ? new P() : GSON.fromJson(GSON.toJson(from), P.class);
            if (from != null) save();
        }
        root().phones.put(key, p);
        CHECKED.add(key);
        if (p.wall == null) p.wall = byColor(color);
        boolean okWall = false;
        for (String n : OsAtlas.WALLPAPERS) if (n.equals(p.wall)) okWall = true;
        if (!okWall) p.wall = byColor(color);
        if (p.home == null || p.dock == null) {
            if (p.home == null && p.dock == null) p.accent = accentBy(color);
            p.home = defaultHome();
            p.dock = new ArrayList<>(List.of("a:store", "a:settings"));
        }
        if (p.installed == null) p.installed = new ArrayList<>();
        if (p.best == null) p.best = new HashMap<>();      // новый (или прежний) телефон — только встроенное
        p.appearance = Math.floorMod(p.appearance, 3);
        p.accent = Math.floorMod(p.accent, 8);
        p.tint = Math.floorMod(p.tint, 8);
        p.brightness = Math.max(40, Math.min(100, p.brightness));
        sanitize(p);
        return p;
    }

    private static List<Item> defaultHome() {
        List<Item> l = new ArrayList<>();
        l.add(new Item("w:weather", 0, 0));
        l.add(new Item("w:calendar", 2, 0));
        l.add(new Item("w:clock", 0, 2));
        return l;
    }

    /** Убирает неизвестное, повторы и то, что не влезает или наезжает на другое. */
    static void sanitize(P p) {
        Set<String> seen = new HashSet<>();
        List<String> dock = new ArrayList<>();
        p.installed.removeIf(i -> i == null || !known(i) || BUILTIN.contains(i));
        for (String d : p.dock) if (d != null && d.startsWith("a:") && known(d) && installed(p, d) && seen.add(d) && dock.size() < DOCK_MAX) dock.add(d);
        p.dock = dock;
        boolean[][][] used = new boolean[MAX_PAGES][COLS][ROWS];
        List<Item> home = new ArrayList<>();
        int top = 0;
        for (Item it : p.home) {
            if (it == null || it.id == null || !known(it.id) || !installed(p, it.id) || !seen.add(it.id)) continue;
            if (it.p < 0 || it.p >= MAX_PAGES || !fits(used[it.p], it.id, it.c, it.r)) continue;
            mark(used[it.p], it.id, it.c, it.r);
            home.add(it);
            top = Math.max(top, it.p);
        }
        p.home = home;
        p.pages = Math.max(1, Math.min(MAX_PAGES, Math.max(p.pages, top + 1)));
    }

    static boolean fits(boolean[][] used, String id, int c, int r) {
        int[] s = size(id);
        if (c < 0 || r < 0 || c + s[0] > COLS || r + s[1] > ROWS) return false;
        for (int i = c; i < c + s[0]; i++) for (int j = r; j < r + s[1]; j++) if (used[i][j]) return false;
        return true;
    }

    static void mark(boolean[][] used, String id, int c, int r) {
        int[] s = size(id);
        for (int i = c; i < c + s[0]; i++) for (int j = r; j < r + s[1]; j++) used[i][j] = true;
    }

    /** Занятые клетки стола page, кроме skip. */
    static boolean[][] used(P p, Item skip, int page) {
        boolean[][] u = new boolean[COLS][ROWS];
        for (Item it : p.home) if (it != skip && it.p == page) mark(u, it.id, it.c, it.r);
        return u;
    }

    /** Первое свободное место под id на столе page или null. */
    static int[] freeSpot(P p, String id, int page) {
        boolean[][] u = used(p, null, page);
        for (int r = 0; r < ROWS; r++) for (int c = 0; c < COLS; c++) if (fits(u, id, c, r)) return new int[] {c, r, page};
        return null;
    }

    /** Свободное место: сначала на prefer, потом на других столах, иначе — новый стол. {c, r, стол} или null. */
    static int[] freeSpotAny(P p, String id, int prefer) {
        int[] at = prefer >= 0 && prefer < p.pages ? freeSpot(p, id, prefer) : null;
        for (int k = 0; at == null && k < p.pages; k++) at = freeSpot(p, id, k);
        if (at == null && p.pages < MAX_PAGES) {
            p.pages++;
            at = new int[] {0, 0, p.pages - 1};
        }
        return at;
    }

    /** Убрать пустые столы (кроме первого), сдвинув номера остальных. */
    static void compactPages(P p) {
        int out = 0;
        int[] map = new int[MAX_PAGES];
        for (int k = 0; k < p.pages; k++) {
            boolean any = false;
            for (Item it : p.home) if (it.p == k) any = true;
            map[k] = out;
            if (any || k == 0) out++;
        }
        for (Item it : p.home) it.p = map[Math.max(0, Math.min(MAX_PAGES - 1, it.p))];
        p.pages = Math.max(1, out);
    }

    static boolean placed(P p, String id) {
        if (p.dock.contains(id)) return true;
        for (Item it : p.home) if (it.id.equals(id)) return true;
        return false;
    }

    /** Скачалось: в список и на первое свободное место (или в док, или только в библиотеку). */
    static void install(P p, String id) {
        if (installed(p, id)) return;
        p.installed.add(id);
        if (!placed(p, id)) {
            int[] at = freeSpotAny(p, id, 0);
            if (at != null) p.home.add(new Item(id, at[0], at[1], at[2]));
            else if (p.dock.size() < DOCK_MAX) p.dock.add(id);
        }
        save();
    }

    static void uninstall(P p, String id) {
        if (BUILTIN.contains(id)) return;
        p.installed.remove(id);
        p.dock.remove(id);
        p.home.removeIf(it -> it.id.equals(id));
        save();
    }

    /** Телефон key достали: если его потеряют, новый начнёт с его настроек. */
    static void touch(String key) {
        if (key.equals(root().last) || !root().phones.containsKey(key)) return;
        root().last = key;
        save();
    }

    static int volume() {
        return Math.max(0, Math.min(100, root().volume));
    }

    static void setVolume(int v) {
        root().volume = Math.max(0, Math.min(100, v));
    }

    private static long saveAt;

    /** Сохранить чуть позже (ползунки шлют много изменений) — запись в фоне. */
    static void save() {
        saveAt = System.currentTimeMillis() + 400;
    }

    /** Из кадра телефона: пора ли записать файл. */
    static void tick() {
        if (saveAt == 0 || System.currentTimeMillis() < saveAt) return;
        saveAt = 0;
        String json = GSON.toJson(root());
        Path f = file();
        com.retrotech.client.SaveIo.write(f, json);
    }

    /** Другой мир: дописать и забыть — следующее чтение возьмёт файл нового мира. */
    static void reload() {
        flush();
        root = null;
        CHECKED.clear();
    }

    /** Записать сразу, если что-то ждёт записи (телефон убрали). */
    static void flush() {
        if (saveAt == 0) return;
        saveAt = 1;
        tick();
    }

    /** Совместимость: обои этой расцветки. */
    static String wallpaper(String color) {
        return get(color).wall;
    }

    static void setWallpaper(String color, String wall) {
        get(color).wall = wall;
        get(color).photoWall = null;
        save();
    }

    static void setPhotoWall(String color, String key) {
        get(color).photoWall = key;
        save();
    }

    private PhonePrefs() {}
}
