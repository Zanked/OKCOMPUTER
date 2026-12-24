package com.retrotech.client.os.apps;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.retrotech.client.os.Installed;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** События календаря: .minecraft/paranoid/calendar.json. Напоминания приходят в ОС или тостом в игре. */
public final class Events {
    public static final class Ev {
        long id;
        String date = "";
        /** Минуты от полуночи; -1 — весь день. */
        int start = 9 * 60;
        int dur = 60;
        String title = "";
        int cal;
        /** За сколько минут напомнить; -1 — не напоминать. */
        int remind = -1;
        boolean fired;

        LocalDate day() {
            try {
                return LocalDate.parse(date);
            } catch (Exception e) {
                return LocalDate.now();
            }
        }

        boolean allDay() {
            return start < 0;
        }

        Ev copy() {
            Ev e = new Ev();
            e.id = id;
            e.date = date;
            e.start = start;
            e.dur = dur;
            e.title = title;
            e.cal = cal;
            e.remind = remind;
            e.fired = fired;
            return e;
        }
    }

    private static final class Data {
        List<Ev> events = new ArrayList<>();
        Set<Integer> hidden = new LinkedHashSet<>();
        long nextId = 1;
        boolean seeded;
    }

    /** Цвета календарей: Дом, Работа, Майнкрафт, Праздники. */
    static final int[] COLORS = {0xFF007AFF, 0xFFFF9500, 0xFF34C759, 0xFFFF3B30};
    static final int HOLIDAYS = 3;
    /** Праздники: месяц, день, ключ. */
    private static final int[][] HOLI = {{1, 1}, {2, 14}, {3, 8}, {4, 1}, {5, 17}, {10, 31}, {11, 18}, {12, 31}};
    private static final String[] HOLI_KEYS = {"ny", "val", "w8", "fool", "mc", "hw", "mc1", "nye"};

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Data data;
    private static int tick;
    static int version;

    private static Path file() {
        return com.retrotech.client.Profile.file("calendar.json");
    }

    private static Data d() {
        if (data == null) {
            try (Reader r = Files.newBufferedReader(file(), StandardCharsets.UTF_8)) {
                data = GSON.fromJson(r, Data.class);
            } catch (Exception e) {
                data = null;
            }
            if (data == null) data = new Data();
            if (data.events == null) data.events = new ArrayList<>();
            if (data.hidden == null) data.hidden = new LinkedHashSet<>();
            data.events.removeIf(e -> e == null || e.date == null);
            for (Ev e : data.events) {
                if (e.title == null) e.title = "";
                e.cal = Math.max(0, Math.min(2, e.cal));
                e.dur = Math.max(15, Math.min(24 * 60, e.dur));
                data.nextId = Math.max(data.nextId, e.id + 1);
            }
            if (!data.seeded) seed();
            language = null;
        }
        if (!Samples.language().equals(language)) translate();
        return data;
    }

    private static String language;

    private static void translate() {
        language = Samples.language();
        boolean any = false;
        for (Ev e : data.events) {
            String t = Samples.localized(e.title, "os.retrotech.cal.seed1", "os.retrotech.cal.seed2");
            if (t == null) continue;
            e.title = t;
            any = true;
        }
        Samples.forget();
        if (any) {
            version++;
            save();
        }
    }

    /** Пара событий для примера, чтобы календарь не был пустым. */
    private static void seed() {
        data.seeded = true;
        LocalDate t = LocalDate.now();
        Ev a = new Ev();
        a.date = t.toString();
        a.start = Math.min(22 * 60, (LocalDateTime.now().getHour() + 2) * 60);
        a.dur = 60;
        a.title = OsDraw.tr("os.retrotech.cal.seed1");
        a.cal = 2;
        add(a);
        Ev b = new Ev();
        b.date = t.plusDays(2).toString();
        b.start = 18 * 60;
        b.dur = 90;
        b.title = OsDraw.tr("os.retrotech.cal.seed2");
        b.cal = 0;
        b.remind = 15;
        add(b);
    }

    static List<Ev> all() {
        return d().events;
    }

    static void add(Ev e) {
        e.id = d().nextId++;
        d().events.add(e);
        changed();
    }

    static void remove(Ev e) {
        d().events.removeIf(x -> x.id == e.id);
        changed();
    }

    static void replace(Ev e) {
        List<Ev> l = d().events;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id == e.id) {
                l.set(i, e);
                changed();
                return;
            }
        }
        add(e);
    }

    static boolean hidden(int cal) {
        return d().hidden.contains(cal);
    }

    static void toggle(int cal) {
        if (!d().hidden.remove(cal)) d().hidden.add(cal);
        changed();
    }

    static void changed() {
        version++;
        save();
    }

    /** События дня (видимых календарей): сначала «весь день», потом по времени. Праздники — тоже здесь. */
    static List<Ev> on(LocalDate day) {
        List<Ev> out = new ArrayList<>();
        if (!hidden(HOLIDAYS)) {
            for (int i = 0; i < HOLI.length; i++) {
                if (HOLI[i][0] == day.getMonthValue() && HOLI[i][1] == day.getDayOfMonth()) {
                    Ev e = new Ev();
                    e.id = -1 - i;
                    e.date = day.toString();
                    e.start = -1;
                    e.cal = HOLIDAYS;
                    e.title = OsDraw.tr("os.retrotech.cal.h." + HOLI_KEYS[i]);
                    out.add(e);
                }
            }
        }
        String key = day.toString();
        for (Ev e : d().events) if (e.date.equals(key) && !hidden(e.cal)) out.add(e);
        out.sort((a, b) -> Integer.compare(a.start, b.start));
        return out;
    }

    /** Перед сменой мира: дописать заметки и календарь в папку прежнего мира. */
    public static void flushForSwitch() {
        Notes.flushNow();
        save();
    }

    public static void reload() {
        Notes.reload();
        data = null;
        version++;
    }

    static void save() {
        if (data != null) com.retrotech.client.SaveIo.write(file(), GSON.toJson(data));
    }

    /** Каждый тик клиента: раз в секунду проверяем напоминания. */
    public static void tick() {
        if (++tick % 20 != 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !Installed.has("calendar")) return;
        LocalDateTime now = LocalDateTime.now();
        boolean dirty = false;
        for (Ev e : d().events) {
            if (e.remind < 0 || e.fired) continue;
            LocalDateTime at = e.day().atStartOfDay().plusMinutes(e.allDay() ? 9 * 60 : e.start);
            LocalDateTime fire = at.minusMinutes(e.remind);
            if (now.isBefore(fire)) continue;
            e.fired = true;
            dirty = true;
            if (now.isAfter(at.plusHours(2))) continue;          // давно прошло — молча
            String when = e.allDay() ? OsDraw.tr("os.retrotech.cal.allday")
                    : now.isBefore(at) ? OsDraw.tr("os.retrotech.cal.in", (int) Math.max(1, java.time.Duration.between(now, at).toMinutes() + 1))
                    : OsDraw.tr("os.retrotech.cal.now");
            String time = e.allDay() ? "" : String.format(Locale.ROOT, "%d:%02d · ", e.start / 60, e.start % 60);
            String title = e.title.isBlank() ? OsDraw.tr("os.retrotech.cal.untitled") : e.title;
            if (mc.screen instanceof OsScreen os) os.notifyIcon(com.retrotech.client.os.gen.OsAtlas.APP_CALENDAR, title, time + when);
            else net.minecraft.client.gui.components.toasts.SystemToast.add(mc.getToasts(),
                    net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
                    net.minecraft.network.chat.Component.literal(title), net.minecraft.network.chat.Component.literal(time + when));
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.6F, 0.5F));
        }
        if (dirty) save();
    }

    private Events() {}
}
