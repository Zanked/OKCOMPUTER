package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Desk;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.config.OsConfig;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * ОС телефона в духе iOS, пиксельная: экран блокировки с большими часами и уведомлениями, домашний экран
 * с виджетами (часы, погода, календарь, музыка) и пункт управления (Wi-Fi, «Не беспокоить», тёмная тема,
 * звук щелчков, яркость, громкость, музыка). Холст 124x160; приложений пока нет.
 */
final class PhoneOs {
    static final int W = PhoneView.W, H = PhoneView.H;
    private static final String[] MOONS = {"full", "waning_gibbous", "third_quarter", "waning_crescent", "new", "waxing_crescent", "first_quarter", "waxing_gibbous"};
    private static final int WHITE = 0xFFFFFFFF, SOFT = 0xD9FFFFFF, DIM = 0xA6FFFFFF;
    private static final int PINK = 0xFFFF6FAE, BLUE = 0xFF0A84FF, PURPLE = 0xFF8E6CF0, ORANGE = 0xFFFF9F0A;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final String color;
    private final PhoneMusic music = new PhoneMusic();
    private final PhoneCalls calls = new PhoneCalls();
    private final PhoneBank bank = new PhoneBank();
    private final PhoneSettings settings;
    /** Открытое приложение и анимация: из значка в весь экран и обратно. */
    private PhoneApp app, closingApp;
    private long appAt = -1;
    private int[] appFrom = {W / 2 - 10, H - 24, 20, 20};
    private boolean locked = true;
    private long unlockAt = -1, ccAt = -1, ccCloseAt = -1, openedAt = System.nanoTime();
    private boolean cc;
    /** Перетаскивание: откуда начали (для смахиваний) и какой ползунок тянем (0 — нет, 1 — яркость, 2 — громкость). */
    private int downX, downY, slider;
    private boolean down;

    PhoneOs(String color) {
        this.color = color;
        this.settings = new PhoneSettings(color);
    }

    /** Идёт вызов — сразу экран звонка (как в iOS: поверх блокировки и любого приложения). */
    private void callTakeover() {
        if (!ClientCalls.busy() || app == calls) return;
        locked = false;
        unlockAt = System.nanoTime() - 1_000_000_000L;
        cc = false;
        ccAt = -1;
        app = calls;
        closingApp = null;
        appFrom = new int[] {0, 0, W, H};
        appAt = System.nanoTime();
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics g, int mx, int my, double fx, double fy) {
        hits.clear();
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        callTakeover();
        Theme.update();
        wallpaper(g);
        float u = unlockAt < 0 ? 0 : Anim.easeOut(Math.min(1, (System.nanoTime() - unlockAt) / 3.5e8F));
        float a = appValue();
        boolean appFull = a > 0.99F && app != null && !locked;
        float c = ccValue();
        int hx = c > 0 || appFull ? -999 : mx;
        if (!appFull && (!locked || u > 0)) home(g, locked ? -999 : hx, my, u);
        PhoneApp shown = app != null ? app : closingApp;
        if (shown != null && a > 0 && (!locked || u > 0)) appFrame(g, shown, a, appFull && c <= 0 ? mx : -999, my);
        if (locked || u < 1) lock(g, u, locked ? mx : -999, my);
        if (c > 0) controlCenter(g, mx, my, c);
        boolean dark = shown != null && a > 0.5F && shown.lightStatus() && c < 0.5F && !locked;
        statusBar(g, mx, my, c, dark);
        if (!locked && shown != null && a > 0.5F) homeIndicator(g, dark);
        touch(g, fx, fy);
    }

    // ------------------------------------------------------------------ приложения
    private float appValue() {
        if (appAt < 0) return 0;
        float k = Math.min(1, (System.nanoTime() - appAt) / 3.2e8F);
        if (app != null) return Anim.easeOut(k);
        float v = 1 - Anim.easeOut(k);
        if (v <= 0) {
            closingApp = null;
            appAt = -1;
        }
        return Math.max(0, v);
    }

    private void openApp(PhoneApp a, int x, int y, int w, int h) {
        if (app != null) return;
        app = a;
        closingApp = null;
        appFrom = new int[] {x, y, w, h};
        appAt = System.nanoTime();
        click(1.5F);
    }

    void goHome() {
        if (app == null) return;
        closingApp = app;
        app = null;
        appAt = System.nanoTime();
        click(1.2F);
    }

    /** Приложение растёт из своего значка во весь экран (и сжимается обратно). */
    private void appFrame(GuiGraphics g, PhoneApp a, float t, int mx, int my) {
        float sx = appFrom[2] / (float) W, sy = appFrom[3] / (float) H;
        float s = sx + (1 - sx) * t, sv = sy + (1 - sy) * t;
        float cx = appFrom[0] + appFrom[2] / 2F, cy = appFrom[1] + appFrom[3] / 2F;
        float x = (cx - W / 2F * s) * (1 - t), y = (cy - H / 2F * sv) * (1 - t);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, sv, 1);
        float was = com.retrotech.client.os.OsDraw.fade;
        com.retrotech.client.os.OsDraw.fade = Math.min(1, t * 1.6F);
        try {
            a.render(g, t > 0.99F ? mx : -999, my);
        } finally {
            com.retrotech.client.os.OsDraw.fade = was;
            g.pose().popPose();
        }
    }

    private void homeIndicator(GuiGraphics g, boolean dark) {
        pill(g, W / 2 - 20, H - 4, 40, 2, dark ? 0xFF1D1D1F : WHITE);
    }

    boolean back() {
        if (cc) {
            setCc(false);
            return true;
        }
        if (app != null) {
            if (!app.back()) goHome();
            return true;
        }
        return false;
    }

    boolean wantsText() {
        return app != null && !cc && !locked && app.wantsText();
    }

    void scroll(double delta) {
        if (app != null && !cc && !locked) app.scroll(delta);
    }

    void typed(char c) {
        if (app != null && !cc && !locked) app.typed(c);
    }

    private float ccValue() {
        if (ccAt < 0) return 0;
        if (cc) return Anim.easeOut(Math.min(1, (System.nanoTime() - ccAt) / 2.6e8F));
        float k = 1 - Math.min(1, (System.nanoTime() - ccCloseAt) / 2.0e8F);
        if (k <= 0) ccAt = -1;
        return Math.max(0, k * k);
    }

    private void wallpaper(GuiGraphics g) {
        // портретный кусок обоев компьютера (480x320): середина 248x320 → 124x160
        blit(g, tex("wall_" + PhonePrefs.wallpaper(color)), 0, 0, W, H, 116, 0, 248, 320, 480, 320);
    }

    // ------------------------------------------------------------------ строка состояния
    private void statusBar(GuiGraphics g, int mx, int my, float c, boolean dark) {
        var level = Minecraft.getInstance().level;
        int fg = dark ? 0xFF1D1D1F : WHITE, soft = dark ? 0x991D1D1F : SOFT;
        if (locked && unlockAt < 0) text(g, "PearNet", 6, 3, soft, false, 50);
        else text(g, WorldInfo.clock(level), 6, 3, fg, true, 50);
        // справа: сигнал, Wi-Fi, батарея
        int x = W - 6 - 15;
        battery(g, x, 3, fg);
        x -= 14;
        glyph(g, OsAtlas.G_WIFI, x, 4, Desk.wifiOff() ? (fg & 0x55FFFFFF) : fg);
        x -= 13;
        for (int i = 0; i < 4; i++) fill(g, x + i * 3, 9 - (i + 1) * 2 + 1, 2, (i + 1) * 2, fg);
        if (!locked) {                                                     // правый верх — пункт управления
            hits.add(new Hit(W - 50, 0, 50, 13, () -> setCc(!cc)));
        }
    }

    private void battery(GuiGraphics g, int x, int y, int fg) {
        outline(g, x, y, 13, 7, 2, (fg & 0xCCFFFFFF));
        fill(g, x + 13, y + 2, 1, 3, (fg & 0xCCFFFFFF));
        fill(g, x + 2, y + 2, 9, 3, fg);
    }

    // ------------------------------------------------------------------ экран блокировки
    private void lock(GuiGraphics g, float u, int mx, int my) {
        var level = Minecraft.getInstance().level;
        int dy = Math.round(-H * u);
        float a = 1 - u;
        if (a <= 0) return;
        com.retrotech.client.os.OsDraw.fade = a;
        try {
            glyphCentered(g, OsAtlas.G_LOCK, W / 2, dy + 19, SOFT);
            long[] t = WorldInfo.time(level);
            int phase = (int) Math.floorMod(t[2] - 1, 8L);
            String date = tr("os.retrotech.shell.day", t[2]);
            textCentered(g, date, W / 2, dy + 26, SOFT, true, W - 10);
            String time = WorldInfo.clock(level);
            int scale = width(time, true) * 3 <= W - 10 ? 3 : 2;
            int tw = width(time, true) * scale;
            textBig(g, time, W / 2 - tw / 2 + 1, dy + 38, 0x33000000, scale, true, W);
            textBig(g, time, W / 2 - tw / 2, dy + 37, WHITE, scale, true, W);
            // уведомления: до двух последних
            List<Notifs.Notif> list = OsConfig.LOCK_NOTES.get() ? Notifs.all() : List.of();
            int ny = dy + 72;
            for (int i = 0; i < Math.min(2, list.size()); i++) {
                Notifs.Notif n = list.get(i);
                rect(g, 5, ny, W - 10, 26, 6, 0x59FFFFFF);
                outline(g, 5, ny, W - 10, 26, 6, 0x40FFFFFF);
                com.retrotech.client.os.Glass.appIcon(g, n.icon, 9, ny + 6, 0.5F);        // значок приложения 14 px
                text(g, n.title.isEmpty() ? n.app : n.title, 9 + 18, ny + 4, WHITE, true, W - 46);
                text(g, n.body, 9 + 18, ny + 14, SOFT, false, W - 40);
                textRight(g, Notifs.ago(n.at), W - 9, ny + 4, DIM, false, 30);
                ny += 29;
            }
            // подсказка и полоска «домой»
            float pulse = 0.6F + 0.4F * (float) Math.sin((System.nanoTime() - openedAt) / 4e8);
            textCentered(g, tr("os.retrotech.phone.unlock"), W / 2, dy + H - 20, alphaOf(WHITE, (int) (0xCC * pulse)), false, W - 10);
            pill(g, W / 2 - 20, dy + H - 6, 40, 2, WHITE);
        } finally {
            com.retrotech.client.os.OsDraw.fade = 1;
        }
        if (locked) hits.add(new Hit(0, 14, W, H - 14, this::unlock));
    }

    private void unlock() {
        if (!locked) return;
        locked = false;
        unlockAt = System.nanoTime();
        click(1.6F);
    }

    void lockNow() {
        locked = true;
        openedAt = System.nanoTime();
        unlockAt = -1;
        setCc(false);
        ccAt = -1;
    }

    // ------------------------------------------------------------------ домашний экран
    private void home(GuiGraphics g, int mx, int my, float u) {
        var mc = Minecraft.getInstance();
        var level = mc.level;
        // виджеты «приезжают» чуть из глубины, пока уходит блокировка
        float z = locked ? u : 1;
        com.retrotech.client.os.OsDraw.fade = z;
        g.pose().pushPose();
        float s = 0.92F + 0.08F * z;
        g.pose().translate(W / 2F, H / 2F, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-W / 2F, -H / 2F, 0);
        try {
            weatherWidget(g, 5, 15, 55, 52, level);
            calendarWidget(g, 64, 15, 55, 52, level);
            clockWidget(g, 5, 71, W - 10, 28);
            musicWidget(g, 5, 103, W - 10, 21, mx, my);
            disc(g, W / 2 - 2, 127, 3, WHITE);                                  // одна страница
            dock(g, mx, my);
            pill(g, W / 2 - 20, H - 4, 40, 2, WHITE);
        } finally {
            g.pose().popPose();
            com.retrotech.client.os.OsDraw.fade = 1;
        }
    }

    /** Док: стеклянная полка с приложениями. */
    private void dock(GuiGraphics g, int mx, int my) {
        int y = 132, h = 24;
        rect(g, 5, y + 1, W - 10, h, 9, 0x1A000000);
        rect(g, 5, y, W - 10, h, 9, 0x40FFFFFF);
        outline(g, 5, y, W - 10, h, 9, 0x4DFFFFFF);
        fill(g, 14, y, W - 28, 1, 0x66FFFFFF);
        // четыре приложения поровну по ширине дока
        com.retrotech.client.os.Sprite[] icons = {OsAtlas.APP_PHONE, OsAtlas.APP_MUSIC, OsAtlas.APP_BANK, OsAtlas.APP_SETTINGS};
        PhoneApp[] apps = {calls, music, bank, settings};
        int gap = 7, total = 4 * 20 + 3 * gap, x0 = W / 2 - total / 2;
        for (int i = 0; i < 4; i++) icon(g, icons[i], x0 + i * (20 + gap), y + 2, mx, my, apps[i]);
    }

    private void icon(GuiGraphics g, com.retrotech.client.os.Sprite s, int x, int y, int mx, int my, PhoneApp a) {
        boolean over = in(x, y, 20, 20, mx, my);
        int lift = over ? 1 : 0;
        com.retrotech.client.os.Glass.appIcon(g, s, x, y - lift, 20 / 28F);
        hits.add(new Hit(x, y, 20, 20, () -> openApp(a, x, y, 20, 20)));
    }

    private void glassCard(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x, y + 1, w, h, 8, 0x1A000000);
        rect(g, x, y, w, h, 8, 0x4DFFFFFF);
        outline(g, x, y, w, h, 8, 0x55FFFFFF);
        fill(g, x + 8, y, w - 16, 1, 0x80FFFFFF);
    }

    private void clockWidget(GuiGraphics g, int x, int y, int w, int h) {
        var level = Minecraft.getInstance().level;
        glassCard(g, x, y, w, h);
        long[] t = WorldInfo.time(level);
        // циферблат
        int d = h - 8, cx = x + 4 + d / 2, cy = y + 4 + d / 2;
        disc(g, x + 4, y + 4, d, 0xF2FFFFFF);
        for (int i = 0; i < 12; i++) {
            double ang = i * Math.PI / 6;
            int r = d / 2 - 3;
            fill(g, cx + (int) Math.round(Math.sin(ang) * r), cy - (int) Math.round(Math.cos(ang) * r), 1, 1, i % 3 == 0 ? 0xFF2B2B33 : 0x802B2B33);
        }
        double hm = (t[0] % 12 + t[1] / 60.0) * Math.PI / 6, mm = t[1] * Math.PI / 30;
        hand(g, cx, cy, hm, d / 2 - 8, 0xFF2B2B33);
        hand(g, cx, cy, mm, d / 2 - 4, 0xFF2B2B33);
        fill(g, cx, cy, 1, 1, PINK);
        // справа — цифрами и день
        String time = WorldInfo.clock(level);
        textBig(g, time, x + d + 12, y + (h - 14) / 2, WHITE, 2, true, w - d - 16);
    }

    private static void hand(GuiGraphics g, int cx, int cy, double ang, int len, int color) {
        for (int i = 0; i <= len; i++) {
            fill(g, cx + (int) Math.round(Math.sin(ang) * i), cy - (int) Math.round(Math.cos(ang) * i), 1, 1, color);
        }
    }

    private void weatherWidget(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        WorldInfo.Weather wx = WorldInfo.weather(level, Minecraft.getInstance().player.blockPosition());
        int top = switch (wx.sky()) {
            case NIGHT -> 0xFF26306B;
            case RAIN, THUNDER -> 0xFF4A5A78;
            case SNOW -> 0xFF7F9CC4;
            default -> 0xFF3E8DF0;
        };
        rect(g, x, y + 1, w, h, 8, 0x1A000000);
        rect(g, x, y, w, h, 8, top);
        rect(g, x, y + h / 2, w, h - h / 2, 8, Theme.mix(top, 0xFFFFFFFF, 0.12F), BL | BR);
        text(g, wx.biome(), x + 5, y + 5, WHITE, false, w - 9);
        textBig(g, WorldInfo.degrees(wx.temp()), x + 5, y + 17, WHITE, 2, false, w - 8);
        sprite(g, wx.icon(), x + w - 3 - wx.icon().w(), y + h - 3 - wx.icon().h());
        text(g, tr(wx.key()), x + 5, y + h - 11, SOFT, false, w - 10 - wx.icon().w());
    }

    private void calendarWidget(GuiGraphics g, int x, int y, int w, int h, net.minecraft.world.level.Level level) {
        rect(g, x, y + 1, w, h, 8, 0x1A000000);
        rect(g, x, y, w, h, 8, 0xF7FFFFFF);
        long[] t = WorldInfo.time(level);
        text(g, tr("os.retrotech.phone.day").toUpperCase(java.util.Locale.ROOT), x + 6, y + 5, 0xFFFF3B30, true, w - 10);
        textBig(g, String.valueOf(t[2]), x + 6, y + 15, 0xFF1D1D1F, 2, true, w - 10);
        moon(g, x + 6, y + h - 16, (int) Math.floorMod(t[2] - 1, 8L), 0xF7FFFFFF);
    }

    /** Пиксельная луна в фазе мира (0 — полная, 4 — новая): светлый диск, тень наезжает сбоку. */
    private static void moon(GuiGraphics g, int x, int y, int phase, int bg) {
        int d = 11;
        disc(g, x, y, d, 0xFFFFD66B);
        if (phase == 0) return;
        if (phase == 4) {
            disc(g, x, y, d, 0xFF3A3A48);
            return;
        }
        // убывающая (1..3) — тень слева направо, растущая (5..7) — справа налево
        int k = phase < 4 ? phase : 8 - phase;
        int off = Math.round(d * (1 - k / 4F));
        disc(g, phase < 4 ? x - off : x + off, y, d, 0xFF3A3A48);
        // всё, что тень вылезла за луну, перекрываем фоном виджета
        int cut = phase < 4 ? x - off : x + d;
        if (phase < 4) fill(g, cut, y, x - cut, d, bg);
        else fill(g, x + d, y, off, d, bg);
    }

    private void musicWidget(GuiGraphics g, int x, int y, int w, int h, int mx, int my) {
        glassCard(g, x, y, w, h);
        Library.Track tr = MusicPlayer.current();
        int cs = h - 6;
        if (tr != null) com.retrotech.client.os.apps.MusicApp.cover(g, tr.cover(), x + 3, y + 3, cs);
        else {                                                            // без песни — градиентный квадрат с нотой
            rect(g, x + 3, y + 3, cs, cs, 4, PINK);
            rect(g, x + 3, y + 3 + cs / 2, cs, cs - cs / 2, 4, PURPLE, BL | BR);
            glyphCentered(g, OsAtlas.G_NOTE, x + 3 + cs / 2, y + h / 2, WHITE);
        }
        int tx = x + cs + 7, tw = w - cs - 46;
        hits.add(new Hit(x, y, w - 40, h, () -> openApp(music, x, y, w, h)));
        if (tr == null) {
            text(g, tr("os.retrotech.phone.music.none"), tx, y + h / 2 - 4, WHITE, true, w - cs - 12);
            return;
        }
        text(g, tr.title(), tx, y + h / 2 - 4, WHITE, true, tw);
        int bx = x + w - 38, by = y + h / 2 - 6;
        button(g, OsAtlas.G_PREV, bx, by, mx, my, MusicPlayer::prev);
        button(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, bx + 12, by, mx, my, MusicPlayer::toggle);
        button(g, OsAtlas.G_NEXT, bx + 24, by, mx, my, MusicPlayer::next);
    }

    private void button(GuiGraphics g, com.retrotech.client.os.Sprite s, int x, int y, int mx, int my, Runnable r) {
        boolean over = in(x, y, 12, 12, mx, my);
        if (over) disc(g, x, y, 12, 0x33FFFFFF);
        glyphCentered(g, s, x + 6, y + 6, WHITE);
        hits.add(new Hit(x, y, 12, 12, () -> {
            click(1.2F);
            r.run();
        }));
    }

    // ------------------------------------------------------------------ пункт управления
    private void setCc(boolean on) {
        if (on == cc) return;
        cc = on;
        if (on) ccAt = System.nanoTime();
        else ccCloseAt = System.nanoTime();
        click(on ? 1.5F : 1.3F);
    }

    private void controlCenter(GuiGraphics g, int mx, int my, float c) {
        fill(g, 0, 0, W, H, alphaOf(0xFF140F24, (int) (0xE0 * c)));
        com.retrotech.client.os.OsDraw.fade = c;
        g.pose().pushPose();
        g.pose().translate(0, Math.round(-18 * (1 - c)), 0);
        int imy = my + Math.round(18 * (1 - c));
        try {
            // связь: Wi-Fi, «Не беспокоить», тёмная тема, звук щелчков
            int x = 6, y = 16, s = 54;
            tile(g, x, y, s, s);
            toggle(g, x + 5, y + 5, OsAtlas.G_WIFI, !Desk.wifiOff(), BLUE, mx, imy, () -> Desk.wifi(Desk.wifiOff()));
            toggle(g, x + 29, y + 5, OsAtlas.G_MOON, Notifs.dnd(), PURPLE, mx, imy, Notifs::cycleDnd);
            toggle(g, x + 5, y + 29, OsAtlas.G_APPEARANCE, Theme.dark, 0xFF3A3A44, mx, imy, () -> set(OsConfig.APPEARANCE, Theme.dark ? 0 : 1));
            toggle(g, x + 29, y + 29, OsAtlas.G_SPEAKER, OsConfig.CLICKS.get(), ORANGE, mx, imy, () -> set(OsConfig.CLICKS, !OsConfig.CLICKS.get()));
            // музыка
            int mx0 = 64;
            tile(g, mx0, y, s, s);
            Library.Track tr = MusicPlayer.current();
            text(g, tr != null ? tr.title() : tr("os.retrotech.phone.music"), mx0 + 5, y + 6, WHITE, true, s - 10);
            text(g, tr != null ? tr.artist() : "", mx0 + 5, y + 16, SOFT, false, s - 10);
            button(g, OsAtlas.G_PREV, mx0 + 5, y + 34, mx, imy, MusicPlayer::prev);
            button(g, MusicPlayer.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, mx0 + 21, y + 34, mx, imy, MusicPlayer::toggle);
            button(g, OsAtlas.G_NEXT, mx0 + 37, y + 34, mx, imy, MusicPlayer::next);
            // яркость и громкость — вертикальные ползунки
            int sy = y + s + 6, sh = 54;
            vslider(g, x, sy, 24, sh, (OsConfig.BRIGHTNESS.get() - 40) / 60F, OsAtlas.G_SUN, 1);
            vslider(g, x + 30, sy, 24, sh, OsConfig.VOLUME.get() / 100F, OsAtlas.G_SPEAKER, 2);
            // блокировка и «закрыть»
            square(g, mx0, sy, 24, 24, OsAtlas.G_LOCK, mx, imy, () -> {
                lockNow();
                click(0.9F);
            });
            square(g, mx0 + 30, sy, 24, 24, OsAtlas.G_X, mx, imy, Phone::close);
        } finally {
            g.pose().popPose();
            com.retrotech.client.os.OsDraw.fade = 1;
        }
        hits.add(0, new Hit(0, 0, W, H, () -> setCc(false)));             // мимо плиток — закрыть
    }

    private void tile(GuiGraphics g, int x, int y, int w, int h) {
        rect(g, x, y, w, h, 9, 0x2EFFFFFF);
        outline(g, x, y, w, h, 9, 0x26FFFFFF);
    }

    private void toggle(GuiGraphics g, int x, int y, com.retrotech.client.os.Sprite s, boolean on, int color, int mx, int my, Runnable r) {
        boolean over = in(x, y, 20, 20, mx, my);
        disc(g, x, y, 20, on ? color : over ? 0x59FFFFFF : 0x40FFFFFF);
        glyphCentered(g, s, x + 10, y + 10, WHITE);
        hits.add(new Hit(x, y, 20, 20, () -> {
            click(on ? 1.1F : 1.4F);
            r.run();
        }));
    }

    private void square(GuiGraphics g, int x, int y, int w, int h, com.retrotech.client.os.Sprite s, int mx, int my, Runnable r) {
        boolean over = in(x, y, w, h, mx, my);
        rect(g, x, y, w, h, 7, over ? 0x59FFFFFF : 0x40FFFFFF);
        glyphCentered(g, s, x + w / 2, y + h / 2, WHITE);
        hits.add(new Hit(x, y, w, h, r));
    }

    private void vslider(GuiGraphics g, int x, int y, int w, int h, float v, com.retrotech.client.os.Sprite s, int id) {
        v = Math.max(0, Math.min(1, v));
        rect(g, x, y, w, h, 9, 0x40FFFFFF);
        int fh = Math.round(h * v);
        if (fh > 0) {
            rect(g, x, y + h - fh, w, fh, 9, 0xF2FFFFFF, fh >= h - 4 ? ALL : BL | BR);
        }
        glyphCentered(g, s, x + w / 2, y + h - 9, v > 0.12F ? 0xFF6E6E73 : WHITE);
        hits.add(new Hit(x, y, w, h, () -> slider = id));
        sliderBox[id] = new int[] {x, y, w, h};
    }

    private final int[][] sliderBox = new int[3][];

    // ------------------------------------------------------------------ ввод
    void press(int mx, int my) {
        down = true;
        downX = mx;
        downY = my;
        slider = 0;
        appTouch = false;
        if (app != null && appValue() > 0.99F && !cc && !locked) {
            if (my < 13 && mx >= W - 50) {                                  // строка состояния справа — пункт управления
                setCc(true);
                return;
            }
            if (my >= H - 6) {                                              // полоска «домой»
                homeSwipe = true;
                return;
            }
            appTouch = true;
            app.press(mx, my);
            return;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x, h.y, h.w, h.h, mx, my)) {
                h.run.run();
                break;
            }
        }
        if (slider != 0) drag(mx, my);
    }

    void drag(int mx, int my) {
        if (appTouch && app != null) {
            app.drag(mx, my);
            return;
        }
        if (homeSwipe) {
            if (downY - my > 12) {
                homeSwipe = false;
                goHome();
            }
            return;
        }
        if (slider != 0 && sliderBox[slider] != null) {
            int[] b = sliderBox[slider];
            float v = 1 - (my - b[1]) / (float) b[3];
            v = Math.max(0, Math.min(1, v));
            if (slider == 1) OsConfig.BRIGHTNESS.set(Math.round(40 + v * 60));
            else OsConfig.VOLUME.set(Math.round(v * 100));
            return;
        }
        if (!down) return;
        // смахивания: вверх по блокировке — открыть, вниз от правого верха — пункт управления
        if (locked && downY - my > 18) {
            down = false;
            unlock();
        } else if (!locked && !cc && downY < 16 && downX > W / 2 && my - downY > 14) {
            down = false;
            setCc(true);
        } else if (cc && downY - my > 20) {
            down = false;
            setCc(false);
        }
    }

    void release(int mx, int my) {
        if (appTouch && app != null) app.release(mx, my);
        else if (homeSwipe) goHome();                                       // нажатие по полоске — тоже домой
        appTouch = homeSwipe = false;
        if (slider != 0) OsConfig.saveSoon();
        slider = 0;
        down = false;
    }

    private boolean appTouch, homeSwipe;

    boolean key(int key) {
        if (locked && (key == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE || key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER)) {
            unlock();
            return true;
        }
        if (app != null && !cc && !locked) return app.key(key);
        return false;
    }

    // ------------------------------------------------------------------ касание и звук
    private boolean pressedNow;

    void setPressed(boolean p) {
        pressedNow = p;
    }

    /** Курсор телефона — мягкий кружок, как касание пальцем. */
    private void touch(GuiGraphics g, double fx, double fy) {
        if (fx < -100) return;
        int x = (int) Math.floor(fx), y = (int) Math.floor(fy);
        g.pose().pushPose();
        g.pose().translate((float) (fx - x), (float) (fy - y), 0);
        int d = pressedNow ? 7 : 9;
        disc(g, x - d / 2, y - d / 2, d, pressedNow ? 0x8CFFFFFF : 0x59FFFFFF);
        outline(g, x - d / 2, y - d / 2, d, d, d / 2, 0x40000000);
        g.pose().popPose();
    }

    private static <T> void set(net.neoforged.neoforge.common.ModConfigSpec.ConfigValue<T> v, T value) {
        v.set(value);
        OsConfig.saveSoon();
    }

    private static int alphaOf(int c, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF);
    }

    static void click(float pitch) {
        if (!OsConfig.CLICKS.get()) return;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.18F));
    }
}
