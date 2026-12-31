package com.retrotech.client.places;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.apps.MusicApp;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import com.retrotech.places.Place;
import com.retrotech.places.PlaceNet;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/**
 * Настройка места: строки, ползунки и переключатели. Одна и та же и на телефоне, и на компьютере — отличаются только
 * ширина и то, как части разложены. Кнопки собираются во время рисования.
 */
public final class PlaceForm {
    /** Что умеет приложение вокруг. */
    public interface Host {
        void click(float pitch);
        /** Открыть выбор музыки. */
        void pick(Place p);
        /** Убрать экран и отмечать углы в мире. */
        void mark(Place p);
        /** Места больше нет. */
        void gone();
    }

    private record Hit(int x, int y, int w, int h, Runnable run) {}
    private record Slide(String id, int x, int y, int w, int h, IntConsumer to, int min, int max) {}

    private final Host host;
    private final int accent, round;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Slide> slides = new ArrayList<>();
    private String drag;
    private int x, w, mx, my, top, bottom;
    private boolean sure;
    private long sureAt;
    private String note;
    private long noteAt;

    public PlaceForm(Host host, int accent, int round) {
        this.host = host;
        this.accent = accent;
        this.round = round;
    }

    /** Начать кадр: мышь и видимая полоса по высоте. */
    public void begin(int mx, int my, int top, int bottom) {
        hits.clear();
        slides.clear();
        this.mx = my >= top && my < bottom ? mx : -999;
        this.my = my;
        this.top = top;
        this.bottom = bottom;
    }

    /** Столбец, в который рисуем дальше. */
    public void column(int x, int w) {
        this.x = x;
        this.w = w;
    }

    private int accent() { return accent != 0 ? accent : Theme.ACCENT; }
    private boolean seen(int y, int h) { return y + h > top && y < bottom; }
    private void hit(int x, int y, int w, int h, Runnable r) { if (seen(y, h)) hits.add(new Hit(x, y, w, h, r)); }
    private boolean over(int x, int y, int w, int h) { return drag == null && in(x, y, w, h, mx, my); }

    // ---------------------------------------------------------------- нажатия
    public boolean press(int px, int py) {
        if (py < top || py >= bottom) return false;
        for (Slide s : slides) if (in(s.x - 5, s.y, s.w + 10, s.h, px, py)) {
            drag = s.id;
            drag(px);
            return true;
        }
        return false;
    }

    public boolean dragging() { return drag != null; }

    public void drag(int px) {
        for (Slide s : slides) if (s.id.equals(drag)) s.to.accept(Mth.clamp(Math.round(s.min + (px - s.x) / (float) s.w * (s.max - s.min)), s.min, s.max));
    }

    public void release() { drag = null; }

    public boolean tap(int px, int py) {
        if (py < top || py >= bottom) return false;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!in(h.x, h.y, h.w, h.h, px, py)) continue;
            h.run.run();
            return true;
        }
        return false;
    }

    // ---------------------------------------------------------------- строки
    private int label(GuiGraphics g, int y, String s) {
        if (seen(y, 10)) text(g, s, x + 3, y, Theme.TEXT2, false, w - 6);
        return y + 10;
    }

    private void card(GuiGraphics g, int y, int h) {
        if (!seen(y, h)) return;
        rect(g, x, y, w, h, round, Theme.CARD);
        outline(g, x, y, w, h, round, Theme.dark ? 0x14FFFFFF : 0x12000000);
    }

    private void sep(GuiGraphics g, int y, int in) { if (seen(y, 1)) fill(g, x + in, y, w - in, 1, Theme.SEP); }

    private int row(GuiGraphics g, int y, Sprite icon, int color, String label, String value, boolean arrow, Runnable r) {
        int h = 16;
        if (!seen(y, h)) return y + h;
        if (r != null && over(x, y, w, h)) rect(g, x + 1, y, w - 2, h, 3, Theme.HOVER);
        int tx = x + 6, right = x + w - 6;
        if (icon != null) {
            rect(g, x + 4, y + 3, 10, 10, 3, color);
            glyphCentered(g, icon, x + 9, y + 8, Theme.WHITE);
            tx = x + 19;
        }
        if (arrow) {
            glyph(g, OsAtlas.G_CHEV_R_S, right - 3, y + 6, Theme.TEXT3);
            right -= 7;
        }
        int vw = 0;
        if (value != null) {
            vw = Math.min(width(value, false), (right - tx) / 2);
            textRight(g, value, right, y + 4, Theme.TEXT2, false, vw);
        }
        text(g, label, tx, y + 4, Theme.TEXT, false, right - tx - vw - 4);
        if (r != null) hit(x, y, w, h, r);
        return y + h;
    }

    private int slider(GuiGraphics g, int y, String id, String label, String value, int v, int min, int max, IntConsumer to) {
        int h = 25;
        if (!seen(y, h)) return y + h;
        text(g, label, x + 6, y + 4, Theme.TEXT, false, w - 16 - width(value, false));
        textRight(g, value, x + w - 6, y + 4, id.equals(drag) ? accent() : Theme.TEXT2, false, w / 2);
        int sx = x + 8, sw = w - 16, sy = y + 17, f = Math.round(sw * (v - min) / (float) (max - min));
        pill(g, sx, sy, sw, 3, Theme.CONTROL2);
        if (f > 0) pill(g, sx, sy, Math.max(3, f), 3, accent());
        int kx = sx + f - 4;
        disc(g, kx, sy - 3, 9, Theme.dark ? 0xFF8E8E93 : 0xFFC4C4C9);
        disc(g, kx + 1, sy - 2, 7, Theme.WHITE);
        slides.add(new Slide(id, sx, y + 11, sw, 14, to, min, max));
        return y + h;
    }

    private int segments(GuiGraphics g, int y, int sel, IntConsumer to, String... names) {
        int h = 13, sx = x + 4, sw = w - 8;
        if (!seen(y, h + 4)) return y + h + 4;
        rect(g, sx, y + 2, sw, h, 4, Theme.CONTROL);
        for (int i = 0; i < names.length; i++) {
            int ax = sx + sw * i / names.length, bw = sx + sw * (i + 1) / names.length - ax, k = i;
            if (i == sel) rect(g, ax + 1, y + 3, bw - 2, h - 2, 3, Theme.dark ? 0xFF636366 : Theme.WHITE);
            else if (over(ax, y + 2, bw, h)) rect(g, ax + 1, y + 3, bw - 2, h - 2, 3, Theme.HOVER);
            textCentered(g, names[i], ax + bw / 2, y + 5, i == sel ? Theme.TEXT : Theme.TEXT2, false, bw - 2);
            hit(ax, y + 2, bw, h, () -> {
                if (k == sel) return;
                host.click(1.3F);
                to.accept(k);
            });
        }
        return y + h + 4;
    }

    private int hour(GuiGraphics g, int y, String label, int v, IntConsumer to) {
        int h = 16;
        if (!seen(y, h)) return y + h;
        text(g, label, x + 6, y + 4, Theme.TEXT, false, w - 70);
        int r = x + w - 5;
        small(g, r - 13, y + 2, OsAtlas.G_PLUS, () -> to.accept((v + 1) % 24));
        textCentered(g, v + ":00", r - 28, y + 4, Theme.TEXT, true, 30);
        small(g, r - 56, y + 2, OsAtlas.G_MINUS, () -> to.accept((v + 23) % 24));
        return y + h;
    }

    private void small(GuiGraphics g, int bx, int by, Sprite s, Runnable r) {
        rect(g, bx, by, 12, 12, 3, over(bx, by, 12, 12) ? Theme.CONTROL2 : Theme.CONTROL);
        glyphCentered(g, s, bx + 6, by + 6, Theme.TEXT);
        hit(bx - 1, by - 2, 14, 16, () -> {
            host.click(1.3F);
            r.run();
        });
    }

    // ---------------------------------------------------------------- значок и подписи
    /** Квадратик места: обложка первой песни, если она у нас есть, иначе цвет места с нотой. */
    public static void badge(GuiGraphics g, Place p, int x, int y, int size, int bg) {
        String c = p.songs.isEmpty() ? null : ClientPlaces.cover(p.songs.get(0));
        if (c != null && Library.cover(c) != null) {
            MusicApp.cover(g, c, x, y, size);
            roundCorners(g, x, y, size, size, bg);
            return;
        }
        rect(g, x, y, size, size, size > 20 ? 5 : 3, p.on ? p.color : 0xFF8E8E93);
        fill(g, x + 3, y, size - 6, 1, Theme.mix(p.on ? p.color : 0xFF8E8E93, Theme.WHITE, 0.3F));
        if (size > 24) glyph(g, OsAtlas.G_NOTE, x + size / 2 - OsAtlas.G_NOTE.w(), y + size / 2 - OsAtlas.G_NOTE.h(), Theme.WHITE, 2);
        else glyphCentered(g, OsAtlas.G_NOTE, x + size / 2, y + size / 2, Theme.WHITE);
    }

    public static boolean live(Place p) {
        var lv = Minecraft.getInstance().level;
        return p.on && lv != null && p.open(lv.getDayTime()) && p.now(ClientPlaces.clock()) != null;
    }

    /** Одной строкой: что играет или почему тихо. */
    public static String status(Place p) {
        var lv = Minecraft.getInstance().level;
        if (ClientPlaces.busy(p)) return tr("os.retrotech.places.reading");
        if (p.songs.isEmpty()) return tr("os.retrotech.places.nosongs");
        if (!p.on) return tr("os.retrotech.places.off");
        if (lv != null && !p.open(lv.getDayTime())) return tr("os.retrotech.places.closed", p.from + ":00");
        Place.Now n = p.now(ClientPlaces.clock());
        return n != null ? n.song().title() : tr("os.retrotech.places.sending");
    }

    public static String name(Place p) { return p.name.isEmpty() ? tr("os.retrotech.places.new") : p.name; }

    public static int span(Place p) { return Math.max(40, Math.round((p.room ? Math.max(p.x2 - p.x + 1, p.z2 - p.z + 1) : p.r * 2) * 1.5F)); }

    private void say(String key) {
        note = key;
        noteAt = net.minecraft.Util.getMillis();
    }

    // ---------------------------------------------------------------- части
    /** Музыка: что играет, порядок. */
    public int music(GuiGraphics g, int y, Place p, boolean mine) {
        y = label(g, y, tr("os.retrotech.places.music"));
        int most = Math.min(4, p.songs.size()), rest = p.songs.size() - most, h = (mine ? 16 : 0) + most * 12 + (rest > 0 ? 12 : 0) + (mine && p.songs.size() > 1 ? 19 : 0) + (most > 0 ? 5 : mine ? 0 : 16);
        card(g, y, h);
        int y0 = y;
        if (mine) y = row(g, y, OsAtlas.G_DISC7, 0xFFFA2D48, tr("os.retrotech.places.choose"), p.songs.isEmpty() ? tr("os.retrotech.places.pick_none") : String.valueOf(p.songs.size()), true, () -> {
            host.click(1.3F);
            host.pick(p);
        });
        else if (most == 0) y = row(g, y, null, 0, tr("os.retrotech.places.nosongs"), null, false, null);
        if (most > 0) {
            if (mine) sep(g, y - 1, 19);
            y += 2;
            Place.Now n = live(p) ? p.now(ClientPlaces.clock()) : null;
            int first = 0;
            if (n != null) for (int i = 0; i < p.songs.size(); i++) if (p.songs.get(i).key().equals(n.song().key())) first = Mth.clamp(i - 1, 0, p.songs.size() - most);
            for (int i = first; i < first + most; i++) {
                Place.Song s = p.songs.get(i);
                boolean cur = n != null && n.song().key().equals(s.key());
                if (seen(y, 12)) {
                    if (cur) bars(g, x + 7, y + 2, accent());
                    else textCentered(g, String.valueOf(i + 1), x + 10, y + 2, Theme.TEXT3, false, 14);
                    String t = Library.time(s.seconds());
                    textRight(g, t, x + w - 6, y + 2, Theme.TEXT3, false, 34);
                    text(g, s.title(), x + 19, y + 2, cur ? accent() : s.ready() ? Theme.TEXT : Theme.TEXT3, false, w - 30 - width(t, false));
                }
                y += 12;
            }
            if (rest > 0) {
                if (seen(y, 12)) text(g, tr("os.retrotech.places.more", rest), x + 19, y + 2, Theme.TEXT3, false, w - 26);
                y += 12;
            }
            y += 2;
            if (mine && p.songs.size() > 1) y = segments(g, y, p.shuffle ? 1 : 0, k -> {
                p.shuffle = k == 1;
                ClientPlaces.touch(p);
            }, tr("os.retrotech.places.row"), tr("os.retrotech.places.mix"));
        }
        y = y0 + h;
        float up = mine ? ClientPlaces.uploading() : -1;
        if (up >= 0 && p.songs.stream().anyMatch(s -> !s.ready())) {           // песня едет на сервер
            y += 4;
            if (seen(y, 13)) {
                text(g, tr("os.retrotech.places.upload"), x + 3, y, Theme.TEXT2, false, w - 34);
                textRight(g, Math.round(up * 100) + "%", x + w - 3, y, Theme.TEXT2, false, 30);
                pill(g, x + 3, y + 10, w - 6, 2, Theme.CONTROL2);
                pill(g, x + 3, y + 10, Math.max(2, Math.round((w - 6) * up)), 2, accent());
            }
            y += 13;
        }
        String o = mine ? ClientPlaces.oops() : null;
        if (o != null) y = say(g, y + 4, tr("os.retrotech.places.oops." + o));
        return y + 7;
    }

    private int say(GuiGraphics g, int y, String s) {
        for (String l : wrap(s, w - 6)) {
            if (seen(y, 9)) text(g, l, x + 3, y, 0xFFFF9500, false, w - 4);
            y += 9;
        }
        return y;
    }

    /** Строки не шире max. */
    public static List<String> wrap(String s, int max) {
        List<String> o = new ArrayList<>();
        StringBuilder b = new StringBuilder();
        for (String t : s.split(" ")) {
            if (!b.isEmpty() && width(b + " " + t, false) > max) {
                o.add(b.toString());
                b.setLength(0);
            }
            if (!b.isEmpty()) b.append(' ');
            b.append(t);
        }
        o.add(b.toString());
        return o;
    }

    public static void bars(GuiGraphics g, int x, int y, int color) {
        long t = System.nanoTime() / 90_000_000L;
        for (int i = 0; i < 3; i++) {
            int h = 2 + (int) ((t * (i + 2) + i * 3) % 5);
            fill(g, x + i * 2, y + 7 - h, 1, h, color);
        }
    }

    /** Где слышно: круг или помещение, край, громкость. */
    public int where(GuiGraphics g, int y, Place p) {
        y = label(g, y, tr("os.retrotech.places.where"));
        int h = 19 + (p.room ? 32 : 41) + 50;
        card(g, y, h);
        int y0 = y;
        y = segments(g, y + 1, p.room ? 1 : 0, k -> {
            if (k == 1) room(p);
            else {
                p.room = false;
                p.x = (p.x + p.x2) / 2;
                p.z = (p.z + p.z2) / 2;
                p.y = p.y + 1;
                ClientPlaces.touch(p);
            }
        }, tr("os.retrotech.places.circle"), tr("os.retrotech.places.room")) + 1;
        if (p.room) {
            y = row(g, y, OsAtlas.G_WAND, 0xFF5E5CE6, tr("os.retrotech.places.find"), (p.x2 - p.x + 1) + "×" + (p.z2 - p.z + 1) + "×" + (p.y2 - p.y + 1), false, () -> {
                host.click(1.3F);
                room(p);
            });
            y = row(g, y, OsAtlas.G_EXPAND, 0xFF32ADE6, tr("os.retrotech.places.mark"), null, true, () -> {
                host.click(1.3F);
                host.mark(p);
            });
        } else {
            y = slider(g, y, "r", tr("os.retrotech.places.radius"), tr("os.retrotech.places.blocks", p.r), p.r, Place.MIN_R, Place.MAX_R, v -> {
                if (p.r == v) return;
                p.r = v;
                ClientPlaces.touch(p);
            });
            y = row(g, y, OsAtlas.G_PIN, 0xFF32ADE6, tr("os.retrotech.places.here"), null, false, () -> {
                host.click(1.4F);
                ClientPlaces.here(p);
                ClientPlaces.touch(p);
            });
        }
        sep(g, y, 6);
        y = slider(g, y, "soft", tr(p.room ? "os.retrotech.places.behind" : "os.retrotech.places.soft"), p.soft == 0 ? tr("os.retrotech.places.none") : tr("os.retrotech.places.blocks", p.soft), p.soft, 0, Place.MAX_SOFT, v -> {
            if (p.soft == v) return;
            p.soft = v;
            ClientPlaces.touch(p);
        });
        y = slider(g, y, "vol", tr("os.retrotech.places.volume"), p.volume + "%", p.volume, 0, 100, v -> {
            if (p.volume == v) return;
            p.volume = v;
            ClientPlaces.touch(p);
        });
        y = y0 + h;
        if (note != null && net.minecraft.Util.getMillis() - noteAt < 7000) y = say(g, y + 4, tr(note));
        return y + 7;
    }

    private void room(Place p) {
        Minecraft mc = Minecraft.getInstance();
        note = null;
        if (RoomFinder.find(mc.level, mc.player.blockPosition(), p)) {
            ClientPlaces.touch(p);
            return;
        }
        say("os.retrotech.places.outside");
        if (p.room) return;                                                  // стен вокруг нет: пока коробка вокруг игрока, углы можно отметить
        var at = mc.player.blockPosition();
        p.room = true;
        p.dim = mc.level.dimension().location();
        p.x = at.getX() - 4;
        p.x2 = at.getX() + 4;
        p.z = at.getZ() - 4;
        p.z2 = at.getZ() + 4;
        p.y = at.getY();
        p.y2 = at.getY() + 4;
        ClientPlaces.touch(p);
    }

    /** Когда играет, и удаление. */
    public int when(GuiGraphics g, int y, Place p) {
        y = label(g, y, tr("os.retrotech.places.when"));
        boolean all = p.always();
        int h = 19 + (all ? 0 : 33);
        card(g, y, h);
        int y0 = y;
        y = segments(g, y + 1, all ? 0 : 1, k -> {
            p.from = k == 0 ? 0 : 8;
            p.to = k == 0 ? 0 : 20;
            ClientPlaces.touch(p);
        }, tr("os.retrotech.places.always"), tr("os.retrotech.places.hours")) + 1;
        if (!all) {
            y = hour(g, y, tr("os.retrotech.places.from"), p.from, v -> {
                p.from = v == p.to ? (v + (v == (p.from + 1) % 24 ? 1 : 23)) % 24 : v;
                ClientPlaces.touch(p);
            });
            hour(g, y, tr("os.retrotech.places.to"), p.to, v -> {
                p.to = v == p.from ? (v + (v == (p.to + 1) % 24 ? 1 : 23)) % 24 : v;
                ClientPlaces.touch(p);
            });
        }
        return y0 + h + 7;
    }

    public int delete(GuiGraphics g, int y, Place p) {
        if (sure && net.minecraft.Util.getMillis() - sureAt > 3500) sure = false;
        card(g, y, 16);
        if (seen(y, 16)) {
            if (over(x, y, w, 16)) rect(g, x + 1, y, w - 2, 16, round, Theme.HOVER);
            textCentered(g, tr(sure ? "os.retrotech.places.sure" : "os.retrotech.places.delete"), x + w / 2, y + 4, Theme.BAD, sure, w - 10);
        }
        hit(x, y, w, 16, () -> {
            host.click(sure ? 0.9F : 1.2F);
            if (!sure) {
                sure = true;
                sureAt = net.minecraft.Util.getMillis();
                return;
            }
            sure = false;
            ClientPlaces.delete(p);
            host.gone();
        });
        return y + 23;
    }

    /** Кому можно создавать места: все, кто сейчас в игре, и те, кому уже разрешили. */
    public int people(GuiGraphics g, int y) {
        List<PlaceNet.Friend> l = new ArrayList<>();
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() != null) for (var i : mc.getConnection().getOnlinePlayers()) if (mc.player == null || !i.getProfile().getId().equals(mc.player.getUUID())) l.add(new PlaceNet.Friend(i.getProfile().getId(), i.getProfile().getName()));
        for (PlaceNet.Friend f : ClientPlaces.allowed()) if (l.stream().noneMatch(o -> o.id().equals(f.id()))) l.add(f);
        for (String s : wrap(tr("os.retrotech.places.people_hint"), w - 6)) {
            if (seen(y, 9)) text(g, s, x + 3, y, Theme.TEXT2, false, w - 4);
            y += 9;
        }
        y += 5;
        if (l.isEmpty()) {
            card(g, y, 20);
            textCentered(g, tr("os.retrotech.places.alone"), x + w / 2, y + 6, Theme.TEXT3, false, w - 10);
            return y + 26;
        }
        card(g, y, l.size() * 18);
        for (int i = 0; i < l.size(); i++) {
            PlaceNet.Friend f = l.get(i);
            boolean on = ClientPlaces.allowed().stream().anyMatch(o -> o.id().equals(f.id()));
            if (seen(y, 18)) {
                if (over(x, y, w, 18)) rect(g, x + 1, y, w - 2, 18, 3, Theme.HOVER);
                var info = mc.getConnection() == null ? null : mc.getConnection().getPlayerInfo(f.id());
                if (info != null) playerFace(g, info.getSkin(), x + 5, y + 4, 10);
                else {
                    rect(g, x + 5, y + 4, 10, 10, 2, Theme.CONTROL2);
                    glyphCentered(g, OsAtlas.G_PERSON, x + 10, y + 9, Theme.TEXT2);
                }
                text(g, f.name(), x + 20, y + 5, Theme.TEXT, false, w - 46);
                pill(g, x + w - 23, y + 4, 18, 10, on ? Theme.OK : Theme.CONTROL2);
                disc(g, on ? x + w - 14 : x + w - 22, y + 5, 8, Theme.WHITE);
                if (i + 1 < l.size()) sep(g, y + 17, 20);
            }
            hit(x, y, w, 18, () -> {
                host.click(on ? 1.1F : 1.4F);
                ClientPlaces.allow(f, !on);
            });
            y += 18;
        }
        return y + 6;
    }

    /** Своя громкость: только для себя, у остальных не меняется. */
    public int mine(GuiGraphics g, int y) {
        card(g, y, 25);
        int v = OsConfig.PLACES.get();
        slider(g, y, "mine", tr("os.retrotech.places.mine"), v == 0 ? tr("os.retrotech.places.mute") : v + "%", v, 0, 100, k -> {
            if (k == OsConfig.PLACES.get()) return;
            OsConfig.PLACES.set(k);
            OsConfig.saveSoon();
        });
        return y + 32;
    }
}
