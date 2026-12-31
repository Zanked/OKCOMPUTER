package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library.Track;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.places.ClientPlaces;
import com.retrotech.client.places.PlaceBorder;
import com.retrotech.client.places.PlaceForm;
import com.retrotech.client.places.PlaceMap;
import com.retrotech.client.places.PlaceMarker;
import com.retrotech.client.places.PlaceRadio;
import com.retrotech.places.Place;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Вкладка «Места» в музыке телефона: карта, список и настройка места, в котором стоишь. */
final class PhonePlaces implements PlaceForm.Host {
    private static final int W = PhoneView.W, RED = 0xFFFA2D48;
    /** Ширина списка: все места видны на карте сразу. */
    private static final int[] SPANS = {96, 192, 384};

    private final PhoneMusic m;
    final PlaceForm form = new PlaceForm(this, RED, 6);
    private static final PlaceMap MAP = new PlaceMap("phone"), SMALL = new PlaceMap("phone_place");
    private int zoom = 1;
    /** Имя правится прямо в заголовке. */
    private boolean naming;
    private final StringBuilder text = new StringBuilder();

    PhonePlaces(PhoneMusic m) { this.m = m; }

    // ---------------------------------------------------------------- список
    int list(GuiGraphics g, int y0, float scroll, int mx, int my, int bottom) {
        form.begin(mx, my, y0, bottom);
        form.column(6, W - 12);
        int y = y0 - Math.round(scroll), start = y;
        y += m.bigTitle(g, tr("os.retrotech.places.title"), y);
        if (!ClientPlaces.known()) {
            glyphCentered(g, OsAtlas.G_PIN, W / 2, y + 16, Theme.TEXT3);
            y = lines(g, tr("os.retrotech.places.noserver"), y + 28);
            return y - start;
        }
        int h = 58;
        Place hit = MAP.draw(g, 6, y, W - 12, h, null, SPANS[zoom], mx, my);
        roundCorners(g, 6, y, W - 12, h, Theme.BG);
        m.hit(6, y, W - 12, h, () -> { if (hit != null) open(hit); });
        round(g, W - 21, y + h - 29, OsAtlas.G_PLUS, zoom > 0, mx, my, () -> zoom = Math.max(0, zoom - 1));
        round(g, W - 21, y + h - 15, OsAtlas.G_MINUS, zoom < SPANS.length - 1, mx, my, () -> zoom = Math.min(SPANS.length - 1, zoom + 1));
        y += h + 6;
        if (ClientPlaces.can()) {
            boolean o = in(6, y, W - 12, 16, mx, my);
            rect(g, 6, y, W - 12, 16, 6, o ? Theme.mix(RED, 0xFF000000, 0.1F) : RED);
            String s = tr("os.retrotech.places.add");
            int tw = width(s, true) + 11;
            glyph(g, OsAtlas.G_PLUS, W / 2 - tw / 2, y + 5, Theme.WHITE);
            text(g, s, W / 2 - tw / 2 + 11, y + 4, Theme.WHITE, true, W - 30);
            m.hit(6, y, W - 12, 16, this::create);
            y += 22;
        }
        if (ClientPlaces.all().isEmpty()) y = lines(g, tr(ClientPlaces.can() ? "os.retrotech.places.empty" : "os.retrotech.places.empty_guest"), y + 2) + 4;
        for (Place p : ClientPlaces.all()) y = row(g, y, p, mx, my, bottom);
        y += 6;
        if (ClientPlaces.boss()) y = m.navRow(g, y, OsAtlas.G_PEOPLE, tr("os.retrotech.places.people"), mx, my, bottom, () -> m.go(PhoneMusic.Kind.PEOPLE, null)) + 6;
        y = form.mine(g, y);
        return y - start;
    }

    private int lines(GuiGraphics g, String s, int y) {
        for (String l : PlaceForm.wrap(s, W - 20)) {
            textCentered(g, l, W / 2, y, Theme.TEXT2, false, W - 12);
            y += 10;
        }
        return y;
    }

    private void round(GuiGraphics g, int x, int y, com.retrotech.client.os.Sprite s, boolean on, int mx, int my, Runnable r) {
        disc(g, x, y, 12, in(x, y, 12, 12, mx, my) && on ? Theme.mix(0xFFFFFFFF, 0xFF000000, 0.08F) : 0xF2FFFFFF);
        glyphCentered(g, s, x + 6, y + 6, on ? 0xFF1D1D1F : 0xFFB0B0B6);
        m.hit(x - 1, y, 14, 13, () -> {
            click(1.3F);
            r.run();
        });
    }

    private int row(GuiGraphics g, int y, Place p, int mx, int my, int bottom) {
        int rh = 23;
        if (m.visible(y, rh, bottom)) {
            if (in(0, y, W, rh, mx, my)) fill(g, 0, y, W, rh, Theme.HOVER);
            PlaceForm.badge(g, p, 6, y + 2, 18, Theme.BG);
            boolean live = PlaceForm.live(p), here = PlaceRadio.at() == p && PlaceRadio.audible();
            text(g, PlaceForm.name(p), 28, y + 2, Theme.TEXT, true, W - 50);
            if (live) PlaceForm.bars(g, 28, y + 13, RED);
            text(g, PlaceForm.status(p), live ? 37 : 28, y + 13, here ? RED : Theme.TEXT2, false, W - (live ? 54 : 45));
            glyph(g, OsAtlas.G_CHEV_R, W - 12, y + 8, Theme.TEXT3);
            fill(g, 28, y + rh - 1, W - 28, 1, Theme.SEP);
            m.hit(0, y, W, rh, () -> open(p));
        }
        return y + rh;
    }

    private void open(Place p) {
        naming = false;
        m.go(PhoneMusic.Kind.PLACE, p.id);
    }

    private void create() {
        Place p = ClientPlaces.create(tr("os.retrotech.places.new"));
        open(p);
        naming = true;                                                       // имя можно набрать сразу
        text.setLength(0);
    }

    // ---------------------------------------------------------------- одно место
    int place(GuiGraphics g, int id, int y0, float scroll, int mx, int my, int bottom) {
        Place p = ClientPlaces.get(id);
        form.begin(mx, my, y0, bottom);
        form.column(6, W - 12);
        int y = y0 - Math.round(scroll) + 2, start = y;
        if (p == null) {                                                     // удалили с другого телефона
            y = lines(g, tr("os.retrotech.places.deleted"), y + 30);
            return y - start;
        }
        boolean mine = ClientPlaces.mine(p);
        if (mine) PlaceBorder.show(p);
        PlaceForm.badge(g, p, 6, y, 28, Theme.BG2);
        if (naming) {
            rect(g, 38, y + 2, W - 44, 12, 3, Theme.CARD);
            outline(g, 38, y + 2, W - 44, 12, 3, RED);
            String s = text.toString();
            if (s.isEmpty()) text(g, PlaceForm.name(p), 41, y + 4, Theme.TEXT3, false, W - 50);
            while (width(s, false) > W - 54) s = s.substring(1);
            int e = text(g, s, 41, y + 4, Theme.TEXT, false, W - 50);
            if (System.nanoTime() / 500_000_000L % 2 == 0) fill(g, 41 + e + (e > 0 ? 1 : 0), y + 4, 1, 8, RED);
        } else {
            int e = text(g, PlaceForm.name(p), 39, y + 4, Theme.TEXT, true, W - 56);
            if (mine) {
                glyph(g, OsAtlas.G_PEN, 42 + e, y + 4, Theme.TEXT3);
                m.hit(37, y, W - 40, 14, () -> {
                    click(1.3F);
                    naming = true;
                    text.setLength(0);
                    text.append(p.name);
                });
            }
        }
        boolean live = PlaceForm.live(p);
        if (live) PlaceForm.bars(g, 39, y + 17, RED);
        text(g, PlaceForm.status(p), live ? 48 : 39, y + 17, live ? RED : Theme.TEXT2, false, W - (live ? 54 : 45));
        y += 33;
        if (mine && !p.songs.isEmpty()) {                                    // назад, пауза, дальше
            button(g, W / 2 - 34, y, OsAtlas.G_PREV, live, mx, my, () -> ClientPlaces.skip(p, false));
            button(g, W / 2, y, p.on ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, true, mx, my, () -> {
                p.on = !p.on;
                ClientPlaces.touch(p);
            });
            button(g, W / 2 + 34, y, OsAtlas.G_NEXT, live, mx, my, () -> ClientPlaces.skip(p, true));
            y += 23;
        }
        y = form.music(g, y, p, mine);
        SMALL.draw(g, 6, y, W - 12, 50, p, PlaceForm.span(p), mx, my);
        roundCorners(g, 6, y, W - 12, 50, Theme.BG2);
        y += 56;
        if (mine) {
            y = form.where(g, y, p);
            y = form.when(g, y, p);
            y = form.delete(g, y, p);
        } else if (!p.ownerName.isEmpty()) {
            textCentered(g, tr("os.retrotech.places.by", p.ownerName), W / 2, y, Theme.TEXT3, false, W - 12);
            y += 12;
        }
        return y - start;
    }

    private void button(GuiGraphics g, int cx, int y, com.retrotech.client.os.Sprite s, boolean on, int mx, int my, Runnable r) {
        boolean o = on && in(cx - 13, y, 26, 17, mx, my);
        rect(g, cx - 13, y, 26, 17, 6, o ? Theme.CONTROL2 : Theme.CONTROL);
        glyphCentered(g, s, cx, y + 8, on ? RED : Theme.TEXT3);
        if (on) m.hit(cx - 13, y, 26, 17, () -> {
            click(1.2F);
            r.run();
        });
    }

    int people(GuiGraphics g, int y0, float scroll, int mx, int my, int bottom) {
        form.begin(mx, my, y0, bottom);
        form.column(6, W - 12);
        int y = y0 - Math.round(scroll), start = y;
        y += m.bigTitle(g, tr("os.retrotech.places.people"), y);
        return form.people(g, y) - start;
    }

    // ---------------------------------------------------------------- приложение вокруг
    @Override public void click(float pitch) { PhoneOs.click(pitch); }
    @Override public void pick(Place p) { m.go(PhoneMusic.Kind.PICK, p.id); }
    @Override public void gone() { m.back(); }

    @Override
    public void mark(Place p) {
        var hand = Phone.hand();
        PlaceMarker.start(p, () -> { if (Phone.holding() && Minecraft.getInstance().screen == null) Phone.open(hand); });
        Phone.close();
    }

    /** Выбрали музыку: ставим и возвращаемся к месту. */
    void picked(int id, List<Track> list, boolean mix) {
        Place p = ClientPlaces.get(id);
        if (p == null) return;
        if (list.size() > 1) p.shuffle = mix;
        ClientPlaces.pick(p, list);
        String c = list.isEmpty() ? null : list.get(0).cover();
        if (c != null) p.color = com.retrotech.client.music.Library.palette(c)[0] | 0xFF000000;
    }

    // ---------------------------------------------------------------- имя
    boolean naming() { return naming; }

    void typed(char c) { if (c >= ' ' && c != 127 && text.length() < Place.MAX_NAME) text.append(c); }

    boolean key(int id, int key) {
        if (!naming) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && !text.isEmpty()) text.setLength(text.length() - 1);
        else if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) stop(id);
        return true;
    }

    /** Закончить с именем: пустое — остаётся прежнее. */
    void stop(int id) {
        if (!naming) return;
        naming = false;
        Place p = ClientPlaces.get(id);
        String s = text.toString().strip();
        if (p == null || s.isEmpty() || s.equals(p.name)) return;
        p.name = s;
        ClientPlaces.touch(p);
    }
}
