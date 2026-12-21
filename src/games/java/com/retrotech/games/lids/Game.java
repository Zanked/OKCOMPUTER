package com.retrotech.games.lids;

import static com.retrotech.games.engine.Motion.ease;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;

/** «Под крышкой»: вечер в кафе, найди одинаковые сладости под спящими крышками, пока не закрылись. */
public final class Game extends Shell implements Rules.Events {
    private static final Cam PLAY = new Cam().set(-0.28F, 4.95F, 6.75F, 0, -0.522F);

    private final View view;
    private final Hud hud;
    private final Cam from = new Cam(), orbit = new Cam();
    private Rules rules;
    // забег
    private int no, pairs, bestStreak, bonusTime, bonusClean;
    private final Talk matre = new Talk(), thief = new Talk();
    private int tick = -1;
    private float idle, bot, lastX, lastY, solid = 1;
    private boolean keys, lost;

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
        flat.clear();
        matre.hush();
        thief.hush();
        demo();
        go(Screen.TITLE);
    }

    private void demo() {
        rules = new Rules(Rules.Table.demo(), 0, 0, rnd, this);
        view.reset(rules, false);
        hud.reset(0);
        bot = 1;
    }

    @Override
    protected void start() {
        no = pairs = bestStreak = 0;
        rules = null;
        fresh();
        next();
    }

    @Override
    protected void next() {
        Rules was = rules;
        no++;
        paused = false;
        flat.clear();
        rules = new Rules(Rules.Table.of(no), was == null ? 0 : was.coins, was == null ? 0 : was.streak, rnd, this);
        view.reset(rules, true);
        hud.reset(rules.coins);
        matre.hush();
        thief.hush();
        tick = -1;
        idle = 0;
        keys = false;
        from.set(-1.9F, 3.1F, 9.4F, -0.18F, -0.20F);
        go(Screen.INTRO);
    }

    @Override
    protected int score() {
        return isDemo() ? 0 : rules.coins;
    }

    @Override
    protected int level() {
        return no;
    }

    @Override
    protected Host.Track track() {
        return screen == Screen.RUN && rules.state == Rules.State.RUN && rules.time < 12 ? Host.Track.RUSH
                : screen == Screen.RUN || screen == Screen.INTRO || screen == Screen.CLEAR ? Host.Track.PLAY : Host.Track.TITLE;
    }

    private boolean isDemo() {
        return rules == null || rules.table.no() == 0;
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected boolean key(int code, boolean live) {
        if (!live) return false;
        int n = rules.table.cols() * rules.table.rows(), c = rules.table.cols(), f = view.focus;
        switch (code) {
            case Keys.LEFT, Keys.RIGHT, Keys.UP, Keys.DOWN -> {
                int d = code == Keys.LEFT ? -1 : code == Keys.RIGHT ? 1 : code == Keys.UP ? -c : c;
                keys = true;
                if (f < 0) f = n / 2 - (d > 0 ? 1 : 0);
                else if (Math.abs(d) == 1) f = f / c * c + Math.floorMod(f % c + d, c);
                else f = Math.floorMod(f + d, n);
                view.focus = f;
                host.sound(Snd.TICK, 0.25F, 1.3F);
            }
            case Keys.ENTER, Keys.PAD_ENTER, Keys.SPACE -> {
                if (f >= 0) open(f);
            }
            case 'X' -> shoo();
            default -> {
                return false;
            }
        }
        return true;
    }

    private void open(int slot) {
        idle = 0;
        if (rules.press(slot)) return;
        Rules.Lid l = rules.at(slot);
        if (l == null || l.done || l.open || rules.state != Rules.State.RUN) return;
        view.pat(l.id);                                       // её сейчас несёт воришка
        host.sound(Snd.NOPE, 0.4F, 1.4F);
    }

    private void shoo() {
        if (rules.shoo()) idle = 0;
    }

    @Override
    protected boolean clicked(double x, double y) {
        float px = (float) x, py = (float) y;
        if ((rules.thief == Rules.Thief.SNEAK || rules.thief == Rules.Thief.GIGGLE) && view.onThief(cam, px, py)) {
            shoo();
            return true;
        }
        int s = view.pick(cam, px, py);
        if (s >= 0) {
            keys = false;
            view.focus = s;
            open(s);
            return true;
        }
        if (view.onMatre(cam, px, py)) {
            view.cheer(0.5F);
            matre.say(pick("say.pet"), 1.3F);
            host.sound(Snd.MEOW, 0.6F, 1.1F);
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ события стола
    private void snd(Snd s, float v, float p) {
        if (!isDemo()) host.sound(s, v, p);
    }

    @Override
    public void started() {
        if (rules.table.dark()) snd(Snd.SWITCH, 0.7F, 1);
    }

    @Override
    public void opened(Rules.Lid l) {
        view.opened(l);
        snd(Snd.LID, 0.7F, 0.94F + rnd.nextFloat() * 0.14F);
    }

    @Override
    public void closed(Rules.Lid l) {
        view.closed(l);
        snd(Snd.SHUT, 0.5F, 0.95F + rnd.nextFloat() * 0.12F);
    }

    @Override
    public void pair(Rules.Lid a, Rules.Lid b, int coins) {
        boolean gold = a.dish == Rules.GOLD;
        view.pair(a, b, gold);
        if (isDemo()) return;
        pairs++;
        bestStreak = Math.max(bestStreak, rules.streak);
        hud.pair(rules.streak >= 2);
        host.sound(gold ? Snd.GOLD : Snd.DING, 0.7F, gold ? 1 : 1 + 0.07F * Math.min(8, rules.streak - 1));
        host.sound(Snd.COIN, 0.4F, 1);
        cam.project(view.x(b.slot), 0.95F, view.z(b.slot));
        float px = Math.max(40, Math.min(Cam.W - 40, cam.sx)), py = Math.max(60, cam.sy);
        hud.pops.add(host.tr(gold ? "pop.gold" : "pop.pair"), px, py - 6, GOLD, true);
        hud.pops.add("+" + coins, px, py + 6, WHITE, true);
        if (rules.left() > 0 && rnd.nextInt(3) == 0) matre.say(pick("say.pair"), 1.7F);
    }

    @Override
    public void miss(Rules.Lid a, Rules.Lid b) {
        view.miss(a, b);
        snd(Snd.NOPE, 0.45F, 1.15F);
        if (!isDemo() && rnd.nextInt(4) == 0) matre.say(pick("say.miss"), 1.6F);
    }

    @Override
    public void bell() {
        view.bell();
        snd(Snd.BELL, 0.8F, 1);
        if (!isDemo()) matre.say(host.tr("say.bell"), 2);
    }

    @Override
    public void coffee(int seconds) {
        hud.extraTime();
        snd(Snd.SIP, 0.8F, 1);
        if (!isDemo()) {
            hud.pops.add(host.tr("pop.time", seconds), Cam.W - 44, 44, 0xFFB6FFC4, true);
            matre.say(host.tr("say.coffee"), 2);
        }
    }

    @Override
    public void thief(Rules.Thief t) {
        switch (t) {
            case GIGGLE -> {
                thief.say(host.tr("say.thief"), Rules.GIGGLE);
                snd(Snd.GIGGLE, 0.8F, 1);
            }
            case SCARED -> {
                thief.say(pick("say.scared"), 0.9F);
                snd(Snd.YELP, 0.8F, 1);
                hud.purse.coin();
                hud.pops.add("+" + Rules.SHOO, 54, 150, GOLD, true);
            }
            case AWAY -> thief.hush();
            default -> {}
        }
    }

    @Override
    public void swapping(Rules.Lid a, Rules.Lid b) {
        view.swapping(a, b);
        snd(Snd.WHOOSH, 0.7F, 1.1F);
    }

    @Override
    public void swapped() {
        snd(Snd.SHUT, 0.7F, 0.9F);
    }

    @Override
    public void over(boolean won) {
        if (isDemo()) return;
        thief.hush();
        view.focus = -1;
        if (won) {
            bonusTime = rules.bonusTime();
            bonusClean = rules.bonusClean();
            stars = rules.stars();
            go(Screen.CLEAR);
        } else {
            lost = true;
            view.reveal = true;
            matre.say(host.tr("say.closing"), 3);
            host.sound(Snd.SWITCH, 0.8F, 0.8F);
            go(Screen.LOST);
        }
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        switch (screen) {
            case TITLE, HELP, RECORDS -> bot(dt);
            case INTRO -> {
                if (at > 2.3F) go(Screen.RUN);
            }
            case RUN -> run(dt);
            case CLEAR -> {
                if (at > 0.95F && at - dt <= 0.95F) {
                    view.dance();
                    view.cheer(2.4F);
                    matre.say(pick("say.clear"), 2.2F);
                    host.sound(Snd.FANFARE, 0.8F, 1);
                    confetti(80);
                }
                if (at > 3.4F) {
                    rules.coins += bonusTime + bonusClean;
                    starsShown = 0;
                    go(Screen.SUMMARY);
                }
            }
            case SUMMARY -> {
                starsTick();
                view.cheer(0.2F);
            }
            case LOST -> {
                if (at > 3.2F) {
                    submit();
                    host.sound(Snd.LOSE, 0.8F, 1);
                    if (place <= 5 && rules.coins > 0) confetti(60);
                    go(Screen.OVER);
                }
            }
            default -> {}
        }
        int slotA = rules.swapA == null ? -1 : rules.swapA.slot, slotB = rules.swapB == null ? -1 : rules.swapB.slot;
        view.update(dt, rules, mx, my);
        if (slotA >= 0 && rules.thief == Rules.Thief.SWAP && rules.thiefT + dt >= rules.table.swap() && !landed) {
            landed = true;
            view.swapped(slotA, slotB);
        }
        if (rules.thief != Rules.Thief.SWAP) landed = false;
        matre.update(dt);
        thief.update(dt);
        float lx = mx, ly = my;
        if (keys && view.focus >= 0 || mx < -900) {
            int s = Math.max(0, view.focus);
            cam.project(view.x(s), 0.3F, view.z(s));
            lx = cam.sx;
            ly = cam.sy;
        }
        hud.update(dt, rules, screen == Screen.RUN && rules.table.dark() && rules.state == Rules.State.RUN || screen == Screen.LOST, lx, ly);
    }

    private boolean landed;

    private void run(float dt) {
        if (Math.abs(mx - lastX) + Math.abs(my - lastY) > 0.5F) keys = false;
        lastX = mx;
        lastY = my;
        if (!keys) view.focus = view.pick(cam, mx, my);
        solid = Motion.chase(solid, view.shows(rules, view.focus) ? 0.35F : 1, 10, dt);
        float was = rules.look;
        rules.update(dt);
        if (screen != Screen.RUN) return;
        if (rules.state == Rules.State.LOOK) {
            if (was > 0.95F && rules.look <= 0.95F) host.sound(Snd.WHOOSH, 0.5F, 0.7F);
            for (int k = 0; k < 4; k++) {                     // крышки падают одна за другой
                float t = 0.72F - k * 0.2F;
                if (was > t && rules.look <= t) host.sound(Snd.SHUT, 0.4F, 0.9F + k * 0.08F);
            }
            return;
        }
        idle += dt;
        int t = (int) Math.ceil(rules.time);
        if (t != tick && t <= 10 && t > 0) host.sound(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
        if (t != tick && t == 20) matre.say(pick("say.hurry"), 2);
        tick = t;
        if (!matre.on() && matre.quiet() > 9 && idle > 3) matre.say(pick("say.wait"), 2.2F);
    }

    /** На заставке стол накрывается сам: половину пар «помнит», остальное угадывает. */
    private void bot(float dt) {
        rules.update(dt);
        if (rules.state == Rules.State.WON) {
            bot += dt;
            if (bot > 2.6F) demo();
            return;
        }
        if (rules.state != Rules.State.RUN || rules.second != null) return;
        bot -= dt;
        if (bot > 0) return;
        bot = rules.first == null ? 0.75F : 1.5F;
        Rules.Lid pick = null;
        for (int i = 0; i < 40 && pick == null; i++) {
            Rules.Lid l = rules.lids.get(rnd.nextInt(rules.lids.size()));
            if (!l.open && !l.done && (rules.first == null || i > 25 || rnd.nextInt(3) == 0 || l.dish == rules.first.dish)) pick = l;
        }
        if (pick != null) rules.press(pick.slot);
        if (rules.left() == 0) bot = 0;
    }

    // ------------------------------------------------------------------ сцена
    @Override
    protected void scene(Stage st) {
        float a = orbitT * 0.21F, th = 0.24F * (float) Math.sin(a), h = 0.40F + 0.07F * (float) Math.sin(a * 2 + 0.6F), d = 8.9F, ty = 0.95F;
        orbit.look((float) Math.sin(th) * d * (float) Math.cos(h), ty + (float) Math.sin(h) * d, -1.2F + (float) Math.cos(th) * d * (float) Math.cos(h), 0, ty, -1.2F);
        switch (screen) {
            case TITLE, HELP, RECORDS -> cam.mix(orbit, orbit, 0);
            case INTRO -> cam.mix(from, PLAY, ease(at / 1.9F));
            case SUMMARY, OVER -> cam.mix(PLAY, orbit, 0.5F * ease(at / 3));
            default -> cam.mix(PLAY, PLAY, 0);
        }
        view.draw(st, cam, rules);
    }

    // ------------------------------------------------------------------ интерфейс
    @Override
    protected Spr logo() {
        return host.russian() ? Art.LIDS_LOGO_RU : Art.LIDS_LOGO_EN;
    }

    @Override
    protected Spr paw() {
        return Art.PAW_GINGER;
    }

    @Override
    protected int pawX() {
        return Art.PAW_GINGER_X;
    }

    @Override
    protected int pawY() {
        return Art.PAW_GINGER_Y;
    }

    @Override
    protected float pawSolid() {
        return solid;
    }

    @Override
    protected void drawPlay() {
        boolean run = screen == Screen.RUN;
        hud.badges(rules, view, cam);
        hud.dark(view, cam, rules);
        if (run && keys && view.focus >= 0 && rules.state == Rules.State.RUN) {
            cam.project(view.x(view.focus), 0.72F, view.z(view.focus));
            ui.sprite(Art.ARROW, Math.round(cam.sx) - Art.ARROW.w() / 2, Math.round(cam.sy) - 12 - Math.round(3 * Math.abs((float) Math.sin(time * 5))));
        }
        hud.plates(rules, run);
        if (run) pauseButton();
        if (run) {
            view.matreTop(cam);
            matre.draw(ui, cam.sx, cam.sy);
        } else if (screen != Screen.INTRO) matre.draw(ui, 302, 126);     // лента закрывает место над колпаком — говорит сбоку
        view.thiefTop(cam);
        thief.draw(ui, cam.sx, cam.sy);
        hud.hint(run && !paused ? hint() : null);
        if (screen == Screen.INTRO) banner(host.tr("table", no), host.tr(introKey()), at, 2.3F, 0xFF9A78E0);
        else if (screen == Screen.CLEAR && at > 0.95F) banner(host.tr("clear"), host.tr("clear.sub"), at - 0.95F, 2.4F, GREEN);
        else if (screen == Screen.LOST) banner(host.tr("lost"), host.tr("lost.sub"), at, 3.1F, RED);
        hud.pops.draw(ui);
    }

    private String introKey() {
        Rules.Table t = rules.table;
        return t.dark() ? "intro.dark" : t.no() <= 4 ? "intro." + t.no() : t.every() == 2 ? "intro.thief" : t.no() % 6 == 0 && t.no() > 6 ? "intro.rush" : "intro.twins";
    }

    /** Что подсказать внизу экрана (null — ничего). */
    private String hint() {
        if (rules.state == Rules.State.LOOK) return host.tr("hint.look");
        if (rules.state != Rules.State.RUN) return null;
        if (rules.thief == Rules.Thief.GIGGLE && no <= 6) return host.tr("hint.thief");
        if (no > 2 && idle < 6) return null;
        return host.tr(rules.first == null || rules.second != null ? "hint.open" : "hint.same");
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        switch (i) {
            case 0 -> ui.sprite(Art.H_LID, x + 22 - Art.H_LID.w() / 2, y + 17 - Art.H_LID.h() / 2);
            case 1 -> {
                ui.sprite(Art.H_PAIR, x + 1, y + 17 - Art.H_PAIR.h() / 2);
                ui.sprite(Art.H_PAIR, x + 43 - Art.H_PAIR.w(), y + 17 - Art.H_PAIR.h() / 2);
            }
            case 2 -> ui.sprite(Art.H_THIEF, x + 22 - Art.H_THIEF.w() / 2, y + 17 - Art.H_THIEF.h() / 2);
            default -> {
                ui.sprite(Art.H_COFFEE, x + 2, y + 3);
                ui.sprite(Art.H_BELL, x + 42 - Art.H_BELL.w(), y + 31 - Art.H_BELL.h());
            }
        }
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {
        float c = counted();
        summary(host.tr("summary", no), GREEN, rules.coins - Math.round((bonusTime + bonusClean) * (1 - c)), host.tr("sum.next"), host.tr("sum.go", no + 1),
                new Row(host.tr("sum.moves"), Integer.toString(rules.moves), INK),
                new Row(host.tr("sum.time"), "+" + Math.round(bonusTime * c), GOOD),
                new Row(host.tr("sum.clean"), bonusClean > 0 ? "+" + Math.round(bonusClean * c) : "—", bonusClean > 0 ? GOOD : MUTED));
    }

    @Override
    protected void drawOver() {
        over(host.tr("lost"), new Row(host.tr("over.level"), Integer.toString(no), INK), new Row(host.tr("over.pairs"), Integer.toString(pairs), INK),
                new Row(host.tr("over.combo"), Integer.toString(bestStreak), INK));
    }

    // ------------------------------------------------------------------ для проверок
    void jump(int n) {
        start();
        no = n - 1;
        next();
    }

    Rules rules() {
        return rules;
    }

    View view() {
        return view;
    }

    Cam cam() {
        return cam;
    }
}
