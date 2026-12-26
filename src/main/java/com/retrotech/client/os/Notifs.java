package com.retrotech.client.os;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

/**
 * Уведомления за игровую сессию (для центра уведомлений и экрана блокировки) и режим «Не беспокоить»: выключен, на час,
 * до утра в мире или пока не выключат. В «Не беспокоить» баннеры не всплывают, но всё копится здесь. Компьютер и телефон —
 * разные устройства: у каждого свой список и свой режим.
 */
public final class Notifs {
    public static final Notifs PC = new Notifs(), PHONE = new Notifs();

    /** Куда прийти уведомлению, которое не привязано к устройству: за компьютером — на компьютер, иначе — на телефон. */
    public static Notifs here() {
        return Minecraft.getInstance().screen instanceof OsScreen ? PC : PHONE;
    }

    public static final class Notif {
        public final Sprite icon;
        public final String app, title, body;
        public final long at;
        public final Runnable action;
        public boolean read;

        Notif(Sprite icon, String app, String title, String body, Runnable action) {
            this.icon = icon;
            this.app = app;
            this.title = title == null ? "" : title;
            this.body = body == null ? "" : body;
            this.action = action;
            this.at = System.currentTimeMillis();
        }
    }

    private final List<Notif> list = new ArrayList<>();
    public int version;

    /** 0 — выключено, 1 — на час, 2 — до утра в мире, 3 — пока не выключат. */
    private int dnd;
    private long dndUntil;

    public void add(Sprite icon, String app, String title, String body, Runnable action) {
        list.add(0, new Notif(icon, app, title, body, action));
        while (list.size() > 60) list.remove(list.size() - 1);
        version++;
    }

    public List<Notif> all() {
        return list;
    }

    public int unread() {
        int n = 0;
        for (Notif x : list) if (!x.read) n++;
        return n;
    }

    public void readAll() {
        for (Notif x : list) x.read = true;
    }

    public void remove(Notif n) {
        list.remove(n);
        version++;
    }

    public void removeGroup(Sprite icon) {
        list.removeIf(n -> n.icon == icon);
        version++;
    }

    public void clear() {
        list.clear();
        version++;
    }

    // ------------------------------------------------------------------ не беспокоить
    public int dndMode() {
        if (dnd == 1 && System.currentTimeMillis() >= dndUntil) dnd = 0;
        if (dnd == 2) {
            var level = Minecraft.getInstance().level;
            if (level != null) {
                long t = Math.floorMod(level.getDayTime(), 24000L);
                if (t >= 0 && t < 12000 && dndUntil == 1) dnd = 0;        // настало утро
                if (t >= 12000) dndUntil = 1;                               // ждём, пока ночь сменится утром
            }
        }
        return dnd;
    }

    public boolean dnd() {
        return dndMode() != 0;
    }

    /** По кругу: выкл → на час → до утра → всегда → выкл. */
    public void cycleDnd() {
        setDnd((dndMode() + 1) % 4);
    }

    public void setDnd(int mode) {
        dnd = mode;
        if (mode == 1) dndUntil = System.currentTimeMillis() + 3600_000L;
        if (mode == 2) {
            var level = Minecraft.getInstance().level;
            long t = level != null ? Math.floorMod(level.getDayTime(), 24000L) : 0;
            dndUntil = t >= 12000 ? 1 : 0;                                  // днём — сначала дождаться ночи
        }
        version++;
    }

    /** Подпись состояния: «Выкл», «До 15:30», «До утра», «Вкл». */
    public String dndLabel() {
        return switch (dndMode()) {
            case 1 -> OsDraw.tr("os.retrotech.dnd.until", Math.max(1, (dndUntil - System.currentTimeMillis() + 59_999) / 60_000));
            case 2 -> OsDraw.tr("os.retrotech.dnd.morning");
            case 3 -> OsDraw.tr("os.retrotech.cc.on");
            default -> OsDraw.tr("os.retrotech.cc.off");
        };
    }

    /** «сейчас», «5 мин», «2 ч», «вчера». */
    public static String ago(long at) {
        long s = (System.currentTimeMillis() - at) / 1000;
        if (s < 60) return OsDraw.tr("os.retrotech.shell.now");
        if (s < 3600) return OsDraw.tr("os.retrotech.nc.min", s / 60);
        if (s < 86400) return OsDraw.tr("os.retrotech.nc.hours", s / 3600);
        return OsDraw.tr("os.retrotech.nc.days", s / 86400);
    }

    /** Совсем коротко, для телефона: «5м», «2ч», «3д»; пустая строка — только что. */
    public static String agoShort(long at) {
        long s = (System.currentTimeMillis() - at) / 1000;
        if (s < 60) return "";
        if (s < 3600) return OsDraw.tr("os.retrotech.nc.s.min", s / 60);
        if (s < 86400) return OsDraw.tr("os.retrotech.nc.s.hours", s / 3600);
        return OsDraw.tr("os.retrotech.nc.s.days", Math.min(99, s / 86400));
    }

    private Notifs() {}
}
