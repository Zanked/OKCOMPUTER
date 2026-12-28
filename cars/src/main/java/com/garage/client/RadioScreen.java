package com.garage.client;

import com.garage.entity.CarEntity;
import com.garage.net.Net;
import com.garage.radio.Clips;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Окно радио: тёплая шкала со станциями, что играет сейчас, громкость, вставки и список песен из папки. */
public final class RadioScreen extends UiScreen {
    static final int AMBER = 0xFFFFC24B;
    private static final int W = 340, H = 244, LIST_X = 172, LIST_Y = 134, ROW = 13, ROWS = 6;
    private static final String[] NOTE = {"..####..", "..#..#..", "..#..#..", "..#..#..", "###.###.", "###.###."};

    private final CarEntity car;
    private float scroll, needle = -1;
    private int volume = -1, dialFrom, sent = -1;
    private boolean dragging;
    private long sentAt;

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
        list(g, s, on);
    }

    // ---------------------------------------------------------------- шкала
    private void dial(GuiGraphics g, Net.RadioState s, boolean on) {
        int x = 10, y = 28, w = W - 20, h = 42;
        Ui.rr(g, x, y, w, h, 5, 0xFF26242E);
        int gx = x + 4, gy = y + 4, gw = w - 8, gh = h - 8;
        if (on) g.fillGradient(gx, gy, gx + gw, gy + gh, 0xFFFFDB85, 0xFFF3A93A);
        else g.fillGradient(gx, gy, gx + gw, gy + gh, 0xFF5A4A34, 0xFF46392A);
        g.fill(gx, gy, gx + gw, gy + 1, 0x33000000);
        int ink = on ? 0xFF4A2D10 : 0xFFA08C6C, dim = on ? 0xFFA0702A : 0xFF7C6A4E;
        List<String> st = Songs.stations;
        int n = Math.min(st.size(), 5), cell = gw / Math.max(1, n), cur = Math.max(0, st.indexOf(s == null ? "" : s.station()));
        dialFrom = Math.max(0, Math.min(dialFrom, st.size() - n));
        for (int i = 0; i <= gw / 6; i++) {
            int tx = gx + 2 + i * 6;
            if (tx < gx + gw - 1) g.fill(tx, gy + 3, tx + 1, gy + (i % 5 == 0 ? 10 : 7), dim);
        }
        for (int i = 0; i < n; i++) {
            int k = i + dialFrom, cx = gx + i * cell;
            String name = st.get(k).isEmpty() ? Ui.tr("gui.garage.all") : st.get(k);
            boolean hv = over(cx, gy, cell, gh);
            if (hv) g.fill(cx, gy + 12, cx + cell, gy + gh, 0x22FFFFFF);
            Ui.squeeze(g, name, cx + cell / 2, gy + 14, k == cur ? ink : dim, 1, cell - 8);
            Ui.squeeze(g, k == 0 ? Ui.tr("gui.garage.freq", "88.0") : Ui.tr("gui.garage.freq", String.format(Locale.ROOT, "%.1f", 88 + k * 3.7 % 20)), cx + cell / 2, gy + 24, dim, 1, cell - 8);
            hit(cx, gy, cell, gh, () -> {
                tap(1.1F);
                send(Net.STATION, 0, st.get(k));
                if (!on) send(Net.POWER, 1, "");
            });
        }
        if (cur >= dialFrom && cur < dialFrom + n) {
            float to = gx + (cur - dialFrom + 0.5F) * cell;
            needle = needle < 0 ? to : needle + (to - needle) * 0.18F;
            g.pose().pushPose();
            g.pose().translate(needle, 0, 0);
            g.fill(-1, gy, 1, gy + 12, on ? 0xFFD8341C : 0xFF7A3526);
            g.pose().popPose();
        }
        if (dialFrom > 0) arrow(g, gx + 2, gy + 11, -1, ink);
        if (dialFrom + n < st.size()) arrow(g, gx + gw - 8, gy + 11, 1, ink);
    }

    private void arrow(GuiGraphics g, int x, int y, int dir, int c) {
        for (int i = 0; i < 4; i++) g.fill(dir > 0 ? x + i : x + 5 - i, y + i, dir > 0 ? x + i + 1 : x + 6 - i, y + 8 - i, c);
        hit(x - 3, y - 6, 12, 20, () -> { tap(1); dialFrom += dir; });
    }

    // ---------------------------------------------------------------- что играет
    private void now(GuiGraphics g, Deck d, Net.RadioState s, boolean on) {
        int x = 10, y = 75, w = W - 20;
        Ui.rr(g, x, y, w, 42, 6, Ui.KEY);
        if (!on) {
            Ui.txt(g, Ui.tr("gui.garage.off"), x + w / 2, y + 17, Ui.SUB, 1, w - 20);
            return;
        }
        Net.Item n = s.now();
        boolean song = n.kind() == 2;
        Ui.rr(g, x + 6, y + 6, 30, 30, 5, song ? AMBER : Ui.DARK);
        g.pose().pushPose();
        g.pose().translate(x + 13, y + 14, 0);
        g.pose().scale(2, 2, 1);
        note(g, 0, 0, song ? Ui.DARK : AMBER);
        g.pose().popPose();
        if (n.kind() == 0) {
            Ui.txt(g, Ui.tr("gui.garage.tuning"), x + 44, y + 17, Ui.SUB, 0, w - 56);
            return;
        }
        Clips.Clip c = n.kind() == 1 ? Clips.ALL.get(n.key()) : null;
        int tw = w - 54;
        if (c != null && !c.text().isEmpty()) {                              // слова вставки: читать удобнее, чем разбирать на слух
            Ui.head(g, n.title(), x + 44, y + 4, Ui.INK, 0, tw);
            words(g, c.text(), x + 44, y + 14, tw, d.at() / (float) n.ms());
        } else {
            Ui.head(g, n.title(), x + 44, y + 6, Ui.INK, 0, tw);
            String by = n.artist().isEmpty() ? Ui.tr("gui.garage.song") : n.artist();
            if (song && !s.dj().isEmpty()) by += "  ·  " + Ui.tr("gui.garage.from", s.dj());
            Ui.txt(g, d.loading() && Songs.get(n.key()) == null ? Ui.tr("gui.garage.loading") : by, x + 44, y + 17, Ui.SUB, 0, tw);
            float f = Math.min(1, d.at() / (float) Math.max(1, n.ms()));
            String t = clock(Math.min(d.at(), n.ms())) + " / " + clock(n.ms());
            int bw = tw - font.width(t) - 8;
            g.fill(x + 44, y + 32, x + 44 + bw, y + 35, Ui.LINE);
            g.fill(x + 44, y + 32, x + 44 + Math.round(bw * f), y + 35, tint);
            g.drawString(font, t, x + 44 + bw + 8, y + 30, Ui.SUB, false);
        }
    }

    /** Две строки текста, которые листаются вслед за голосом. */
    private void words(GuiGraphics g, String s, int x, int y, int w, float f) {
        List<net.minecraft.util.FormattedCharSequence> l = font.split(net.minecraft.network.chat.FormattedText.of(s), w);
        int first = l.size() <= 2 ? 0 : Math.max(0, Math.min(l.size() - 2, (int) (f * l.size() - 0.4F)));
        for (int i = 0; i < 2 && first + i < l.size(); i++) g.drawString(font, l.get(first + i), x, y + 2 + i * 11, Ui.SUB, false);
    }

    private static String clock(int ms) { return ms / 60000 + ":" + String.format(Locale.ROOT, "%02d", ms / 1000 % 60); }

    // ---------------------------------------------------------------- кнопки
    private void controls(GuiGraphics g, Net.RadioState s, boolean on) {
        int x = 10, y = 123, w = 152;
        button(g, x, y, 74, 20, Ui.tr(on ? "gui.garage.turn_off" : "gui.garage.turn_on"), true, !on, () -> send(Net.POWER, on ? 0 : 1, ""));
        button(g, x + 78, y, 74, 20, Ui.tr("gui.garage.next"), on, on, () -> { tap(1.2F); send(Net.NEXT, 0, ""); });
        Ui.txt(g, Ui.tr("gui.garage.volume"), x, y + 28, Ui.INK, 0, 100);
        Ui.txt(g, Math.max(0, volume) + "%", x + w, y + 28, Ui.SUB, 2, 50);
        int by = y + 40, kx = x + Math.round((w - 8) * Math.max(0, volume) / 100F);
        Ui.rr(g, x, by + 2, w, 5, 2, Ui.LINE);
        Ui.rr(g, x, by + 2, Math.max(4, kx - x + 4), 5, 2, tint);
        Ui.rr(g, kx, by - 1, 8, 11, 3, dragging || over(x, by - 3, w, 15) ? Ui.shade(Ui.DARK, 0.1F) : Ui.DARK);
        Ui.txt(g, Ui.tr("gui.garage.talk"), x, y + 58, Ui.INK, 0, w);
        int cw = w / 3, talk = s == null ? 1 : s.talk();
        Ui.rr(g, x, y + 69, w, 18, 5, Ui.KEY);
        for (int i = 0; i < 3; i++) {
            int k = i, cx = x + i * cw + (i == 2 ? w - cw * 3 : 0);
            if (i == talk) Ui.rr(g, cx + 1, y + 70, cw - 2, 16, 4, Ui.DARK);
            else if (over(cx, y + 69, cw, 18)) Ui.rr(g, cx + 1, y + 70, cw - 2, 16, 4, Ui.KEY_HV);
            Ui.squeeze(g, Ui.tr("gui.garage.talk" + i), cx + cw / 2, y + 74, i == talk ? Ui.WHITE : Ui.INK, 1, cw - 6);
            hit(cx, y + 69, cw, 18, () -> { tap(1 + k * 0.1F); send(Net.TALK, k, ""); });
        }
        Ui.squeeze(g, Ui.tr("gui.garage.everyone"), x + w / 2, y + 93, 0xFFA1A1A6, 1, w);
    }

    // ---------------------------------------------------------------- песни
    private void list(GuiGraphics g, Net.RadioState s, boolean on) {
        int x = LIST_X, w = W - 10 - x, y = 123;
        List<Songs.Track> l = Songs.of(s == null || !Songs.stations.contains(s.station()) ? "" : s.station());
        Ui.head(g, Songs.scanning ? Ui.tr("gui.garage.scan") : Ui.tr("gui.garage.songs", l.size()), x + 2, y, Ui.INK, 0, w - 4);
        int h = ROW * ROWS;
        Ui.rr(g, x, LIST_Y, w, h + 2, 5, Ui.KEY);
        if (l.isEmpty()) {
            if (!Songs.scanning) {
                Ui.head(g, Ui.tr("gui.garage.empty"), x + w / 2, LIST_Y + 12, Ui.INK, 1, w - 10);
                Ui.wrap(g, Ui.tr("gui.garage.empty2"), x + w / 2, LIST_Y + 26, w - 14, Ui.SUB, 1, 6);
            }
        } else {
            float max = Math.max(0, l.size() - ROWS);
            scroll = Math.max(0, Math.min(max, scroll));
            int from = Math.round(scroll);
            for (int i = 0; i < ROWS && from + i < l.size(); i++) {
                Songs.Track t = l.get(from + i);
                int ry = LIST_Y + 1 + i * ROW, rw = w - (max > 0 ? 7 : 2);
                boolean cur = on && s.now().key().equals(t.key()), hv = over(x, ry, rw, ROW);
                if (cur || hv) Ui.rr(g, x + 1, ry, rw - 1, ROW, 3, cur ? AMBER : Ui.KEY_HV);
                String time = clock(t.ms());
                int tw = font.width(time);
                Ui.txt(g, t.artist().isEmpty() ? t.title() : t.title() + " - " + t.artist(), x + 5, ry + 3, Ui.INK, 0, rw - tw - 14);
                g.drawString(font, time, x + rw - tw - 3, ry + 3, cur ? 0xFF7A4E10 : 0xFFA1A1A6, false);
                hit(x, ry, rw, ROW, () -> {
                    if (minecraft.player.connection.getOnlinePlayers().size() > 1 && t.size() > Net.MAX_SONG) say(Ui.tr("gui.garage.big"), false);
                    tap(1.15F);
                    Songs.played(t);
                    PacketDistributor.sendToServer(new Net.Song(car.getId(), t.item(), true));
                });
            }
            if (max > 0) {
                int bh = Math.max(10, Math.round(h * ROWS / (float) l.size())), by = LIST_Y + 1 + Math.round((h - bh) * scroll / max);
                Ui.rr(g, x + w - 5, by, 3, bh, 1, 0xFFC7C7CC);
            }
        }
        int b = LIST_Y + h + 5;
        button(g, x, b, 98, 16, Ui.tr("gui.garage.folder"), true, false, () -> { tap(1); Songs.open(); });
        button(g, x + 102, b, w - 102, 16, Ui.tr("gui.garage.refresh"), true, false, () -> { tap(1); if (!Songs.scanning) Songs.rescan(() -> say(Ui.tr("gui.garage.songs", Songs.all.size()), true)); });
    }

    // ---------------------------------------------------------------- мышь и клавиши
    private int ux(double x) { return (int) Math.floor((x - ox) / k); }
    private int uy(double y) { return (int) Math.floor((y - oy) / k); }

    private void volumeAt(double x, boolean end) {
        int v = Math.max(0, Math.min(100, Math.round((ux(x) - 14) / 144F * 100)));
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
        if (ux(x) >= 8 && ux(x) < 164 && uy(y) >= 159 && uy(y) < 175) {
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
        if (uy(y) < 72) dialFrom -= (int) Math.signum(dy);
        else scroll -= (float) dy * 2;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (ClientSetup.RADIO.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
