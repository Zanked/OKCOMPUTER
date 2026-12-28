package com.garage.client;

import com.garage.entity.CarEntity;
import com.garage.net.Net;
import com.garage.radio.Clips;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Окно радио: шкала со станциями, что играет, громкость, вставки и своя музыка — песни, альбомы, исполнители, папки, поиск и порядок. */
public final class RadioScreen extends UiScreen {
    static final int AMBER = 0xFFFFC24B;
    private static final int W = 420, H = 264, LX = 152, LW = W - 10 - LX, LY = 152, ROW = 13, ROWS = 6, FAINT = 0xFFA1A1A6;
    private static final String[] NOTE = {"..####..", "..#..#..", "..#..#..", "..#..#..", "###.###.", "###.###."};
    /** Вкладка и порядок остаются такими же, когда окно открывают снова. */
    private static int tab, sort;

    /** Строка списка: группа (альбом, исполнитель, папка) или песня. */
    private record Row(String station, int count, int ms, Songs.Track track) {}

    private final CarEntity car;
    private float scroll, needle = -1;
    private int volume = -1, dialFrom, sent = -1;
    private boolean dragging, typing;
    private long sentAt;
    private String query = "", open, built = "";
    private List<Row> rows = List.of();

    RadioScreen(CarEntity car) {
        super(Component.translatable("gui.garage.radio"), W, H);
        this.car = car;
        tint = 0xFFE8950F;
        Songs.load();
    }

    static void note(GuiGraphics g, int x, int y, int c) {
        for (int r = 0; r < NOTE.length; r++) for (int i = 0; i < 8; i++) if (NOTE[r].charAt(i) == '#') g.fill(x + i, y + r + 1, x + i + 1, y + r + 2, c);
    }

    private void send(int what, int arg, String s) { ClientSetup.send(car, what, arg, s); }

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.getVehicle() != car) onClose();
    }

    @Override
    protected void body(GuiGraphics g, float pt) {
        Deck d = Deck.of(car);
        Net.RadioState s = d == null ? null : d.state;
        boolean on = s != null && s.on();
        if (!dragging && s != null && (sent < 0 || s.volume() == sent || Util.getMillis() - sentAt > 1500)) {
            volume = s.volume();
            sent = -1;
        }
        dial(g, s, on);
        now(g, d, s, on);
        controls(g, s, on);
        library(g, s, on);
    }

    // ---------------------------------------------------------------- шкала
    private void dial(GuiGraphics g, Net.RadioState s, boolean on) {
        int x = 10, y = 26, w = W - 20, h = 36, gx = x + 3, gy = y + 3, gw = w - 6, gh = h - 6;
        Ui.rr(g, x, y, w, h, 5, 0xFF26242E);
        if (on) g.fillGradient(gx, gy, gx + gw, gy + gh, 0xFFFFDB85, 0xFFF3A93A);
        else g.fillGradient(gx, gy, gx + gw, gy + gh, 0xFF5A4A34, 0xFF46392A);
        g.fill(gx, gy, gx + gw, gy + 1, 0x33000000);
        int ink = on ? 0xFF4A2D10 : 0xFFA08C6C, dim = on ? 0xFF90601E : 0xFF7C6A4E;
        List<String> st = Songs.stations;
        String now = s == null ? "" : s.station();
        if (!st.contains(now)) {                                             // альбом или исполнитель — тоже станция
            st = new ArrayList<>(st);
            st.add(1, now);
        }
        int n = Math.min(st.size(), 5), cell = gw / Math.max(1, n), cur = Math.max(0, st.indexOf(now));
        dialFrom = Math.max(0, Math.min(dialFrom, st.size() - n));
        for (int i = 0; i <= gw / 6; i++) if (2 + i * 6 < gw - 1) g.fill(gx + 2 + i * 6, gy + 3, gx + 3 + i * 6, gy + (i % 5 == 0 ? 10 : 7), dim);
        for (int i = 0; i < n; i++) {
            int k = i + dialFrom, cx = gx + i * cell;
            String id = st.get(k);
            if (over(cx, gy, cell, gh)) g.fill(cx, gy + 12, cx + cell, gy + gh, 0x33FFFFFF);
            Ui.squeeze(g, Songs.label(id), cx + cell / 2, gy + 16, k == cur ? ink : dim, 1, cell - 14);
            hit(cx, gy, cell, gh, () -> tune(id, on));
        }
        if (cur >= dialFrom && cur < dialFrom + n) {
            float to = gx + (cur - dialFrom + 0.5F) * cell;
            needle = needle < 0 ? to : needle + (to - needle) * 0.18F;
            g.pose().pushPose();
            g.pose().translate(needle, 0, 0);
            g.fill(-1, gy, 1, gy + 13, on ? 0xFFD8341C : 0xFF7A3526);
            g.pose().popPose();
        }
        if (dialFrom > 0) arrow(g, gx + 2, gy + 15, -1, ink);
        if (dialFrom + n < st.size()) arrow(g, gx + gw - 8, gy + 15, 1, ink);
    }

    /** Включить станцию: папку, альбом, исполнителя или всё подряд. */
    private void tune(String station, boolean on) {
        tap(1.1F);
        send(Net.STATION, 0, station);
        if (!on) send(Net.POWER, 1, "");
    }

    private void arrow(GuiGraphics g, int x, int y, int dir, int c) {
        for (int i = 0; i < 4; i++) g.fill(dir > 0 ? x + i : x + 5 - i, y + i, dir > 0 ? x + i + 1 : x + 6 - i, y + 8 - i, c);
        hit(x - 3, y - 6, 12, 20, () -> { tap(1); dialFrom += dir; });
    }

    // ---------------------------------------------------------------- что играет
    private void now(GuiGraphics g, Deck d, Net.RadioState s, boolean on) {
        int x = 10, y = 66, w = W - 20;
        Ui.rr(g, x, y, w, 40, 6, Ui.KEY);
        if (!on) {
            Ui.txt(g, Ui.tr("gui.garage.off"), x + w / 2, y + 16, Ui.SUB, 1, w - 20);
            return;
        }
        Net.Item n = s.now();
        boolean song = n.kind() == 2;
        Ui.rr(g, x + 5, y + 5, 30, 30, 5, song ? AMBER : Ui.DARK);
        g.pose().pushPose();
        g.pose().translate(x + 12, y + 13, 0);
        g.pose().scale(2, 2, 1);
        note(g, 0, 0, song ? Ui.DARK : AMBER);
        g.pose().popPose();
        int tx = x + 43, tw = w - 53;
        if (n.kind() == 0) {
            Ui.txt(g, Ui.tr("gui.garage.tuning"), tx, y + 16, Ui.SUB, 0, tw);
            return;
        }
        Clips.Clip c = n.kind() == 1 ? Clips.ALL.get(n.key()) : null;
        if (c != null && !c.text().isEmpty()) {                              // сверху — как говорят коты, ниже — перевод
            float f = d.at() / (float) n.ms();
            Ui.head(g, n.title(), tx, y + 4, Ui.INK, 0, tw);
            line(g, c.cat(), tx, y + 15, tw, f, 0xFFC57A08);
            line(g, c.text(), tx, y + 27, tw, f, Ui.SUB);
        } else {
            Ui.head(g, n.title(), tx, y + 5, Ui.INK, 0, tw);
            String by = n.artist().isEmpty() ? Ui.tr("gui.garage.song") : n.artist();
            if (song && !s.dj().isEmpty()) by += "  \u00b7  " + Ui.tr("gui.garage.from", s.dj());
            Ui.txt(g, d.loading() && Songs.get(n.key()) == null ? Ui.tr("gui.garage.loading") : by, tx, y + 16, Ui.SUB, 0, tw);
            String t = clock(Math.min(d.at(), n.ms())) + " / " + clock(n.ms());
            int bw = tw - font.width(t) - 8;
            g.fill(tx, y + 31, tx + bw, y + 34, Ui.LINE);
            g.fill(tx, y + 31, tx + Math.round(bw * Math.min(1, d.at() / (float) Math.max(1, n.ms()))), y + 34, tint);
            g.drawString(font, t, tx + bw + 8, y + 29, Ui.SUB, false);
        }
    }

    /** Одна строка длинного текста, которая листается вслед за голосом. */
    private void line(GuiGraphics g, String s, int x, int y, int w, float f, int c) {
        List<net.minecraft.util.FormattedCharSequence> l = font.split(net.minecraft.network.chat.FormattedText.of(s), w);
        if (!l.isEmpty()) g.drawString(font, l.get(Math.max(0, Math.min(l.size() - 1, (int) (f * l.size())))), x, y, c, false);
    }

    private static String clock(int ms) { return ms / 60000 + ":" + String.format(Locale.ROOT, "%02d", ms / 1000 % 60); }

    // ---------------------------------------------------------------- кнопки
    private void controls(GuiGraphics g, Net.RadioState s, boolean on) {
        int x = 10, y = 112, w = 132;
        button(g, x, y, 64, 18, Ui.tr(on ? "gui.garage.turn_off" : "gui.garage.turn_on"), true, !on, () -> send(Net.POWER, on ? 0 : 1, ""));
        button(g, x + 68, y, 64, 18, Ui.tr("gui.garage.next"), on, on, () -> { tap(1.2F); send(Net.NEXT, 0, ""); });
        Ui.txt(g, Ui.tr("gui.garage.volume"), x, y + 28, Ui.INK, 0, 90);
        Ui.txt(g, Math.max(0, volume) + "%", x + w, y + 28, Ui.SUB, 2, 50);
        int by = VY, kx = x + Math.round((w - 8) * Math.max(0, volume) / 100F);
        Ui.rr(g, x, by + 2, w, 5, 2, Ui.LINE);
        Ui.rr(g, x, by + 2, Math.max(4, kx - x + 4), 5, 2, tint);
        Ui.rr(g, kx, by - 1, 8, 11, 3, dragging || over(x, by - 3, w, 15) ? Ui.shade(Ui.DARK, 0.1F) : Ui.DARK);
        Ui.txt(g, Ui.tr("gui.garage.talk"), x, y + 62, Ui.INK, 0, w);
        int cw = w / 3, talk = s == null ? 1 : s.talk(), ty = y + 74;
        Ui.rr(g, x, ty, w, 18, 5, Ui.KEY);
        for (int i = 0; i < 3; i++) {
            int k = i, cx = x + i * cw;
            if (i == talk) Ui.rr(g, cx + 1, ty + 1, cw - 2, 16, 4, Ui.DARK);
            else if (over(cx, ty, cw, 18)) Ui.rr(g, cx + 1, ty + 1, cw - 2, 16, 4, Ui.KEY_HV);
            Ui.squeeze(g, Ui.tr("gui.garage.talk" + i), cx + cw / 2, ty + 5, i == talk ? Ui.WHITE : Ui.INK, 1, cw - 6);
            hit(cx, ty, cw, 18, () -> { tap(1 + k * 0.1F); send(Net.TALK, k, ""); });
        }
        Ui.wrap(g, Ui.tr("gui.garage.everyone"), x + w / 2, y + 102, w, FAINT, 1, 2);
        button(g, x, H - 24, 78, 16, Ui.tr("gui.garage.open_folder"), true, false, () -> { tap(1); Songs.open(); });
        button(g, x + 82, H - 24, w - 82, 16, Ui.tr("gui.garage.refresh"), true, false, () -> { tap(1); if (!Songs.scanning) Songs.rescan(() -> say(Ui.tr("gui.garage.count", Songs.all.size()), true)); });
    }

    // ---------------------------------------------------------------- музыка
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replace('\u0451', '\u0435'); }

    private static final Comparator<String> NAMES = Comparator.comparing((String s) -> s.isEmpty()).thenComparing(RadioScreen::plain);

    private static Comparator<Songs.Track> order() {
        Comparator<Songs.Track> title = Comparator.comparing(Songs.Track::title, NAMES), artist = Comparator.comparing(Songs.Track::artist, NAMES),
                album = Comparator.comparing(Songs.Track::album, NAMES);
        return switch (sort) {
            case 1 -> artist.thenComparing(album).thenComparingInt(Songs.Track::number).thenComparing(title);
            case 2 -> album.thenComparingInt(Songs.Track::number).thenComparing(title);
            case 3 -> Comparator.comparingInt(Songs.Track::ms).thenComparing(title);
            default -> title;
        };
    }

    /** Подходит, если каждое слово поиска нашлось в названии, исполнителе, альбоме или папке. */
    private static boolean fits(Songs.Track t, String[] words) {
        String all = plain(t.title() + " " + t.artist() + " " + t.album() + " " + t.station());
        for (String w : words) if (!all.contains(w)) return false;
        return true;
    }

    /** Строки собираются заново только когда что-то поменялось. */
    private void build() {
        String key = tab + "|" + sort + "|" + open + "|" + query + "|" + Songs.version;
        if (key.equals(built)) return;
        built = key;
        String[] words = plain(query.strip()).split("\\s+");
        boolean find = !query.isBlank();
        List<Row> out = new ArrayList<>();
        if (tab == 0 || open != null) {
            List<Songs.Track> l = new ArrayList<>(open != null ? Songs.of(open) : Songs.all);
            if (find) l.removeIf(t -> !fits(t, words));
            if (open == null || !open.startsWith(Songs.ALBUM)) l.sort(order());
            for (Songs.Track t : l) out.add(new Row(null, 0, 0, t));
        } else {
            Map<String, int[]> m = new LinkedHashMap<>();
            for (Songs.Track t : Songs.all) {
                if (find && !fits(t, words)) continue;
                String k = tab == 1 ? Songs.ALBUM + t.album() : tab == 2 ? Songs.ARTIST + t.artist() : t.station().isEmpty() ? Songs.ROOT : t.station();
                int[] c = m.computeIfAbsent(k, q -> new int[2]);
                c[0]++;
                c[1] += t.ms() / 1000;
            }
            m.forEach((k, c) -> out.add(new Row(k, c[0], c[1], null)));
            out.sort(Comparator.comparing((Row r) -> r.station.equals(Songs.ALBUM) || r.station.equals(Songs.ARTIST) || r.station.equals(Songs.ROOT)).thenComparing(r -> plain(Songs.label(r.station))));
        }
        rows = out;
        scroll = 0;
    }

    private void library(GuiGraphics g, Net.RadioState s, boolean on) {
        build();
        // вкладки
        int cw = LW / 4;
        Ui.rr(g, LX, 112, LW, 18, 5, Ui.KEY);
        for (int i = 0; i < 4; i++) {
            int k = i, cx = LX + i * cw, w = i == 3 ? LW - cw * 3 : cw;
            if (i == tab) Ui.rr(g, cx + 1, 113, w - 2, 16, 4, Ui.DARK);
            else if (over(cx, 112, w, 18)) Ui.rr(g, cx + 1, 113, w - 2, 16, 4, Ui.KEY_HV);
            Ui.squeeze(g, Ui.tr("gui.garage.tab" + i), cx + w / 2, 117, i == tab ? Ui.WHITE : Ui.INK, 1, w - 6);
            hit(cx, 112, w, 18, () -> { tap(1 + k * 0.06F); tab = k; open = null; });
        }
        // поиск и порядок
        int fw = LW - 104;
        Ui.rr(g, LX, 133, fw, 16, 5, typing ? tint : Ui.LINE);
        Ui.rr(g, LX + 1, 134, fw - 2, 14, 4, Ui.WHITE);
        lens(g, LX + 6, 137, typing ? tint : FAINT);
        String q = query;
        while (font.width(q) > fw - 38) q = q.substring(1);
        if (query.isEmpty() && !typing) Ui.txt(g, Ui.tr("gui.garage.search"), LX + 18, 137, FAINT, 0, fw - 30);
        else g.drawString(font, q, LX + 18, 137, Ui.INK, false);
        if (typing && Util.getMillis() / 500 % 2 == 0) g.fill(LX + 18 + font.width(q), 136, LX + 19 + font.width(q), 146, Ui.INK);
        hit(LX, 133, fw, 16, () -> typing = true);
        if (!query.isEmpty()) {
            int cx = LX + fw - 13;
            for (int i = 0; i < 5; i++) {
                g.fill(cx + i, 139 + i, cx + i + 1, 140 + i, Ui.SUB);
                g.fill(cx + 4 - i, 139 + i, cx + 5 - i, 140 + i, Ui.SUB);
            }
            hit(cx - 4, 133, 16, 16, () -> { tap(0.9F); query = ""; });
        }
        boolean songs = tab == 0 || open != null && !open.startsWith(Songs.ALBUM);
        button(g, LX + fw + 4, 133, 100, 16, Ui.tr("gui.garage.sort" + (open != null && open.startsWith(Songs.ALBUM) ? 2 : sort)), songs, false, () -> { tap(1.1F); sort = (sort + 1) % 4; });
        // открытый альбом: назад и «играть всё»
        int top = LY, n = ROWS;
        if (open != null) {
            String group = open;
            boolean hv = over(LX, LY, LW - 92, 16);
            for (int i = 0; i < 4; i++) g.fill(LX + 4 + i, LY + 8 - i, LX + 5 + i, LY + 9 + i, hv ? tint : Ui.SUB);
            Ui.head(g, Songs.label(group), LX + 13, LY + 4, hv ? tint : Ui.INK, 0, LW - 112);
            hit(LX, LY, LW - 92, 16, () -> { tap(0.9F); open = null; });
            button(g, LX + LW - 88, LY, 88, 15, Ui.tr("gui.garage.play_all"), true, true, () -> tune(group, on));
            top += 17;
            n--;
        }
        int h = n * ROW + 2 + (open != null ? 0 : 4);
        Ui.rr(g, LX, top, LW, h, 5, Ui.KEY);
        if (rows.isEmpty()) {
            boolean none = Songs.all.isEmpty();
            if (Songs.scanning) Ui.txt(g, Ui.tr("gui.garage.scan"), LX + LW / 2, top + h / 2 - 4, Ui.SUB, 1, LW - 10);
            else {
                Ui.head(g, Ui.tr(none ? "gui.garage.empty" : "gui.garage.nothing"), LX + LW / 2, top + 10, Ui.INK, 1, LW - 10);
                Ui.wrap(g, Ui.tr(none ? "gui.garage.empty2" : "gui.garage.nothing2"), LX + LW / 2, top + 24, LW - 20, Ui.SUB, 1, 5);
            }
        } else list(g, s, on, top + 1 + (open != null ? 0 : 2), n);
        Ui.txt(g, Songs.scanning ? Ui.tr("gui.garage.scan") : query.isBlank() ? Ui.tr("gui.garage.count", Songs.all.size()) : Ui.tr("gui.garage.found", rows.size()), LX + 2, H - 20, Ui.SUB, 0, LW);
    }

    private void lens(GuiGraphics g, int x, int y, int c) {
        g.fill(x + 1, y, x + 5, y + 1, c);
        g.fill(x + 1, y + 5, x + 5, y + 6, c);
        g.fill(x, y + 1, x + 1, y + 5, c);
        g.fill(x + 5, y + 1, x + 6, y + 5, c);
        g.fill(x + 5, y + 5, x + 7, y + 7, c);
        g.fill(x + 6, y + 6, x + 8, y + 8, c);
    }

    private void list(GuiGraphics g, Net.RadioState s, boolean on, int top, int n) {
        int max = Math.max(0, rows.size() - n), from;
        scroll = Math.max(0, Math.min(max, scroll));
        from = Math.round(scroll);
        for (int i = 0; i < n && from + i < rows.size(); i++) {
            Row r = rows.get(from + i);
            int ry = top + i * ROW, rw = LW - (max > 0 ? 7 : 2);
            Songs.Track t = r.track;
            boolean cur = on && s != null && (t != null ? s.now().key().equals(t.key()) : s.station().equals(r.station));
            if (cur || over(LX, ry, rw, ROW)) Ui.rr(g, LX + 1, ry, rw - 1, ROW, 3, cur ? AMBER : Ui.KEY_HV);
            String right = t != null ? clock(t.ms()) : r.count + " \u00b7 " + clock(r.ms * 1000);
            int tw = font.width(right), room = rw - tw - 14, grey = cur ? 0xFF7A4E10 : FAINT;
            g.drawString(font, right, LX + rw - tw - 3, ry + 3, grey, false);
            if (t == null) {
                Ui.txt(g, Songs.label(r.station), LX + 5, ry + 3, Ui.INK, 0, room);
                hit(LX, ry, rw, ROW, () -> { tap(1.1F); open = r.station; });
                continue;
            }
            String title = Ui.fit(t.title(), t.artist().isEmpty() ? room : Math.max(room * 6 / 10, room - 10 - font.width(t.artist())));
            Ui.txt(g, title, LX + 5, ry + 3, Ui.INK, 0, room);
            int used = font.width(title) + 8;
            if (room - used > 16) Ui.txt(g, t.artist(), LX + 5 + used, ry + 3, grey, 0, room - used);
            hit(LX, ry, rw, ROW, () -> play(t, s, on));
        }
        if (max > 0) {
            int h = n * ROW, bh = Math.max(10, Math.round(h * n / (float) rows.size())), by = top + Math.round((h - bh) * scroll / max);
            Ui.rr(g, LX + LW - 5, by, 3, bh, 1, 0xFFC7C7CC);
        }
    }

    /** Песня из альбома или папки: дальше играет эта же подборка. */
    private void play(Songs.Track t, Net.RadioState s, boolean on) {
        if (minecraft.player.connection.getOnlinePlayers().size() > 1 && t.size() > Net.MAX_SONG) say(Ui.tr("gui.garage.big"), false);
        tap(1.15F);
        String want = open != null ? open : "";
        if (s == null || !s.station().equals(want)) send(Net.STATION, 1, want);
        Songs.played(t);
        PacketDistributor.sendToServer(new Net.Song(car.getId(), t.item(), true));
    }

    // ---------------------------------------------------------------- мышь и клавиши
    private static final int VY = 152;

    private int ux(double x) { return (int) Math.floor((x - ox) / k); }
    private int uy(double y) { return (int) Math.floor((y - oy) / k); }

    private void volumeAt(double x, boolean end) {
        int v = Math.max(0, Math.min(100, Math.round((ux(x) - 14) / 124F * 100)));
        volume = v;
        long t = Util.getMillis();
        if (end || v != sent && t - sentAt > 90) {
            sent = v;
            sentAt = t;
            send(Net.VOLUME, v, "");
        }
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        typing = false;
        if (ux(x) >= 8 && ux(x) < 144 && uy(y) >= VY - 3 && uy(y) < VY + 12) {
            dragging = true;
            volumeAt(x, false);
            return true;
        }
        return super.mouseClicked(x, y, b);
    }

    @Override
    public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
        if (!dragging) return super.mouseDragged(x, y, b, dx, dy);
        volumeAt(x, false);
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int b) {
        if (dragging) {
            dragging = false;
            volumeAt(x, true);
            return true;
        }
        return super.mouseReleased(x, y, b);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (uy(y) < 64) dialFrom -= (int) Math.signum(dy);
        else scroll -= (float) dy * 2;
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (!typing) return super.charTyped(c, mods);
        if (c >= ' ' && c != 127 && query.length() < 60) query += c;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (typing) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) typing = false;
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) query = hasControlDown() ? "" : query.substring(0, query.length() - 1);
            else if (isPaste(key)) query = (query + minecraft.keyboardHandler.getClipboard().replaceAll("\\p{Cntrl}", " ")).substring(0, Math.min(60, query.length() + minecraft.keyboardHandler.getClipboard().length()));
            return true;                                                     // буквы идут в поиск, а не в кнопки окна
        }
        if (key == GLFW.GLFW_KEY_F && hasControlDown()) {
            typing = true;
            return true;
        }
        if (open != null && key == GLFW.GLFW_KEY_BACKSPACE) {
            open = null;
            return true;
        }
        if (ClientSetup.RADIO.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
