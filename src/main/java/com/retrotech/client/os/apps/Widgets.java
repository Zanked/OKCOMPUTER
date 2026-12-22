package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Desk;
import com.retrotech.client.os.Desk.Widget;
import com.retrotech.client.os.Glass;
import com.retrotech.client.os.MenuItem;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.level.Level;

/**
 * Виджеты рабочего стола в стиле macOS: погода, день и луна, музыка, часы, календарь, заметки, координаты,
 * «Активность» (здоровье, сытость, опыт). Их можно двигать мышью, убирать и добавлять из галереи
 * («Изменить виджеты»); раскладка хранится в {@link Desk}.
 */
public class Widgets {
    private static final String[] TYPES = {"weather", "day", "clock", "calendar", "calendar", "notes", "notes", "coords", "activity", "music"};
    private static final int[] SIZES = {0, 0, 0, 0, 1, 0, 1, 0, 1, 1};
    /** Галерея при редактировании: панель внизу экрана. */
    private static final int GY = H - 128, GH = 124;

    private final OsScreen os;
    private boolean editing;
    private long editAt;

    // нажатие и перетаскивание
    private Widget press, drag;
    private int pressX, pressY, offX, offY, origX, origY;
    private boolean fromGallery;

    public Widgets(OsScreen os) {
        this.os = os;
    }

    public boolean editing() {
        return editing;
    }

    public void startEditing() {
        editing = true;
        editAt = System.nanoTime();
        galleryFirst = 0;
    }

    public void stopEditing() {
        editing = false;
        press = drag = null;
    }

    // ------------------------------------------------------------------ отрисовка
    public void render(GuiGraphics g, int mx, int my, float pt) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        if (Glass.ON) Theme.glassText();
        try {
            renderAll(g, level, mx, my, pt);
        } finally {
            if (Glass.ON) Theme.update();
        }
    }

    private void renderAll(GuiGraphics g, Level level, int mx, int my, float pt) {
        for (Widget w : Desk.widgets()) {
            if (w == drag) continue;
            draw(g, w, level, mx, my, pt);
            if (editing) removeBadge(g, w, mx, my);
        }
        if (drag != null && !fromGallery) {
            // место, куда виджет встанет
            int[] spot = landing(drag);
            if (spot != null) {
                rect(g, spot[0], spot[1], drag.w(), drag.h(), 4, 0x30FFFFFF);
                outline(g, spot[0], spot[1], drag.w(), drag.h(), 4, 0x80FFFFFF);
            }
            g.pose().pushPose();
            g.pose().translate(0, 0, 20);
            draw(g, drag, level, -999, -999, pt);
            g.pose().popPose();
        }
    }

    /** Галерея виджетов (в режиме редактирования) и виджет, который тащат из неё. */
    public void renderGallery(GuiGraphics g, int mx, int my, float pt) {
        Level level = Minecraft.getInstance().level;
        if (level == null) return;
        float a = Anim.easeOut((System.nanoTime() - editAt) / 2e8F);
        int y0 = GY + Math.round((1 - a) * 40);
        shadow(g, 4, y0, W - 8, GH, 6, 0x60);
        if (Glass.ON) Glass.frost(g, 4, y0, W - 8, GH, 6);
        else {
            rect(g, 4, y0, W - 8, GH, 6, Theme.dark ? 0xF0222226 : 0xF0F4F4F8);
            outline(g, 4, y0, W - 8, GH, 6, Theme.dark ? 0x30FFFFFF : 0x22000000);
        }
        text(g, tr("os.retrotech.wg.title"), 14, y0 + 7, Theme.TEXT, true, 200);
        String hint = tr("os.retrotech.wg.hint");
        text(g, hint, 14 + width(tr("os.retrotech.wg.title"), true) + 8, y0 + 7, Theme.TEXT3, false, W - 120 - width(tr("os.retrotech.wg.title"), true));
        String done = tr("os.retrotech.wg.done");
        int dw = width(done, true) + 16, dx = W - 14 - dw;
        boolean od = in(dx, y0 + 4, dw, 13, mx, my);
        pill(g, dx, y0 + 4, dw, 13, od ? Theme.mix(Theme.ACCENT, 0xFF000000, 0.15F) : Theme.ACCENT);
        textCentered(g, done, dx + dw / 2, y0 + 7, Theme.WHITE, true, dw);
        // лента виджетов: страница из тех, что помещаются целиком (ничего не вылезает за панель)
        int yy = y0 + 22;
        float t = Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F);
        int slide = Math.round((1 - Anim.easeOut(t)) * 16 * pageDir);
        for (int[] it : galleryPage()) {
            int i = it[0], x = it[1] + slide;
            Widget w = new Widget(TYPES[i], x, yy, SIZES[i]);
            boolean over = in(x, yy, w.w(), w.h() + 12, mx, my) && drag == null;
            float hv = Anim.to(Anim.key(i, 0, 91), over, 1.4F);
            drawGlassAware(g, w, level, 0);
            if (hv > 0.02F) outline(g, x - 1, yy - 1, w.w() + 2, w.h() + 2, 5, Theme.alpha(Theme.ACCENT, (int) (255 * hv)));
            disc(g, x - 4, yy - 4, 12, Theme.OK);
            fill(g, x - 1, yy + 1, 6, 2, Theme.WHITE);
            fill(g, x + 1, yy - 1, 2, 6, Theme.WHITE);
            textCentered(g, tr("os.retrotech.wg." + TYPES[i]), x + w.w() / 2, yy + w.h() + 4, Theme.TEXT2, false, w.w());
        }
        // стрелки и точки страниц
        if (galleryFirst > 0) arrow(g, 8, yy + 32, true, mx, my);
        if (galleryLast() < TYPES.length - 1) arrow(g, W - 26, yy + 32, false, mx, my);
        int pages = galleryPages(), cur = galleryPageIndex();
        for (int pIdx = 0; pIdx < pages && pages > 1; pIdx++) {
            int dx2 = W / 2 - pages * 4 + pIdx * 8;
            disc(g, dx2, y0 + GH - 6, 4, pIdx == cur ? Theme.TEXT : Theme.alpha(Theme.TEXT3, 0x80));
        }
        if (fromGallery && drag != null) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 30);
            int[] spot = landing(drag);
            if (spot != null && drag.y + drag.h() < GY) {
                rect(g, spot[0], spot[1], drag.w(), drag.h(), 4, 0x30FFFFFF);
                outline(g, spot[0], spot[1], drag.w(), drag.h(), 4, 0x80FFFFFF);
            }
            drawGlassAware(g, drag, level, pt);
            g.pose().popPose();
        }
    }


    private static void arrow(GuiGraphics g, int x, int y, boolean left, int mx, int my) {
        boolean over = in(x, y, 18, 18, mx, my);
        shadow(g, x, y, 18, 18, 9, 0x40);
        disc(g, x, y, 18, over ? Theme.ACCENT : Theme.dark ? 0xFF3A3A3E : 0xFFFFFFFF);
        glyph(g, left ? OsAtlas.G_CHEV_L : OsAtlas.G_CHEV_R, x + 7, y + 5, over ? Theme.WHITE : Theme.TEXT);
    }

    /** Виджет вне основного прохода (галерея): со своей палитрой стекла. */
    private void drawGlassAware(GuiGraphics g, Widget w, Level level, float pt) {
        if (Glass.ON) Theme.glassText();
        try {
            draw(g, w, level, -999, -999, pt);
        } finally {
            if (Glass.ON) Theme.update();
        }
    }

    private static boolean sizeChoice(String type) {
        return type.equals("calendar") || type.equals("notes");
    }

    private void removeBadge(GuiGraphics g, Widget w, int mx, int my) {
        boolean over = in(w.x - 5, w.y - 5, 12, 12, mx, my);
        disc(g, w.x - 5, w.y - 5, 12, over ? 0xFF6E6E73 : 0xFF8E8E93);
        fill(g, w.x - 2, w.y, 6, 2, Theme.WHITE);
    }

    private void draw(GuiGraphics g, Widget w, Level level, int mx, int my, float pt) {
        int[] r = {w.x, w.y, w.w(), w.h()};
        switch (w.type) {
            case "weather" -> weather(g, r, level);
            case "day" -> day(g, r, level);
            case "music" -> music(g, r, mx, my, pt);
            case "clock" -> clock(g, r);
            case "calendar" -> calendar(g, r, w.size == 1);
            case "notes" -> notes(g, r, w.size == 1);
            case "coords" -> coords(g, r, level);
            case "activity" -> activity(g, r);
            default -> base(g, r, Theme.CARD, Theme.CARD);
        }
    }

    private static void base(GuiGraphics g, int[] r, int top, int bottom) {
        if (Glass.ON) {
            shadow(g, r[0], r[1], r[2], r[3], 4, 0x30);
            Glass.clear(g, r[0], r[1], r[2], r[3], 6);
            return;
        }
        shadow(g, r[0], r[1], r[2], r[3], 4, Theme.dark ? 0x50 : 0x22);
        for (int y = 0; y < r[3]; y++) {
            int c = top == bottom ? top : Theme.mix(top, bottom, y / (float) (r[3] - 1));
            int p = circleCut(y, r[3]);
            fill(g, r[0] + p, r[1] + y, r[2] - 2 * p, 1, c);
        }
    }

    /** Срез строки y скруглённого прямоугольника высоты h с радиусом 4 (как OsDraw.rect r=4). */
    private static int circleCut(int y, int h) {
        int i = Math.min(y, h - 1 - y);
        return i == 0 ? 4 : i == 1 ? 2 : i < 4 ? 1 : 0;
    }

    // ---- погода
    private void weather(GuiGraphics g, int[] r, Level level) {
        WorldInfo.Weather w = WorldInfo.weather(level, os.pos);
        int top, bottom;
        switch (w.sky()) {
            case NIGHT -> { top = 0xFF283A78; bottom = 0xFF121B3E; }
            case RAIN -> { top = 0xFF7C8DA3; bottom = 0xFF4E5D72; }
            case SNOW -> { top = 0xFF9DB4D3; bottom = 0xFF6E89AF; }
            case THUNDER -> { top = 0xFF575C78; bottom = 0xFF2E3146; }
            default -> { top = 0xFF5AB0F7; bottom = 0xFF2F7DE1; }
        }
        base(g, r, top, bottom);
        int x = r[0] + 7, y = r[1] + 6;
        text(g, w.biome(), x, y, Theme.WHITE, true, r[2] - 34);
        sprite(g, w.icon(), r[0] + r[2] - 23, y - 1);
        String deg = WorldInfo.degrees(w.temp());
        textBig(g, deg, x, y + 13, Theme.WHITE, OsDraw.width(deg, false) * 3 <= r[2] - 14 ? 3 : 2, false, r[2] - 14);
        text(g, tr(w.key()), x, y + 44, Theme.WHITE, false, r[2] - 14);
        int[] day = os.app("weather") instanceof WeatherApp a ? a.today(level) : new int[] {w.temp() - 5, w.temp() + 3};
        String hl = tr("os.retrotech.weather.hl", WorldInfo.degrees(day[1]), WorldInfo.degrees(day[0]));
        text(g, hl, x, y + 55, 0xCCFFFFFF, false, r[2] - 14);
    }

    private static final String[] MOON = {"full", "waning_gibbous", "third_quarter", "waning_crescent", "new", "waxing_crescent", "first_quarter", "waxing_gibbous"};

    // ---- день и луна
    private void day(GuiGraphics g, int[] r, Level level) {
        base(g, r, Theme.CARD, Theme.CARD);
        int x = r[0] + 7, y = r[1] + 6;
        long[] t = WorldInfo.time(level);
        text(g, tr("os.retrotech.widget.day"), x, y, 0xFFFF3B30, true, r[2] - 14);
        String n = String.valueOf(t[2]);
        int scale = width(n, false) * 3 <= r[2] - 14 ? 3 : 2;
        textBig(g, n, x - 1, y + 11, Theme.TEXT, scale, false, r[2] - 12);
        text(g, WorldInfo.clock(level), x, y + 40, Theme.TEXT, true, r[2] - 14);
        int phase = Math.floorMod(level.getMoonPhase(), 8);
        text(g, tr("os.retrotech.moon." + MOON[phase]), x, y + 50, Theme.TEXT2, false, r[2] - 14);
        text(g, tr(WorldInfo.night(level) ? "os.retrotech.widget.night" : "os.retrotech.widget.daytime"), x, y + 60, Theme.TEXT3, false, r[2] - 14);
    }

    // ---- музыка
    private void music(GuiGraphics g, int[] r, int mx, int my, float pt) {
        base(g, r, Theme.CARD, Theme.CARD);
        Library.Track cur = MusicPlayer.current();
        coverRounded(g, cur != null ? cur.cover() : null, r[0] + 8, r[1] + 8, 64, Theme.CARD);
        int x = r[0] + 80, w = r[2] - 88;
        text(g, tr(MusicPlayer.playing() ? "os.retrotech.widget.playing" : "os.retrotech.widget.music"), x, r[1] + 9, Glass.ON ? Theme.TEXT2 : Theme.ACCENT, true, w);
        if (cur != null) {
            text(g, cur.title(), x, r[1] + 21, Theme.TEXT, true, w);
            text(g, cur.artist() != null ? cur.artist() : tr("os.retrotech.music.unknown"), x, r[1] + 31, Theme.TEXT2, false, w);
        } else {
            text(g, tr("os.retrotech.music.nothing"), x, r[1] + 21, Theme.TEXT, true, w);
            text(g, tr("os.retrotech.widget.tap"), x, r[1] + 31, Theme.TEXT2, false, w);
        }
        int bx = r[0] + 80, by = r[1] + 50;
        Ui.iconButton(g, OsAtlas.G_PREV, bx - 1, by, 13, Theme.TEXT, !editing && in(bx - 1, by, 13, 13, mx, my));
        Ui.iconButton(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, bx + 21, by, 13, Theme.TEXT, !editing && in(bx + 21, by, 13, 13, mx, my));
        Ui.iconButton(g, OsAtlas.G_NEXT, bx + 43, by, 13, Theme.TEXT, !editing && in(bx + 43, by, 13, 13, mx, my));
        float f = MusicApp.fraction(pt);
        pill(g, x, r[1] + 70, w, 2, Theme.CONTROL);
        if (f > 0) pill(g, x, r[1] + 70, Math.max(2, Math.round(w * f)), 2, Theme.ACCENT);
    }

    /** Обложка size x size со скруглёнными углами: углы закрашиваются цветом фона bg. */
    public static void coverRounded(GuiGraphics g, String cover, int x, int y, int size, int bg) {
        MusicApp.cover(g, cover, x, y, size);
        roundCorners(g, x, y, size, size, bg);
    }

    // ---- часы: стрелки по настоящему времени
    private void clock(GuiGraphics g, int[] r) {
        int bg = Theme.dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        base(g, r, bg, bg);
        int cx = r[0] + r[2] / 2, cy = r[1] + r[3] / 2, d = 70;
        disc(g, cx - d / 2, cy - d / 2, d, Glass.ON ? 0x24FFFFFF : Theme.dark ? 0xFF2C2C2E : 0xFFF2F2F7);
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            int len = i % 3 == 0 ? 4 : 2;
            for (int k = 0; k < len; k++) {
                int rr = 31 - k;
                int px = cx + (int) Math.round(Math.sin(a) * rr), py = cy - (int) Math.round(Math.cos(a) * rr);
                fill(g, px, py, 1, 1, i % 3 == 0 ? Theme.TEXT : Theme.TEXT3);
            }
        }
        textCentered(g, "12", cx, cy - 24, Theme.TEXT2, false, 20);
        LocalTime t = LocalTime.now();
        double sec = t.getSecond() + t.getNano() / 1e9;
        double min = t.getMinute() + sec / 60, hr = t.getHour() % 12 + min / 60;
        hand(g, cx, cy, hr * Math.PI / 6, 15, 2, Theme.TEXT);
        hand(g, cx, cy, min * Math.PI / 30, 24, 2, Theme.TEXT);
        hand(g, cx, cy, Math.floor(sec) * Math.PI / 30, 27, 1, 0xFFFF9500);
        disc(g, cx - 2, cy - 2, 5, 0xFFFF9500);
        if (!Glass.ON) fill(g, cx, cy, 1, 1, bg);
        String ampm = t.getHour() < 12 ? "AM" : "PM";
        text(g, ampm, r[0] + 6, r[1] + r[3] - 11, Theme.TEXT3, false, 20);
    }

    /** Стрелка: отрезок из пикселей толщиной th под углом a (от 12 часов по часовой). */
    private static void hand(GuiGraphics g, int cx, int cy, double a, int len, int th, int color) {
        double sx = Math.sin(a), sy = -Math.cos(a);
        for (int i = 0; i <= len; i++) {
            int px = cx + (int) Math.round(sx * i), py = cy + (int) Math.round(sy * i);
            fill(g, px - th / 2, py - th / 2, th, th, color);
        }
    }

    // ---- календарь
    private void calendar(GuiGraphics g, int[] r, boolean medium) {
        int bg = Theme.dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        base(g, r, bg, bg);
        LocalDate today = LocalDate.now();
        String[] wd = tr("os.retrotech.wg.wd_full").split(",");
        String day = wd.length == 7 ? wd[today.getDayOfWeek().getValue() - 1] : "";
        int x = r[0] + 8, sw = 96 - 16;
        text(g, day.toUpperCase(Locale.ROOT), x, r[1] + 7, 0xFFFF3B30, true, sw);
        textBig(g, String.valueOf(today.getDayOfMonth()), x - 1, r[1] + 17, Theme.TEXT, 3, false, sw);
        // ближайшее событие сегодня
        Events.Ev next = null;
        int now = LocalTime.now().getHour() * 60 + LocalTime.now().getMinute();
        for (Events.Ev e : Events.on(today)) {
            if (e.allDay() || e.start + e.dur >= now) {
                next = e;
                break;
            }
        }
        int ey = r[1] + 46;
        if (next == null) {
            text(g, tr("os.retrotech.wg.no_events"), x, ey + 4, Theme.TEXT3, false, sw);
        } else {
            int col = Events.COLORS[next.cal];
            fill(g, x, ey, 2, 19, col);
            String title = next.title.isBlank() ? tr("os.retrotech.cal.untitled") : next.title;
            text(g, title, x + 5, ey + 1, Theme.TEXT, true, sw - 5);
            String when = next.allDay() ? tr("os.retrotech.cal.allday")
                    : String.format(Locale.ROOT, "%d:%02d–%d:%02d", next.start / 60, next.start % 60, (next.start + next.dur) / 60 % 24, (next.start + next.dur) % 60);
            text(g, when, x + 5, ey + 11, Theme.TEXT2, false, sw - 5);
        }
        if (!medium) return;
        // мини-месяц справа
        int mx0 = r[0] + 94, cw = 14;
        String[] months = tr("os.retrotech.cal.months").split(",");
        text(g, (months.length == 12 ? months[today.getMonthValue() - 1] : "").toUpperCase(Locale.ROOT), mx0 + 2, r[1] + 7, 0xFFFF3B30, true, 96);
        YearMonth ym = YearMonth.from(today);
        LocalDate start = ym.atDay(1).minusDays(ym.atDay(1).getDayOfWeek().getValue() - 1);
        String[] wds = tr("os.retrotech.cal.wd").split(",");
        for (int c = 0; c < 7; c++) textCentered(g, wds.length == 7 ? wds[c].substring(0, 1) : "", mx0 + c * cw + cw / 2, r[1] + 18, Theme.TEXT3, false, cw);
        for (int row = 0; row < 6; row++) {
            for (int c = 0; c < 7; c++) {
                LocalDate d = start.plusDays(row * 7 + c);
                if (d.getMonthValue() != ym.getMonthValue()) continue;
                int dx = mx0 + c * cw, dy = r[1] + 27 + row * 8;
                if (d.equals(today)) rect(g, dx + 1, dy - 1, cw - 2, 9, 2, 0xFFFF3B30);
                textCentered(g, String.valueOf(d.getDayOfMonth()), dx + cw / 2, dy, d.equals(today) ? Theme.WHITE : c >= 5 ? Theme.TEXT3 : Theme.TEXT, false, cw);
            }
        }
    }

    // ---- заметки
    private void notes(GuiGraphics g, int[] r, boolean medium) {
        int bg = Theme.dark ? 0xFF1C1C1E : 0xFFFFFFFF;
        base(g, r, bg, bg);
        int x = r[0] + 8, w = r[2] - 16;
        glyph(g, OsAtlas.G_LINES, x, r[1] + 7, 0xFFE8A800);
        text(g, tr("os.retrotech.app.notes"), x + 11, r[1] + 7, 0xFFE8A800, true, w - 11);
        List<Notes.Note> list = new ArrayList<>();
        for (Notes.Note n : Notes.all()) if (n.deleted == 0) list.add(n);
        list.sort((a, b) -> Long.compare(b.modified, a.modified));
        if (list.isEmpty()) {
            text(g, tr("os.retrotech.wg.no_notes"), x, r[1] + 22, Theme.TEXT3, false, w);
            return;
        }
        if (!medium) {
            Notes.Note n = list.get(0);
            String title = n.title().isEmpty() ? tr("os.retrotech.notes.new_note") : n.title();
            text(g, title, x, r[1] + 21, Theme.TEXT, true, w);
            int y = r[1] + 32;
            String body = n.text.indexOf('\n') >= 0 ? n.text.substring(n.text.indexOf('\n') + 1) : "";
            body = body.replace("[ ] ", "○ ").replace("[x] ", "● ");
            for (String l : Wrap.clamp(body.replace('\n', ' ').strip(), w, false, 4)) {
                text(g, l, x, y, Theme.TEXT2, false, w);
                y += 10;
            }
            return;
        }
        int y = r[1] + 20;
        for (int i = 0; i < 3 && i < list.size(); i++) {
            Notes.Note n = list.get(i);
            String title = n.title().isEmpty() ? tr("os.retrotech.notes.new_note") : n.title();
            text(g, title, x, y, Theme.TEXT, true, w);
            String pv = n.preview();
            text(g, pv.isEmpty() ? tr("os.retrotech.notes.no_text") : pv, x, y + 9, Theme.TEXT2, false, w);
            if (i < 2 && i < list.size() - 1) fill(g, x, y + 19, w, 1, Theme.SEP);
            y += 20;
        }
    }

    // ---- координаты и компас
    private void coords(GuiGraphics g, int[] r, Level level) {
        base(g, r, Theme.dark ? 0xFF1E3A2A : 0xFF3FAE6A, Theme.dark ? 0xFF132619 : 0xFF2A8A50);
        var p = Minecraft.getInstance().player;
        int x = r[0] + 7;
        text(g, tr("os.retrotech.wg.coords_t"), x, r[1] + 6, 0xE6FFFFFF, true, r[2] - 34);
        if (p == null) return;
        String[] labels = {"X", "Y", "Z"};
        long[] v = {Math.round(Math.floor(p.getX())), Math.round(Math.floor(p.getY())), Math.round(Math.floor(p.getZ()))};
        for (int i = 0; i < 3; i++) {
            int y = r[1] + 20 + i * 12;
            text(g, labels[i], x, y, 0x99FFFFFF, true, 10);
            text(g, String.valueOf(v[i]), x + 11, y, Theme.WHITE, true, r[2] - 22);
        }
        float yaw = p.getYRot();
        int dir = Math.floorMod(Math.round(yaw / 90F), 4);           // 0 юг, 1 запад, 2 север, 3 восток
        text(g, tr("os.retrotech.wg.dir" + dir), x, r[1] + 63, 0xCCFFFFFF, false, r[2] - 14);
        // компас
        int cx = r[0] + r[2] - 17, cy = r[1] + 17;
        disc(g, cx - 11, cy - 11, 23, 0x33FFFFFF);
        disc(g, cx - 9, cy - 9, 19, 0x22000000);
        double a = Math.toRadians(180 - yaw);                           // куда смотрит игрок относительно севера
        double sx = Math.sin(a), sy = -Math.cos(a);
        for (int i = 1; i <= 7; i++) fill(g, cx + (int) Math.round(-sx * i), cy + (int) Math.round(-sy * i), 1, 1, 0xFFFF4D4D);
        for (int i = 1; i <= 7; i++) fill(g, cx + (int) Math.round(sx * i), cy + (int) Math.round(sy * i), 1, 1, Theme.WHITE);
        fill(g, cx - 1, cy - 1, 2, 2, Theme.WHITE);
        textCentered(g, tr("os.retrotech.wg.n"), cx, cy - 20 + 1, 0xCCFFFFFF, false, 10);
    }

    // ---- «Активность»: кольца здоровья, сытости и опыта
    private static final Map<Long, int[]> RINGS = new HashMap<>();

    private void activity(GuiGraphics g, int[] r) {
        base(g, r, 0xFF101012, 0xFF101012);
        var p = Minecraft.getInstance().player;
        float hp = p != null ? p.getHealth() / Math.max(1, p.getMaxHealth()) : 0;
        int food = p != null ? p.getFoodData().getFoodLevel() : 0;
        float xp = p != null ? p.experienceProgress : 0;
        int lvl = p != null ? p.experienceLevel : 0;
        int cx = r[0] + 40, cy = r[1] + 40;
        int[] cols = {0xFFFA114F, 0xFFFF9F0A, 0xFF92E82A};
        float[] f = {hp, food / 20F, xp};
        for (int i = 0; i < 3; i++) ring(g, cx, cy, 34 - i * 9, 7, f[i], cols[i]);
        int tx = r[0] + 84, tw = r[2] - 92;
        String[] labels = {tr("os.retrotech.wg.health"), tr("os.retrotech.wg.food"), tr("os.retrotech.wg.xp")};
        String[] vals = {p != null ? Math.round(p.getHealth()) + "/" + Math.round(p.getMaxHealth()) : "—", food + "/20", tr("os.retrotech.wg.lvl", lvl)};
        for (int i = 0; i < 3; i++) {
            int y = r[1] + 9 + i * 22;
            text(g, labels[i], tx, y, 0xFFB0B0B8, false, tw);
            text(g, vals[i], tx, y + 9, cols[i], true, tw);
        }
    }

    /** Кольцо-прогресс толщиной th и долей f (по часовой от 12 часов); строки кэшируются отрезками. */
    private static void ring(GuiGraphics g, int cx, int cy, int rOut, int th, float f, int color) {
        int q = Math.round(Math.max(0, Math.min(1, f)) * 120);
        long key = ((long) rOut << 40) | ((long) th << 32) | q;
        int[] runs = RINGS.get(key);
        if (runs == null) {
            List<Integer> out = new ArrayList<>();
            float rIn = rOut - th;
            for (int y = -rOut; y < rOut; y++) {
                int runStart = 0, runKind = -1;
                for (int x = -rOut; x <= rOut; x++) {
                    int kind = -1;
                    if (x < rOut) {
                        double dx = x + 0.5, dy = y + 0.5, d = Math.sqrt(dx * dx + dy * dy);
                        if (d <= rOut && d >= rIn) {
                            double a = Math.atan2(dx, -dy);
                            if (a < 0) a += 2 * Math.PI;
                            kind = a / (2 * Math.PI) <= q / 120.0 ? 1 : 0;
                        }
                    }
                    if (kind != runKind) {
                        if (runKind >= 0) {
                            out.add(y);
                            out.add(runStart);
                            out.add(x - runStart);
                            out.add(runKind);
                        }
                        runKind = kind;
                        runStart = x;
                    }
                }
            }
            runs = out.stream().mapToInt(Integer::intValue).toArray();
            if (RINGS.size() > 400) RINGS.clear();
            RINGS.put(key, runs);
        }
        int dim = Theme.alpha(color, 0x40);
        for (int i = 0; i < runs.length; i += 4) fill(g, cx + runs[i + 1], cy + runs[i], runs[i + 2], 1, runs[i + 3] == 1 ? color : dim);
    }

    // ------------------------------------------------------------------ мышь
    private Widget at(int mx, int my) {
        List<Widget> l = Desk.widgets();
        for (int i = l.size() - 1; i >= 0; i--) {
            Widget w = l.get(i);
            if (in(w.x, w.y, w.w(), w.h(), mx, my)) return w;
        }
        return null;
    }

    public void press(int mx, int my) {
        press = null;
        fromGallery = false;
        if (editing) {
            // «−» у виджета
            List<Widget> l = Desk.widgets();
            for (int i = l.size() - 1; i >= 0; i--) {
                Widget w = l.get(i);
                if (in(w.x - 5, w.y - 5, 12, 12, mx, my) && my < GY) {
                    os.click();
                    Desk.remove(w);
                    return;
                }
            }
            if (my >= GY) {
                galleryPress(mx, my);
                return;
            }
        }
        Widget w = at(mx, my);
        if (w == null) {
            if (editing && my < GY) stopEditing();         // щелчок по пустому столу — готово
            return;
        }
        press = w;
        pressX = mx;
        pressY = my;
        offX = mx - w.x;
        offY = my - w.y;
        origX = w.x;
        origY = w.y;
    }

    private void galleryPress(int mx, int my) {
        String done = tr("os.retrotech.wg.done");
        int dw = width(done, true) + 16, dx = W - 14 - dw;
        if (in(dx, GY + 4, dw, 13, mx, my)) {
            os.click();
            stopEditing();
            return;
        }
        int yy = GY + 22;
        if (galleryFirst > 0 && in(8, yy + 32, 18, 18, mx, my)) {
            os.click();
            pageBack();
            return;
        }
        if (galleryLast() < TYPES.length - 1 && in(W - 26, yy + 32, 18, 18, mx, my)) {
            os.click();
            pageForward();
            return;
        }
        for (int[] it : galleryPage()) {
            int i = it[0], x = it[1];
            Widget w = new Widget(TYPES[i], x, yy, SIZES[i]);
            if (in(x - 5, yy - 5, w.w() + 5, w.h() + 17, mx, my)) {
                press = w;
                fromGallery = true;
                pressX = mx;
                pressY = my;
                offX = mx - x;
                offY = my - yy;
                return;
            }
        }
    }

    // ---- страницы галереи
    private static final int G_LEFT = 32, G_RIGHT = W - 32, G_GAP = 12;
    private int galleryFirst, pageDir;
    private long pageAt;

    private static int gw(int i) {
        return SIZES[i] == 1 ? 200 : 96;
    }

    /** Сколько виджетов влезает, начиная с first. */
    private static int fit(int first) {
        int used = 0, n = 0;
        for (int i = first; i < TYPES.length; i++) {
            int add = gw(i) + (n > 0 ? G_GAP : 0);
            if (used + add > G_RIGHT - G_LEFT) break;
            used += add;
            n++;
        }
        return Math.max(1, n);
    }

    /** {индекс, x} виджетов текущей страницы — по центру ленты. */
    private List<int[]> galleryPage() {
        int n = fit(galleryFirst), used = 0;
        for (int i = galleryFirst; i < galleryFirst + n; i++) used += gw(i) + (i > galleryFirst ? G_GAP : 0);
        int x = G_LEFT + (G_RIGHT - G_LEFT - used) / 2;
        List<int[]> out = new ArrayList<>();
        for (int i = galleryFirst; i < galleryFirst + n; i++) {
            out.add(new int[] {i, x});
            x += gw(i) + G_GAP;
        }
        return out;
    }

    private int galleryLast() {
        return galleryFirst + fit(galleryFirst) - 1;
    }

    private static int[] pageStarts() {
        List<Integer> st = new ArrayList<>();
        for (int f = 0; f < TYPES.length; f += fit(f)) st.add(f);
        return st.stream().mapToInt(Integer::intValue).toArray();
    }

    private int galleryPages() {
        return pageStarts().length;
    }

    private int galleryPageIndex() {
        int[] st = pageStarts();
        int k = 0;
        for (int i = 0; i < st.length; i++) if (st[i] <= galleryFirst) k = i;
        return k;
    }

    private void pageForward() {
        int[] st = pageStarts();
        int k = galleryPageIndex();
        if (k + 1 < st.length) {
            galleryFirst = st[k + 1];
            pageDir = 1;
            pageAt = System.nanoTime();
        }
    }

    private void pageBack() {
        int[] st = pageStarts();
        int k = galleryPageIndex();
        if (k > 0) {
            galleryFirst = st[k - 1];
            pageDir = -1;
            pageAt = System.nanoTime();
        }
    }

    public boolean drag(int mx, int my) {
        if (press == null) return false;
        if (drag == null && (Math.abs(mx - pressX) > 3 || Math.abs(my - pressY) > 3)) {
            drag = press;
            if (!fromGallery) Desk.toFront(drag);
        }
        if (drag != null) {
            drag.x = mx - offX;
            drag.y = my - offY;
        }
        return true;
    }

    /** Куда встанет виджет: по сетке 4 px, в свободное место рядом. */
    private int[] landing(Widget w) {
        int sx = Math.round(w.x / 4F) * 4, sy = Math.round(w.y / 4F) * 4;
        sx = Math.max(4, Math.min(W - 4 - w.w(), sx));
        sy = Math.max(Desk.TOP, Math.min(Desk.BOTTOM - w.h(), sy));
        if (!Desk.overlaps(w, sx, sy, w.w(), w.h())) return new int[] {sx, sy};
        return Desk.freeSpot(w, sx, sy, w.w(), w.h());
    }

    public void release(int mx, int my) {
        Widget p = press, d = drag;
        boolean gal = fromGallery;
        press = drag = null;
        fromGallery = false;
        if (p == null) return;
        if (d != null) {
            if (gal) {
                if (d.y + d.h() >= GY) return;                    // бросили обратно на галерею
                int[] spot = landing(d);
                if (spot == null) return;
                d.x = spot[0];
                d.y = spot[1];
                os.click();
                Desk.add(d);
            } else {
                int[] spot = landing(d);
                if (spot == null) {
                    d.x = origX;
                    d.y = origY;
                } else {
                    d.x = spot[0];
                    d.y = spot[1];
                }
                Desk.changed();
            }
            return;
        }
        if (gal) {                                                // щелчок по виджету в галерее — поставить
            int[] spot = Desk.freeSpot(null, 12, Desk.TOP + 8, p.w(), p.h());
            if (spot == null) return;
            os.click();
            Desk.add(new Widget(p.type, spot[0], spot[1], p.size));
            return;
        }
        if (!editing) action(p, mx, my);
    }

    public void scroll(int mx, int my, double delta) {
        if (my < GY) return;
        if (delta < 0) pageForward();
        else pageBack();
    }

    private void action(Widget w, int mx, int my) {
        switch (w.type) {
            case "music" -> {
                int bx = w.x + 80, by = w.y + 50;
                if (in(bx - 1, by, 13, 13, mx, my)) { os.click(); MusicPlayer.prev(); return; }
                if (in(bx + 21, by, 13, 13, mx, my)) { os.click(); MusicPlayer.toggle(); return; }
                if (in(bx + 43, by, 13, 13, mx, my)) { os.click(); MusicPlayer.next(); return; }
                if (!os.installed("music")) {                           // Музыку теперь ставят из PearStore
                    openOrStore("music");
                    return;
                }
                os.open(os.music());
                if (MusicPlayer.current() != null) os.music().showNow();
            }
            case "day" -> os.openSettings(4);
            case "calendar" -> openOrStore("calendar");
            case "weather" -> openOrStore("weather");
            case "notes" -> openOrStore("notes");
            case "coords" -> {
                var p = Minecraft.getInstance().player;
                if (p == null) return;
                String s = (long) Math.floor(p.getX()) + " " + (long) Math.floor(p.getY()) + " " + (long) Math.floor(p.getZ());
                Minecraft.getInstance().keyboardHandler.setClipboard(s);
                os.click();
                os.notifyIcon(OsAtlas.APP_LAUNCHPAD, tr("os.retrotech.wg.coords"), tr("os.retrotech.wg.copied", s));
            }
            default -> {}
        }
    }

    private void openOrStore(String id) {
        if (os.installed(id)) os.openId(id);
        else os.showInStore(id, false);
    }

    /** Контекстное меню виджета (null — мимо виджетов). */
    public List<MenuItem> menu(int mx, int my) {
        if (editing && my >= GY) return new ArrayList<>();
        Widget w = at(mx, my);
        if (w == null) return null;
        List<MenuItem> items = new ArrayList<>();
        if (sizeChoice(w.type)) {
            items.add(MenuItem.check(tr("os.retrotech.wg.s"), w.size == 0, () -> resize(w, 0)));
            items.add(MenuItem.check(tr("os.retrotech.wg.m"), w.size == 1, () -> resize(w, 1)));
            items.add(MenuItem.SEP);
        }
        if (!editing) items.add(MenuItem.of(tr("os.retrotech.ctx.edit_widgets"), OsAtlas.G_APPEARANCE, this::startEditing));
        items.add(MenuItem.danger(tr("os.retrotech.wg.remove"), OsAtlas.G_TRASH, () -> Desk.remove(w)));
        return items;
    }

    private void resize(Widget w, int size) {
        if (w.size == size) return;
        int old = w.size;
        w.size = size;
        if (w.x + w.w() > W - 4 || Desk.overlaps(w, w.x, w.y, w.w(), w.h())) {
            int[] spot = Desk.freeSpot(w, w.x, w.y, w.w(), w.h());
            if (spot == null) {
                w.size = old;
                return;
            }
            w.x = spot[0];
            w.y = spot[1];
        }
        Desk.changed();
    }
}
