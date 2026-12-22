package com.retrotech.client.os;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Раскладка рабочего стола: порядок иконок в доке и виджеты (тип, место, размер). .minecraft/paranoid/desktop.json */
public final class Desk {
    /** Виджет на столе. size: 0 — маленький (96x80), 1 — средний (200x80). */
    public static final class Widget {
        public String type = "";
        public int x, y, size;

        public Widget() {}

        public Widget(String type, int x, int y, int size) {
            this.type = type;
            this.x = x;
            this.y = y;
            this.size = size;
        }

        public int w() {
            return size == 1 ? 200 : 96;
        }

        public int h() {
            return 80;
        }
    }

    private static final class Data {
        List<String> dock = new ArrayList<>();
        List<Widget> widgets = new ArrayList<>();
        /** Корзина: убранные в неё приложения (их можно вернуть). */
        List<String> trash = new ArrayList<>();
        /** Приложения аддонов, которые уже показывались в доке: убрал — сами больше не возвращаются. */
        List<String> seen = new ArrayList<>();
        boolean seeded, wifiOff;
        /** Куда игрок перетащил значок диска; пусто — справа вверху. */
        Integer discX, discY;
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    public static int version;

    private static Path file() {
        return com.retrotech.client.Profile.file("desktop.json");
    }

    private static Data d() {
        if (data == null) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                data = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.dock == null) data.dock = new ArrayList<>();
            if (data.widgets == null) data.widgets = new ArrayList<>();
            if (data.trash == null) data.trash = new ArrayList<>();
            if (data.seen == null) data.seen = new ArrayList<>();
            data.widgets.removeIf(w -> w == null || w.type == null);
            for (Widget w : data.widgets) {
                w.size = w.size == 1 ? 1 : 0;
                clamp(w);
            }
            if (!data.seeded) {
                data.seeded = true;
                for (String id : OsScreen.IDS) if (OsScreen.SYSTEM.contains(id) || Installed.has(id)) data.dock.add(id);
                data.widgets.add(new Widget("weather", 12, 22, 0));
                data.widgets.add(new Widget("day", 116, 22, 0));
                data.widgets.add(new Widget("music", 12, 110, 1));
                save();
            }
        }
        return data;
    }

    public static List<String> dock() {
        return d().dock;
    }

    public static boolean pinned(String id) {
        return d().dock.contains(id);
    }

    /** Больше значков приложений в доке не помещается (экран 480 px). */
    public static final int MAX_DOCK = 12;

    /** Сколько закреплённых значков реально в доке (установленные или качающиеся). */
    public static int pinnedCount() {
        int n = 0;
        for (String id : d().dock) if (OsScreen.SYSTEM.contains(id) || Installed.has(id) || Installed.downloading(id)) n++;
        return n;
    }

    public static boolean dockFull() {
        return pinnedCount() >= MAX_DOCK;
    }

    /** Закрепить в доке; false — места нет. */
    public static boolean pin(String id) {
        if (d().dock.contains(id)) return true;
        if (dockFull()) return false;
        d().dock.add(id);
        changed();
        return true;
    }

    /** Приложение аддона впервые на этом компьютере — закрепить в доке (один раз). */
    static void pinNew(String id) {
        if (d().seen.contains(id)) return;
        d().seen.add(id);
        if (!pin(id)) changed();
    }

    // ---- корзина
    public static List<String> trash() {
        return d().trash;
    }

    public static void toTrash(String id) {
        d().trash.remove(id);
        d().trash.add(0, id);
        d().dock.remove(id);
        changed();
    }

    public static void untrash(String id) {
        if (d().trash.remove(id)) changed();
    }

    public static void emptyTrash() {
        if (!d().trash.isEmpty()) {
            d().trash.clear();
            changed();
        }
    }

    // ---- Wi-Fi
    public static boolean wifiOff() {
        return d().wifiOff;
    }

    /** Когда Wi-Fi включили (для анимации поиска сети). */
    public static long wifiOnAt;

    public static void wifi(boolean on) {
        if (d().wifiOff == !on) return;
        if (on) wifiOnAt = System.nanoTime();
        d().wifiOff = !on;
        changed();
    }

    public static void unpin(String id) {
        if (d().dock.remove(id)) changed();
    }

    /** Переставить приложение id на место index среди закреплённых. */
    public static void move(String id, int index) {
        List<String> l = d().dock;
        if (!l.remove(id)) return;
        l.add(Math.max(0, Math.min(l.size(), index)), id);
        changed();
    }

    public static List<Widget> widgets() {
        return d().widgets;
    }

    public static void add(Widget w) {
        clamp(w);
        d().widgets.add(w);
        changed();
    }

    public static void remove(Widget w) {
        if (d().widgets.remove(w)) changed();
    }

    /** Поднять виджет наверх (последний рисуется поверх). */
    public static void toFront(Widget w) {
        if (d().widgets.remove(w)) d().widgets.add(w);
    }

    /** Область для виджетов: под строкой меню и над доком. */
    public static final int TOP = 16, BOTTOM = OsDraw.H - 44;

    public static void clamp(Widget w) {
        w.x = Math.max(4, Math.min(OsDraw.W - 4 - w.w(), w.x));
        w.y = Math.max(TOP, Math.min(BOTTOM - w.h(), w.y));
    }

    public static boolean overlaps(Widget a, int x, int y, int w, int h) {
        for (Widget o : d().widgets) {
            if (o == a) continue;
            if (x < o.x + o.w() + 4 && x + w + 4 > o.x && y < o.y + o.h() + 4 && y + h + 4 > o.y) return true;
        }
        return false;
    }

    /** Ближайшее к (x, y) свободное место для виджета w x h; null — места нет. */
    public static int[] freeSpot(Widget self, int x, int y, int w, int h) {
        int best = Integer.MAX_VALUE;
        int[] out = null;
        for (int cy = TOP; cy + h <= BOTTOM; cy += 4) {
            for (int cx = 4; cx + w <= OsDraw.W - 4; cx += 4) {
                int d = (cx - x) * (cx - x) + (cy - y) * (cy - y);
                if (d >= best) continue;
                if (overlaps(self, cx, cy, w, h)) continue;
                best = d;
                out = new int[] {cx, cy};
            }
        }
        return out;
    }

    /** Где игрок хочет видеть значок диска w x h; null — не двигал. */
    static int[] disc(int w, int h) {
        Data q = d();
        if (q.discX == null || q.discY == null) return null;
        return new int[] {Math.max(4, Math.min(OsDraw.W - 4 - w, q.discX)), Math.max(TOP, Math.min(BOTTOM - h, q.discY))};
    }

    static void disc(int[] at) {
        d().discX = at[0];
        d().discY = at[1];
        changed();
    }

    public static void reload() {
        data = null;
        version++;
    }

    public static void changed() {
        version++;
        save();
    }

    public static void save() {
        if (data != null) com.retrotech.client.SaveIo.write(file(), GSON.toJson(data));
    }

    private Desk() {}
}
