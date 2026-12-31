package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Smooth;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.places.ClientPlaces;
import com.retrotech.client.places.PlaceBorder;
import com.retrotech.client.places.PlaceForm;
import com.retrotech.client.places.PlaceMap;
import com.retrotech.client.places.PlaceMarker;
import com.retrotech.client.places.PlaceRadio;
import com.retrotech.places.Place;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** «Места» в музыке компьютера: карта и список, внутри — настройка в два столбца. */
final class PlacesPane implements PlaceForm.Host {
    private static final int TOP = 31;
    private static final int[] SPANS = {128, 256, 512};
    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final OsScreen os;
    private final int x0;
    private final Runnable choose;
    private final PlaceForm form = new PlaceForm(this, 0, 3);
    private final PlaceMap map = new PlaceMap("pc"), small = new PlaceMap("pc_place");
    private final List<Hit> hits = new ArrayList<>();
    private final Smooth scroll = new Smooth();
    private int open, picking, zoom = 1, bottom;
    private boolean people, naming;
    private final StringBuilder text = new StringBuilder();

    PlacesPane(OsScreen os, int x0, Runnable choose) {
        this.os = os;
        this.x0 = x0;
        this.choose = choose;
    }

    void dispose() {
        map.dispose();
        small.dispose();
    }

    private void hit(int x, int y, int w, int h, Runnable r) { if (y + h > TOP && y < bottom) hits.add(new Hit(x, y, w, h, r)); }

    private void show(int id) {
        stop();
        open = id;
        people = false;
        scroll.reset();
    }

    /** Ушли на другую вкладку: дописать имя. */
    void leave() { stop(); }

    // ---------------------------------------------------------------- кадр
    void render(GuiGraphics g, int w, int h, int mx, int my) {
        hits.clear();
        bottom = h;
        int cw = w - x0 - 12;
        form.begin(mx, my, TOP, h);
        if (my < TOP) mx = -999;
        int s = scroll.now();
        PlaceMap.outer = new int[] {x0 - 11, TOP, w - x0 + 11, h - TOP};
        clip(g, x0 - 11, TOP, w - x0 + 11, h - TOP);
        int y = TOP + 8 - s, end = ClientPlaces.get(open) != null ? place(g, ClientPlaces.get(open), y, cw, mx, my) : people ? people(g, y, cw, mx, my) : list(g, y, cw, mx, my);
        PlaceMap.outer = null;
        unclip(g);
        int all = end - y + 10, view = h - TOP;
        scroll.step(all - view);
        if (all > view) {
            int sh = Math.max(10, view * view / all);
            pill(g, w - 5, TOP + 2 + (view - 4 - sh) * s / Math.max(1, all - view), 3, sh, Theme.dark ? 0x59FFFFFF : 0x40000000);
        }
    }

    private int list(GuiGraphics g, int y, int cw, int mx, int my) {
        textBig(g, tr("os.retrotech.places.title"), x0, y, Theme.TEXT, 2, true, 160);
        if (!ClientPlaces.known()) {
            glyphCentered(g, OsAtlas.G_PIN, x0 + cw / 2, y + 60, Theme.TEXT3);
            textCentered(g, tr("os.retrotech.places.noserver"), x0 + cw / 2, y + 72, Theme.TEXT2, false, cw);
            return y + 90;
        }
        if (ClientPlaces.can()) {
            String s = tr("os.retrotech.places.add");
            int bw = Ui.buttonWidth(s, OsAtlas.G_PLUS), bx = x0 + cw - bw;
            Ui.button(g, bx, y + 1, s, OsAtlas.G_PLUS, true, Theme.ACCENT, in(bx, y + 1, bw, 13, mx, my));
            hit(bx, y + 1, bw, 13, () -> {
                click(1);
                Place p = ClientPlaces.create(tr("os.retrotech.places.new"));
                show(p.id);
                naming = true;
                text.setLength(0);
            });
        }
        y += 22;
        int mh = Math.max(64, Math.min(110, cw * 34 / 100));
        Place over = map.draw(g, x0, y, cw, mh, null, SPANS[zoom], mx, my);
        roundCorners(g, x0, y, cw, mh, Theme.BG);
        hit(x0, y, cw, mh, () -> { if (over != null) go(over); });
        if (over != null) Ui.tooltip(g, PlaceForm.name(over), Math.max(x0 + 40, Math.min(x0 + cw - 40, mx)), my - 6);
        round(g, x0 + cw - 17, y + mh - 31, OsAtlas.G_PLUS, zoom > 0, mx, my, () -> zoom--);
        round(g, x0 + cw - 17, y + mh - 16, OsAtlas.G_MINUS, zoom < SPANS.length - 1, mx, my, () -> zoom++);
        y += mh + 8;
        if (ClientPlaces.all().isEmpty()) {
            Ui.group(g, x0, y, cw, 34);
            textCentered(g, tr(ClientPlaces.can() ? "os.retrotech.places.empty" : "os.retrotech.places.empty_guest"), x0 + cw / 2, y + 13, Theme.TEXT2, false, cw - 12);
            y += 40;
        } else {
            Ui.group(g, x0, y, cw, ClientPlaces.all().size() * 24);
            int i = 0;
            for (Place p : ClientPlaces.all()) {
                row(g, p, y, cw, mx, my);
                if (++i < ClientPlaces.all().size()) fill(g, x0 + 28, y + 23, cw - 28, 1, Theme.SEP);
                y += 24;
            }
            y += 7;
        }
        int half = ClientPlaces.boss() ? (cw - 8) / 2 : cw;
        form.column(x0, half);
        form.mine(g, y);
        if (ClientPlaces.boss()) {
            int bx = x0 + half + 8;
            Ui.group(g, bx, y, half, 25);
            boolean o = in(bx, y, half, 25, mx, my);
            if (o) rect(g, bx, y, half, 25, 3, Theme.HOVER);
            glyphCentered(g, OsAtlas.G_PEOPLE, bx + 14, y + 12, Theme.ACCENT);
            text(g, tr("os.retrotech.places.people"), bx + 26, y + 9, Theme.TEXT, false, half - 40);
            glyph(g, OsAtlas.G_CHEV_R_S, bx + half - 9, y + 10, Theme.TEXT3);
            hit(bx, y, half, 25, () -> {
                click(1);
                people = true;
                scroll.reset();
            });
        }
        return y + 30;
    }

    private void go(Place p) {
        click(1);
        show(p.id);
    }

    private void round(GuiGraphics g, int x, int y, Sprite s, boolean on, int mx, int my, Runnable r) {
        disc(g, x, y, 13, in(x, y, 13, 13, mx, my) && on ? 0xFFE8E8EC : 0xF2FFFFFF);
        glyphCentered(g, s, x + 6, y + 6, on ? 0xFF1D1D1F : 0xFFB0B0B6);
        hit(x, y, 13, 13, () -> {
            if (!on) return;
            click(1);
            r.run();
        });
    }

    private void row(GuiGraphics g, Place p, int y, int cw, int mx, int my) {
        if (in(x0, y, cw, 24, mx, my)) rect(g, x0 + 1, y, cw - 2, 23, 3, Theme.HOVER);
        PlaceForm.badge(g, p, x0 + 5, y + 3, 18, Theme.CARD);
        boolean live = PlaceForm.live(p), here = PlaceRadio.at() == p && PlaceRadio.audible(), mine = ClientPlaces.mine(p);
        int right = x0 + cw - (mine ? 30 : 8);
        String when = p.always() ? "" : p.from + ":00 – " + p.to + ":00";
        textRight(g, when, right, y + 8, Theme.TEXT3, false, 80);
        int tw = right - x0 - 34 - OsDraw.width(when, false);
        text(g, PlaceForm.name(p), x0 + 29, y + 3, Theme.TEXT, true, tw);
        if (live) PlaceForm.bars(g, x0 + 29, y + 13, Theme.ACCENT);
        text(g, PlaceForm.status(p), x0 + (live ? 38 : 29), y + 13, here ? Theme.ACCENT : Theme.TEXT2, false, tw - 10);
        hit(x0, y, cw, 24, () -> go(p));
        if (!mine) return;
        Ui.toggle(g, x0 + cw - 24, y + 7, p.on);
        hit(x0 + cw - 28, y, 28, 24, () -> {
            click(1);
            p.on = !p.on;
            ClientPlaces.touch(p);
        });
    }

    private int people(GuiGraphics g, int y, int cw, int mx, int my) {
        back(g, y, tr("os.retrotech.places.title"), mx, my);
        textBig(g, tr("os.retrotech.places.people"), x0, y + 14, Theme.TEXT, 2, true, cw);
        form.column(x0, Math.min(cw, 220));
        return form.people(g, y + 38);
    }

    private void back(GuiGraphics g, int y, String s, int mx, int my) {
        int bw = OsDraw.width(s, false) + 14;
        boolean o = in(x0 - 3, y - 2, bw, 12, mx, my);
        glyph(g, OsAtlas.G_CHEV_L, x0, y, Theme.ACCENT);
        text(g, s, x0 + 8, y, o ? Theme.mix(Theme.ACCENT, Theme.TEXT, 0.3F) : Theme.ACCENT, false, 120);
        hit(x0 - 3, y - 2, bw, 12, () -> {
            click(1);
            back();
        });
    }

    private int place(GuiGraphics g, Place p, int y, int cw, int mx, int my) {
        boolean mine = ClientPlaces.mine(p), live = PlaceForm.live(p);
        if (mine) PlaceBorder.show(p);
        back(g, y, tr("os.retrotech.places.title"), mx, my);
        y += 14;
        PlaceForm.badge(g, p, x0, y, 36, Theme.BG);
        int tx = x0 + 44, tw = cw - 44 - (mine && !p.songs.isEmpty() ? 58 : 0);
        if (naming) {
            rect(g, tx, y + 3, Math.min(tw, 170), 14, 2, Theme.dark ? 0xFF2C2C2F : 0xFFFFFFFF);
            outline(g, tx, y + 3, Math.min(tw, 170), 14, 2, Theme.ACCENT);
            String s = text.toString();
            if (s.isEmpty()) text(g, PlaceForm.name(p), tx + 4, y + 6, Theme.TEXT3, false, 160);
            while (OsDraw.width(s, false) > Math.min(tw, 170) - 10) s = s.substring(1);
            int e = text(g, s, tx + 4, y + 6, Theme.TEXT, false, 160);
            if (System.nanoTime() / 500_000_000L % 2 == 0) fill(g, tx + 4 + e + (e > 0 ? 1 : 0), y + 6, 1, 8, Theme.ACCENT);
        } else {
            textBig(g, PlaceForm.name(p), tx, y + 2, Theme.TEXT, 2, true, tw - 14);
            if (mine) {
                int e = Math.min(tw - 14, OsDraw.width(PlaceForm.name(p), true) * 2);
                glyph(g, OsAtlas.G_PEN, tx + e + 5, y + 7, in(tx, y, tw, 18, mx, my) ? Theme.TEXT : Theme.TEXT3);
                hit(tx, y, tw, 19, () -> {
                    click(1);
                    naming = true;
                    text.setLength(0);
                    text.append(p.name);
                });
            }
        }
        if (live) PlaceForm.bars(g, tx, y + 24, Theme.ACCENT);
        text(g, PlaceForm.status(p), tx + (live ? 9 : 0), y + 24, live ? Theme.ACCENT : Theme.TEXT2, false, tw - 10);
        if (mine && !p.songs.isEmpty()) {
            int bx = x0 + cw - 52, by = y + 10;
            button(g, bx, by, OsAtlas.G_PREV, live, mx, my, () -> ClientPlaces.skip(p, false));
            button(g, bx + 18, by, p.on ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, true, mx, my, () -> {
                p.on = !p.on;
                ClientPlaces.touch(p);
            });
            button(g, bx + 36, by, OsAtlas.G_NEXT, live, mx, my, () -> ClientPlaces.skip(p, true));
        }
        y += 44;
        boolean two = cw >= 240;
        int c = two ? (cw - 10) / 2 : cw, mh = two ? 74 : 60, left = y, right = y, rx = two ? x0 + c + 10 : x0;
        small.draw(g, x0, left, c, mh, p, PlaceForm.span(p), mx, my);
        roundCorners(g, x0, left, c, mh, Theme.BG);
        left += mh + 6;
        if (mine) {
            form.column(x0, c);
            left = form.where(g, left, p);
        }
        form.column(rx, c);
        right = form.music(g, two ? right : left, p, mine);
        if (mine) {
            right = form.when(g, right, p);
            right = form.delete(g, right, p);
        } else if (!p.ownerName.isEmpty()) {
            text(g, tr("os.retrotech.places.by", p.ownerName), rx + 3, right, Theme.TEXT3, false, c);
            right += 12;
        }
        return Math.max(left, right);
    }

    private void button(GuiGraphics g, int x, int y, Sprite s, boolean on, int mx, int my, Runnable r) {
        Ui.iconButton(g, s, x, y, 15, on ? Theme.TEXT : Theme.TEXT3, on && in(x, y, 15, 15, mx, my));
        if (on) hit(x, y, 15, 15, () -> {
            click(1);
            r.run();
        });
    }

    // ---------------------------------------------------------------- выбор музыки: полоска снизу
    boolean picking() { return picking != 0 && ClientPlaces.get(picking) != null; }
    void cancel() { picking = 0; }

    void picked(List<Track> list) {
        Place p = ClientPlaces.get(picking);
        picking = 0;
        if (p == null) return;
        ClientPlaces.pick(p, list);
        String c = list.isEmpty() ? null : list.get(0).cover();
        if (c != null) p.color = Library.palette(c)[0] | 0xFF000000;
    }

    void banner(GuiGraphics g, int side, int w, int h, int mx, int my) {
        Place p = ClientPlaces.get(picking);
        if (p == null) return;
        String s = tr("os.retrotech.places.banner", PlaceForm.name(p)), c = tr("os.retrotech.places.cancel");
        int cb = Ui.buttonWidth(c, null), bw = Math.min(w - side - 16, OsDraw.width(s, true) + cb + 26), x = side + (w - side - bw) / 2, y = h - 25;
        shadow(g, x, y, bw, 19, 4, 40);
        rect(g, x, y, bw, 19, 4, Theme.POPOVER | 0xFF000000);
        outline(g, x, y, bw, 19, 4, Theme.dark ? 0x26FFFFFF : 0x1A000000);
        text(g, s, x + 9, y + 6, Theme.TEXT, true, bw - cb - 20);
        Ui.button(g, x + bw - cb - 4, y + 3, c, null, false, 0, in(x + bw - cb - 4, y + 3, cb, 13, mx, my));
        cancelAt = new int[] {x + bw - cb - 4, y, cb + 4, 19, x, bw};
    }

    private int[] cancelAt;

    /** true — нажали «Отмена». */
    boolean bannerClick(int side, int w, int h, int mx, int my) {
        if (cancelAt == null || !in(cancelAt[0], cancelAt[1], cancelAt[2], cancelAt[3], mx, my)) return false;
        picking = 0;
        return true;
    }

    // ---------------------------------------------------------------- ввод
    boolean click(int mx, int my) {
        if (naming) {
            stop();
            return true;
        }
        if (form.press(mx, my) || form.tap(mx, my)) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x, h.y, h.w, h.h, mx, my)) {
                h.run.run();
                return true;
            }
        }
        return false;
    }

    boolean drag(int mx) {
        if (!form.dragging()) return false;
        form.drag(mx);
        return true;
    }

    boolean dragging() { return form.dragging(); }
    void release() { form.release(); }

    boolean scroll(double d) {
        scroll.by((float) -d * 28);
        return true;
    }

    boolean back() {
        if (naming) {
            naming = false;
            return true;
        }
        if (open == 0 && !people) return false;
        show(0);
        return true;
    }

    boolean key(int key) {
        if (!naming) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) text.setLength(text.length() - 1);
        else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) stop();
        return true;
    }

    boolean typed(char c) {
        if (!naming) return false;
        if (c >= ' ' && c != 127 && text.length() < Place.MAX_NAME) text.append(c);
        return true;
    }

    private void stop() {
        if (!naming) return;
        naming = false;
        Place p = ClientPlaces.get(open);
        String s = text.toString().strip();
        if (p == null || s.isEmpty() || s.equals(p.name)) return;
        p.name = s;
        ClientPlaces.touch(p);
    }

    // ---------------------------------------------------------------- PlaceForm.Host
    @Override public void click(float pitch) { os.click(); }

    @Override
    public void pick(Place p) {
        picking = p.id;
        choose.run();
    }

    @Override
    public void mark(Place p) {
        PlaceMarker.start(p, null);
        Minecraft.getInstance().setScreen(null);
    }

    @Override public void gone() { show(0); }
}
