package com.retrotech.games.engine;

import static com.retrotech.games.engine.Motion.ease;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.Host.Score;
import com.retrotech.games.engine.Host.Snd;
import java.util.List;
import java.util.Random;

/**
 * Общее для всех игр с дисков: заставка, справка, рекорды, пауза, итоги, шторка между экранами, лапа-курсор, ввод и ход
 * времени. Сама игра дописывает правила, сцену и свой интерфейс. Рисует через {@link Stage}, всё остальное спрашивает у
 * {@link Host}, поэтому один и тот же код работает и в Minecraft, и в проверках без него.
 */
public abstract class Shell {
    public enum Screen { TITLE, HELP, RECORDS, SELECT, GARAGE, LOBBY, ROOM, INTRO, RUN, CLEAR, SUMMARY, LOST, OVER }

    protected static final int GREEN = 0xFF5DB86A, PINK = 0xFFF2688A, BLUE = 0xFF5A9CE0, GREY = 0xFF8E82AE, AMBER = 0xFFE8A02E, RED = 0xFFD8405C;
    protected static final int GOOD = 0xFF3FA85A, MONEY = 0xFFB8741A, SOFT = 0xFF8A74A8;

    /** Строка в итогах: название, значение, цвет значения. */
    public record Row(String name, String value, int color) {}

    protected final Host host;
    protected final Ui ui = new Ui();
    protected final Fx flat = new Fx();
    protected final Cam cam = new Cam();
    protected final Random rnd;
    protected Screen screen = Screen.TITLE;
    /** Сколько секунд длится экран; вся игра; полёт камеры на заставке. */
    protected float at, time, orbitT;
    protected float mx = -999, my = -999;
    protected boolean paused;
    private boolean closing, submitted;
    private float press;
    /** Место в таблице диска после забега. */
    protected int place;
    /** Звёзды итогов: сколько заслужили и сколько уже показали. */
    protected int stars, starsShown;
    /** Шторка: −1 — нет, 0..1 — закрывается и открывается; посередине под ней меняется сцена. */
    private float wipe = -1;
    private Runnable under;
    private final int[] drip = new int[60];

    protected Shell(Host host, long seed) {
        this.host = host;
        rnd = new Random(seed);
        ui.onClick = () -> host.sound(Snd.CLICK, 0.6F, 1);
        for (int i = 0; i < drip.length; i++) drip[i] = 6 + rnd.nextInt(34);
    }

    // ------------------------------------------------------------------ что своё у каждой игры
    /** Вернуться на заставку: подготовить её сцену и вызвать go(TITLE). */
    protected abstract void title();

    /** Новый забег с первого уровня. */
    protected abstract void start();

    /** Следующий уровень. */
    protected abstract void next();

    /** Шаг времени (не больше 1/30 с); на паузе не вызывается. */
    protected abstract void tick(float dt);

    /** Поставить камеру и нарисовать сцену. */
    protected abstract void scene(Stage st);

    /** Интерфейс поверх сцены, пока идёт игра. */
    protected abstract void drawPlay();

    protected abstract void drawSummary();

    protected abstract void drawOver();

    /** Картинка к строке справки; место 44x34. */
    protected abstract void helpIcon(int i, int x, int y);

    protected abstract Spr logo();

    /** Щелчок во время игры; true — забрали. */
    protected abstract boolean clicked(double x, double y);

    /** Клавиша игры (коды {@link Keys}); live — идёт игра, можно действовать. true — это её клавиша. */
    protected abstract boolean key(int code, boolean live);

    protected abstract Host.Track track();

    /** Счёт и уровень забега для таблицы рекордов; 0 монет — записывать нечего. */
    protected abstract int score();

    protected abstract int level();

    /** «Играть» на заставке: сразу забег или сперва свой экран выбора. */
    protected void play() {
        wipe(this::start);
    }

    /** Свои экраны игры: выбор забега и гараж. */
    protected void drawSelect() {}

    protected void drawGarage() {}

    /** Игра с друзьями: список комнат и своя комната. */
    protected void drawLobby() {}

    protected void drawRoom() {}

    /** Куда вернуться с этого экрана по Esc. */
    protected Screen behind(Screen s) {
        return s == Screen.GARAGE ? Screen.SELECT : Screen.TITLE;
    }

    /** По сети время не остановить: пауза — только меню поверх игры. */
    protected boolean freezes() {
        return true;
    }

    /** Отпустили клавишу. */
    protected void released(int code) {}

    /** Программу закрывают прямо сейчас: своё сохранить до рекорда. */
    protected void stopping() {}

    /** Кончик лапы-курсора: картинка и её точка. */
    protected Spr paw() {
        return Art.PAW_CREAM;
    }

    protected int pawX() {
        return Art.PAW_CREAM_X;
    }

    protected int pawY() {
        return Art.PAW_CREAM_Y;
    }

    /** Насколько лапа плотная: игра делает её прозрачнее, когда она заслоняет важное. */
    protected float pawSolid() {
        return 1;
    }

    // ------------------------------------------------------------------ переходы между экранами
    protected final void go(Screen s) {
        screen = s;
        at = 0;
        ui.unfocus();
    }

    protected final void wipe(Runnable r) {
        if (wipe >= 0) return;
        wipe = 0;
        under = r;
        for (int i = 0; i < drip.length; i++) drip[i] = 6 + rnd.nextInt(34);
        host.sound(Snd.WHOOSH, 0.7F, 0.8F);
    }

    /** Начат новый забег: результат ещё не записан. */
    protected final void fresh() {
        submitted = false;
    }

    /** Забег окончен (проиграли или вышли): результат — на диск, один раз. */
    protected final void submit() {
        if (submitted || score() <= 0) return;
        submitted = true;
        place = 1;
        for (Score s : host.records()) if (s.coins() >= score()) place++;
        host.submit(score(), level());
    }

    protected final boolean running() {
        return screen == Screen.INTRO || screen == Screen.RUN || screen == Screen.CLEAR || screen == Screen.SUMMARY;
    }

    /** Можно действовать: идёт игра, ничего её не закрывает. */
    protected final boolean live() {
        return screen == Screen.RUN && !paused && wipe < 0;
    }

    /** Программу закрывают: сохранить, что успели. */
    public final void leave() {
        stopping();
        if (running() || screen == Screen.LOST) submit();
    }

    public final boolean finished() {
        return closing;
    }

    public final void pause() {
        if (running() && !paused && wipe < 0) {
            paused = true;
            ui.unfocus();
        }
    }

    /** Окно игры не на виду: поставить паузу, если это никому не мешает. */
    public final void idle() {
        if (freezes()) pause();
    }

    public final void keyUp(int code) {
        released(code);
    }

    /** Клавиша паузы: поставить или снять. */
    public final void pauseKey() {
        if (paused) paused = false;
        else pause();
    }

    // ------------------------------------------------------------------ ввод
    /** Нажали клавишу (коды {@link Keys}). */
    public final void keyDown(int code) {
        if (key(code, live())) return;
        switch (code) {
            case Keys.UP, Keys.LEFT -> step(-1);
            case Keys.DOWN, Keys.RIGHT, Keys.TAB -> step(1);
            case Keys.ENTER, Keys.PAD_ENTER, Keys.SPACE -> enter();
            case 'P' -> pauseKey();
            case 'M' -> music();
            default -> {}
        }
    }

    public final void click(double x, double y) {
        mx = (float) x;
        my = (float) y;
        press = 1;
        if (live()) {
            if (onPause(x, y)) {
                host.sound(Snd.CLICK, 0.6F, 1);
                pause();
                return;
            }
            if (clicked(x, y)) return;
        }
        if (wipe < 0) ui.clicked();
    }

    /** Кнопка паузы под левой плашкой. */
    private boolean onPause(double x, double y) {
        return x >= 4 && y >= pauseY() - 2 && x < 26 && y < pauseY() + 18;
    }

    /** Где кнопка паузы: под левой плашкой. */
    protected int pauseY() {
        return 31;
    }

    public final void step(int d) {
        ui.step(d);
    }

    public final void enter() {
        if (wipe < 0) ui.entered();
    }

    /** Esc; false — программу пора закрыть. */
    public final boolean escape() {
        if (wipe >= 0) return true;
        if (paused) {
            paused = false;
            return true;
        }
        switch (screen) {
            case TITLE -> {
                return false;
            }
            case HELP, RECORDS, SELECT, GARAGE, LOBBY, ROOM -> go(behind(screen));
            case OVER -> wipe(this::title);
            case LOST -> {}
            default -> pause();
        }
        return true;
    }

    public final void music() {
        host.flag("music", true, !host.flag("music", true));
    }

    // ------------------------------------------------------------------ кадр
    private void update(float dt) {
        time += dt;
        press = Math.max(0, press - dt * 7);
        if (wipe >= 0) {
            float was = wipe;
            wipe += dt / 0.95F;
            if (was < 0.5F && wipe >= 0.5F && under != null) {
                Runnable r = under;
                under = null;
                r.run();
            }
            if (wipe >= 1) wipe = -1;
        }
        if (paused && freezes()) return;
        at += dt;
        orbitT += dt;
        flat.update(dt);
        tick(dt);
    }

    /** Кадр: mx, my — мышь в пикселях экрана (−999 — мимо), dt — секунд с прошлого кадра. */
    public final void frame(Stage st, double mouseX, double mouseY, float dt) {
        mx = (float) mouseX;
        my = (float) mouseY;
        dt = Math.min(dt, 0.25F);
        do {                                                  // при подвисании — мелкими шагами, чтобы ничего не проскочить
            float d = Math.min(dt, 1 / 30F);
            update(d);
            dt -= d;
        } while (dt > 1e-4F);
        host.music(host.flag("music", true) ? track() : null);
        scene(st);
        boolean covered = !paused && wipe >= 0;
        ui.begin(st, covered ? -999 : mx, covered ? -999 : my, time);
        switch (screen) {
            case TITLE -> drawTitle();
            case HELP -> drawHelp();
            case RECORDS -> drawRecords();
            case SELECT -> drawSelect();
            case GARAGE -> drawGarage();
            case LOBBY -> drawLobby();
            case ROOM -> drawRoom();
            case SUMMARY -> drawSummary();
            case OVER -> drawOver();
            default -> drawPlay();
        }
        flat.draw2(st);
        if (paused) drawPause();
        if (wipe >= 0) drawWipe(wipe);
        cursor();
        ui.end();
    }

    private void cursor() {
        if (mx < -900) return;
        float dy = press > 0.4F ? 2 : 0;
        ui.sprite(paw(), Math.round(mx) - pawX(), Math.round(my) - pawY() + dy, alpha(WHITE, live() ? pawSolid() : 1));
    }

    /** Глазурь стекает сверху и уходит вниз; t — 0..1. */
    protected void drawWipe(float t) {
        int n = drip.length, w = Cam.W / n;
        float a = ease(t / 0.48F), b = ease((t - 0.52F) / 0.48F);
        for (int i = 0; i < n; i++) {
            float bottom = a * (Cam.H + 46) - (1 - a) * 6 - drip[i] * (t < 0.48F ? 1 : 0), top = b * (Cam.H + 46) - drip[(i * 7 + 11) % n];
            if (b <= 0) top = -4;
            if (bottom <= top) continue;
            ui.fill(i * w, top, w, bottom - top, 0xFFFF9CC0);
            ui.fill(i * w + 1, bottom, w - 2, 2, 0xFFF288B0);
            ui.fill(i * w + 2, bottom + 2, w - 4, 1, 0xFFE87AA6);
            if (i % 3 == 0) ui.fill(i * w + 2, Math.max(top, bottom - 26), 2, Math.min(18, bottom - top), 0xFFFFD0E0);
            if (b > 0) ui.fill(i * w + 1, top - 2, w - 2, 2, 0xFFFFB9D2);
        }
    }

    // ------------------------------------------------------------------ мелочи для игр
    /** Один вариант из перечисленных через «|». */
    protected final String pick(String key) {
        String[] s = host.tr(key).split("\\|");
        return s[rnd.nextInt(s.length)];
    }

    protected final void confetti(int n) {
        int[] c = {0xFFFF6F91, 0xFFFFD23F, 0xFF7CE08C, 0xFF6FB6F2, 0xFFB48CF0, 0xFFFFFFFF};
        for (int i = 0; i < n; i++)
            flat.add(Fx.CONFETTI, rnd.nextInt(Cam.W), -10 - rnd.nextInt(90), 0, (rnd.nextFloat() - 0.5F) * 60, 60 + rnd.nextFloat() * 60, 0, 2.6F + rnd.nextFloat() * 1.4F, c[i % c.length], -110);
    }

    protected final void pauseButton() {
        ui.plate(6, pauseY(), 17, 15, onPause(ui.mx, ui.my) ? 0xE08C7BD8 : 0xBE22183C);
        ui.sprite(Art.PAUSE, 12, pauseY() + 4);
    }

    /** Лента с надписью через весь экран: въезжает слева, уезжает вправо. */
    protected final void banner(String big, String small, float t, float life, int color) {
        banner(big, small, t, life, color, 36);
    }

    protected final void banner(String big, String small, float t, float life, int color, int y) {
        float in = ease(t / 0.28F), out = ease((t - life + 0.3F) / 0.3F), x = (in - 1 + out) * Cam.W;
        if (in <= 0 || out >= 1) return;
        ui.ox = Math.round(x);
        ui.fill(0, y + 4, Cam.W, 48, 0xDA22183C);
        ui.fill(0, y, Cam.W, 4, color);
        ui.fill(0, y + 52, Cam.W, 4, color);
        for (int i = 0; i < Cam.W; i += 8) {
            ui.fill(i + 1, y + 4, 5, 2, color);
            ui.fill(i + 2, y + 6, 3, 1, color);
        }
        int k = width(big, true) * 2 < Cam.W - 30 ? 2 : 1;
        ui.title(big, Cam.W / 2F, k == 2 ? y + 12 : y + 16, k, WHITE, mix(color, 0xFF2A1040, 0.55F));
        ui.fit(small, Cam.W / 2F, y + 37, Cam.W - 30, GOLD, SHADE, true);
        ui.ox = 0;
    }

    // ------------------------------------------------------------------ заставка
    private void drawTitle() {
        Spr logo = logo();
        float bob = 2 * (float) Math.sin(time * 1.6F);
        ui.sprite(logo, (Cam.W - logo.w()) / 2F, Math.round(10 + bob));
        for (int i = 0; i < 12; i++) ui.fill(0, 236 + i * 7, Cam.W, 7, 10 + i * 5 << 24 | 0x22103C);     // снизу темнее — под кнопками
        int y = 236;
        if (ui.button(Cam.W / 2 - 74, y, 148, 24, host.tr("title.play"), PINK, Art.PLAY)) play();
        if (ui.button(Cam.W / 2 - 168, y + 31, 108, 20, host.tr("title.records"), AMBER, null)) go(Screen.RECORDS);
        if (ui.button(Cam.W / 2 - 54, y + 31, 108, 20, host.tr("title.help"), BLUE, null)) go(Screen.HELP);
        if (ui.button(Cam.W / 2 + 60, y + 31, 108, 20, host.tr("title.exit"), GREY, null)) closing = true;
        toggles();
        List<Score> rec = host.records();
        String s = rec.isEmpty() ? host.tr("title.none") : host.tr("title.best", rec.get(0).coins(), rec.get(0).name());
        int w = width(s, false) + 22;
        ui.plate((Cam.W - w) / 2F, 297, w, 15);
        ui.sprite(Art.CROWN, (Cam.W - w) / 2F + 5, 302);
        ui.text(s, (Cam.W - w) / 2F + 18, 300, WHITE, SHADE, false);
    }

    /** Музыка и звук: две маленькие кнопки в углу. */
    private void toggles() {
        boolean m = host.flag("music", true), s = host.flag("sound", true);
        if (ui.button(Cam.W - 30, 8, 22, 20, "", m ? 0xFF8C7BD8 : GREY, m ? Art.NOTE : Art.NOTE_OFF)) host.flag("music", true, !m);
        if (ui.button(Cam.W - 58, 8, 22, 20, "", s ? 0xFF8C7BD8 : GREY, s ? Art.BELL : Art.BELL_OFF)) host.flag("sound", true, !s);
    }

    /** Лист бумаги с цветной шапкой, выезжает снизу; после содержимого вернуть ui.oy = 0. */
    protected final void sheet(int w, int h, String title, int color) {
        ui.fill(0, 0, Cam.W, Cam.H, 0x6622103C);
        float k = Math.min(1, at / 0.24F);
        ui.oy = Math.round((1 - k) * (1 - k) * 60);
        int x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        ui.card(x, y, w, h, PAPER);
        ui.fill(x + 3, y + 3, w - 6, 19, color);
        ui.fill(x + 3, y + 3, w - 6, 1, mix(color, WHITE, 0.5F));
        ui.fill(x + 3, y + 22, w - 6, 1, mix(color, 0xFF000000, 0.25F));
        for (int i = x + 6; i < x + w - 8; i += 8) {
            ui.fill(i, y + 23, 5, 2, color);
            ui.fill(i + 1, y + 25, 3, 1, color);
        }
        ui.fit(title, Cam.W / 2F, y + 9, w - 20, WHITE, mix(color, 0xFF2A1040, 0.5F), true);
    }

    private void drawHelp() {
        int w = 332, h = 226, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("help"), BLUE);
        for (int i = 0; i < 4; i++) {
            int ry = y + 34 + i * 40;
            ui.fill(x + 10, ry, 44, 34, 0xFFEFE4F4);
            ui.fill(x + 10, ry, 44, 1, 0xFFD9CBE6);
            helpIcon(i, x + 10, ry);
            String[] rows = host.tr("help." + i).split("\n");
            for (int k = 0; k < rows.length; k++) ui.text(rows[k], x + 62, ry + (34 - rows.length * 11) / 2 + k * 11 + 1, k == 0 ? INK : 0xFF6E5F92, 0, false);
        }
        if (ui.button(Cam.W / 2 - 50, y + h - 28, 100, 20, host.tr("back"), GREY, null)) go(Screen.TITLE);
        ui.oy = 0;
    }

    private void drawRecords() {
        int w = 300, h = 206;
        sheet(w, h, host.tr("records"), AMBER);
        table((Cam.W - w) / 2 + 12, (Cam.H - h) / 2 + 34, w - 24);
        if (ui.button(Cam.W / 2 - 50, (Cam.H + h) / 2 - 28, 100, 20, host.tr("back"), GREY, null)) go(Screen.TITLE);
        ui.oy = 0;
    }

    /** Таблица рекордов диска. */
    private void table(int x, int y, int w) {
        List<Score> rec = host.records();
        for (int i = 0; i < 5; i++) {
            int ry = y + i * 26;
            Score s = i < rec.size() ? rec.get(i) : null;
            ui.fill(x, ry, w, 22, i % 2 == 0 ? 0xFFF3EAF6 : 0xFFFAF3EC);
            if (i < 3) ui.scaled(Art.CROWN, x + 14, ry + 11, 1, i == 0 ? WHITE : i == 1 ? 0xFFC8D0E4 : 0xFFE0A070);
            ui.text(Integer.toString(i + 1), x + 25, ry + 8, INK, 0, true);
            if (s == null) {
                ui.text("—", x + 42, ry + 7, MUTED, 0, false);
                continue;
            }
            ui.text(cut(s.name(), 100, false), x + 42, ry + 7, INK, 0, false);
            ui.text(host.tr("records.level", s.shift()), x + 148, ry + 7, SOFT, 0, false);
            String c = Integer.toString(s.coins());
            ui.text(c, x + w - 8 - width(c, true), ry + 8, MONEY, 0, true);
            ui.sprite(Art.COIN[0], x + w - 20 - width(c, true), ry + 7);
        }
    }

    // ------------------------------------------------------------------ итоги
    protected final void row(int x, int y, int w, String name, String value, int color) {
        for (int i = x + width(name, false) + 5; i < x + w - width(value, true) - 6; i += 3) ui.fill(i, y + 7, 1, 1, 0xFFC9B8D6);
        ui.text(name, x, y, INK, 0, false);
        ui.text(value, x + w - width(value, true), y, color, 0, true);
    }

    /** Звёзды загораются по одной; вызывать каждый шаг экрана итогов. */
    protected final void starsTick() {
        if (starsShown >= stars || at <= 0.55F + starsShown * 0.32F) return;
        host.sound(Snd.STAR, 0.8F, 1 + starsShown * 0.18F);
        int sx = Cam.W / 2 - 46 + starsShown * 46;
        for (int i = 0; i < 10; i++) {
            double a = i * 0.628;
            flat.add(Fx.PLUS, sx, 122, 0, (float) Math.cos(a) * 70, (float) Math.sin(a) * 70 - 20, 0, 0.5F, 0xFFFFF6C8, -160);
        }
        starsShown++;
    }

    /** Насколько уже досчитались монеты на экране итогов, 0..1. */
    protected final float counted() {
        return ease((at - 1.0F) / 0.9F);
    }

    /** Итоги уровня: звёзды, три строки, монеты и кнопка дальше. */
    protected final void summary(String title, int color, int total, String note, String go, Row a, Row b, Row c) {
        int w = 256, h = 206, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, title, color);
        for (int i = 0; i < 3; i++) {
            boolean on = i < starsShown;
            float k = on ? Math.min(1, (at - 0.55F - i * 0.32F) / 0.25F) : 1, s = on ? 1.6F - 0.6F * ease(k) : 1;
            Spr p = on ? Art.STAR_ON : Art.STAR_OFF;
            ui.scaled(p, Cam.W / 2F - 46 + i * 46, y + 48 - (i == 1 ? 4 : 0), s, WHITE);
        }
        row(x + 24, y + 78, w - 48, a.name, a.value, a.color);
        row(x + 24, y + 94, w - 48, b.name, b.value, b.color);
        row(x + 24, y + 110, w - 48, c.name, c.value, c.color);
        ui.fill(x + 24, y + 125, w - 48, 1, 0xFFC9B8D6);
        float k = counted();
        row(x + 24, y + 131, w - 48, host.tr("sum.total"), Integer.toString(total), MONEY);
        ui.sprite(Art.COIN[k > 0 && k < 1 ? (int) (time * 12) % 4 : 0], x + w - 38 - width(Integer.toString(total), true), y + 130);
        ui.center(note, Cam.W / 2F, y + 151, SOFT, 0, false);
        if (ui.button(Cam.W / 2 - 66, y + h - 33, 132, 22, go, PINK, Art.PLAY)) wipe(this::next);
        ui.oy = 0;
    }

    /** Конец забега: счёт, место на диске, три строки, рекорд и кнопки. */
    protected final void over(String title, Row a, Row b, Row c) {
        int w = 300, h = 214, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2, coins = score();
        boolean top = place <= 5 && coins > 0;
        sheet(w, h, title, RED);
        ui.sprite(Art.COIN[(int) (time * 6) % 4], Cam.W / 2F - width(Integer.toString(coins), true) - 14, y + 42);
        ui.title(Integer.toString(coins), Cam.W / 2F, y + 38, 2, 0xFFFFC93C, INK);
        if (top) {
            String s = host.tr(place == 1 ? "over.best" : "over.top", place);
            ui.fit(s, Cam.W / 2F, y + 63, w - 24, time * 2 % 1 < 0.5F ? 0xFFE8638C : 0xFFD8902E, 0, true);
        } else ui.center(host.tr(coins > 0 ? "over.try" : "over.zero"), Cam.W / 2F, y + 63, SOFT, 0, false);
        row(x + 34, y + 84, w - 68, a.name, a.value, a.color);
        row(x + 34, y + 100, w - 68, b.name, b.value, b.color);
        row(x + 34, y + 116, w - 68, c.name, c.value, c.color);
        List<Score> rec = host.records();
        String best = rec.isEmpty() ? "—" : rec.get(0).coins() + " — " + rec.get(0).name();
        ui.fill(x + 34, y + 132, w - 68, 1, 0xFFC9B8D6);
        String d = host.tr("over.disc");
        ui.text(d, x + 34, y + 139, INK, 0, false);
        String v = cut(best, w - 76 - width(d, false), false);
        ui.text(v, x + w - 34 - width(v, false), y + 139, MONEY, 0, false);
        if (ui.button(x + 26, y + h - 48, 120, 22, host.tr("over.again"), PINK, null)) wipe(this::start);
        if (ui.button(x + w - 146, y + h - 48, 120, 22, host.tr("menu"), GREY, null)) wipe(this::title);
        ui.oy = 0;
    }

    private void drawPause() {
        ui.fill(0, 0, Cam.W, Cam.H, 0x8022103C);
        int w = 184, h = 172, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        ui.card(x, y, w, h, PAPER);
        ui.fill(x + 3, y + 3, w - 6, 19, 0xFF8C7BD8);
        ui.fill(x + 3, y + 3, w - 6, 1, 0xFFC4B9F0);
        ui.center(host.tr("pause"), Cam.W / 2F, y + 9, WHITE, 0xFF4A3A8C, true);
        boolean m = host.flag("music", true), s = host.flag("sound", true);
        if (ui.button(x + 14, y + 32, w - 28, 22, host.tr("pause.go"), PINK, Art.PLAY)) paused = false;
        if (ui.button(x + 14, y + 60, w - 28, 20, host.tr(m ? "music.on" : "music.off"), m ? BLUE : GREY, m ? Art.NOTE : Art.NOTE_OFF)) host.flag("music", true, !m);
        if (ui.button(x + 14, y + 86, w - 28, 20, host.tr(s ? "sound.on" : "sound.off"), s ? BLUE : GREY, s ? Art.BELL : Art.BELL_OFF)) host.flag("sound", true, !s);
        if (freezes() && ui.button(x + 14, y + 112, w - 28, 20, host.tr("pause.again"), AMBER, null)) {
            submit();
            wipe(this::start);
        }
        if (ui.button(x + 14, y + 138, w - 28, 20, host.tr("menu"), GREY, null)) {
            submit();
            wipe(this::title);
        }
    }

    // ------------------------------------------------------------------ для проверок
    public final Screen screen() {
        return screen;
    }

    public final boolean paused() {
        return paused;
    }
}
