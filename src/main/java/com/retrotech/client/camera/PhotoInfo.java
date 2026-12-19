package com.retrotech.client.camera;

import static com.retrotech.client.os.OsDraw.tr;

import com.retrotech.client.chat.Waypoint;
import com.retrotech.client.os.WeatherModel;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Подписи для «Фото»: даты по-человечески, место съёмки, сведения о снимке и маршрут туда. Общее для ПК и телефона. */
public final class PhotoInfo {
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");
    private static final Map<String, int[]> SIZES = new HashMap<>();

    public static boolean ru() {
        return Minecraft.getInstance().getLanguageManager().getSelected().startsWith("ru");
    }

    private static LocalDate date(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    /** «Сегодня», «Вчера» или «19 декабря» (год — если не этот). */
    public static String day(long ms) {
        LocalDate d = date(ms), now = LocalDate.now();
        if (d.equals(now)) return tr("os.retrotech.photos.today");
        if (d.equals(now.minusDays(1))) return tr("os.retrotech.photos.yesterday");
        boolean r = ru();
        String p = d.getYear() == now.getYear() ? (r ? "d MMMM" : "MMMM d") : (r ? "d MMMM yyyy" : "MMMM d, yyyy");
        return d.format(DateTimeFormatter.ofPattern(p, r ? Locale.forLanguageTag("ru") : Locale.ENGLISH));
    }

    public static boolean sameDay(long a, long b) {
        return date(a).equals(date(b));
    }

    public static String time(long ms) {
        return Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(HM);
    }

    public static String count(int n) {
        return tr(n == 1 ? "os.retrotech.photos.count1" : "os.retrotech.photos.count", n);
    }

    public static String filterName(int f) {
        return tr("os.retrotech.photos.f." + Photos.FILTERS[Math.max(0, Math.min(Photos.FILTERS.length - 1, f))]);
    }

    /** Название биома на языке игры. */
    public static String biome(Photos.Meta m) {
        if (m == null || m.biome == null || m.biome.isEmpty()) return "";
        String[] p = m.biome.split(":", 2);
        String key = p.length == 2 ? "biome." + p[0] + "." + p[1] : "biome.minecraft." + p[0];
        return Component.translatable(key).getString();
    }

    public static String dim(Photos.Meta m) {
        if (m == null || m.dim == null) return "";
        return switch (m.dim) {
            case "minecraft:overworld" -> tr("os.retrotech.photos.dim.overworld");
            case "minecraft:the_nether" -> tr("os.retrotech.photos.dim.nether");
            case "minecraft:the_end" -> tr("os.retrotech.photos.dim.end");
            default -> m.dim.substring(m.dim.indexOf(':') + 1);
        };
    }

    /** Размер картинки из заголовка PNG (без чтения всего файла), {ширина, высота} или null. */
    public static int[] size(File f) {
        String k = f.getPath() + "@" + f.lastModified();
        int[] c = SIZES.get(k);
        if (c != null || SIZES.containsKey(k)) return c;
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            in.skipBytes(16);
            c = new int[] {in.readInt(), in.readInt()};
        } catch (Exception e) {
            c = null;
        }
        if (SIZES.size() > 500) SIZES.clear();
        SIZES.put(k, c);
        return c;
    }

    /** Строки «Сведений» под ширину maxPx: {значок: 0 дата, 1 место, 2 мир, 3 время, 4 файл; текст}. */
    public static List<Object[]> rows(Photos.Item i, int maxPx) {
        List<Object[]> out = new ArrayList<>();
        String when = day(i.time()) + " · " + time(i.time());
        out.add(new Object[] {0, com.retrotech.client.os.OsDraw.width(when, false) <= maxPx ? when : day(i.time())});
        Photos.Meta m = Photos.meta(i);
        if (m == null) {
            out.add(new Object[] {1, tr("os.retrotech.photos.no_info")});
        } else {
            String b = biome(m);
            if (!b.isEmpty()) out.add(new Object[] {1, b});
            out.add(new Object[] {2, dim(m)});
            out.add(new Object[] {1, "X " + m.x + " Y " + m.y + " Z " + m.z});
            if (m.world != null && !m.world.isEmpty()) out.add(new Object[] {2, m.world});
            out.add(new Object[] {3, tr("os.retrotech.photos.day", m.day, WeatherModel.clockAt(m.tod))});
            out.add(new Object[] {3, tr("os.retrotech.photos.w." + (m.weather == null ? "clear" : m.weather))});
            if (m.filter != null) out.add(new Object[] {4, tr("os.retrotech.photos.filter", tr("os.retrotech.photos.f." + m.filter))});
        }
        int[] s = size(i.file());
        long len = i.file().length();
        String sz = len < 1048576 ? (len + 1023) / 1024 + (ru() ? " КБ" : " KB") : String.format(Locale.ROOT, "%.1f %s", len / 1048576.0, ru() ? "МБ" : "MB");
        String full = s == null ? sz : s[0] + " × " + s[1] + " · " + sz;
        out.add(new Object[] {4, com.retrotech.client.os.OsDraw.width(full, false) <= maxPx || s == null ? full : s[0] + " × " + s[1]});
        return out;
    }

    public static boolean canRoute(Photos.Item i) {
        return Photos.meta(i) != null && Photos.meta(i).dim != null;
    }

    public static boolean routeOn(Photos.Item i) {
        Photos.Meta m = Photos.meta(i);
        return m != null && Waypoint.active(m.x, m.y, m.z);
    }

    /** Включить/выключить маршрут к месту снимка. Возвращает ключ подсказки для тоста (или null). */
    public static String toggleRoute(Photos.Item i) {
        Photos.Meta m = Photos.meta(i);
        var mc = Minecraft.getInstance();
        if (m == null || mc.level == null) return null;
        if (Waypoint.active(m.x, m.y, m.z)) {
            Waypoint.clear();
            return null;
        }
        String label = biome(m).isEmpty() ? tr("os.retrotech.app.photos") : biome(m);
        Waypoint.set(label, m.dim, m.x, m.y, m.z);
        return mc.level.dimension().location().toString().equals(m.dim) ? null : "os.retrotech.photos.other_dim";
    }

    private PhotoInfo() {}
}
