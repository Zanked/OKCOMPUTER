package com.retrotech.games.granny;

import static com.retrotech.games.engine.Motion.ease;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;
import java.util.ArrayList;
import java.util.List;

/** «Бабушкин торт»: угадай слои торта, спрятанного под золотой крышкой; бабушка пробует и подсказывает лапками. */
public final class Game extends Shell implements Rules.Events {
    private static final Cam PLAY = new Cam().set(0.15F, 3.35F, 6.75F, 0, -0.205F), SECRET = new Cam().set(1.75F, 2.75F, 4.75F, -0.03F, -0.135F);

    private final View view;
    private final Hud hud;
    private final Cam from = new Cam(), orbit = new Cam();
    private Rules rules;
    // забег
    private int no, cakes, bestStreak, prize;
    private final Talk granny = new Talk(), gold = new Talk();
    private float idle, bot;
    private boolean solved;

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
        granny.hush();
        gold.hush();
        demo();
        go(Screen.TITLE);
    }

    private void demo() {
        rules = new Rules(Rules.Level.demo(), Rules.HEARTS, 0, 0, rnd, this);
        view.reset();
        hud.reset(0, Rules.HEARTS);
        solved = false;
        bot = 1.2F;
    }

    @Override
    protected void start() {
        no = 1;
        cakes = bestStreak = 0;
        fresh();
        deal(Rules.HEARTS, 0, 0);
    }

    @Override
    protected void next() {
        if (solved) no++;                                     // не угадал — ещё один торт той же сложности
        int hearts = rules.hearts;
        if (solved && stars == 3) hearts = Math.min(Rules.HEARTS, hearts + 1);
        deal(hearts, rules.coins, rules.streak);
    }

    private void deal(int hearts, int coins, int streak) {
        paused = false;
        flat.clear();
        rules = new Rules(Rules.Level.of(no), hearts, coins, streak, rnd, this);
        view.reset();
        hud.reset(coins, hearts);
        granny.hush();
        gold.hush();
        solved = false;
        idle = 0;
        from.set(-2.6F, 3.0F, 8.4F, -0.26F, -0.11F);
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
        return screen == Screen.RUN && rules.shelf.size() == rules.level.tries() - 1 ? Host.Track.RUSH
                : screen == Screen.RUN || screen == Screen.INTRO || screen == Screen.CLEAR ? Host.Track.PLAY : Host.Track.TITLE;
    }

    private boolean isDemo() {
        return rules == null || rules.level.no() == 0;
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected boolean key(int code, boolean live) {
        int k = code >= '1' && code <= '6' ? code - '1' : code > Keys.PAD_0 && code <= Keys.PAD_0 + 6 ? code - Keys.PAD_0 - 1 : -1;
        if (k >= 0) {
            if (live) put(k);
            return true;
        }
        if (!live) return false;
        switch (code) {
            case Keys.SPACE, Keys.ENTER, Keys.PAD_ENTER -> give();
            case Keys.BACKSPACE, Keys.DELETE -> undo();
            default -> {
                return false;
            }
        }
        return true;
    }

    private void put(int k) {
        idle = 0;
        hud.pressed(k);
        if (rules.add(k)) host.sound(Snd.KEY, 0.7F, 0.95F + k * 0.03F);
        else {
            if (rules.state == Rules.State.BUILD && rules.full()) hud.nope();
            host.sound(Snd.KEY, 0.35F, 0.7F);
        }
    }

    private void undo() {
        idle = 0;
        if (rules.undo()) host.sound(Snd.WHOOSH, 0.4F, 1.5F);
    }

    private void give() {
        idle = 0;
        if (rules.give()) return;
        if (rules.state == Rules.State.BUILD) {
            hud.nope();
            host.sound(Snd.NOPE, 0.5F, 1);
        }
    }

    @Override
    protected boolean clicked(double x, double y) {
        float px = (float) x, py = (float) y;
        int k = Hud.keyAt(x, y);
        if (k >= 0) {
            put(k);
            return true;
        }
        if (Hud.onGive(x, y)) {
            give();
            return true;
        }
        if (rules.state == Rules.State.BUILD) {
            if (rules.count > 0 && (hud.onUndo(x, y) || view.onCake(cam, px, py, rules.count))) {
                undo();
                return true;
            }
            if (!rules.peeked && hud.onPeek(x, y)) {
                idle = 0;
                if (!rules.peek()) {
                    host.sound(Snd.NOPE, 0.5F, 1);
                    hud.pops.add(host.tr("pop.poor"), Hud.PEEK_X + 26, Hud.PEEK_Y - 4, 0xFFFFC2CC, true);
                }
                return true;
            }
            int s = view.pickShelf(cam, px, py, rules.shelf.size());
            if (s >= 0) {
                idle = 0;
                rules.copy(s);
                host.sound(Snd.PAPER, 0.6F, 1);
                return true;
            }
        }
        if (y >= Hud.PY) return false;
        int t = view.thing(cam, px, py);
        if (t < 0) return false;
        view.touch(t);
        switch (t) {
            case View.GRANNY -> {
                if (rules.state == Rules.State.BUILD) granny.say(pick("say.pet"), 1.6F);
                host.sound(Snd.MEOW, 0.6F, 0.8F);
            }
            case View.GOLD -> {
                gold.say(pick("say.gold"), 1.3F);
                host.sound(Snd.GIGGLE, 0.5F, 1.25F);
            }
            case View.SAMOVAR -> host.sound(Snd.PUFF, 0.7F, 1.3F);
            case View.CLOCK -> host.sound(Snd.TICK, 0.6F, 1);
            case View.FISH -> host.sound(Snd.POP, 0.6F, 1.3F);
            default -> host.sound(Snd.KEY, 0.6F, 1.2F + 0.15F * Math.max(0, t - View.DOLL));
        }
        return true;
    }

    // ------------------------------------------------------------------ события
    private void snd(Snd s, float v, float p) {
        if (!isDemo()) host.sound(s, v, p);
    }

    @Override
    public void added(int at, int flavor) {
        view.added(at, flavor);
    }

    @Override
    public void removed(int at, int flavor) {
        view.removed(at, flavor);
    }

    @Override
    public void given() {
        hud.given();
        snd(Snd.CLICK, 0.7F, 0.8F);
        if (!isDemo()) granny.say(pick("say.taste"), 1.1F);
    }

    @Override
    public void bite() {
        view.bite(rules.cake[Math.min(1, rules.count - 1)]);
        snd(Snd.YUM, 0.7F, 0.9F);
    }

    @Override
    public void paw(int i, int kind) {
        hud.paw(i);
        snd(kind == Rules.RIGHT ? Snd.DING : kind == Rules.NEAR ? Snd.POP : Snd.TICK, kind == Rules.NONE ? 0.35F : 0.6F, kind == Rules.RIGHT ? 1 + 0.09F * i : 0.9F + 0.05F * i);
        if (i < rules.level.layers() - 1) return;
        Rules.Guess g = rules.answer;
        view.judged(g, rules.level.layers());
        if (isDemo() || g.right() == rules.level.layers()) return;
        int left = rules.level.layers() - g.right();
        granny.say(pick(left == 1 || g.right() + g.near() == rules.level.layers() ? "say.hot" : g.right() * 2 + g.near() >= rules.level.layers() ? "say.warm" : g.right() + g.near() == 0 ? "say.zero" : "say.cold"), 2.6F);
    }

    @Override
    public void shelved(Rules.Guess g) {
        boolean won = g.right() == rules.level.layers();
        view.shelved(g, rules.shelf.size() - 1, won);
        hud.shelved();
        idle = 0;
        if (!won) snd(Snd.WHOOSH, 0.5F, 1);
    }

    @Override
    public void solved(int coins) {
        view.reveal(true);
        bot = 4.5F;
        if (isDemo()) return;
        cakes++;
        bestStreak = Math.max(bestStreak, rules.streak);
        prize = coins;
        stars = rules.stars();
        solved = true;
        go(Screen.CLEAR);
        host.sound(Snd.FANFARE, 0.8F, 1);
        host.sound(Snd.GOLD, 0.6F, 1);
        granny.say(pick("say.solved"), 2.8F);
        confetti(90);
    }

    @Override
    public void failed(int hearts) {
        view.reveal(false);
        bot = 4;
        if (isDemo()) return;
        solved = false;
        stars = 0;
        prize = 0;
        hud.purse.heart(hearts);
        host.sound(Snd.WRONG, 0.7F, 1);
        granny.say(pick("say.failed"), 3);
        go(hearts > 0 ? Screen.CLEAR : Screen.LOST);
    }

    @Override
    public void peeked(int flavor) {
        view.peek();
        hud.known(flavor);
        snd(Snd.LID, 0.7F, 0.8F);
        snd(Snd.COIN, 0.5F, 0.8F);
        gold.say(pick("say.peek"), 1.8F);
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        switch (screen) {
            case TITLE, HELP, RECORDS -> bot(dt);
            case INTRO -> {
                if (at > 2.2F) {
                    go(Screen.RUN);
                    granny.say(pick("say.hello"), 2.4F);
                }
            }
            case RUN -> {
                rules.update(dt);
                idle += dt;
                if (screen == Screen.RUN && rules.state == Rules.State.BUILD && !granny.on() && granny.quiet() > 11 && idle > 5) granny.say(pick("say.wait"), 2.4F);
            }
            case CLEAR -> {
                if (at > 3.6F) {
                    starsShown = 0;
                    go(Screen.SUMMARY);
                }
            }
            case SUMMARY -> {
                starsTick();
                if (solved) view.cheer(0.2F);
            }
            case LOST -> {
                if (at > 3.8F) {
                    submit();
                    host.sound(Snd.LOSE, 0.8F, 1);
                    if (place <= 5 && rules.coins > 0) confetti(60);
                    go(Screen.OVER);
                }
            }
            default -> {}
        }
        view.update(dt, rules, mx, my);
        for (int n = view.takeLanded(); n > 0; n--) snd(Snd.DROP, 0.5F, 0.8F + 0.06F * rules.count);
        granny.update(dt);
        gold.update(dt);
        hud.update(dt, rules, screen != Screen.RUN && screen != Screen.INTRO);
    }

    /** На заставке бабушка гадает сама: каждый раз берёт торт, который не спорит с прошлыми ответами. */
    private void bot(float dt) {
        rules.update(dt);
        if (rules.state == Rules.State.TASTE) return;
        bot -= dt;
        if (bot > 0) return;
        if (rules.state != Rules.State.BUILD) {
            demo();
            return;
        }
        if (rules.full()) {
            rules.give();
            bot = 1.0F;
            return;
        }
        if (rules.count == 0) plan = guess(rules, rnd);
        rules.add(plan[rules.count]);
        bot = rules.full() ? 0.9F : 0.42F;
        if (rules.shelf.size() == rules.level.tries() - 1 && rules.full()) bot = 0.9F;
    }

    private int[] plan = new int[0];

    /** Случайный торт, который подходит ко всем ответам бабушки. */
    static int[] guess(Rules r, java.util.Random rnd) {
        int n = r.level.layers(), f = r.level.flavors();
        List<int[]> fit = new ArrayList<>();
        int[] c = new int[n];
        int all = (int) Math.round(Math.pow(f, n));
        for (int code = 0; code < all; code++) {
            for (int i = 0, q = code; i < n; i++, q /= f) c[i] = q % f;
            boolean ok = true;
            if (!r.level.repeats()) for (int i = 0; i < n && ok; i++) for (int k = 0; k < i; k++) ok &= c[i] != c[k];
            for (int g = 0; g < r.shelf.size() && ok; g++) {
                Rules.Guess a = Rules.compare(c, r.shelf.get(g).layers()), b = r.shelf.get(g);
                ok = a.right() == b.right() && a.near() == b.near();
            }
            if (ok) fit.add(c.clone());
        }
        return fit.get(rnd.nextInt(fit.size()));
    }

    // ------------------------------------------------------------------ сцена
    @Override
    protected void scene(Stage st) {
        float a = orbitT * 0.21F, th = 0.10F + 0.21F * (float) Math.sin(a), h = 0.17F + 0.05F * (float) Math.sin(a * 2 + 0.6F), d = 8.0F, ty = 2.0F, tx = 0.55F;
        orbit.look(tx + (float) Math.sin(th) * d * (float) Math.cos(h), ty + (float) Math.sin(h) * d, -1 + (float) Math.cos(th) * d * (float) Math.cos(h), tx, ty, -1);
        switch (screen) {
            case TITLE, HELP, RECORDS -> cam.mix(orbit, orbit, 0);
            case INTRO -> cam.mix(from, PLAY, ease(at / 1.8F));
            case CLEAR, LOST -> cam.mix(PLAY, SECRET, ease((at - 0.1F) / 1.1F));
            case SUMMARY, OVER -> cam.mix(SECRET, orbit, 0.5F * ease(at / 3));
            default -> cam.mix(PLAY, PLAY, 0);
        }
        view.draw(st, cam, rules);
    }

    // ------------------------------------------------------------------ интерфейс
    @Override
    protected Spr logo() {
        return host.russian() ? Art.GRANNY_LOGO_RU : Art.GRANNY_LOGO_EN;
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
    protected void drawPlay() {
        boolean run = screen == Screen.RUN, open = screen == Screen.CLEAR || screen == Screen.LOST;
        hud.labels(rules, view, cam, run && rules.state == Rules.State.BUILD ? view.pickShelf(cam, ui.mx, ui.my, rules.shelf.size()) : -1);
        hud.secret(view, cam, open);
        hud.paws(rules, view, cam);
        if (run) hud.buttons(rules);
        view.goldTop(cam);
        if (run) gold.draw(ui, cam.sx - 30, cam.sy + 8);
        hud.plates(rules);
        if (run) pauseButton();
        hud.legend();
        hud.console(rules, run && !paused, hint());
        view.grannyTop(cam);
        if (run) granny.draw(ui, cam.sx + (rules.level.layers() > 4 && rules.state == Rules.State.TASTE ? 22 : -2), cam.sy);     // не задевать лапки над высоким тортом
        else if (open) granny.draw(ui, cam.sx - 2, cam.sy);
        if (screen == Screen.INTRO) banner(host.tr("cake", no), host.tr(introKey(), rules.level.layers(), rules.level.flavors()), at, 2.2F, 0xFF4FA595);
        else if (screen == Screen.CLEAR) banner(host.tr(solved ? "clear" : "miss"), host.tr(solved ? "clear.sub" : "miss.sub"), at - 0.3F, 3.2F, solved ? GREEN : RED, 248);
        else if (screen == Screen.LOST) banner(host.tr("lost"), host.tr("lost.sub"), at - 0.3F, 3.4F, RED, 248);
        hud.pops.draw(ui);
    }

    private String introKey() {
        Rules.Level l = rules.level;
        return l.repeats() ? "intro.repeats" : l.tries() < 6 ? "intro.tries" : "intro";
    }

    /** Подсказка новичку на первом торте. */
    private int hint() {
        if (screen != Screen.RUN || paused || no > 1 || rules.state != Rules.State.BUILD) return -1;
        if (rules.full()) return 6;
        return rules.shelf.isEmpty() ? rules.count : -1;
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        switch (i) {
            case 0 -> ui.sprite(Art.H_GOLD, x + 22 - Art.H_GOLD.w() / 2, y + 17 - Art.H_GOLD.h() / 2);
            case 1 -> ui.sprite(Art.H_CAKE, x + 22 - Art.H_CAKE.w() / 2, y + 17 - Art.H_CAKE.h() / 2);
            case 2 -> {
                for (int k = 0; k < 3; k++) ui.sprite(Art.PAW_B, x + 1 + k * 14, y + (k == 1 ? 16 : 5), Hud.PAW[2 - k]);
            }
            default -> {
                ui.scaled(Art.HEART, x + 13, y + 17, 2, WHITE);
                ui.sprite(Art.COIN[(int) (time * 8) % 4], x + 29, y + 13);
            }
        }
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {
        float c = counted();
        int left = solved ? rules.prizeTries() : 0, layers = solved ? rules.prizeLayers() : 0;
        summary(host.tr(solved ? "summary" : "summary.miss", no), solved ? GREEN : RED, rules.coins - Math.round(prize * (1 - c)),
                host.tr(solved && stars == 3 && rules.hearts < Rules.HEARTS ? "sum.heart" : solved ? "sum.next" : "sum.again"), host.tr("sum.go", solved ? no + 1 : no),
                new Row(host.tr("sum.tries"), Integer.toString(rules.shelf.size()), INK),
                new Row(host.tr("sum.layers"), solved ? "+" + Math.round(layers * c) : "—", solved ? GOOD : MUTED),
                new Row(host.tr("sum.left"), solved ? "+" + Math.round((left + Math.max(0, prize - left - layers)) * c) : "—", solved ? GOOD : MUTED));
    }

    @Override
    protected void drawOver() {
        over(host.tr("lost"), new Row(host.tr("over.level"), Integer.toString(no), INK), new Row(host.tr("over.cakes"), Integer.toString(cakes), INK),
                new Row(host.tr("over.combo"), Integer.toString(bestStreak), INK));
    }

    // ------------------------------------------------------------------ для проверок
    void jump(int n) {
        start();
        no = n;
        deal(Rules.HEARTS, 0, 0);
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
