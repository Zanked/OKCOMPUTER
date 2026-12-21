package com.retrotech.games.cakes;

import static com.retrotech.games.engine.Motion.ease;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;

/** «Фабрика тортов»: смена у конвейера, камера цеха, реплики котиков и счёт забега. */
public final class Game extends Shell implements Rules.Events {
    private static final Cam PLAY = new Cam().set(1.45F, 3.95F, 7.05F, 0.052F, -0.262F);
    /** Клавиши пульта по порядку: буквы, цифровой блок (как они лежат), цифры. */
    private static final String LETTERS = "QWEASDZXC", PAD = "789456123";

    private final View view;
    private final Hud hud;
    private final Cam from = new Cam(), orbit = new Cam();
    private Rules rules;
    // забег
    private int shift, cakes, bestCombo;
    private int bonusTime, bonusClean;
    private boolean lostByTime;
    /** Реплика курьера и повара. */
    private String say = "", yum = "";
    private float sayT, yumT, quiet;
    private int yumChef, tick = -1;
    // заставка: бот не спеша печёт торты
    private float botT;

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        view = new View(model);
        hud = new Hud(ui, host);
        title();
        orbitT = 2;
    }

    // ------------------------------------------------------------------ переходы между экранами
    @Override
    protected void title() {
        paused = false;
        view.reset();
        view.drive = 0;
        view.away = false;
        rules = new Rules(Rules.Shift.demo(), 3, 0, 0, 1, rnd, this);
        flat.clear();
        say = "";
        go(Screen.TITLE);
    }

    @Override
    protected void start() {
        shift = 0;
        cakes = 0;
        bestCombo = 0;
        fresh();
        rules = null;
        next();
    }

    @Override
    protected void next() {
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

    @Override
    protected int score() {
        return demo() ? 0 : rules.coins;
    }

    @Override
    protected int level() {
        return shift;
    }

    @Override
    protected Host.Track track() {
        return screen == Screen.RUN && !demo() && rules.time < 12 ? Host.Track.RUSH
                : screen == Screen.RUN || screen == Screen.INTRO || screen == Screen.CLEAR ? Host.Track.PLAY : Host.Track.TITLE;
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected boolean key(int code, boolean live) {
        int k = code >= Keys.PAD_0 && code <= Keys.PAD_0 + 9 ? PAD.indexOf('0' + code - Keys.PAD_0) : code >= '1' && code <= '9' ? code - '1' : code < 128 ? LETTERS.indexOf(code) : -1;
        if (k < 0) return false;
        if (live) act(k);
        return true;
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

    @Override
    protected boolean clicked(double x, double y) {
        int k = Hud.keyAt(x, y);
        if (k >= 0) act(k);
        return k >= 0;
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
            if (!demo()) hud.pops.add(host.tr("pop.gold"), 49, 192, GOLD, false);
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
            if (!demo()) hud.pops.add(host.tr("pop.wrong"), cam.sx, cam.sy + 10, 0xFFFFC2CC, true);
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
        hud.purse.coin();
        if (rules.combo >= 2) hud.combo();
        host.sound(Snd.BOX, 0.7F, 1);
        host.sound(Snd.DING, 0.7F, 1 + 0.07F * Math.min(8, rules.combo - 1));
        cam.project(View.SX[4], View.BY + 1.05F, View.BZ);
        hud.pops.add("+" + coins, cam.sx, cam.sy, GOLD, true);
    }

    @Override
    public void shuffled() {
        hud.shuffled(keysWas);
        snd(Snd.SHUFFLE, 0.7F, 1);
        snd(Snd.MEOW, 0.7F, 1);
        if (!demo()) hud.pops.add(host.tr("pop.shuffle"), 252, 246, 0xFFFFFFFF, true);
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
        hud.purse.heart(left);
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

    private void say(String text, float seconds) {
        say = text;
        sayT = seconds;
        quiet = seconds + 4 + rnd.nextFloat() * 3;
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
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
                        go(Screen.SUMMARY);
                    }
                }
            }
            case SUMMARY -> {
                starsTick();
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

    // ------------------------------------------------------------------ сцена
    private static void camOrbit(Cam c, float th, float h, float d, float ty) {
        float ch = (float) Math.cos(h);
        c.look(0.95F + (float) Math.sin(th) * d * ch, ty + (float) Math.sin(h) * d, -1.3F + (float) Math.cos(th) * d * ch, 0.95F, ty, -1.3F);
    }

    @Override
    protected void scene(Stage st) {
        float a = orbitT * 0.24F;
        camOrbit(orbit, 0.02F + 0.38F * (float) Math.sin(a), 0.235F + 0.07F * (float) Math.sin(a * 2 + 0.6F), 8.8F, screen == Screen.TITLE ? 2.5F : 2.1F);
        switch (screen) {
            case TITLE, HELP, RECORDS -> cam.mix(orbit, orbit, 0);
            case INTRO -> cam.mix(from, PLAY, ease(at / 1.7F));
            case SUMMARY, OVER -> cam.mix(PLAY, orbit, 0.55F * ease(at / 3));
            default -> cam.mix(PLAY, PLAY, 0);
        }
        float s = view.shake();
        if (s != 0) cam.set(cam.x, cam.y + s, cam.z, cam.yaw, cam.pitch);
        view.english = !host.russian();
        view.draw(st, cam, rules);
    }

    // ------------------------------------------------------------------ интерфейс
    @Override
    protected Spr logo() {
        return host.russian() ? Art.LOGO_RU : Art.LOGO_EN;
    }

    @Override
    protected void drawPlay() {
        boolean run = screen == Screen.RUN;
        hud.tags(rules, view, cam);
        hud.plates(rules, run);
        hud.ticket(rules);
        hud.console(rules, run && !paused, hint());
        if (hint() >= 0) tip();
        if (run) pauseButton();
        if (screen == Screen.INTRO) banner(host.tr("shift", shift), host.tr(introKey()), at, 2.5F, PINK);
        else if (screen == Screen.CLEAR && at > 0.75F) banner(host.tr("clear"), host.tr("clear.sub"), at - 0.75F, 2.4F, GREEN);
        else if (screen == Screen.LOST) banner(host.tr(lostByTime ? "lost.time" : "lost.hearts"), host.tr(lostByTime ? "lost.time.sub" : "lost.hearts.sub"), at, 3.2F, RED);
        if (sayT > 0 && view.drive < 0.05F) {
            view.courierTop(cam);
            ui.bubble(say, cam.sx, cam.sy - 1, Math.min(1, sayT * 8));
        }
        if (yumT > 0) {
            view.chefTop(cam, yumChef);
            ui.bubble(yum, cam.sx, cam.sy, Math.min(1, yumT * 8));
        }
        hud.pops.draw(ui);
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

    @Override
    protected void helpIcon(int i, int x, int y) {
        switch (i) {
            case 0 -> ui.sprite(Art.TAG[0], x + 22 - Art.TAG[0].w() / 2, y + 4);
            case 1 -> {
                ui.sprite(Art.KEY[3], x + 3, y + 7);
                ui.sprite(Art.KEY[6], x + 22, y + 7);
            }
            case 2 -> {
                ui.scaled(Art.HEART, x + 15, y + 17, 2, WHITE);
                ui.scaled(Art.HEART_OFF, x + 32, y + 17, 2, 0xFFB9A9CC);
            }
            default -> {
                ui.scaled(Art.CLOCK, x + 13, y + 17, 2, WHITE);
                ui.sprite(Art.COIN[(int) (time * 8) % 4], x + 29, y + 13);
            }
        }
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {
        float c = counted();
        summary(host.tr("summary", shift), GREEN, rules.coins - Math.round((bonusTime + bonusClean) * (1 - c)), host.tr(rules.hearts < Rules.MAX_HEARTS ? "sum.heart" : "sum.next"), host.tr("sum.go", shift + 1),
                new Row(host.tr("sum.cakes"), Integer.toString(rules.delivered), INK),
                new Row(host.tr("sum.time"), "+" + Math.round(bonusTime * c), GOOD),
                new Row(host.tr("sum.clean"), bonusClean > 0 ? "+" + Math.round(bonusClean * c) : "—", bonusClean > 0 ? GOOD : MUTED));
    }

    @Override
    protected void drawOver() {
        over(host.tr(lostByTime ? "lost.time" : "lost.hearts"), new Row(host.tr("over.level"), Integer.toString(shift), INK),
                new Row(host.tr("over.cakes"), Integer.toString(cakes), INK), new Row(host.tr("over.combo"), Integer.toString(bestCombo), INK));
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
}
