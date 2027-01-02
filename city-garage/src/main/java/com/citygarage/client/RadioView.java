package com.citygarage.client;

import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import com.citygarage.radio.Air;
import com.citygarage.radio.Clips;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Наклон к магнитоле. Окна нет: камера подъезжает к приборке, мышь нажимает настоящие кнопки и строки на её экране, ехать при этом можно дальше.
 * Кнопки: песни, альбомы, исполнители, папки, лупа, дальше; левая ручка — громкость, правая — станции.
 */
public final class RadioView extends Screen {
    private static final int X = Panel.SX, Y = Panel.SY, W = Panel.SW, TOP = 28, ROW = 14, ROWS = 6, BUTTONS = 6;
    private static int tab, sort;
    /** Раздел выбрал сам игрок: больше не переключаем за него. */
    private static boolean chosen;

    private record Row(String station, int count, int secs, Songs.Track track, int open) {}
    private record Hit(int x, int y, int w, int h, Runnable act) {}

    private final CarEntity car;
    private final List<Hit> hits = new ArrayList<>();
    private List<Row> rows = List.of();
    private float scroll;
    private boolean typing;
    private String query = "", open, built = "", toast = "", list = "";
    private long toastAt = -100_000;

    RadioView(CarEntity car) {
        super(Component.translatable("key.city_garage.radio"));
        this.car = car;
        Songs.look();
        Net.RadioState s = Dash.state(car);
        if (s != null && s.on() && Air.is(s.station())) tab = 3;                // слушаем волну — список волн сразу перед глазами
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}
    @Override public void render(GuiGraphics g, int x, int y, float pt) {}

    @Override
    public void tick() {
        if (minecraft.player == null || minecraft.player.getVehicle() != car) onClose();
        else if (!chosen && !Songs.scanning && Songs.all.isEmpty()) tab = 3;    // своих песен нет — показываем волны
    }

    // ---------------------------------------------------------------- езда не прерывается
    /** Нажата ли кнопка езды: пока открыта магнитола, игра сама их не читает. */
    static boolean held(KeyMapping k) {
        Minecraft mc = Minecraft.getInstance();
        return mc.screen instanceof RadioView r && !r.typing && k.getKey().getType() == InputConstants.Type.KEYSYM && k.getKey().getValue() > 0 && InputConstants.isKeyDown(mc.getWindow().getWindow(), k.getKey().getValue());
    }

    // ---------------------------------------------------------------- список
    private static String plain(String s) { return s.toLowerCase(Locale.ROOT).replace('\u0451', '\u0435'); }

    private static final Comparator<String> NAMES = Comparator.comparing((String s) -> s.isEmpty()).thenComparing(RadioView::plain);

    private static Comparator<Songs.Track> order() {
        Comparator<Songs.Track> title = Comparator.comparing(Songs.Track::title, NAMES), artist = Comparator.comparing(Songs.Track::artist, NAMES), album = Comparator.comparing(Songs.Track::album, NAMES);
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
        String what = tab + "|" + sort + "|" + open + "|" + query, key = what + "|" + Songs.version;
        if (key.equals(built)) return;
        built = key;
        String[] words = plain(query.strip()).split("\\s+");
        boolean find = !query.isBlank();
        List<Row> out = new ArrayList<>();
        if (tab == 0 || open != null || find) {                              // поиск всегда показывает сами песни
            List<Songs.Track> l = new ArrayList<>(open != null ? Songs.of(open) : Songs.all);
            if (find) l.removeIf(t -> !fits(t, words));
            if (open == null || !open.startsWith(Songs.ALBUM)) l.sort(order());
            for (Songs.Track t : l) out.add(new Row(null, 0, 0, t, 0));
        } else {
            Map<String, int[]> m = new LinkedHashMap<>();
            Map<String, Songs.Track> first = new LinkedHashMap<>();
            for (Songs.Track t : Songs.all) {
                String k = tab == 1 ? Songs.ALBUM + t.album() : tab == 2 ? Songs.ARTIST + t.artist() : t.station().isEmpty() ? Songs.ROOT : t.station();
                int[] c = m.computeIfAbsent(k, q -> new int[2]);
                first.putIfAbsent(k, t);
                c[0]++;
                c[1] += t.ms() / 1000;
            }
            m.forEach((k, c) -> out.add(new Row(k, c[0], c[1], first.get(k), 0)));
            out.sort(Comparator.comparing((Row r) -> r.station.equals(Songs.ALBUM) || r.station.equals(Songs.ARTIST) || r.station.equals(Songs.ROOT)).thenComparing(r -> plain(Songs.label(r.station))));
            if (tab == 3) {
                for (int i = 0; i < Air.STATIONS.size(); i++) out.add(i, new Row(Air.STATIONS.get(i), 0, 0, null, 0));
                out.add(new Row(null, 0, 0, null, 1));
                out.add(new Row(null, 0, 0, null, 2));
            }
        }
        rows = out;
        if (!what.equals(list)) scroll = 0;
        list = what;
    }

    // ---------------------------------------------------------------- рисунок
    private boolean over(int x, int y, int w, int h) { return Dash.cx >= x && Dash.cx < x + w && Dash.cy >= y && Dash.cy < y + h; }
    private void hit(int x, int y, int w, int h, Runnable act) { hits.add(new Hit(x, y, w, h, act)); }
    private static int buttonX(int i) { return Math.round(Dash.canvasX(30.4F + i * 1.64F)); }
    private boolean knob(boolean left) { return Math.hypot(Dash.cx - Dash.canvasX(left ? 28.6F : 42F), Dash.cy - Dash.canvasY(2.7F)) < 29; }

    void paint(GuiGraphics g, Deck d, Net.RadioState s) {
        Dash.mouse(minecraft.mouseHandler.xpos() * width / Math.max(1, minecraft.getWindow().getScreenWidth()), minecraft.mouseHandler.ypos() * height / Math.max(1, minecraft.getWindow().getScreenHeight()), width, height);
        hits.clear();
        build();
        boolean on = s != null && s.on();
        int hover = buttons(g);
        if (typing || !query.isEmpty()) search(g);
        else now(g, d, s, on, hover);
        int n = ROWS, top = Y + TOP;
        if (open != null) {
            group(g, top, on);
            top += ROW;
            n--;
        }
        if (rows.isEmpty()) nothing(g, top, n);
        else rows(g, s, on, top, n);
        if (Util.getMillis() - Dash.volumeAt < 1300 || Dash.station != null) Dash.popup(g, s);
    }

    /** Кнопки под экраном: подсветка открытого раздела и той, что под мышкой. */
    private int buttons(GuiGraphics g) {
        Dash.lit = 0;
        int hover = -1, by = Math.round(Dash.canvasY(3.5F)), h = 32;
        for (int i = 0; i < BUTTONS; i++) {
            int k = i, x = buttonX(i);
            if (over(x, by, 30, h)) hover = i;
            boolean lit = i == 4 ? typing : i == tab && query.isEmpty();
            if (hover == i || lit) {
                Dash.lit |= 1 << i;
                g.fill(Dash.barX(i) - 3, Dash.BAR - 3, Dash.barX(i) + 23, Dash.BAR + 6, hover == i ? 0xFFFFE9C4 : 0xFFFFB648);
            }
            hit(x, by, 30, h, () -> button(k));
        }
        return hover;
    }

    private void button(int i) {
        ClientSetup.tap(1 + i * 0.05F);
        Dash.touch(car, i + 2);
        if (i == 5) {
            Dash.next(car, false);
            return;
        }
        ClientSetup.send(car, Net.TOUCH, i + 2, "");
        if (i == 4) {
            typing = !typing;
            if (!typing) query = "";
            return;
        }
        if (i == 0 && tab == 0 && open == null && query.isEmpty()) sort = (sort + 1) % 4;      // ещё раз «Песни» — другой порядок
        tab = i;
        chosen = true;
        open = null;
        query = "";
        typing = false;
    }

    private String caption() { return tab == 0 && open == null ? Ui.tr("gui.city_garage.sort" + sort) : Ui.tr("gui.city_garage.tab" + tab); }

    private void now(GuiGraphics g, Deck d, Net.RadioState s, boolean on, int hover) {
        boolean news = Util.getMillis() - toastAt < 2600;
        String side = hover >= 0 ? Ui.tr(hover == 4 ? "gui.city_garage.search" : hover == 5 ? "key.city_garage.next" : hover == 0 && tab == 0 && open == null ? "gui.city_garage.reorder" : "gui.city_garage.tab" + hover)
                : knob(true) ? Ui.tr(on ? "gui.city_garage.knob_on" : "gui.city_garage.knob_off") : knob(false) ? Ui.tr("gui.city_garage.knob_right") : caption();
        int rw = 92, rx = X + W - 4 - rw, tw = W - 34 - rw;
        Ui.squeeze(g, side, X + W - 4, Y + 3, hover >= 0 || knob(true) || knob(false) ? Dash.WHITE : Dash.DIM, 2, rw);
        if (tab == 0 && open == null) hit(rx, Y, rw + 4, 13, () -> { ClientSetup.tap(1.1F); sort = (sort + 1) % 4; });
        g.fill(X, Y + 25, X + W, Y + 26, Dash.LINE);
        if (news) {
            Ui.wrap(g, toast, X + 6, Y + 4, W - 16 - rw, Dash.WHITE, 0, 2);
            return;
        }
        if (!on) {
            Ui.squeeze(g, Ui.tr("gui.city_garage.off"), X + 6, Y + 3, Dash.INK, 0, W - 16 - rw);
            Ui.squeeze(g, Ui.tr("gui.city_garage.turn_on"), X + 6, Y + 14, Dash.DIM, 0, W - 12);
            return;
        }
        Net.Item n = s.now();
        if (n.kind() == 0) {
            Ui.squeeze(g, Ui.tr("gui.city_garage.tuning"), X + 6, Y + 8, Dash.DIM, 0, W - 16 - rw);
            return;
        }
        Covers.draw(g, n, X + 2, Y + 2, 21);
        Dash.slide(g, Dash.title(n), X + 28, Y + 3, tw, 1, Dash.WHITE);
        Clips.Clip k = n.kind() == 1 ? Clips.ALL.get(n.key()) : null;
        float f = Math.min(1, d.at() / (float) Math.max(1, n.ms()));
        String time = Dash.clock(Math.min(d.at(), n.ms())) + " / " + Dash.clock(n.ms());
        g.drawString(font, time, X + W - 4 - font.width(time), Y + 14, Dash.DIM, false);
        int sw = W - 28 - 12 - font.width(time);
        if (k != null && !Dash.melody(n)) {
            var l = font.split(Component.literal(Ui.tr("radio.city_garage." + k.id() + ".text")), sw);
            g.drawString(font, l.get(Math.min(l.size() - 1, (int) (f * l.size()))), X + 28, Y + 14, Dash.INK, false);
        } else Dash.slide(g, Dash.by(d, s), X + 28, Y + 14, sw, 1, Dash.INK);
        g.fill(X, Y + 25, X + Math.round(W * f), Y + 26, Dash.INK);
    }

    private void search(GuiGraphics g) {
        g.fill(X, Y + 25, X + W, Y + 26, typing ? Dash.INK : Dash.LINE);
        Ui.icon(g, Ui.LENS, X + 6, Y + 8, typing ? Dash.INK : Dash.DIM);
        int w = W - 122;
        String q = query;
        while (font.width(q) > w) q = q.substring(q.offsetByCodePoints(0, 1));
        if (query.isEmpty()) Ui.squeeze(g, Ui.tr("gui.city_garage.type"), X + 20, Y + 9, Dash.DIM, 0, w);
        else g.drawString(font, q, X + 20, Y + 9, Dash.WHITE, false);
        if (typing && Util.getMillis() / 500 % 2 == 0) g.fill(X + 20 + font.width(q), Y + 7, X + 21 + font.width(q), Y + 18, Dash.WHITE);
        hit(X, Y, W - 24, 25, () -> typing = true);
        if (!query.isEmpty()) Ui.squeeze(g, Ui.tr("gui.city_garage.found", rows.size()), X + W - 24, Y + 9, Dash.DIM, 2, 74);
        boolean hv = over(X + W - 20, Y, 20, 25);
        Ui.icon(g, Ui.CROSS, X + W - 13, Y + 9, hv ? Dash.WHITE : Dash.DIM);
        hit(X + W - 20, Y, 20, 25, () -> { ClientSetup.tap(0.9F); query = ""; typing = false; });
    }

    /** Открытый альбом, исполнитель или папка: назад и «играть всё». */
    private void group(GuiGraphics g, int y, boolean on) {
        String play = Ui.tr("gui.city_garage.play_all"), group = open;
        int pw = font.width(play) + 20, px = X + W - pw - 6;
        boolean back = over(X, y, px - X - 4, ROW), all = over(px, y, pw, ROW);
        Ui.icon(g, Ui.BACK, X + 4, y + 3, back ? Dash.WHITE : Dash.INK);
        Ui.squeeze(g, Songs.label(group), X + 17, y + 3, back ? Dash.WHITE : Dash.INK, 0, px - X - 24);
        hit(X, y, px - X - 4, ROW, () -> { ClientSetup.tap(0.9F); open = null; });
        g.fill(px, y + 1, px + pw, y + ROW - 1, all ? 0xFFFFD48A : 0xFFFFB648);
        Ui.icon(g, Ui.PLAY, px + 5, y + 3, 0xFF2A1A08);
        g.drawString(font, play, px + 15, y + 3, 0xFF2A1A08, false);
        hit(px, y, pw, ROW, () -> {
            ClientSetup.tap(1.1F);
            Dash.touch(car, 8);
            ClientSetup.send(car, Net.STATION, 0, group);
            if (!on) ClientSetup.send(car, Net.POWER, 1, "");
        });
    }

    private void nothing(GuiGraphics g, int top, int n) {
        boolean none = Songs.all.isEmpty();
        int cx = X + W / 2;
        if (Songs.scanning && none) {
            Ui.squeeze(g, Ui.tr("gui.city_garage.scan"), cx, top + 30, Dash.DIM, 1, W - 10);
            return;
        }
        Ui.squeeze(g, Ui.tr(none ? "gui.city_garage.empty" : "gui.city_garage.nothing"), cx, top + 8, Dash.WHITE, 1, W - 10);
        Ui.wrap(g, Ui.tr(none ? "gui.city_garage.empty2" : "gui.city_garage.nothing2"), cx, top + 21, W - 24, Dash.DIM, 1, 3);
        if (!none) return;
        String s = Ui.tr("gui.city_garage.my_music");
        int w = Math.min(W - 20, font.width(s) + 16), y = top + ROW * n - 20;
        g.fill(cx - w / 2, y, cx + w / 2, y + 15, over(cx - w / 2, y, w, 15) ? 0xFFFFD48A : 0xFFFFB648);
        Ui.squeeze(g, s, cx, y + 4, 0xFF2A1A08, 1, w - 6);
        hit(cx - w / 2, y, w, 15, () -> { ClientSetup.tap(1); Songs.open(); });
    }

    private void rows(GuiGraphics g, Net.RadioState s, boolean on, int top, int n) {
        int max = Math.max(0, rows.size() - n), from;
        scroll = Math.max(0, Math.min(max, scroll));
        from = Math.round(scroll);
        int rw = W - (max > 0 ? 7 : 0);
        for (int i = 0; i < n && from + i < rows.size(); i++) {
            Row r = rows.get(from + i);
            Songs.Track t = r.track;
            int y = top + i * ROW;
            boolean hv = over(X, y, rw, ROW), song = r.station == null && t != null, cur = on && (song ? s.now().key().equals(t.key()) : r.station != null && s.station().equals(r.station));
            if (hv || cur) g.fill(X, y, X + rw, y + ROW - 1, hv ? 0xFF4C3218 : Dash.SEL);
            int ink = cur ? 0xFFFFB648 : hv ? Dash.WHITE : 0xFFF2DCBC;
            if (r.open > 0) {
                Ui.icon(g, Ui.FOLDER, X + 5, y + 3, Dash.DIM);
                Ui.squeeze(g, Ui.tr(r.open == 1 ? "gui.city_garage.my_music" : "gui.city_garage.my_ads"), X + 19, y + 3, hv ? Dash.WHITE : Dash.INK, 0, rw - 24);
                hit(X, y, rw, ROW, () -> { ClientSetup.tap(1); if (r.open == 1) Songs.open(); else Ads.open(); });
                continue;
            }
            if (t == null) {                                                 // волна самого мода: сразу включаем
                Covers.wave(g, r.station, X + 2, y + 1, 11);
                String kind = Ui.tr("radio.city_garage.genre." + r.station.substring(Air.FM.length()));
                int w = Math.min(font.width(kind), rw / 2);
                Ui.squeeze(g, kind, X + rw - 4, y + 3, Dash.DIM, 2, rw / 2);
                Ui.squeeze(g, Songs.label(r.station), X + 18, y + 3, ink, 0, rw - w - 30);
                hit(X, y, rw, ROW, () -> tune(r.station, on));
                continue;
            }
            Covers.draw(g, Covers.of(t.key()), t.album().isEmpty() ? t.title() : t.album(), false, X + 2, y + 1, 11);
            String right = song ? Dash.clock(t.ms()) : Ui.tr("gui.city_garage.count", r.count);
            int w = font.width(right), room = rw - w - 27;
            g.drawString(font, right, X + rw - w - 4, y + 3, Dash.DIM, false);
            String title = song ? t.title() : Songs.label(r.station), sub = song ? t.artist() : "";
            if (hv && font.width(title) > room) {                            // под мышкой длинное название проезжает целиком
                Dash.slide(g, title, X + 18, y + 3, room, 1, ink);
            } else {
                int tw = sub.isEmpty() ? room : Math.max(room * 6 / 10, room - 10 - font.width(sub));
                title = Ui.fit(title, tw);
                g.drawString(font, title, X + 18, y + 3, ink, false);
                int used = font.width(title) + 8;
                if (!sub.isEmpty() && room - used > 18) Ui.txt(g, sub, X + 18 + used, y + 3, Dash.DIM, 0, room - used);
            }
            hit(X, y, rw, ROW, song ? () -> play(t, s) : () -> { ClientSetup.tap(1.1F); open = r.station; });
        }
        if (max > 0) {
            int h = n * ROW, bh = Math.max(10, Math.round(h * n / (float) rows.size())), by = top + Math.round((h - bh) * scroll / max);
            g.fill(X + W - 4, top, X + W - 2, top + h - 1, Dash.LINE);
            g.fill(X + W - 5, by, X + W - 1, by + bh - 1, Dash.DIM);
        }
    }

    private void tune(String station, boolean on) {
        ClientSetup.tap(1.1F);
        ClientSetup.tune();
        Dash.touch(car, 1);
        Dash.station = null;
        ClientSetup.send(car, Net.STATION, 0, station);
        if (!on) ClientSetup.send(car, Net.POWER, 1, "");
    }

    /** Песня из альбома или папки: дальше играет эта же подборка. */
    private void play(Songs.Track t, Net.RadioState s) {
        if (minecraft.player.connection.getOnlinePlayers().size() > 1 && t.size() > Net.MAX_SONG) say(Ui.tr("gui.city_garage.big"));
        ClientSetup.tap(1.15F);
        Dash.touch(car, 8);
        ClientSetup.send(car, Net.TOUCH, 8, "");
        String want = open != null ? open : "";
        if (s == null || !s.station().equals(want)) ClientSetup.send(car, Net.STATION, 1, want);
        Songs.played(t);
        PacketDistributor.sendToServer(new Net.Song(car.getId(), t.item(), false, true));
    }

    private void say(String s) {
        toast = s;
        toastAt = Util.getMillis();
    }

    // ---------------------------------------------------------------- мышь и клавиши
    /** Нажатие в точку лица магнитолы. */
    boolean press(float x, float y) {
        Dash.cx = x;
        Dash.cy = y;
        if (knob(true)) {
            Dash.power(car);
            return true;
        }
        if (knob(false)) {
            Dash.turnStation(car, 1);
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit t = hits.get(i);
            if (x < t.x || x >= t.x + t.w || y < t.y || y >= t.y + t.h) continue;
            t.act.run();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseClicked(double x, double y, int b) {
        Dash.mouse(x, y, width, height);
        if (b != 0) {                                                        // правой кнопкой — назад
            if (open != null) open = null;
            else onClose();
            return true;
        }
        return press(Dash.cx, Dash.cy);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        Dash.mouse(x, y, width, height);
        int d = (int) Math.signum(dy);
        if (knob(true)) Dash.turnVolume(car, d * 5);
        else if (knob(false)) Dash.turnStation(car, d);
        else scroll -= (float) dy * 2;
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (typing && c >= ' ' && c != 127 && query.length() < 60) query += c;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (typing) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                typing = false;
                query = "";
            } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) typing = false;
            else if (key == GLFW.GLFW_KEY_BACKSPACE && !query.isEmpty()) query = hasControlDown() ? "" : query.substring(0, query.offsetByCodePoints(query.length(), -1));
            else if (isPaste(key)) {
                String s = query + minecraft.keyboardHandler.getClipboard().replaceAll("\\p{Cntrl}", " ");
                query = s.length() > 60 ? s.substring(0, 60) : s;
            }
            return true;                                                     // буквы идут в поиск, а не в кнопки машины
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && !query.isEmpty()) query = "";
        else if (key == GLFW.GLFW_KEY_ESCAPE || ClientSetup.RADIO.matches(key, scan)) onClose();
        else if (key == GLFW.GLFW_KEY_BACKSPACE && open != null) open = null;
        else if (key == GLFW.GLFW_KEY_F && hasControlDown()) typing = true;
        else ClientSetup.pressed(car, key, scan);
        return true;
    }
}
