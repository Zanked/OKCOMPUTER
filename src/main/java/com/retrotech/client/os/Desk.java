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

    /** Раскладка одного компьютера. */
    private static class Pc {
        List<String> dock = new ArrayList<>();
        List<Widget> widgets = new ArrayList<>();
        /** Куда игрок перетащил значок диска; пусто — справа вверху. */
        Integer discX, discY;
        long used;

        void copy(Pc o) {
            dock = new ArrayList<>(o.dock);
            widgets = new ArrayList<>();
            for (Widget w : o.widgets) widgets.add(new Widget(w.type, w.x, w.y, w.size));
            discX = o.discX;
            discY = o.discY;
        }

        void check() {
            if (dock == null) dock = new ArrayList<>();
            if (widgets == null) widgets = new ArrayList<>();
            dock.removeIf(i -> i == null);
            widgets.removeIf(w -> w == null || w.type == null);
            for (Widget w : widgets) {
                w.size = w.size == 1 ? 1 : 0;
                clamp(w);
            }
        }
    }

    /** Сам файл — раскладка, с которой начнёт новый компьютер (последняя, что правили), и общее для всех: корзина, Wi-Fi. */
    private static final class Data extends Pc {
        /** Раскладки по номерам компьютеров. */
        java.util.Map<String, Pc> pcs = new java.util.HashMap<>();
        /** Корзина: убранные в неё приложения (их можно вернуть). */
        List<String> trash = new ArrayList<>();
        /** Приложения аддонов, которые уже показывались в доке: убрал — сами больше не возвращаются. */
        List<String> seen = new ArrayList<>();
        boolean seeded, wifiOff;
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
            if (data.trash == null) data.trash = new ArrayList<>();
            if (data.seen == null) data.seen = new ArrayList<>();
            data.check();
            if (data.pcs == null) data.pcs = new java.util.HashMap<>();
            data.pcs.values().removeIf(p -> p == null);
            for (Pc p : data.pcs.values()) p.check();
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

    private static final int MAX_PCS = 40;
    private static String pc = "";

    /** За каким компьютером сидим (0 — номера ещё нет): у каждого своя раскладка. */
    public static void use(int number) {
        String k = number == 0 ? "" : Integer.toUnsignedString(number, 36);
        if (k.equals(pc)) return;
        pc = k;
        version++;
    }

    private static Pc p() {
        Data q = d();
        if (pc.isEmpty()) return q;
        Pc p = q.pcs.get(pc);
        if (p == null) {
            if (q.pcs.size() >= MAX_PCS) q.pcs.entrySet().stream().min(java.util.Comparator.comparingLong(e -> e.getValue().used)).ifPresent(e -> q.pcs.remove(e.getKey()));
            p = new Pc();
            p.copy(q);
            p.used = System.currentTimeMillis();
            q.pcs.put(pc, p);
        }
        return p;
    }

    public static List<String> dock() {
        return p().dock;
    }

    public static boolean pinned(String id) {
        return p().dock.contains(id);
    }

    /** Больше значков приложений в доке не помещается (экран 480 px). */
    public static final int MAX_DOCK = 12;

    /** Сколько закреплённых значков реально в доке (установленные или качающиеся). */
    public static int pinnedCount() {
        int n = 0;
        for (String id : p().dock) if (OsScreen.SYSTEM.contains(id) || Installed.has(id) || Installed.downloading(id)) n++;
        return n;
    }

    public static boolean dockFull() {
        return pinnedCount() >= MAX_DOCK;
    }

    /** Закрепить в доке; false — места нет. */
    public static boolean pin(String id) {
        if (p().dock.contains(id)) return true;
        if (dockFull()) return false;
        p().dock.add(id);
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
        p().dock.remove(id);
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
        if (p().dock.remove(id)) changed();
    }

    /** Переставить приложение id на место index среди закреплённых. */
    public static void move(String id, int index) {
        List<String> l = p().dock;
        if (!l.remove(id)) return;
        l.add(Math.max(0, Math.min(l.size(), index)), id);
        changed();
    }

    public static List<Widget> widgets() {
        return p().widgets;
    }

    public static void add(Widget w) {
        clamp(w);
        p().widgets.add(w);
        changed();
    }

    public static void remove(Widget w) {
        if (p().widgets.remove(w)) changed();
    }

    /** Поднять виджет наверх (последний рисуется поверх). */
    public static void toFront(Widget w) {
        if (p().widgets.remove(w)) p().widgets.add(w);
    }

    /** Область для виджетов: под строкой меню и над доком. */
    public static final int TOP = 16, BOTTOM = OsDraw.H - 44;

    public static void clamp(Widget w) {
        w.x = Math.max(4, Math.min(OsDraw.W - 4 - w.w(), w.x));
        w.y = Math.max(TOP, Math.min(BOTTOM - w.h(), w.y));
    }

    public static boolean overlaps(Widget a, int x, int y, int w, int h) {
        for (Widget o : p().widgets) {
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
        Pc q = p();
        if (q.discX == null || q.discY == null) return null;
        return new int[] {Math.max(4, Math.min(OsDraw.W - 4 - w, q.discX)), Math.max(TOP, Math.min(BOTTOM - h, q.discY))};
    }

    static void disc(int[] at) {
        p().discX = at[0];
        p().discY = at[1];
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
        if (data == null) return;
        if (!pc.isEmpty() && data.pcs.containsKey(pc)) {                // новый компьютер начнёт с последней раскладки
            Pc p = data.pcs.get(pc);
            p.used = System.currentTimeMillis();
            data.copy(p);
        }
        com.retrotech.client.SaveIo.write(file(), GSON.toJson(data));
    }

    private Desk() {}
}
