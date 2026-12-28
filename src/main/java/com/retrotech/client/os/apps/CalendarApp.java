package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.Events.Ev;
import com.retrotech.client.os.gen.OsAtlas;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/**
 * «Календарь»: месяц, неделя и день; мини-месяц и календари слева, карточка мира Minecraft (игровой день,
 * время, фаза луны, сколько до заката). События с цветом, длительностью и напоминанием; праздники.
 */
public final class CalendarApp implements OsApp {
    private static final int RED = 0xFFFF3B30, TB = 24, HOUR = 18;
    private static final int[] DURS = {15, 30, 45, 60, 90, 120, 180, 240, 360, 480};
    private static final String[] MOONS = {"full", "waning_gibbous", "third_quarter", "waning_crescent", "new", "waxing_crescent", "first_quarter", "waxing_gibbous"};
    private static final int[] REMINDS = {-1, 0, 5, 15, 30, 60, 24 * 60};

    private final OsScreen os;
    private int w = 452, h = 276;
    private int view = 2;                          // 0 день, 1 неделя, 2 месяц
    private LocalDate sel = LocalDate.now();
    private YearMonth mini = YearMonth.now();
    private float hourScroll = -1, hourScrollTarget;
    private long changedAt;
    private int slideDir;

    // диалог события
    private Ev dlg;
    private boolean dlgNew;
    private final TextField dlgTitle = new TextField(48);
    private long dlgAt;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>();
    private int sideW;

    public CalendarApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.calendar"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 452; }
    @Override public int defaultHeight() { return 276; }
    @Override public int minWidth() { return 250; }
    @Override public int minHeight() { return 200; }

    @Override
    public void opened() {
        if (dlg == null) {
            sel = LocalDate.now();
            mini = YearMonth.from(sel);
            hourScroll = -1;
        }
    }

    @Override
    public void closed() {
        dlg = null;
        Events.save();
    }

    private static String[] months() {
        return tr("os.retrotech.cal.months").split(",");
    }

    private static String[] monthsGen() {
        return tr("os.retrotech.cal.months_gen").split(",");
    }

    private static String[] weekdays() {
        return tr("os.retrotech.cal.wd").split(",");
    }

    private static String month(int m) {
        String[] a = months();
        return a.length == 12 ? a[m - 1] : String.valueOf(m);
    }

    private static String dayMonth(LocalDate d) {
        String[] a = monthsGen();
        return d.getDayOfMonth() + " " + (a.length == 12 ? a[d.getMonthValue() - 1] : d.getMonthValue());
    }

    private static String hm(int min) {
        return String.format(Locale.ROOT, "%d:%02d", min / 60 % 24, min % 60);
    }

    private static String dur(int min) {
        if (min < 60) return tr("os.retrotech.cal.min", min);
        if (min % 60 == 0) return tr("os.retrotech.cal.hours", min / 60);
        return tr("os.retrotech.cal.hours_min", min / 60, min % 60);
    }

    private static String remindLabel(int r) {
        return switch (r) {
            case -1 -> tr("os.retrotech.cal.r.none");
            case 0 -> tr("os.retrotech.cal.r.now");
            case 24 * 60 -> tr("os.retrotech.cal.r.day");
            default -> r >= 60 ? tr("os.retrotech.cal.r.h", r / 60) : tr("os.retrotech.cal.r.min", r);
        };
    }

    private void go(LocalDate d) {
        if (d.equals(sel)) return;
        slideDir = d.isAfter(sel) ? 1 : -1;
        boolean monthChange = !YearMonth.from(d).equals(YearMonth.from(sel));
        sel = d;
        mini = YearMonth.from(d);
        if (view == 2 && monthChange || view != 2) changedAt = System.nanoTime();
    }

    private void step(int dir) {
        os.click();
        go(switch (view) {
            case 0 -> sel.plusDays(dir);
            case 1 -> sel.plusWeeks(dir);
            default -> sel.plusMonths(dir);
        });
    }

    private void setView(int v) {
        if (v == view) return;
        view = v;
        changedAt = System.nanoTime();
        slideDir = 0;
    }

    // ------------------------------------------------------------------ отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        boolean modal = dlg != null;
        int amx = modal ? -999 : mx, amy = modal ? -999 : my;
        sideW = w >= 400 ? 122 : 0;
        rect(g, 0, 0, w, h, OsDraw.winR, Theme.BG, ALL);
        if (sideW > 0) {
            rect(g, 0, 0, sideW, h, OsDraw.winR, Theme.SIDEBAR, TL | BL);
            fill(g, sideW - 1, 0, 1, h, Theme.dark ? 0xFF000000 : 0x1A000000);
            sidebar(g, amx, amy);
        }
        int cx = sideW, cw = w - sideW;
        // содержимое с плавным въездом
        float t = Math.min(1, (System.nanoTime() - changedAt) / 2.2e8F);
        float e = Anim.easeOut(t);
        int off = t < 1 ? Math.round((1 - e) * 14 * slideDir) : 0;
        g.pose().pushPose();
        g.pose().translate(off, 0, 0);
        switch (view) {
            case 0 -> hours(g, cx, cw, 1, amx - off, amy);
            case 1 -> hours(g, cx, cw, 7, amx - off, amy);
            default -> monthView(g, cx, cw, amx - off, amy);
        }
        g.pose().popPose();
        if (t < 1) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            fill(g, cx, TB + 1, cw, h - TB - 1, Theme.alpha(Theme.BG, (int) (200 * (1 - e))));
            g.pose().popPose();
        }
        toolbar(g, cx, cw, amx, amy);
        if (modal) dialog(g, mx, my);
    }

    private void toolbar(GuiGraphics g, int cx, int cw, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        rect(g, cx, 0, cw, TB, OsDraw.winR, Theme.BG, sideW > 0 ? TR : TL | TR);
        fill(g, cx, TB, cw, 1, Theme.SEP);
        int x = cx + (sideW == 0 ? 52 : 8);
        // заголовок: «Декабрь 2026» / «14 декабря 2026»
        String head = switch (view) {
            case 0 -> dayMonth(sel) + " " + sel.getYear();
            case 1 -> {
                LocalDate a = weekStart(sel), b = a.plusDays(6);
                yield a.getMonth() == b.getMonth() ? month(a.getMonthValue()) + " " + a.getYear()
                        : shortMonth(a.getMonthValue()) + " – " + shortMonth(b.getMonthValue()) + " " + b.getYear();
            }
            default -> month(sel.getMonthValue()) + " " + sel.getYear();
        };
        // правые элементы: [<][Сегодня][>]  [День|Неделя|Месяц]  [+]
        int plusX = w - 20;
        iconBtn(g, OsAtlas.G_PLUS, plusX, 5, mx, my, () -> newEvent(sel, defaultStart()));
        String[] labels = {tr("os.retrotech.cal.day"), tr("os.retrotech.cal.week"), tr("os.retrotech.cal.month")};
        int segW = 0;
        for (String l : labels) segW = Math.max(segW, OsDraw.width(l, true) + 10);
        segW *= 3;
        int segX = plusX - 6 - segW;
        String today = tr("os.retrotech.cal.today");
        int headW = OsDraw.width(head, true);
        int todayW = OsDraw.width(today, false) + 12;
        // места мало — сначала прячем «Сегодня» (остаются стрелки), потом переключатель вида
        boolean roomSeg = segX - x > Math.min(headW, 60) + 40;
        int right = roomSeg ? segX : plusX;
        if (right - 8 - (13 + todayW + 13) - x < headW + 6) todayW = 0;
        int navW = todayW > 0 ? 13 + todayW + 14 : 28;
        int navX = right - 8 - navW;
        boolean roomNav = navX > x + 40;
        if (roomSeg) {
            Ui.segmented(g, segX, 5, segW, 14, labels, view, mx, my);
            int sx = segX, sgw = segW;
            hits.add(new Hit(sx, 5, sgw, 14, () -> {
                int k = Ui.segmentAt(sx, 5, sgw, 14, 3, lastMx, lastMy);
                if (k >= 0) {
                    os.click();
                    setView(k);
                }
            }));
        }
        if (roomNav) {
            iconBtn(g, OsAtlas.G_CHEV_L, navX, 5, mx, my, () -> step(-1));
            if (todayW > 0) {
                boolean over = in(navX + 14, 5, todayW, 14, mx, my);
                rect(g, navX + 14, 5, todayW, 14, 3, over ? Theme.CONTROL2 : Theme.CONTROL);
                textCentered(g, today, navX + 14 + todayW / 2, 8, Theme.TEXT, false, todayW);
                hits.add(new Hit(navX + 14, 5, todayW, 14, () -> {
                    os.click();
                    go(LocalDate.now());
                    hourScroll = -1;
                }));
            }
            iconBtn(g, OsAtlas.G_CHEV_R, navX + navW - 14, 5, mx, my, () -> step(1));
        }
        int titleMax = (roomNav ? navX : roomSeg ? segX : plusX) - x - 6;
        if (OsDraw.width(head, true) > titleMax) head = view == 0 ? dayMonth(sel) : view == 2 ? month(sel.getMonthValue()) : head;
        text(g, head, x, 8, Theme.TEXT, true, titleMax);
        g.pose().popPose();
    }

    private static String shortMonth(int m) {
        String s = month(m);
        return s.length() > 3 ? s.substring(0, 3) : s;
    }

    private void iconBtn(GuiGraphics g, com.retrotech.client.os.Sprite icon, int x, int y, int mx, int my, Runnable r) {
        Ui.iconButton(g, icon, x, y, 14, Theme.TEXT2, in(x, y, 14, 14, mx, my));
        hits.add(new Hit(x, y, 14, 14, () -> {
            os.click();
            r.run();
        }));
    }

    private int defaultStart() {
        LocalTime now = LocalTime.now();
        return sel.equals(LocalDate.now()) ? Math.min(23 * 60, (now.getHour() + 1) * 60) : 10 * 60;
    }

    private static LocalDate weekStart(LocalDate d) {
        return d.minusDays(d.getDayOfWeek().getValue() - 1);
    }

    // ---- боковая панель
    private void sidebar(GuiGraphics g, int mx, int my) {
        int x = 8, sw = sideW - 16, y = 26;
        // мини-месяц
        String head = month(mini.getMonthValue()) + " " + mini.getYear();
        text(g, head, x + 1, y, Theme.TEXT, OsDraw.width(head, true) <= sw - 26, sw - 26);
        boolean ol = in(x + sw - 22, y - 2, 10, 11, mx, my), or = in(x + sw - 10, y - 2, 10, 11, mx, my);
        glyph(g, OsAtlas.G_CHEV_L, x + sw - 20, y, ol ? Theme.TEXT : Theme.TEXT3);
        glyph(g, OsAtlas.G_CHEV_R, x + sw - 8, y, or ? Theme.TEXT : Theme.TEXT3);
        hits.add(new Hit(x + sw - 22, y - 2, 10, 11, () -> mini = mini.minusMonths(1)));
        hits.add(new Hit(x + sw - 10, y - 2, 10, 11, () -> mini = mini.plusMonths(1)));
        y += 12;
        int cell = sw / 7;
        String[] wd = weekdays();
        for (int i = 0; i < 7; i++) textCentered(g, wd.length == 7 ? wd[i].substring(0, 1) : "", x + i * cell + cell / 2, y, Theme.TEXT3, false, cell);
        y += 10;
        LocalDate first = mini.atDay(1), start = weekStart(first);
        LocalDate today = LocalDate.now();
        for (int r = 0; r < 6; r++) {
            for (int c = 0; c < 7; c++) {
                LocalDate d = start.plusDays(r * 7 + c);
                int dx = x + c * cell, dy = y + r * 10;
                boolean inMonth = d.getMonthValue() == mini.getMonthValue(), isSel = d.equals(sel), isToday = d.equals(today);
                boolean over = in(dx, dy - 1, cell, 10, mx, my);
                if (isToday) rect(g, dx, dy - 2, cell, 11, 3, RED);
                else if (isSel) rect(g, dx, dy - 2, cell, 11, 3, Theme.CONTROL2);
                else if (over) rect(g, dx, dy - 2, cell, 11, 3, Theme.HOVER);
                int col = isToday ? Theme.WHITE : inMonth ? Theme.TEXT : Theme.TEXT3;
                textCentered(g, String.valueOf(d.getDayOfMonth()), dx + cell / 2, dy, col, false, cell + 2);
                if (!isToday && hasEvents(d)) fill(g, dx + cell / 2 - 1, dy + 8, 2, 1, Theme.TEXT3);
                hits.add(new Hit(dx, dy - 1, cell, 10, () -> {
                    os.click();
                    go(d);
                    hourScroll = -1;
                }));
            }
        }
        y += 62;
        // календари
        Ui.sideHeader(g, tr("os.retrotech.cal.calendars"), x + 1, y);
        y += 11;
        for (int k = 0; k < 4; k++) {
            boolean vis = !Events.hidden(k), over = in(x, y, sw, 12, mx, my);
            if (over) rect(g, x - 2, y - 1, sw + 4, 12, 2, Theme.HOVER);
            rect(g, x + 1, y + 1, 9, 9, 2, vis ? Events.COLORS[k] : Theme.alpha(Events.COLORS[k], 0x40));
            if (vis) glyph(g, OsAtlas.G_CHECK, x + 2, y + 3, Theme.WHITE);
            text(g, tr("os.retrotech.cal.c" + k), x + 15, y + 2, vis ? Theme.TEXT : Theme.TEXT3, false, sw - 16);
            int kk = k;
            hits.add(new Hit(x, y - 1, sw, 12, () -> {
                os.click();
                Events.toggle(kk);
            }));
            y += 12;
        }
        // карточка мира
        if (h - y > 60) minecraftCard(g, x - 2, h - 58, sw + 4);
    }

    private boolean hasEvents(LocalDate d) {
        for (Ev e : Events.all()) if (e.date.equals(d.toString()) && !Events.hidden(e.cal)) return true;
        return false;
    }

    private void minecraftCard(GuiGraphics g, int x, int y, int cw) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        long dt = level.getDayTime();
        long day = dt / 24000 + 1;
        int tod = (int) ((dt % 24000 + 24000) % 24000);
        int clock = (tod + 6000) % 24000;                 // 0 тиков = 6:00
        int hh = clock / 1000, mm = clock % 1000 * 60 / 1000;
        boolean night = tod >= 13000 && tod < 23000;
        int bg = night ? 0xFF1B2140 : 0xFF4A90D9, bg2 = night ? 0xFF2B3566 : 0xFF7DB8EE;
        rect(g, x, y, cw, 52, 4, bg);
        fill(g, x + 3, y, cw - 6, 1, bg2);
        // луна или солнце
        int phase = level.getMoonPhase();
        int sx = x + cw - 22, sy = y + 7;
        if (night) {
            disc(g, sx, sy, 15, 0xFFE8E6D8);
            // тень фазы: 0 — полнолуние, 4 — новолуние
            int shift = switch (phase) {
                case 0 -> 99;
                case 1 -> 10;
                case 2 -> 7;
                case 3 -> 4;
                case 4 -> 0;
                case 5 -> -4;
                case 6 -> -7;
                default -> -10;
            };
            if (shift != 99) disc(g, sx + shift, sy, 15, bg);
            fill(g, x + 10, y + 42, 1, 1, 0xCCFFFFFF);
            fill(g, x + cw - 40, y + 30, 1, 1, 0x99FFFFFF);
            fill(g, x + cw / 2, y + 6, 1, 1, 0xAAFFFFFF);
        } else {
            disc(g, sx - 1, sy - 1, 17, 0x55FFE27A);
            disc(g, sx + 1, sy + 1, 13, 0xFFFFD84A);
        }
        text(g, tr("os.retrotech.cal.mc_day", day), x + 6, y + 6, Theme.WHITE, true, cw - 32);
        text(g, String.format(Locale.ROOT, "%d:%02d", hh, mm), x + 6, y + 17, 0xE6FFFFFF, false, cw - 32);
        String hint;
        if (night) {
            int left = 23000 - tod;
            hint = tr("os.retrotech.cal.dawn_in", Math.max(1, left / 1200));
        } else {
            int left = (13000 - tod + 24000) % 24000;
            hint = tr("os.retrotech.cal.dusk_in", Math.max(1, left / 1200));
        }
        text(g, hint, x + 6, y + 28, 0xCCFFFFFF, false, cw - 12);
        text(g, tr("os.retrotech.moon." + MOONS[Math.floorMod(phase, 8)]), x + 6, y + 39, 0x99FFFFFF, false, cw - 12);
    }

    // ---- месяц
    private void monthView(GuiGraphics g, int cx, int cw, int mx, int my) {
        int top = TB + 1;
        String[] wd = weekdays();
        int cellW = cw / 7;
        int gx = cx + (cw - cellW * 7) / 2;
        for (int i = 0; i < 7; i++) {
            String s = wd.length == 7 ? wd[i] : "";
            textRight(g, s, gx + (i + 1) * cellW - 5, top + 4, i >= 5 ? Theme.TEXT3 : Theme.TEXT2, false, cellW - 4);
        }
        top += 14;
        fill(g, cx, top - 1, cw, 1, Theme.SEP);
        YearMonth ym = YearMonth.from(sel);
        LocalDate start = weekStart(ym.atDay(1));
        int rows = (int) Math.ceil((ChronoUnit.DAYS.between(start, ym.atEndOfMonth()) + 1) / 7.0);
        int cellH = (h - top) / rows;
        LocalDate today = LocalDate.now();
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < 7; c++) {
                LocalDate d = start.plusDays(r * 7 + c);
                int x = gx + c * cellW, y = top + r * cellH;
                boolean inMonth = d.getMonthValue() == ym.getMonthValue();
                boolean isSel = d.equals(sel), over = in(x, y, cellW, cellH, mx, my);
                if (c >= 5 || !inMonth) fill(g, x, y, cellW, cellH, Theme.dark ? 0x0AFFFFFF : 0x06000000);
                if (isSel) fill(g, x, y, cellW, cellH, Theme.alpha(Theme.ACCENT, 0x1C));
                else if (over) fill(g, x, y, cellW, cellH, Theme.alpha(Theme.ACCENT, 0x0E));
                if (c > 0) fill(g, x, y, 1, cellH, Theme.SEP);
                fill(g, x, y + cellH - 1, cellW, 1, Theme.SEP);
                String num = d.getDayOfMonth() == 1 ? d.getDayOfMonth() + " " + shortMonth(d.getMonthValue()) : String.valueOf(d.getDayOfMonth());
                int nw = OsDraw.width(num, true);
                if (nw > cellW - 9) {                                 // узкая клетка: «1 Дек» заехал бы на соседнее число
                    num = String.valueOf(d.getDayOfMonth());
                    nw = OsDraw.width(num, true);
                }
                if (d.equals(today)) {
                    float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 4e8);
                    int pw = Math.max(11, nw + 6);
                    pill(g, x + cellW - pw - 3, y + 2, pw, 11, RED);
                    if (pulse > 0) outline(g, x + cellW - pw - 4, y + 1, pw + 2, 13, 5, Theme.alpha(RED, (int) (60 * pulse)));
                    textCentered(g, num, x + cellW - 3 - pw / 2, y + 4, Theme.WHITE, true, pw);
                } else {
                    text(g, num, x + cellW - 5 - nw, y + 4, inMonth ? Theme.TEXT : Theme.TEXT3, d.getDayOfMonth() == 1, cellW);
                }
                // события
                List<Ev> evs = Events.on(d);
                int ey = y + 15, room = (cellH - 17) / 10;
                for (int i = 0; i < evs.size() && i < room; i++) {
                    Ev ev = evs.get(i);
                    if (i == room - 1 && evs.size() > room) {
                        text(g, tr("os.retrotech.cal.more", evs.size() - room + 1), x + 4, ey + 1, Theme.TEXT3, false, cellW - 6);
                        break;
                    }
                    eventChip(g, ev, x + 2, ey, cellW - 4, inMonth, mx, my);
                    ey += 10;
                }
                LocalDate dd = d;
                hits.add(new Hit(x, y, cellW, cellH, () -> {
                    os.click();
                    if (dd.equals(sel)) {
                        newEvent(dd, defaultStartFor(dd));
                    } else go(dd);
                }));
            }
        }
    }

    private int defaultStartFor(LocalDate d) {
        return d.equals(LocalDate.now()) ? Math.min(23 * 60, (LocalTime.now().getHour() + 1) * 60) : 10 * 60;
    }

    private void eventChip(GuiGraphics g, Ev ev, int x, int y, int cw, boolean bright, int mx, int my) {
        int col = Events.COLORS[ev.cal];
        boolean over = ev.id > 0 && in(x, y, cw, 9, mx, my);
        if (ev.allDay()) {
            rect(g, x, y, cw, 9, 2, Theme.alpha(col, over ? 0xFF : bright ? 0xD8 : 0x70));
            text(g, ev.title, x + 3, y + 1, Theme.WHITE, false, cw - 5);
        } else {
            if (over) rect(g, x, y, cw, 9, 2, Theme.alpha(col, 0x30));
            disc(g, x + 2, y + 2, 5, col);
            String tm = hm(ev.start);
            int tw = OsDraw.width(tm, false);
            boolean showTime = cw > 70;
            int tx = x + 9;
            int titleMax = cw - 11 - (showTime ? tw + 3 : 0);
            text(g, ev.title.isBlank() ? tr("os.retrotech.cal.untitled") : ev.title, tx, y + 1, bright ? Theme.TEXT : Theme.TEXT3, false, titleMax);
            if (showTime) text(g, tm, x + cw - tw - 2, y + 1, Theme.TEXT3, false, tw + 2);
        }
        if (ev.id > 0) hits.add(new Hit(x, y, cw, 9, () -> edit(ev)));
    }

    // ---- неделя и день: сетка часов
    private void hours(GuiGraphics g, int cx, int cw, int days, int mx, int my) {
        LocalDate first = days == 7 ? weekStart(sel) : sel;
        int gutter = 36;
        int colW = (cw - gutter - 4) / days;
        int gx = cx + gutter;
        int top = TB + 1;
        LocalDate today = LocalDate.now();
        String[] wd = weekdays();
        // шапка дней
        for (int i = 0; i < days; i++) {
            LocalDate d = first.plusDays(i);
            int x = gx + i * colW;
            String name = wd.length == 7 ? wd[d.getDayOfWeek().getValue() - 1] : "";
            String num = String.valueOf(d.getDayOfMonth());
            int nw = OsDraw.width(num, true);
            int lw = OsDraw.width(name, false) + 3 + nw + (d.equals(today) ? 6 : 0);
            int lx = x + (colW - lw) / 2;
            if (days == 1) lx = x + 6;
            int ex = text(g, name, lx, top + 5, Theme.TEXT2, false, colW);
            if (d.equals(today)) {
                pill(g, lx + ex + 2, top + 3, nw + 6, 11, RED);
                text(g, num, lx + ex + 5, top + 5, Theme.WHITE, true, 30);
            } else text(g, num, lx + ex + 3, top + 5, d.equals(sel) ? Theme.ACCENT : Theme.TEXT, true, 30);
            LocalDate dd = d;
            if (days == 7) hits.add(new Hit(x, top, colW, 16, () -> {
                os.click();
                sel = dd;
                setView(0);
            }));
        }
        top += 17;
        // весь день
        int allH = 0;
        for (int i = 0; i < days; i++) {
            int n = 0;
            for (Ev e : Events.on(first.plusDays(i))) if (e.allDay()) n++;
            allH = Math.max(allH, Math.min(3, n));
        }
        if (allH > 0) {
            text(g, tr("os.retrotech.cal.allday_s"), cx + 3, top + 2, Theme.TEXT3, false, gutter - 4);
            for (int i = 0; i < days; i++) {
                int k = 0;
                for (Ev e : Events.on(first.plusDays(i))) {
                    if (!e.allDay() || k >= 3) continue;
                    eventChip(g, e, gx + i * colW + 1, top + 1 + k * 10, colW - 2, true, mx, my);
                    k++;
                }
            }
            top += allH * 10 + 3;
        }
        fill(g, cx, top - 1, cw, 1, Theme.SEP);
        int viewH = h - top;
        float max = Math.max(0, 24 * HOUR - viewH + 2);
        if (hourScroll < 0) {
            LocalTime now = LocalTime.now();
            int focus = sel.equals(today) ? now.getHour() - 1 : 8;
            List<Ev> evs = Events.on(sel);
            for (Ev e : evs) if (!e.allDay()) {
                focus = Math.min(focus, e.start / 60);
                break;
            }
            hourScroll = hourScrollTarget = Math.max(0, Math.min(max, focus * HOUR));
        }
        hourScrollTarget = Math.max(0, Math.min(max, hourScrollTarget));
        hourScroll += (hourScrollTarget - hourScroll) * 0.3F;
        if (Math.abs(hourScroll - hourScrollTarget) < 0.5F) hourScroll = hourScrollTarget;
        int base = top - Math.round(hourScroll);
        // выходные чуть темнее
        for (int i = 0; i < days; i++) {
            LocalDate d = first.plusDays(i);
            if (d.getDayOfWeek() == DayOfWeek.SATURDAY || d.getDayOfWeek() == DayOfWeek.SUNDAY) {
                fill(g, gx + i * colW, top, colW, viewH, Theme.dark ? 0x08FFFFFF : 0x05000000);
            }
        }
        boolean nowShown = !first.isAfter(today) && !first.plusDays(days - 1).isBefore(today);
        int nowY = base + (LocalTime.now().getHour() * 60 + LocalTime.now().getMinute()) * HOUR / 60;
        for (int hr = 0; hr <= 24; hr++) {
            int y = base + hr * HOUR;
            if (nowShown && Math.abs(y - nowY) < 12) {               // подпись часа не наезжает на «сейчас»
                if (y >= top && y <= h - 1) fill(g, gx, y, colW * days, 1, Theme.SEP);
                continue;
            }
            if (y < top || y > h - 1) continue;
            fill(g, gx, y, colW * days, 1, Theme.SEP);
            if (hr > 0 && hr < 24 && y + 4 < h && y - 3 > top) textRight(g, hr + ":00", gx - 4, y - 3, Theme.TEXT3, false, gutter - 6);
        }
        for (int i = 1; i < days; i++) fill(g, gx + i * colW, top, 1, viewH, Theme.SEP);
        // события по колонкам: пересекающиеся делят ширину
        for (int i = 0; i < days; i++) {
            LocalDate d = first.plusDays(i);
            List<Ev> evs = new ArrayList<>();
            for (Ev e : Events.on(d)) if (!e.allDay()) evs.add(e);
            int[] lane = new int[evs.size()], lanes = new int[evs.size()];
            List<Integer> ends = new ArrayList<>();
            for (int k = 0; k < evs.size(); k++) {
                Ev e = evs.get(k);
                int l = 0;
                while (l < ends.size() && ends.get(l) > e.start) l++;
                if (l == ends.size()) ends.add(0);
                ends.set(l, e.start + e.dur);
                lane[k] = l;
            }
            for (int k = 0; k < evs.size(); k++) {
                int n = 1;
                Ev a = evs.get(k);
                for (int j = 0; j < evs.size(); j++) {
                    Ev b = evs.get(j);
                    if (b.start < a.start + a.dur && a.start < b.start + b.dur) n = Math.max(n, lane[j] + 1);
                }
                lanes[k] = n;
            }
            int x0 = gx + i * colW;
            for (int k = 0; k < evs.size(); k++) {
                Ev e = evs.get(k);
                int lw = (colW - 3) / lanes[k];
                int ex = x0 + 1 + lane[k] * lw, ey = base + e.start * HOUR / 60 + 1;
                int eh = Math.max(9, Math.min(24 * 60 - e.start, e.dur) * HOUR / 60 - 2);
                int y0 = Math.max(top, ey), y1 = Math.min(h - 1, ey + eh);
                if (y1 - y0 < 3) continue;
                int col = Events.COLORS[e.cal];
                boolean over = in(ex, y0, lw - 1, y1 - y0, mx, my);
                rect(g, ex, y0, lw - 1, y1 - y0, 2, Theme.alpha(col, over ? 0x60 : 0x38));
                fill(g, ex, y0, 2, y1 - y0, col);
                int ty = ey + 2;
                int txtCol = Theme.dark ? Theme.mix(col, 0xFFFFFFFF, 0.55F) : Theme.mix(col, 0xFF000000, 0.45F);
                if (ty >= top && ty + 8 <= y1) {
                    String title = e.title.isBlank() ? tr("os.retrotech.cal.untitled") : e.title;
                    // узкая колонка: одна строка с «…», слова не рвутся пополам
                    boolean narrow = lw < 70;
                    List<String> ls = narrow ? List.of(OsDraw.fit(title, lw - 7, true))
                            : Wrap.clamp(title, lw - 7, true, Math.max(1, (y1 - ty - (eh >= 28 ? 9 : 0)) / 9));
                    for (String l : ls) {
                        if (ty + 8 > y1) break;
                        text(g, l, ex + 4, ty, txtCol, true, lw - 6);
                        ty += 9;
                    }
                    if (ty + 8 <= y1) text(g, hm(e.start) + "–" + hm(e.start + e.dur), ex + 4, ty, Theme.alpha(txtCol, 0xB0), false, lw - 6);
                    if (e.remind >= 0 && lw > 60) glyph(g, OsAtlas.G_BELL, ex + lw - 10, ey + 2, txtCol);
                }
                hits.add(new Hit(ex, y0, lw - 1, y1 - y0, () -> edit(e)));
            }
            // клик по пустому месту — новое событие на этот час
            LocalDate dd = d;
            int bx = x0;
            hits.add(0, new Hit(bx, top, colW, viewH, () -> {
                int min = (int) ((lastMy - base) * 60f / HOUR);
                min = Math.max(0, Math.min(23 * 60 + 30, min / 30 * 30));
                os.click();
                sel = dd;
                newEvent(dd, min);
            }));
        }
        // сейчас
        if (!first.isAfter(today) && !first.plusDays(days - 1).isBefore(today)) {
            LocalTime now = LocalTime.now();
            int y = base + (now.getHour() * 60 + now.getMinute()) * HOUR / 60;
            if (y > top && y < h - 1) {
                int i = (int) ChronoUnit.DAYS.between(first, today);
                fill(g, gx, y, colW * days, 1, Theme.alpha(RED, 0x55));
                fill(g, gx + i * colW, y, colW, 1, RED);
                disc(g, gx + i * colW - 2, y - 2, 5, RED);
                String s = hm(now.getHour() * 60 + now.getMinute());
                int sw = OsDraw.width(s, false) + 4;
                int lx = Math.max(cx + 1, gx - sw - 2);
                rect(g, lx, y - 5, sw, 10, 2, RED);
                text(g, s, lx + 2, y - 3, Theme.WHITE, false, sw);
            }
        }
        if (max > 0) {
            int barH = Math.max(14, Math.round(viewH * viewH / (24f * HOUR)));
            int by = top + Math.round((viewH - barH) * (hourScroll / max));
            pill(g, w - 4, by, 2, barH, Theme.dark ? 0x40FFFFFF : 0x30000000);
        }
    }

    // ------------------------------------------------------------------ диалог события
    private void newEvent(LocalDate d, int start) {
        Ev e = new Ev();
        e.date = d.toString();
        e.start = start;
        e.dur = 60;
        e.cal = 0;
        e.remind = 15;
        dlg = e;
        dlgNew = true;
        dlgTitle.set("");
        dlgTitle.focused = true;
        dlgAt = System.nanoTime();
    }

    private void edit(Ev e) {
        os.click();
        dlg = e.copy();
        dlgNew = false;
        dlgTitle.set(e.title);
        dlgTitle.focused = false;
        dlgAt = System.nanoTime();
    }

    private void saveDialog() {
        if (dlg == null) return;
        os.click();
        dlg.title = dlgTitle.text().strip();
        dlg.fired = false;
        if (dlgNew) Events.add(dlg);
        else Events.replace(dlg);
        sel = dlg.day();
        mini = YearMonth.from(sel);
        dlg = null;
    }

    private int dlgW() {
        return Math.min(214, w - 20);
    }

    private void dialog(GuiGraphics g, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        float t = Math.min(1, (System.nanoTime() - dlgAt) / 1.8e8F);
        fill(g, 0, 0, w, h, Theme.alpha(0xFF000000, (int) (70 * t)));
        int dw = dlgW(), dh = 160;
        int x = (w - dw) / 2, y = Math.max(TB + 2, (h - dh) / 2) + Math.round((1 - Anim.easeOut(t)) * 8);
        shadow(g, x, y, dw, dh, 5, 3);
        rect(g, x, y, dw, dh, 5, Theme.dark ? 0xFF2C2C2F : 0xFFFFFFFF);
        outline(g, x, y, dw, dh, 5, Theme.dark ? 0x30FFFFFF : 0x1A000000);
        int col = Events.COLORS[dlg.cal];
        fill(g, x + 5, y, dw - 10, 2, col);
        // название
        int fx = x + 10, fw = dw - 20, fy = y + 9;
        rect(g, fx, fy, fw, 15, 3, Theme.CONTROL);
        if (dlgTitle.focused) outline(g, fx, fy, fw, 15, 3, col);
        dlgTitle.render(g, fx + 5, fy + 4, fw - 10, tr("os.retrotech.cal.new_title"), col);
        topHits.add(new Hit(fx, fy, fw, 15, () -> {
            dlgTitle.focused = true;
            dlgTitle.clickAt(fx + 5, lastMx);
        }));
        int ry = fy + 21, lx = fx, vx = fx + 70, vw = fw - 70;
        // дата
        ry = stepper(g, tr("os.retrotech.cal.date"), dayMonth(dlg.day()) + " " + dlg.day().getYear(), lx, vx, vw, ry, mx, my,
                () -> dlg.date = dlg.day().minusDays(1).toString(), () -> dlg.date = dlg.day().plusDays(1).toString());
        // весь день
        text(g, tr("os.retrotech.cal.allday_q"), lx, ry + 2, Theme.TEXT2, false, 68);
        Ui.toggle(g, vx + vw - 18, ry + 1, dlg.allDay());
        topHits.add(new Hit(vx, ry - 1, vw, 13, () -> {
            os.click();
            dlg.start = dlg.allDay() ? 10 * 60 : -1;
        }));
        ry += 15;
        if (!dlg.allDay()) {
            ry = stepper(g, tr("os.retrotech.cal.start"), hm(dlg.start), lx, vx, vw, ry, mx, my,
                    () -> dlg.start = (dlg.start - 15 + 24 * 60) % (24 * 60), () -> dlg.start = (dlg.start + 15) % (24 * 60));
            ry = stepper(g, tr("os.retrotech.cal.duration"), dur(dlg.dur) + "  ·  " + hm(dlg.start + dlg.dur), lx, vx, vw, ry, mx, my,
                    () -> dlg.dur = DURS[Math.max(0, durIndex() - 1)], () -> dlg.dur = DURS[Math.min(DURS.length - 1, durIndex() + 1)]);
        } else ry += 30;
        // календарь
        text(g, tr("os.retrotech.cal.calendar"), lx, ry + 2, Theme.TEXT2, false, 68);
        int cxp = vx;
        for (int k = 0; k < 3; k++) {
            boolean on = dlg.cal == k, over = in(cxp, ry - 1, 14, 14, mx, my);
            if (on) disc(g, cxp, ry - 1, 13, Theme.alpha(Events.COLORS[k], 0x50));
            else if (over) disc(g, cxp, ry - 1, 13, Theme.HOVER);
            disc(g, cxp + 2, ry + 1, 9, Events.COLORS[k]);
            if (on) glyph(g, OsAtlas.G_CHECK, cxp + 3, ry + 3, Theme.WHITE);
            int kk = k;
            topHits.add(new Hit(cxp, ry - 1, 14, 14, () -> {
                os.click();
                dlg.cal = kk;
            }));
            cxp += 16;
        }
        text(g, tr("os.retrotech.cal.c" + dlg.cal), cxp + 3, ry + 2, Theme.TEXT, false, vx + vw - cxp - 3);
        ry += 16;
        // напоминание
        ry = stepper(g, tr("os.retrotech.cal.remind"), remindLabel(dlg.remind), lx, vx, vw, ry, mx, my,
                () -> dlg.remind = REMINDS[Math.max(0, remindIndex() - 1)], () -> dlg.remind = REMINDS[Math.min(REMINDS.length - 1, remindIndex() + 1)]);
        // кнопки
        int by = y + dh - Ui.BTN_H - 8;
        String sv = tr("os.retrotech.cal.save"), cn = tr("os.retrotech.cal.cancel");
        int sw = Ui.buttonWidth(sv, null), cnw = Ui.buttonWidth(cn, null);
        int sx = x + dw - 10 - sw, cx = sx - 5 - cnw;
        Ui.button(g, sx, by, sv, null, true, col, in(sx, by, sw, Ui.BTN_H, mx, my));
        Ui.button(g, cx, by, cn, null, false, 0, in(cx, by, cnw, Ui.BTN_H, mx, my));
        topHits.add(new Hit(sx, by, sw, Ui.BTN_H, this::saveDialog));
        topHits.add(new Hit(cx, by, cnw, Ui.BTN_H, () -> {
            os.click();
            dlg = null;
        }));
        if (!dlgNew) {
            String dl = tr("os.retrotech.cal.delete");
            boolean over = in(x + 10, by, OsDraw.width(dl, false) + 4, Ui.BTN_H, mx, my);
            if (cx - 10 > x + 10 + OsDraw.width(dl, false)) {
                text(g, dl, x + 10, by + 3, over ? Theme.mix(Theme.BAD, 0xFFFFFFFF, 0.2F) : Theme.BAD, false, cx - x - 20);
                long id = dlg.id;
                topHits.add(new Hit(x + 10, by, OsDraw.width(dl, false) + 4, Ui.BTN_H, () -> {
                    os.click();
                    for (Ev e : new ArrayList<>(Events.all())) if (e.id == id) Events.remove(e);
                    dlg = null;
                }));
            }
        }
        // клик мимо — ничего (модально)
        topHits.add(0, new Hit(0, 0, w, h, () -> dlgTitle.focused = false));
        g.pose().popPose();
    }

    private int durIndex() {
        int best = 0;
        for (int i = 0; i < DURS.length; i++) if (Math.abs(DURS[i] - dlg.dur) < Math.abs(DURS[best] - dlg.dur)) best = i;
        return best;
    }

    private int remindIndex() {
        for (int i = 0; i < REMINDS.length; i++) if (REMINDS[i] == dlg.remind) return i;
        return 0;
    }

    private int stepper(GuiGraphics g, String label, String value, int lx, int vx, int vw, int y, int mx, int my, Runnable minus, Runnable plus) {
        text(g, label, lx, y + 2, Theme.TEXT2, false, vx - lx - 4);
        rect(g, vx, y - 1, vw, 13, 3, Theme.CONTROL);
        boolean ol = in(vx, y - 1, 13, 13, mx, my), or = in(vx + vw - 13, y - 1, 13, 13, mx, my);
        if (ol) rect(g, vx, y - 1, 13, 13, 3, Theme.CONTROL2);
        if (or) rect(g, vx + vw - 13, y - 1, 13, 13, 3, Theme.CONTROL2);
        glyph(g, OsAtlas.G_CHEV_L, vx + 4, y + 2, Theme.TEXT2);
        glyph(g, OsAtlas.G_CHEV_R, vx + vw - 9, y + 2, Theme.TEXT2);
        textCentered(g, value, vx + vw / 2, y + 2, Theme.TEXT, false, vw - 28);
        topHits.add(new Hit(vx, y - 1, 13, 13, () -> {
            os.click();
            minus.run();
        }));
        topHits.add(new Hit(vx + vw - 13, y - 1, 13, 13, () -> {
            os.click();
            plus.run();
        }));
        return y + 15;
    }

    // ------------------------------------------------------------------ события ввода
    private int lastMx, lastMy;

    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        if (dlg != null) {
            for (int i = topHits.size() - 1; i >= 0; i--) {
                Hit hh = topHits.get(i);
                if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                    hh.action().run();
                    return true;
                }
            }
            return true;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hh = hits.get(i);
            if (in(hh.x(), hh.y(), hh.w(), hh.h(), mx, my)) {
                hh.action().run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (dlg != null) return true;
        if (view == 2 || mx < sideW) {
            if (mx >= sideW) step(delta > 0 ? -1 : 1);
            else mini = delta > 0 ? mini.minusMonths(1) : mini.plusMonths(1);
        } else hourScrollTarget -= (float) delta * 24;
        return true;
    }

    @Override
    public boolean back() {
        if (dlg != null) {
            dlg = null;
            return true;
        }
        return false;
    }

    @Override
    public boolean key(int key, int mods) {
        if (dlg != null) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                saveDialog();
                return true;
            }
            if (dlgTitle.key(key, mods)) return true;
            return key != InputConstants.KEY_ESCAPE;
        }
        switch (key) {
            case InputConstants.KEY_LEFT -> step(-1);
            case InputConstants.KEY_RIGHT -> step(1);
            case InputConstants.KEY_T -> {
                os.click();
                go(LocalDate.now());
                hourScroll = -1;
            }
            case InputConstants.KEY_D -> setView(0);
            case InputConstants.KEY_W -> setView(1);
            case InputConstants.KEY_M -> setView(2);
            case InputConstants.KEY_N -> newEvent(sel, defaultStart());
            case InputConstants.KEY_UP -> {
                if (view == 2) go(sel.minusWeeks(1));
                else hourScrollTarget -= HOUR * 2;
            }
            case InputConstants.KEY_DOWN -> {
                if (view == 2) go(sel.plusWeeks(1));
                else hourScrollTarget += HOUR * 2;
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean typed(char c) {
        if (dlg != null) return dlgTitle.typed(c);
        return false;
    }
}
