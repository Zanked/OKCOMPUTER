package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.music.Library;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Desk;
import com.retrotech.client.os.Notifs;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.client.os.Glass;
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
    private final PhoneTaxi taxi = new PhoneTaxi();
    private final PhoneCars cars = new PhoneCars();
    private final PhoneMessages msgs = new PhoneMessages();
    private final PhoneNotes notes = new PhoneNotes();
    private final PhoneStore store;
    private final PhoneCat cat;
    private final GameBlocks blocks;
    private final GameBird bird;
    private final GameSnake snake;
    private final PhonePuzzle mines = new PhonePuzzle(new com.retrotech.client.puzzle.PocketMines()), sudoku = new PhonePuzzle(new com.retrotech.client.puzzle.PocketSudoku());
    private final PhoneEnglish english = new PhoneEnglish();
    private final PhoneJigsaw jigsaw = new PhoneJigsaw();
    private final PhonePuzzle tiles = new PhonePuzzle(new com.retrotech.client.puzzle.PlayPocket("tiles")), sweets = new PhonePuzzle(new com.retrotech.client.puzzle.PlayPocket("sweets")),
            cards = new PhonePuzzle(new com.retrotech.client.puzzle.PlayPocket("cards"));
    private final PhonePhotos photos;
    private final PhoneSettings settings;
    private final PhoneHome homeScreen;
    /** Щелчки включены (из настроек этого телефона; обновляется каждый кадр). */
    private static boolean clicksOn = true;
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
        this.settings = new PhoneSettings(color, this);
        this.homeScreen = new PhoneHome(this, color);
        this.store = new PhoneStore(color, this);
        this.cat = new PhoneCat(color);
        this.blocks = new GameBlocks(color);
        this.bird = new GameBird(color);
        this.snake = new GameSnake(color);
        this.photos = new PhonePhotos(color);
        scanMusic();
    }

    /** Медиатека телефона читается сама (папка .minecraft/paranoid/music) — компьютер включать не нужно. */
    private static boolean scanned;

    static void scanMusic() {
        if (Library.scanning()) return;
        if (!scanned || Library.get().tracks.isEmpty()) {
            scanned = true;
            Library.rescan();
        }
    }

    private PhonePrefs.P prefs() {
        return PhonePrefs.get(color);
    }

    /** Открыть приложение по id из раскладки («a:music» и т. п.), вырастая из прямоугольника. */
    void openById(String id, int x, int y, int w, int h) {
        if (!PhonePrefs.installed(prefs(), id)) {                       // приложения ещё нет — его страница в PearStore
            store.show(id);
            openApp(store, x, y, w, h);
            return;
        }
        PhoneApp a = switch (id) {
            case "a:phone" -> calls;
            case "a:music" -> music;
            case "a:bank" -> bank;
            case "a:taxi" -> taxi;
            case "a:cars" -> cars;
            case "a:msgs" -> msgs;
            case "a:notes" -> notes;
            case "a:store" -> store;
            case "a:cat" -> cat;
            case "a:blocks" -> blocks;
            case "a:bird" -> bird;
            case "a:snake" -> snake;
            case "a:mines" -> mines;
            case "a:sudoku" -> sudoku;
            case "a:english" -> english;
            case "a:jigsaw" -> jigsaw;
            case "a:tiles" -> tiles;
            case "a:sweets" -> sweets;
            case "a:cards" -> cards;
            case "a:photos" -> photos;
            case "a:settings" -> settings;
            default -> null;
        };
        if (a != null) openApp(a, x, y, w, h);
    }

    /** «Открыть» в PearStore: магазин закрывается, приложение вырастает из центра. */
    void launchFromStore(String id) {
        if (app == null) return;
        app = null;
        closingApp = null;
        appAt = -1;
        openById(id, W / 2 - 10, H / 2 - 10, 20, 20);
    }

    /** Из меню экрана «Домой»: сразу в «Настройки» → «Обои». */
    void openWallpapers() {
        settings.showWallpapers();
        openApp(settings, W / 2 - 10, H / 2 - 10, 20, 20);
    }

    /** Из «Настроек»: закрыть их и включить правку экрана «Домой». */
    void editHome() {
        goHome();
        homeScreen.setEditing(true);
    }

    /** Идёт вызов — сразу экран звонка (как в iOS: поверх блокировки и любого приложения). */
    private void callTakeover() {
        if (!ClientCalls.busy() || app == calls && !locked) return;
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
        store.tick();
        PhonePrefs.P p = prefs();
        boolean d = p.appearance == 1;
        if (p.appearance == 2) {
            long t = Math.floorMod(mc.level.getDayTime(), 24000L);
            d = t >= 12500 && t < 23500;
        }
        Theme.set(d, p.accent);
        Object[] glassWas = Glass.phone(p.glass, p.tint, wallIndex(p.wall));
        photoWall = p.photoWall == null ? null : com.retrotech.client.camera.Photos.wall(p.photoWall);
        if (photoWall != null) Glass.overrideBlur(photoWall[1]);
        MusicPlayer.phoneVolume = PhonePrefs.volume();
        clicksOn = p.clicks;
        try {
            frame(g, mx, my, fx, fy, p);
            g.pose().pushPose();
            g.pose().translate(0, 0, 900);
            com.retrotech.api.OsGuests.draw(g, PhoneView.W, PhoneView.H, true);
            g.pose().popPose();
        } finally {
            Glass.restore(glassWas);
            Theme.update();
            PhonePrefs.tick();
        }
    }

    private static int wallIndex(String wall) {
        for (int i = 0; i < OsAtlas.WALLPAPERS.length; i++) if (OsAtlas.WALLPAPERS[i].equals(wall)) return i;
        return 0;
    }

    private void frame(GuiGraphics g, int mx, int my, double fx, double fy, PhonePrefs.P p) {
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
        else if (Notifs.PHONE.unread() > 0) Notifs.PHONE.readAll();            // телефон разблокирован — увидели
        if (c > 0) controlCenter(g, mx, my, c);
        boolean dark = shown != null && a > 0.5F && shown.lightStatus() && c < 0.5F && !locked;
        if (!(homeScreen.editing && shown == null && !locked)) statusBar(g, mx, my, c, dark);
        // яркость телефона — затемнение поверх всего
        int dim = (int) ((100 - p.brightness) * 0.0055F * 255);
        if (dim > 0) fill(g, 0, 0, W, H, alphaOf(0xFF000000, dim));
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
        if (a == music) scanMusic();                                    // добавили песни — подхватим
        app = a;
        closingApp = null;
        appFrom = new int[] {x, y, w, h};
        appAt = System.nanoTime();
        click(1.5F);
    }

    void goHome() {
        if (app == null) return;
        if (app instanceof PhonePuzzle) com.retrotech.client.puzzle.PuzzleStore.saveAll();
        if (app == english) english.hide();
        if (app == jigsaw) jigsaw.hide();
        closingApp = app;
        app = null;
        appAt = System.nanoTime();
        click(1.2F);
    }

    /** Приложение растёт из своего значка во весь экран (и сжимается обратно). */
    private void appFrame(GuiGraphics g, PhoneApp a, float t, int mx, int my) {
        // один масштаб по обеим осям (без сплющивания), центр плавно едет от значка к центру экрана
        float s0 = Math.min(appFrom[2] / (float) W, appFrom[3] / (float) H);
        float s = s0 + (1 - s0) * t;
        float cx = appFrom[0] + appFrom[2] / 2F, cy = appFrom[1] + appFrom[3] / 2F;
        float ccx = cx + (W / 2F - cx) * t, ccy = cy + (H / 2F - cy) * t;
        float x = ccx - W * s / 2, y = ccy - H * s / 2;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(s, s, 1);
        float was = com.retrotech.client.os.OsDraw.fade;
        // при закрытии приложение тает быстрее, чем сжимается — под ним проступает значок
        com.retrotech.client.os.OsDraw.fade = app != null ? Math.min(1, t * 1.6F) : Math.max(0, Math.min(1, (t - 0.25F) / 0.6F));
        try {
            a.render(g, t > 0.99F ? mx : -999, my);
        } finally {
            com.retrotech.client.os.OsDraw.fade = was;
            g.pose().popPose();
        }
    }

    /** Кнопка «Домой» под экраном: разбудить, закрыть пункт управления, выйти из приложения или из правки. */
    void homeButton() {
        var mc = Minecraft.getInstance();
        mc.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 0.8F, 0.25F));
        if (locked) {
            unlock();
            return;
        }
        if (cc) {
            setCc(false);
            return;
        }
        if (app != null) {
            goHome();
            return;
        }
        homeScreen.back();
    }

    boolean back() {
        if (cc) {
            setCc(false);
            return true;
        }
        if (app == null && !locked && homeScreen.back()) return true;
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
        else if (onHome()) homeScreen.scroll(delta);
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

    /** Обои из «Фото» на этот кадр: {обои, размытые} или null. */
    private net.minecraft.resources.ResourceLocation[] photoWall;

    /** Полоса обоев y0..y1 (чтобы прокручиваемое уходило под неподвижный верх). */
    void wallpaperStrip(GuiGraphics g, int y0, int y1) {
        int h = y1 - y0;
        if (h <= 0) return;
        if (photoWall != null) blit(g, photoWall[0], 0, y0, W, h, 116, y0 * 2, 248, h * 2, 480, 320);
        else blit(g, tex("wall_" + prefs().wall), 0, y0, W, h, 116, y0 * 2, 248, h * 2, 480, 320);
    }

    private void wallpaper(GuiGraphics g) {
        // портретный кусок обоев компьютера (480x320): середина 248x320 → 124x160
        if (photoWall != null) blit(g, photoWall[0], 0, 0, W, H, 116, 0, 248, 320, 480, 320);
        else blit(g, tex("wall_" + prefs().wall), 0, 0, W, H, 116, 0, 248, 320, 480, 320);
    }

    boolean taxiShown() {
        return app != null && app == taxi;
    }

    // ------------------------------------------------------------------ строка состояния
    private void statusBar(GuiGraphics g, int mx, int my, float c, boolean dark) {
        var level = Minecraft.getInstance().level;
        int fg = dark ? 0xFF1D1D1F : WHITE, soft = dark ? 0x991D1D1F : SOFT;
        if (locked && unlockAt < 0) text(g, "PearNet", 6, 3, soft, false, 50);
        else text(g, WorldInfo.clock(level), 6, 3, fg, true, 50);
        // справа: сигнал, Wi-Fi, батарея
        // три значка с равными промежутками; сеть и Wi-Fi одной высоты (строки 4..9), батарея по центру той же линии
        int x = W - 6 - 14;
        battery(g, x, 4, fg);
        x -= 4 + OsAtlas.G_WIFI.w();
        glyph(g, OsAtlas.G_WIFI, x, 4, prefs().wifi ? fg : (fg & 0x55FFFFFF));
        x -= 4 + 11;
        for (int i = 0; i < 4; i++) fill(g, x + i * 3, 10 - (3 + i), 2, 3 + i, fg);
        if (!locked) {                                                     // правый верх — пункт управления
            hits.add(new Hit(W - 50, 0, 50, 13, () -> setCc(!cc)));
        }
    }

    /** Батарея 14x6 — той же высоты, что сеть и Wi-Fi. */
    private void battery(GuiGraphics g, int x, int y, int fg) {
        outline(g, x, y, 13, 6, 2, (fg & 0xCCFFFFFF));
        fill(g, x + 13, y + 2, 1, 2, (fg & 0xCCFFFFFF));
        fill(g, x + 2, y + 2, 9, 2, fg);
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
            // уведомления: до двух последних. Время — под значком: рядом с заголовком ему не хватает места
            List<Notifs.Notif> list = prefs().lockNotes ? Notifs.PHONE.all().stream().filter(n -> !n.read).toList() : List.of();
            int ny = dy + 67;
            for (int i = 0; i < Math.min(2, list.size()); i++) {
                Notifs.Notif n = list.get(i);
                List<String> body = n.body.isEmpty() ? List.of() : Wrap.clamp(n.body.replace('\n', ' '), W - 40, false, 2);
                int h = body.size() > 1 ? 33 : 29;
                rect(g, 5, ny, W - 10, h, 6, 0x59201038);                      // тёмное стекло: белый текст читается на любых обоях
                rect(g, 5, ny, W - 10, h, 6, 0x26FFFFFF);
                outline(g, 5, ny, W - 10, h, 6, 0x40FFFFFF);
                com.retrotech.client.os.Glass.appIcon(g, n.icon, 10, ny + 4, 0.5F);       // значок приложения 14 px
                String ago = Notifs.agoShort(n.at);
                if (ago.isEmpty()) disc(g, 15, ny + 21, 4, 0xFF7CF29A);                    // только что — зелёная точка
                else textCentered(g, ago, 17, ny + 20, SOFT, false, 20);
                int ty = ny + (body.size() > 1 ? 3 : body.isEmpty() ? 11 : 6);
                text(g, n.title.isEmpty() ? n.app : n.title, 30, ty, WHITE, true, W - 40);
                for (String line : body) text(g, line, 30, ty += 10, SOFT, false, W - 40);
                ny += h + 2;
            }
            // подсказка и полоска «домой»
            float pulse = 0.6F + 0.4F * (float) Math.sin((System.nanoTime() - openedAt) / 4e8);
            textCentered(g, tr("os.retrotech.phone.unlock"), W / 2, dy + H - 20, alphaOf(WHITE, (int) (0xCC * pulse)), false, W - 10);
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
        homeScreen.reset();
    }

    // ------------------------------------------------------------------ домашний экран
    private void home(GuiGraphics g, int mx, int my, float u) {
        // виджеты «приезжают» чуть из глубины, пока уходит блокировка
        float z = locked ? u : 1;
        com.retrotech.client.os.OsDraw.fade = z;
        g.pose().pushPose();
        float s = 0.92F + 0.08F * z;
        g.pose().translate(W / 2F, H / 2F, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-W / 2F, -H / 2F, 0);
        try {
            homeScreen.render(g, mx, my);
        } finally {
            g.pose().popPose();
            com.retrotech.client.os.OsDraw.fade = 1;
        }
    }

    /** Сейчас виден и принимает касания экран «Домой». */
    private boolean onHome() {
        return !locked && !cc && ccAt < 0 && app == null && closingApp == null;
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
        fill(g, 0, 0, W, H, alphaOf(0xFF140F24, (int) (0xFF * c)));
        com.retrotech.client.os.OsDraw.fade = c;
        g.pose().pushPose();
        g.pose().translate(0, Math.round(-18 * (1 - c)), 0);
        int imy = my + Math.round(18 * (1 - c));
        try {
            // связь: Wi-Fi, «Не беспокоить», тёмная тема, звук щелчков
            int x = 6, y = 16, s = 54;
            tile(g, x, y, s, s);
            PhonePrefs.P p = prefs();
            toggle(g, x + 5, y + 5, OsAtlas.G_WIFI, p.wifi, BLUE, mx, imy, () -> {
                p.wifi = !p.wifi;
                PhonePrefs.save();
            });
            toggle(g, x + 29, y + 5, OsAtlas.G_MOON, Notifs.PHONE.dnd(), PURPLE, mx, imy, () -> Notifs.PHONE.setDnd(Notifs.PHONE.dnd() ? 0 : 3));
            boolean dk = Theme.dark;
            toggle(g, x + 5, y + 29, OsAtlas.G_APPEARANCE, dk, 0xFF3A3A44, mx, imy, () -> {
                p.appearance = dk ? 0 : 1;
                PhonePrefs.save();
            });
            toggle(g, x + 29, y + 29, OsAtlas.G_SPEAKER, p.clicks, ORANGE, mx, imy, () -> {
                p.clicks = !p.clicks;
                PhonePrefs.save();
            });
            // музыка
            int mx0 = 64;
            tile(g, mx0, y, s, s);
            Library.Track tr = Tunes.current();
            text(g, tr != null ? tr.title() : tr("os.retrotech.phone.music"), mx0 + 5, y + 6, WHITE, true, s - 10);
            text(g, tr != null ? tr.artist() : "", mx0 + 5, y + 16, SOFT, false, s - 10);
            button(g, OsAtlas.G_PREV, mx0 + 5, y + 34, mx, imy, Tunes::prev);
            button(g, Tunes.playing() ? OsAtlas.G_PAUSE : OsAtlas.G_PLAY, mx0 + 21, y + 34, mx, imy, Tunes::toggle);
            button(g, OsAtlas.G_NEXT, mx0 + 37, y + 34, mx, imy, Tunes::next);
            // яркость и громкость — вертикальные ползунки
            int sy = y + s + 6, sh = 54;
            vslider(g, x, sy, 24, sh, (p.brightness - 40) / 60F, OsAtlas.G_SUN, 1);
            vslider(g, x + 30, sy, 24, sh, PhonePrefs.volume() / 100F, OsAtlas.G_SPEAKER, 2);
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
        appTouch = homeTouch = false;
        if (app != null && appValue() > 0.99F && !cc && !locked) {
            if (my < 13 && mx >= W - 50) {                                  // строка состояния справа — пункт управления
                setCc(true);
                return;
            }
            appTouch = true;
            app.press(mx, my);
            return;
        }
        if (onHome()) {
            if (my < 13 && mx >= W - 50 && !homeScreen.busy()) {           // строка состояния справа — пункт управления
                setCc(true);
                return;
            }
            homeTouch = true;
            homeScreen.press(mx, my);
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
        if (homeTouch) {
            homeScreen.drag(mx, my);
            // смахивание вниз от правого верха — пункт управления (если не правим экран)
            if (!homeScreen.busy() && downY < 16 && downX > W / 2 && my - downY > 14) {
                homeTouch = false;
                homeScreen.release(-999, -999);
                setCc(true);
            }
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
            if (slider == 1) prefs().brightness = Math.round(40 + v * 60);
            else {
                PhonePrefs.setVolume(Math.round(v * 100));
                MusicPlayer.phoneVolume = PhonePrefs.volume();
            }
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
        else if (homeTouch) homeScreen.release(mx, my);
        else if (homeSwipe) goHome();                                       // нажатие по полоске — тоже домой
        appTouch = homeSwipe = homeTouch = false;
        if (slider != 0) PhonePrefs.save();
        slider = 0;
        down = false;
    }

    private boolean appTouch, homeSwipe, homeTouch;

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

    private static int alphaOf(int c, int a) {
        return (Math.max(0, Math.min(255, a)) << 24) | (c & 0xFFFFFF);
    }

    static void click(float pitch) {
        if (!clicksOn) return;
        Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.18F));
    }
}
