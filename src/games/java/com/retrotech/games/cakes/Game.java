package com.retrotech.games.cakes;

import static com.retrotech.games.cakes.Ui.*;

import com.retrotech.games.cakes.Host.Score;
import com.retrotech.games.cakes.Host.Snd;
import java.util.List;
import java.util.Random;

/**
 * «Фабрика тортов»: экраны (заставка, смена, итоги), камера, звук и ввод. Рисует через {@link Stage}, всё остальное
 * спрашивает у {@link Host}, поэтому один и тот же код работает и в Minecraft, и в проверках без него.
 */
public final class Game implements Rules.Events {
    enum Screen { TITLE, HELP, RECORDS, INTRO, RUN, CLEAR, SUMMARY, LOST, OVER }

    private static final Cam PLAY = new Cam().set(1.45F, 3.95F, 7.05F, 0.052F, -0.262F);
    private static final int GREEN = 0xFF5DB86A, PINK = 0xFFF2688A, BLUE = 0xFF5A9CE0, GREY = 0xFF8E82AE;

    private final Host host;
    private final View view;
    private final Ui ui = new Ui();
    private final Hud hud;
    private final Fx flat = new Fx();
    private final Cam cam = new Cam(), from = new Cam(), orbit = new Cam();
    private final Random rnd;
    private Rules rules;
    private Screen screen = Screen.TITLE;
    /** Сколько секунд длится экран; пауза; вся игра. */
    private float at, time, orbitT;
    private boolean paused, closing, submitted;
    // забег
    private int shift, cakes, bestCombo;
    private int bonusTime, bonusClean, stars, starsShown, place;
    private float shownBonus;
    private boolean lostByTime;
    /** Реплика курьера и повара. */
    private String say = "", yum = "";
    private float sayT, yumT, quiet;
    private int yumChef, tick = -1;
    /** Шторка из глазури: −1 — нет, 0..1 — стекает и уходит; под ней меняется сцена. */
    private float wipe = -1;
    private Runnable under;
    private final int[] drip = new int[60];
    private float mx = -999, my = -999, press;
    // заставка: бот не спеша печёт торты
    private float botT;

    public Game(Model model, Host host, long seed) {
        this.host = host;
        this.rnd = new Random(seed);
        this.view = new View(model);
        this.hud = new Hud(ui, host);
        ui.onClick = () -> host.sound(Snd.CLICK, 0.6F, 1);
        for (int i = 0; i < drip.length; i++) drip[i] = 6 + rnd.nextInt(34);
        title();
        orbitT = 2;
    }

    // ------------------------------------------------------------------ переходы между экранами
    private void go(Screen s) {
        screen = s;
        at = 0;
        ui.unfocus();
    }

    private void wipe(Runnable r) {
        if (wipe >= 0) return;
        wipe = 0;
        under = r;
        for (int i = 0; i < drip.length; i++) drip[i] = 6 + rnd.nextInt(34);
        host.sound(Snd.WHOOSH, 0.7F, 0.8F);
    }

    private void title() {
        paused = false;
        view.reset();
        view.drive = 0;
        view.away = false;
        rules = new Rules(Rules.Shift.demo(), 3, 0, 0, 1, rnd, this);
        flat.clear();
        say = "";
        go(Screen.TITLE);
    }

    private void start() {
        shift = 0;
        cakes = 0;
        bestCombo = 0;
        submitted = false;
        rules = null;
        next();
    }

    private void next() {
        Rules was = rules;
        shift++;
        paused = false;
        view.reset();
        flat.clear();
        rules = new Rules(Rules.Shift.of(shift), was == null ? 3 : Math.min(Rules.MAX_HEARTS, was.hearts + 1), was == null ? 0 : was.coins, was == null ? 0 : was.combo,
                was == null ? 1 : was.nextOrder(), rnd, this);
        hud.reset(rules.coins, rules.hearts);
        view.drive = 1;
        view.away = false;
        tick = -1;
        say = "";
        quiet = 5;
        camOrbit(from, 0.30F, 0.31F, 9.0F, 1.8F);
        go(Screen.INTRO);
        host.sound(Snd.ENGINE, 0.5F, 1);
    }

    /** Забег окончен (проиграли или вышли): результат — на диск, один раз. */
    private void submit() {
        if (submitted || rules == null || rules.shift.no() == 0 || rules.coins <= 0) return;
        submitted = true;
        place = 1;
        for (Score s : host.records()) if (s.coins() >= rules.coins) place++;
        host.submit(rules.coins, shift);
    }

    private boolean running() {
        return screen == Screen.INTRO || screen == Screen.RUN || screen == Screen.CLEAR || screen == Screen.SUMMARY;
    }

    /** Программу закрывают: сохранить, что успели. */
    public void leave() {
        if (running() || screen == Screen.LOST) submit();
    }

    public boolean finished() {
        return closing;
    }

    public void pause() {
        if (running() && !paused && wipe < 0) {
            paused = true;
            ui.unfocus();
        }
    }

    /** Клавиша паузы: поставить или снять. */
    public void pauseKey() {
        if (paused) paused = false;
        else pause();
    }

    // ------------------------------------------------------------------ ввод
    /** Клавиши (порядок: Q W E A S D Z X C), 0..8. */
    public void key(int k) {
        if (screen == Screen.RUN && !paused && wipe < 0 && k >= 0 && k < 9) act(k);
    }

    private void act(int k) {
        int s = k / 3;
        hud.pressed(k);
        switch (rules.press(s, k % 3)) {
            case STARTED -> host.sound(Snd.KEY, 0.8F, 1);
            case QUEUED -> host.sound(Snd.KEY, 0.6F, 1.25F);
            case NOTHING -> host.sound(Snd.KEY, 0.35F, 0.7F);
            case OOPS -> {}
        }
    }

    public void click(double x, double y) {
        mx = (float) x;
        my = (float) y;
        press = 1;
        if (screen == Screen.RUN && !paused && wipe < 0) {
            int k = Hud.keyAt(x, y);
            if (k >= 0) {
                act(k);
                return;
            }
            if (onPause(x, y)) {
                host.sound(Snd.CLICK, 0.6F, 1);
                pause();
                return;
            }
        }
        if (wipe < 0) ui.clicked();
    }

    /** Кнопка паузы под левой плашкой. */
    private static boolean onPause(double x, double y) {
        return x >= 4 && y >= 29 && x < 26 && y < 49;
    }

    public void step(int d) {
        ui.step(d);
    }

    public void enter() {
        if (wipe < 0) ui.entered();
    }

    /** Esc; false — программу пора закрыть. */
    public boolean escape() {
        if (wipe >= 0) return true;
        if (paused) {
            paused = false;
            return true;
        }
        switch (screen) {
            case TITLE -> {
                return false;
            }
            case HELP, RECORDS -> go(Screen.TITLE);
            case OVER -> wipe(this::title);
            case LOST -> {}
            default -> pause();
        }
        return true;
    }

    public void music() {
        host.flag("music", true, !host.flag("music", true));
    }

    // ------------------------------------------------------------------ события смены
    private boolean demo() {
        return rules == null || rules.shift.no() == 0;
    }

    private void snd(Snd s, float v, float p) {
        if (!demo()) host.sound(s, v, p);
    }

    @Override
    public void spawned(Rules.Cake c) {
        snd(Snd.PAPER, 0.5F, 1);
        if (c.gold) {
            snd(Snd.GOLD, 0.6F, 1);
            if (!demo()) hud.pop(host.tr("pop.gold"), 49, 192, GOLD, false);
        }
    }

    @Override
    public void moving() {
        view.moving();
        snd(Snd.BELT, 0.35F, 0.95F + rnd.nextFloat() * 0.1F);
    }

    @Override
    public void started(int s, int what) {
        view.started(s, what);
        snd(s == 0 ? Snd.WHOOSH : s == 1 ? Snd.CREAM : Snd.KEY, s == 0 ? 0.35F : s == 1 ? 0.6F : 0.4F, s == 2 ? 1.5F : 1.1F);
    }

    @Override
    public void hit(int s, Rules.Cake c, boolean ok) {
        view.hit(s, c, ok, rules.combo);
        if (s == 0) {
            snd(Snd.PRESS, 0.8F, 1);
            snd(Snd.PUFF, 0.4F, 1);
        } else if (s == 2) snd(Snd.DROP, 0.7F, 1);
        if (!ok) {
            snd(Snd.WRONG, 0.8F, 1);
            cam.project(View.SX[s + 1], View.BY + 0.95F, View.BZ);
            if (!demo()) hud.pop(host.tr("pop.wrong"), cam.sx, cam.sy + 10, 0xFFFFC2CC, true);
        }
    }

    @Override
    public void oops(int s) {
        view.oops(s);
        hud.wrong(s);
        host.sound(Snd.NOPE, 0.7F, 1);
    }

    @Override
    public void spoiled(int s, Rules.Cake c) {
        view.spoiled(s, c);
    }

    @Override
    public void boxed(Rules.Cake c, int coins) {
        view.boxed(c);
        if (demo()) return;
        cakes++;
        bestCombo = Math.max(bestCombo, rules.combo);
        hud.coin();
        if (rules.combo >= 2) hud.combo();
        host.sound(Snd.BOX, 0.7F, 1);
        host.sound(Snd.DING, 0.7F, 1 + 0.07F * Math.min(8, rules.combo - 1));
        cam.project(View.SX[4], View.BY + 1.05F, View.BZ);
        hud.pop("+" + coins, cam.sx, cam.sy, GOLD, true);
    }

    @Override
    public void shuffled() {
        hud.shuffled(keysWas);
        snd(Snd.SHUFFLE, 0.7F, 1);
        snd(Snd.MEOW, 0.7F, 1);
        if (!demo()) hud.pop(host.tr("pop.shuffle"), 252, 246, 0xFFFFFFFF, true);
    }

    /** Раскладка пульта до того, как кот её перемешал. */
    private final int[][] keysWas = new int[3][3];

    @Override
    public void late() {
        view.courierMood = View.ANGRY;
        say(pick("say.angry"), 2.4F);
        snd(Snd.ANGRY, 0.8F, 1);
    }

    @Override
    public void heart(int left) {
        if (demo()) return;
        hud.heart(left);
    }

    @Override
    public void over(boolean won) {
        if (demo()) return;
        if (won) {
            bonusTime = Math.min(60, (int) Math.floor(rules.time));
            bonusClean = rules.mistakes == 0 ? 25 : 0;
            float spare = rules.time / rules.total;
            stars = rules.mistakes == 0 && spare >= 0.25F ? 3 : rules.mistakes <= 1 && spare >= 0.10F ? 2 : 1;
            go(Screen.CLEAR);
        } else {
            lostByTime = rules.byTime();
            go(Screen.LOST);
        }
    }

    private String pick(String key) {
        String[] s = host.tr(key).split("\\|");
        return s[rnd.nextInt(s.length)];
    }

    private void say(String text, float seconds) {
        say = text;
        sayT = seconds;
        quiet = seconds + 4 + rnd.nextFloat() * 3;
    }

    // ------------------------------------------------------------------ ход времени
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
        if (paused) return;
        at += dt;
        orbitT += dt;
        flat.update(dt);
        for (int i = 0; i < 3; i++) System.arraycopy(rules.keys[i], 0, keysWas[i], 0, 3);
        switch (screen) {
            case TITLE, HELP, RECORDS -> bot(dt);
            case INTRO -> {
                view.drive = Math.max(0, 1 - at / 1.6F);
                if (at > 1.45F && at - dt <= 1.45F) snd(Snd.HORN, 0.5F, 1);
                if (at > 2.5F) go(Screen.RUN);
            }
            case RUN -> run(dt);
            case CLEAR -> {
                if (!view.busy() && at > 0.75F) {
                    if (view.drive == 0 && !view.away) {
                        view.away = true;
                        view.cheer(1.5F);
                        say(pick("say.bye"), 1.5F);
                        host.sound(Snd.FANFARE, 0.8F, 1);
                        confetti(70);
                        at = 0.76F;
                    }
                    if (at > 2.2F) {
                        if (view.drive == 0) host.sound(Snd.ENGINE, 0.6F, 1.1F);
                        view.drive = Math.min(1, view.drive + dt / 1.3F);
                    }
                    if (view.drive >= 1) {
                        rules.coins += bonusTime + bonusClean;
                        starsShown = 0;
                        shownBonus = 0;
                        go(Screen.SUMMARY);
                    }
                }
            }
            case SUMMARY -> {
                if (starsShown < stars && at > 0.55F + starsShown * 0.32F) {
                    host.sound(Snd.STAR, 0.8F, 1 + starsShown * 0.18F);
                    int sx = Cam.W / 2 - 46 + starsShown * 46;
                    for (int i = 0; i < 10; i++) {
                        double a = i * 0.628;
                        flat.add(Fx.PLUS, sx, 122, 0, (float) Math.cos(a) * 70, (float) Math.sin(a) * 70 - 20, 0, 0.5F, 0xFFFFF6C8, -160);
                    }
                    starsShown++;
                }
                view.cheer(0.2F);
            }
            case LOST -> {
                view.courierMood = View.ANGRY;
                if (at > 1.5F && !view.busy()) {
                    view.away = true;
                    if (view.drive == 0) host.sound(Snd.ENGINE, 0.6F, 0.9F);
                    view.drive = Math.min(1, view.drive + dt / 1.3F);
                    if (view.drive >= 1) {
                        submit();
                        host.sound(Snd.LOSE, 0.8F, 1);
                        if (place <= 5 && rules.coins > 0) confetti(60);
                        go(Screen.OVER);
                    }
                }
            }
            default -> {}
        }
        view.update(dt, rules);
        for (int c = view.takeCaught(); c > 0; c--)
            if (!demo()) {
                host.sound(Snd.COIN, 0.7F, 0.95F + rnd.nextFloat() * 0.1F);
                if (rnd.nextInt(4) > 0 || sayT > 0) say(pick("say.happy"), 1.5F);
            }
        int y = view.takeYum();
        if (y >= 0 && !demo()) {
            yum = pick("say.yum");
            yumT = 1.2F;
            yumChef = y;
            host.sound(Snd.YUM, 0.8F, 1);
        }
        sayT = Math.max(0, sayT - dt);
        yumT = Math.max(0, yumT - dt);
        hud.update(dt, rules);
    }

    private void run(float dt) {
        rules.update(dt);
        if (screen != Screen.RUN) return;
        float k = rules.time / rules.total;
        quiet -= dt;
        if (view.courierMood == View.ANGRY && sayT <= 0 && k > 0.25F) view.courierMood = View.CALM;
        else if (view.courierMood == View.HAPPY_CAT || view.courierMood == View.CALM || view.courierMood == View.SQUINT)
            view.courierMood = k < 0.18F ? View.ANGRY : k < 0.4F ? View.SQUINT : View.CALM;
        if (quiet <= 0 && sayT <= 0) say(pick(k < 0.3F ? "say.hurry" : "say.wait"), 2.6F);
        int t = (int) Math.ceil(rules.time);
        if (t != tick && t <= 10 && t > 0) host.sound(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
        tick = t;
    }

    private void bot(float dt) {
        rules.update(dt);
        botT += dt;
        if (rules.moving) botT = 0;
        for (int s = 0; s < 3; s++)
            if (rules.waiting(s) && botT > 0.35F + s * 0.42F) rules.press(s, rules.keyOf(s, rules.at(s).want[s]));
        if (view.courierMood != View.CALM && sayT <= 0) view.courierMood = View.CALM;
    }

    private void confetti(int n) {
        int[] c = {0xFFFF6F91, 0xFFFFD23F, 0xFF7CE08C, 0xFF6FB6F2, 0xFFB48CF0, 0xFFFFFFFF};
        for (int i = 0; i < n; i++)
            flat.add(Fx.CONFETTI, rnd.nextInt(Cam.W), -10 - rnd.nextInt(90), 0, (rnd.nextFloat() - 0.5F) * 60, 60 + rnd.nextFloat() * 60, 0, 2.6F + rnd.nextFloat() * 1.4F, c[i % c.length], -110);
    }

    // ------------------------------------------------------------------ кадр
    private static void camOrbit(Cam c, float th, float h, float d, float ty) {
        float ch = (float) Math.cos(h);
        c.look(0.95F + (float) Math.sin(th) * d * ch, ty + (float) Math.sin(h) * d, -1.3F + (float) Math.cos(th) * d * ch, 0.95F, ty, -1.3F);
    }

    private void camera() {
        float a = orbitT * 0.24F;
        camOrbit(orbit, 0.02F + 0.38F * (float) Math.sin(a), 0.235F + 0.07F * (float) Math.sin(a * 2 + 0.6F), 8.8F, screen == Screen.TITLE ? 2.5F : 2.1F);
        switch (screen) {
            case TITLE, HELP, RECORDS -> cam.mix(orbit, orbit, 0);
            case INTRO -> cam.mix(from, PLAY, Rules.ease(at / 1.7F));
            case SUMMARY, OVER -> cam.mix(PLAY, orbit, 0.55F * Rules.ease(at / 3));
            default -> cam.mix(PLAY, PLAY, 0);
        }
        float s = view.shake();
        if (s != 0) cam.set(cam.x, cam.y + s, cam.z, cam.yaw, cam.pitch);
    }

    /** Кадр: mx, my — мышь в пикселях экрана (−999 — мимо), dt — секунд с прошлого кадра. */
    public void frame(Stage st, double mouseX, double mouseY, float dt) {
        mx = (float) mouseX;
        my = (float) mouseY;
        dt = Math.min(dt, 0.25F);
        do {                                                  // при подвисании — мелкими шагами, чтобы ничего не проскочить
            float d = Math.min(dt, 1 / 30F);
            update(d);
            dt -= d;
        } while (dt > 1e-4F);
        host.music(!host.flag("music", true) ? null : screen == Screen.RUN && !demo() && rules.time < 12 ? Host.Track.RUSH
                : screen == Screen.RUN || screen == Screen.INTRO || screen == Screen.CLEAR ? Host.Track.PLAY : Host.Track.TITLE);
        camera();
        view.english = !host.russian();
        view.draw(st, cam, rules);
        boolean covered = paused || wipe >= 0;
        ui.begin(st, covered && !paused ? -999 : mx, covered && !paused ? -999 : my, time);
        switch (screen) {
            case TITLE -> drawTitle();
            case HELP -> drawHelp();
            case RECORDS -> drawRecords();
            case SUMMARY -> drawSummary();
            case OVER -> drawOver();
            default -> drawPlay();
        }
        flat.draw2(st);
        if (paused) drawPause();
        if (wipe >= 0) drawWipe();
        cursor();
        ui.end();
    }

    private void cursor() {
        if (mx < -900) return;
        float dy = press > 0.4F ? 2 : 0;
        ui.sprite(Art.PAW_CREAM, Math.round(mx) - Art.PAW_CREAM_X, Math.round(my) - Art.PAW_CREAM_Y + dy);
    }

    private void drawWipe() {
        int n = drip.length, w = Cam.W / n;
        float a = Rules.ease(wipe / 0.48F), b = Rules.ease((wipe - 0.52F) / 0.48F);
        for (int i = 0; i < n; i++) {
            float bottom = a * (Cam.H + 46) - (1 - a) * 6 - drip[i] * (wipe < 0.48F ? 1 : 0), top = b * (Cam.H + 46) - drip[(i * 7 + 11) % n];
            if (b <= 0) top = -4;
            if (bottom <= top) continue;
            ui.fill(i * w, top, w, bottom - top, 0xFFFF9CC0);
            ui.fill(i * w + 1, bottom, w - 2, 2, 0xFFF288B0);
            ui.fill(i * w + 2, bottom + 2, w - 4, 1, 0xFFE87AA6);
            if (i % 3 == 0) ui.fill(i * w + 2, Math.max(top, bottom - 26), 2, Math.min(18, bottom - top), 0xFFFFD0E0);
            if (b > 0) ui.fill(i * w + 1, top - 2, w - 2, 2, 0xFFFFB9D2);
        }
    }

    // ------------------------------------------------------------------ смена
    private void drawPlay() {
        boolean run = screen == Screen.RUN;
        hud.tags(rules, view, cam);
        hud.plates(rules, run);
        hud.ticket(rules);
        hud.console(rules, run && !paused, hint());
        if (hint() >= 0) tip();
        if (run) {
            ui.plate(6, 31, 17, 15, onPause(ui.mx, ui.my) ? 0xE08C7BD8 : 0xBE22183C);
            ui.sprite(Art.PAUSE, 12, 35);
        }
        if (screen == Screen.INTRO) banner(host.tr("shift", shift), host.tr(introKey()), at, 2.5F, PINK);
        else if (screen == Screen.CLEAR && at > 0.75F) banner(host.tr("clear"), host.tr("clear.sub"), at - 0.75F, 2.4F, GREEN);
        else if (screen == Screen.LOST) banner(host.tr(lostByTime ? "lost.time" : "lost.hearts"), host.tr(lostByTime ? "lost.time.sub" : "lost.hearts.sub"), at, 3.2F, 0xFFD8405C);
        if (sayT > 0 && view.drive < 0.05F) {
            view.courierTop(cam);
            hud.bubble(say, cam.sx, cam.sy - 1, Math.min(1, sayT * 8));
        }
        if (yumT > 0) {
            view.chefTop(cam, yumChef);
            hud.bubble(yum, cam.sx, cam.sy, Math.min(1, yumT * 8));
        }
        hud.pops();
    }

    private String introKey() {
        Rules.Shift s = rules.shift;
        return s.memory() ? "intro.memory" : s.shuffle() ? "intro.shuffle" : shift <= 4 ? "intro." + shift : "intro.rush";
    }

    /** Подсказка новичку: какую клавишу нажать (первая смена; дальше — если долго думает во второй). */
    private int hint() {
        if (screen != Screen.RUN || paused || shift > 1) return -1;
        for (int s = 0; s < 3; s++)
            if (rules.waiting(s)) {
                Rules.Cake c = rules.at(s);
                return c.no == 1 || view.waited(s) > 1.5F + c.no ? s * 3 + rules.keyOf(s, c.want[s]) : -1;
            }
        return -1;
    }

    private void tip() {
        int s = hint() / 3;
        String t = host.tr("tip." + s);
        int w = width(t, false) + 14, x = Math.round(Math.max(Hud.PX + 2, Math.min(Hud.PX + 301 - w, Hud.PX + 7 + s * Hud.GROUP + 47 - w / 2F)));
        ui.plate(x, 224, w, 13, 0xE022183C);
        ui.text(t, x + 7, 226, WHITE, 0, false);
    }

    /** Лента с надписью через весь экран: въезжает слева, уезжает вправо. */
    private void banner(String big, String small, float t, float life, int color) {
        float in = Rules.ease(t / 0.28F), out = Rules.ease((t - life + 0.3F) / 0.3F), x = (in - 1 + out) * Cam.W;
        if (in <= 0 || out >= 1) return;
        ui.ox = Math.round(x);
        int y = 36;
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
        Spr logo = host.russian() ? Art.LOGO_RU : Art.LOGO_EN;
        float bob = 2 * (float) Math.sin(time * 1.6F);
        ui.sprite(logo, (Cam.W - logo.w()) / 2F, Math.round(10 + bob));
        for (int i = 0; i < 12; i++) ui.fill(0, 236 + i * 7, Cam.W, 7, 10 + i * 5 << 24 | 0x22103C);     // снизу темнее — под кнопками
        int y = 236;
        if (ui.button(Cam.W / 2 - 74, y, 148, 24, host.tr("title.play"), PINK, Art.PLAY)) wipe(this::start);
        if (ui.button(Cam.W / 2 - 168, y + 31, 108, 20, host.tr("title.records"), 0xFFE8A02E, null)) go(Screen.RECORDS);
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

    private void sheet(int w, int h, String title, int color) {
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
            switch (i) {
                case 0 -> ui.sprite(Art.TAG[0], x + 32 - Art.TAG[0].w() / 2, ry + 4);
                case 1 -> {
                    ui.sprite(Art.KEY[3], x + 13, ry + 7);
                    ui.sprite(Art.KEY[6], x + 32, ry + 7);
                }
                case 2 -> {
                    ui.scaled(Art.HEART, x + 25, ry + 17, 2, WHITE);
                    ui.scaled(Art.HEART_OFF, x + 42, ry + 17, 2, 0xFFB9A9CC);
                }
                default -> {
                    ui.scaled(Art.CLOCK, x + 23, ry + 17, 2, WHITE);
                    ui.sprite(Art.COIN[(int) (time * 8) % 4], x + 39, ry + 13);
                }
            }
            String[] rows = host.tr("help." + i).split("\n");
            for (int k = 0; k < rows.length; k++) ui.text(rows[k], x + 62, ry + (34 - rows.length * 11) / 2 + k * 11 + 1, k == 0 ? INK : 0xFF6E5F92, 0, false);
        }
        if (ui.button(Cam.W / 2 - 50, y + h - 28, 100, 20, host.tr("back"), GREY, null)) go(Screen.TITLE);
        ui.oy = 0;
    }

    private void drawRecords() {
        int w = 300, h = 206;
        sheet(w, h, host.tr("records"), 0xFFE8A02E);
        table((Cam.W - w) / 2 + 12, (Cam.H - h) / 2 + 34, w - 24, null);
        if (ui.button(Cam.W / 2 - 50, (Cam.H + h) / 2 - 28, 100, 20, host.tr("back"), GREY, null)) go(Screen.TITLE);
        ui.oy = 0;
    }

    /** Таблица рекордов диска; mark — подсветить свой свежий результат. */
    private void table(int x, int y, int w, Score mark) {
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
            ui.text(host.tr("records.shift", s.shift()), x + 148, ry + 7, 0xFF8A74A8, 0, false);
            String c = Integer.toString(s.coins());
            ui.text(c, x + w - 8 - width(c, true), ry + 8, 0xFFB8741A, 0, true);
            ui.sprite(Art.COIN[0], x + w - 20 - width(c, true), ry + 7);
        }
    }

    // ------------------------------------------------------------------ итоги
    private void row(int x, int y, int w, String name, String value, int color) {
        for (int i = x + width(name, false) + 5; i < x + w - width(value, true) - 6; i += 3) ui.fill(i, y + 7, 1, 1, 0xFFC9B8D6);
        ui.text(name, x, y, INK, 0, false);
        ui.text(value, x + w - width(value, true), y, color, 0, true);
    }

    private void drawSummary() {
        int w = 256, h = 206, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("summary", shift), GREEN);
        for (int i = 0; i < 3; i++) {
            boolean on = i < starsShown;
            float k = on ? Math.min(1, (at - 0.55F - i * 0.32F) / 0.25F) : 1, s = on ? 1.6F - 0.6F * Rules.ease(k) : 1;
            Spr p = on ? Art.STAR_ON : Art.STAR_OFF;
            ui.scaled(p, Cam.W / 2F - 46 + i * 46, y + 48 - (i == 1 ? 4 : 0), s, WHITE);
        }
        float c = Rules.ease((at - 1.0F) / 0.9F);
        row(x + 24, y + 78, w - 48, host.tr("sum.cakes"), Integer.toString(rules.delivered), INK);
        row(x + 24, y + 94, w - 48, host.tr("sum.time"), "+" + Math.round(bonusTime * c), 0xFF3FA85A);
        row(x + 24, y + 110, w - 48, host.tr("sum.clean"), bonusClean > 0 ? "+" + Math.round(bonusClean * c) : "—", bonusClean > 0 ? 0xFF3FA85A : MUTED);
        ui.fill(x + 24, y + 125, w - 48, 1, 0xFFC9B8D6);
        int total = rules.coins - Math.round((bonusTime + bonusClean) * (1 - c));
        row(x + 24, y + 131, w - 48, host.tr("sum.total"), Integer.toString(total), 0xFFB8741A);
        ui.sprite(Art.COIN[c > 0 && c < 1 ? (int) (time * 12) % 4 : 0], x + w - 38 - width(Integer.toString(total), true), y + 130);
        ui.center(host.tr(rules.hearts < Rules.MAX_HEARTS ? "sum.heart" : "sum.next"), Cam.W / 2F, y + 151, 0xFF8A74A8, 0, false);
        if (ui.button(Cam.W / 2 - 66, y + h - 33, 132, 22, host.tr("sum.go", shift + 1), PINK, Art.PLAY)) wipe(this::next);
        ui.oy = 0;
    }

    private void drawOver() {
        int w = 300, h = 214, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        boolean top = place <= 5 && rules.coins > 0;
        sheet(w, h, host.tr(lostByTime ? "lost.time" : "lost.hearts"), 0xFFD8405C);
        ui.sprite(Art.COIN[(int) (time * 6) % 4], Cam.W / 2F - width(Integer.toString(rules.coins), true) - 14, y + 42);
        ui.title(Integer.toString(rules.coins), Cam.W / 2F, y + 38, 2, 0xFFFFC93C, INK);
        if (top) {
            String s = host.tr(place == 1 ? "over.best" : "over.top", place);
            ui.fit(s, Cam.W / 2F, y + 63, w - 24, time * 2 % 1 < 0.5F ? 0xFFE8638C : 0xFFD8902E, 0, true);
        } else ui.center(host.tr(rules.coins > 0 ? "over.try" : "over.zero"), Cam.W / 2F, y + 63, 0xFF8A74A8, 0, false);
        row(x + 34, y + 84, w - 68, host.tr("over.shift"), Integer.toString(shift), INK);
        row(x + 34, y + 100, w - 68, host.tr("over.cakes"), Integer.toString(cakes), INK);
        row(x + 34, y + 116, w - 68, host.tr("over.combo"), Integer.toString(bestCombo), INK);
        List<Score> rec = host.records();
        String best = rec.isEmpty() ? "—" : rec.get(0).coins() + " — " + rec.get(0).name();
        ui.fill(x + 34, y + 132, w - 68, 1, 0xFFC9B8D6);
        String b = host.tr("over.disc");
        ui.text(b, x + 34, y + 139, INK, 0, false);
        String v = cut(best, w - 76 - width(b, false), false);
        ui.text(v, x + w - 34 - width(v, false), y + 139, 0xFFB8741A, 0, false);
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
        if (ui.button(x + 14, y + 112, w - 28, 20, host.tr("pause.again"), 0xFFE8A02E, null)) {
            submit();
            wipe(this::start);
        }
        if (ui.button(x + 14, y + 138, w - 28, 20, host.tr("menu"), GREY, null)) {
            submit();
            wipe(this::title);
        }
    }

    // ------------------------------------------------------------------ для проверок
    void jump(int n) {
        start();
        shift = n - 1;
        next();
    }

    Rules rules() {
        return rules;
    }

    Screen screen() {
        return screen;
    }

    boolean paused() {
        return paused;
    }
}
