package com.retrotech.games.courier;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.courier.Rules.Bonus;
import com.retrotech.games.courier.Rules.End;
import com.retrotech.games.courier.Rules.Hit;
import com.retrotech.games.courier.Rules.Mode;
import com.retrotech.games.courier.Rules.World;
import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;

/** «Котик-курьер»: гонка с доставкой по четырём картам. Заказы, бесконечная дорога с порталами, погоня и рыбный дождь. */
public final class Game extends Shell implements Rules.Events {
    private static final float INTRO = 3.3F, CLEAR = 3.0F, LOST = 2.6F;
    /** Цена котиков и ступеней прокачки. */
    static final int[] CAT_PRICE = {0, 250, 600, 1000}, UP_PRICE = {80, 160, 300, 500, 800};
    private static final String[] UPS = {"magnet", "turbo", "twice"}, MODES = {"orders", "endless", "chase", "fishing"};
    private static final int[] MODE_COLOR = {0xFFE8638C, 0xFF6C8CE8, 0xFFD8483C, 0xFF3EA8B0};

    private final View view;
    private final Hud hud;
    private final Pilot pilot = new Pilot();
    private final Cam back = new Cam(), show = new Cam();
    private Rules rules;
    private boolean demo;
    // выбор
    private Mode mode = Mode.ORDERS;
    private World map = World.CITY;
    private int order = 1;
    // забег: сумма по пройденным заказам
    private int level, points, metres, fish, served, banked, bonusTime, bonusClean, record;
    private boolean done;
    private float camX, camY, camF = 62, hintT, calm, lastX, lastY, said = 9;
    private int count, tick = -1;

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        view = new View(model);
        hud = new Hud(ui, host);
        order = Math.max(1, host.number("order", 1));
        title();
        orbitT = 2;
    }

    // ------------------------------------------------------------------ переходы между экранами
    @Override
    protected void title() {
        paused = false;
        flat.clear();
        bank();
        demo = true;
        rules = Rules.demo(World.values()[rnd.nextInt(4)], rnd, this);
        view.reset();
        hud.reset(rules);
        camX = rules.x;
        go(Screen.TITLE);
    }

    @Override
    protected void play() {
        go(Screen.SELECT);
    }

    @Override
    protected void start() {
        bank();
        level = mode == Mode.ORDERS ? order - 1 : 0;
        points = metres = fish = served = banked = 0;
        done = false;
        record = host.number("best." + MODES[mode.ordinal()], 0);
        rules = null;
        demo = false;
        fresh();
        next();
    }

    @Override
    protected void next() {
        keep();
        level++;
        paused = false;
        flat.clear();
        World w = mode == Mode.ORDERS ? World.values()[(level - 1) % 4] : map;
        rules = new Rules(mode, w, level, perks(), rnd, this);
        view.reset();
        hud.reset(rules);
        camX = camY = 0;
        camF = 62;
        count = 4;
        tick = -1;
        hintT = 0;
        go(Screen.INTRO);
    }

    /** Сложить пройденный заказ в общий счёт забега. */
    private void keep() {
        if (rules == null || demo) return;
        points += rules.points;
        metres += (int) rules.way;
        fish += rules.catches;
        served += rules.served;
        rules = null;
    }

    /** Пойманных рыбок — в кошелёк, лучший счёт режима — в память. */
    private void bank() {
        if (demo) return;
        int now = fish + (rules == null ? 0 : rules.catches);
        if (now > banked) {
            host.number("fish", 0, host.number("fish", 0) + now - banked);
            banked = now;
        }
        String key = "best." + MODES[mode.ordinal()];
        if (score() > host.number(key, 0)) host.number(key, 0, score());
    }

    @Override
    protected void stopping() {
        bank();
    }

    private int cat() {
        int c = host.number("cat", 0);
        return c < 0 || c > 3 || !owned(c) ? 0 : c;
    }

    private boolean owned(int c) {
        return c == 0 || (host.number("cats", 1) >> c & 1) == 1;
    }

    private int boost(int i) {
        return Math.max(0, Math.min(UP_PRICE.length, host.number("up." + UPS[i], 0)));
    }

    private Rules.Perks perks() {
        int c = cat();
        return new Rules.Perks(7 + 1.5F * boost(0), 3.4F + 0.6F * boost(1), 9 + 1.8F * boost(2), c == 1, c == 2, c == 3);
    }

    @Override
    protected int score() {
        return demo ? 0 : points + (rules == null ? 0 : rules.points);
    }

    @Override
    protected int level() {
        return Math.max(1, metres + (rules == null || demo ? 0 : (int) rules.way));
    }

    @Override
    protected Host.Track track() {
        return switch (screen) {
            case INTRO, RUN, CLEAR -> {
                boolean rush = rules.mode == Mode.CHASE ? rules.gap < 0.3F : (rules.mode == Mode.ORDERS || rules.mode == Mode.FISHING) && rules.time < 7;
                if (screen == Screen.RUN && rush) yield Host.Track.RUSH;
                yield switch (rules.world) {
                    case CITY -> Host.Track.PLAY;
                    case NEON -> Host.Track.NEON;
                    case SPACE -> Host.Track.SPACE;
                    case SEA -> Host.Track.SEA;
                };
            }
            default -> Host.Track.TITLE;
        };
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected boolean key(int code, boolean live) {
        if (!live) return false;
        switch (code) {
            case Keys.LEFT, 'A' -> rules.steer(-1);
            case Keys.RIGHT, 'D' -> rules.steer(1);
            case Keys.UP, 'W', Keys.SPACE -> rules.jump();
            case Keys.DOWN, 'S' -> rules.slide();
            default -> {
                return false;
            }
        }
        return true;
    }

    /** Мышкой: слева и справа — на соседнюю дорожку, посередине вверху — прыжок, внизу — пригнуться. */
    @Override
    protected boolean clicked(double x, double y) {
        if (x < Cam.W / 3.0) rules.steer(-1);
        else if (x > Cam.W * 2 / 3.0) rules.steer(1);
        else if (y < Cam.H * 0.6) rules.jump();
        else rules.slide();
        return true;
    }

    // ------------------------------------------------------------------ события заезда
    private void snd(Snd s, float v, float p) {
        if (!demo) host.sound(s, v, p);
    }

    /** Надпись над котиком. */
    private void pop(String s, int color, boolean big, float up) {
        if (demo) return;
        cam.project(rules.x, rules.y + 2.0F + up, 0);
        hud.pops.add(s, Math.max(70, Math.min(Cam.W - 70, cam.sx)), Math.max(70, cam.sy), color, big);
    }

    @Override
    public void jump(boolean extra) {
        view.jumped(rules, extra);
        if (rules.world == World.SEA) snd(Snd.BUBBLE, 0.6F, extra ? 1.15F : 1);
        else snd(extra ? Snd.TURBO : Snd.JUMP, extra ? 0.45F : 0.55F, extra ? 1.3F : 0.97F + rnd.nextFloat() * 0.06F);
    }

    @Override
    public void land(float speed) {
        view.landed(rules, speed);
        if (speed > 5) snd(Snd.LAND, Math.min(0.6F, speed / 22), 1);
    }

    @Override
    public void slide() {
        snd(Snd.SLIDE, 0.5F, 1);
    }

    @Override
    public void lane(int dir) {
        snd(Snd.WHOOSH, 0.22F, 1.5F);
    }

    @Override
    public void fish(Rules.Fish f) {
        view.took(rules, f);
        hud.fish();
        snd(Snd.FISH, f.worth > 1 ? 0.7F : 0.38F, 1 + 0.03F * (rules.combo % 12));
        if (f.worth > 1) pop("+" + f.worth * (rules.twice > 0 ? 2 : 1), GOLD, true, 0);
    }

    @Override
    public void bonus(Bonus b) {
        view.bonus(rules);
        snd(b == Bonus.TURBO ? Snd.TURBO : Snd.POWER, 0.7F, 1);
        pop(host.tr("bonus." + b.ordinal()), 0xFF9FE3FF, true, 0.2F);
        if (b == Bonus.CLOCK) hud.time();
    }

    @Override
    public void crash(Rules.Thing t, Hit how) {
        view.crash(rules, t, how);
        snd(Snd.CRASH, how == Hit.HEART ? 0.8F : 0.5F, how == Hit.SMASH ? 1.2F : 1);
        if (how == Hit.HEART) {
            snd(Snd.YELP, 0.7F, 1);
            pop(pick("pop.ouch"), 0xFFFF7A7A, true, 0);
        } else if (how == Hit.SHIELD) pop(host.tr("pop.shield"), 0xFF9FE3FF, true, 0);
    }

    @Override
    public void bump() {
        view.bumped();
        snd(Snd.NOPE, 0.5F, 0.9F);
    }

    @Override
    public void fell() {
        snd(Snd.YELP, 0.8F, 0.8F);
        pop(pick("pop.ouch"), 0xFFFF7A7A, true, 0);
    }

    @Override
    public void back() {
        view.bonus(rules);
        snd(Snd.POWER, 0.5F, 0.8F);
    }

    @Override
    public void near() {
        pop(host.tr("pop.near", 10 * rules.mult()), 0xFFFFC94A, false, -0.2F);
        snd(Snd.NEAR, 0.4F, 1);
    }

    @Override
    public void served(Rules.Client c, int coins, int seconds) {
        view.served(rules, c);
        snd(Snd.SERVE, 0.8F, 1);
        snd(Snd.MEOW, 0.5F, 1.1F + 0.1F * (c.coat % 3));
        if (demo) return;
        pop(pick("pop.served"), 0xFFB6FFC4, true, 0.35F);
        pop(seconds > 0 ? host.tr("pop.time", coins, seconds) : "+" + coins, WHITE, true, 0);
        if (seconds > 0) hud.time();
    }

    @Override
    public void missed(Rules.Client c) {
        if (demo) return;
        snd(Snd.WRONG, 0.5F, 1);
        pop(host.tr("pop.missed"), 0xFFD8CCF0, true, 0.2F);
    }

    @Override
    public void portal(World to) {
        view.through(to);
        snd(Snd.PORTAL, 0.8F, 1);
        said = 0;
    }

    @Override
    public void turboEnd() {}

    @Override
    public void up(int mult) {
        hud.mult();
        if (!demo) pop("x" + mult, 0xFF8EE6A0, true, 0.6F);
    }

    @Override
    public void over(End why) {
        if (demo) return;
        if (why == End.FINISH) {
            done = true;
            if (mode == Mode.ORDERS) {
                bonusTime = Math.round(rules.time) * 4;
                bonusClean = rules.hits == 0 ? 100 : 0;
                stars = rules.missed == 0 && rules.hits == 0 ? 3 : rules.missed == 0 || rules.missed == 1 && rules.hits <= 1 ? 2 : 1;
                if (level + 1 > host.number("order", 1)) host.number("order", 1, level + 1);
            }
            host.sound(Snd.FANFARE, 0.8F, 1);
            confetti(80);
            go(Screen.CLEAR);
        } else {
            host.sound(why == End.CAUGHT ? Snd.ANGRY : why == End.HUNGRY ? Snd.WRONG : Snd.HORN, 0.7F, 1);
            go(Screen.LOST);
        }
        bank();
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        said += dt;
        switch (screen) {
            case TITLE, HELP, RECORDS, SELECT, GARAGE -> {
                pilot.drive(rules, dt);
                rules.update(dt);
            }
            case INTRO -> {
                int c = (int) Math.ceil((INTRO - at) / 0.72F);
                if (c != count && c > 0 && c <= 3) host.sound(Snd.COUNT, 0.6F, 1);
                count = c;
                if (at >= INTRO) {
                    host.sound(Snd.GO, 0.7F, 1);
                    go(Screen.RUN);
                }
            }
            case RUN -> run(dt);
            case CLEAR -> {
                rules.update(dt);
                if (at > CLEAR) {
                    if (mode == Mode.ORDERS) {
                        rules.points += bonusTime + bonusClean;
                        bank();
                        starsShown = 0;
                        go(Screen.SUMMARY);
                    } else finish();
                }
            }
            case SUMMARY -> {
                rules.update(dt);
                starsTick();
            }
            case LOST -> {
                rules.update(dt * 0.6F);
                if (at > LOST) finish();
            }
            default -> rules.update(dt);
        }
        if (toss != null && (tossT -= dt) <= 0) {                // посылка долетела
            view.happy(toss, rules.way);
            toss = null;
        }
        view.update(dt, rules, screen != Screen.INTRO);
        hud.update(dt, rules);
        calm = Math.abs(mx - lastX) + Math.abs(my - lastY) > 1 ? 0 : calm + dt;
        lastX = mx;
        lastY = my;
    }

    private Rules.Client toss;
    private float tossT;

    private void finish() {
        submit();
        if (mode == Mode.ORDERS) order = level;                 // «ещё раз» — с того же заказа, на котором застряли
        if (!done) host.sound(Snd.LOSE, 0.8F, 1);
        if (place <= 5 && score() > 0) confetti(60);
        go(Screen.OVER);
    }

    private void run(float dt) {
        hintT += dt;
        int was = rules.served;
        rules.update(dt);
        if (rules.served > was) for (Rules.Client c : rules.clients) if (c.state == 1 && c.t < 0.05F) {
            toss = c;
            tossT = 0.42F;
        }
        if (screen != Screen.RUN) return;
        if (rules.mode == Mode.ORDERS || rules.mode == Mode.FISHING) {
            int t = (int) Math.ceil(rules.time);
            if (t != tick && t <= 5 && t > 0) host.sound(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
            tick = t;
        }
    }

    // ------------------------------------------------------------------ сцена
    @Override
    protected void scene(Stage st) {
        float dt = Math.min(0.05F, Math.max(0, time - sceneAt));
        sceneAt = time;
        camX = chase(camX, rules.x, 7, dt);
        camY = chase(camY, rules.falling ? 0 : rules.y, rules.turbo > 0 || rules.ground ? 6 : 2.6F, dt);
        float fast = Math.max(0, Math.min(1, (rules.speed - 14) / 12));
        camF = chase(camF, 62 + 5 * fast + (rules.turbo > 0 ? 8 : 0) + 6 * view.kick, 5, dt);
        float ex = camX * 0.62F + 0.30F + view.shakeX(), ey = 2.35F + camY * 0.88F + view.shakeY(), ez = 4.05F;
        back.set(ex, ey, ez, -0.03F + camX * 0.012F, -0.205F - camY * 0.008F);
        int behind = 0;
        switch (screen) {
            case TITLE, HELP, RECORDS, SELECT, GARAGE -> {
                float a = orbitT * 0.23F;
                back.set(camX * 0.6F + 1.4F * sin(a), 2.9F + 0.4F * sin(a * 1.7F) + camY * 0.5F, 4.7F, 0.16F * sin(a) - 0.02F, -0.30F);
                cam.mix(back, back, 0);
            }
            case INTRO -> {                                     // облёт: сперва мордочка, потом — за спину
                float k = ease(at / (INTRO - 0.75F)), phi = 2.60F * (1 - k), rad = 3.3F + 0.75F * k, tx = ex - 0.30F, tz = -9.8F;
                float n = ease((k - 0.5F) * 2);                 // сперва смотрим на котика, под конец — на дорогу
                show.look((float) Math.sin(phi) * rad + 0.30F * k, 1.25F + 1.1F * k, (float) Math.cos(phi) * rad, tx * n + 0.6F * n, 1.25F - 0.93F * n, -0.1F + (tz + 4.05F) * n);
                float e = ease((k - 0.75F) * 4);
                cam.mix(show, back, e);
                behind = k < 0.8F ? 5 : 0;
            }
            case LOST, OVER -> {
                float k = ease(at / 2.2F) * (screen == Screen.OVER ? 1 : 0.85F);
                show.look(ex + 0.9F * k, ey - 0.35F * k, ez - 0.7F * k, rules.x, 0.9F + rules.y * 0.6F, -1.2F);
                cam.mix(back, show, k);
            }
            default -> cam.mix(back, back, 0);
        }
        cam.zoom(camF, 700);
        view.draw(st, cam, rules, cat(), behind, screen == Screen.RUN);
    }

    private float sceneAt;

    // ------------------------------------------------------------------ интерфейс
    @Override
    protected Spr logo() {
        return host.russian() ? Art.COURIER_LOGO_RU : Art.COURIER_LOGO_EN;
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

    /** Мышкой не двигают — лапа прячется и не закрывает дорогу. */
    @Override
    protected float pawSolid() {
        return Math.max(0, Math.min(1, 1.8F - calm));
    }

    @Override
    protected void drawPlay() {
        boolean run = screen == Screen.RUN;
        if (rules.world == World.NEON) hud.rain(time);
        if (view.flash > 0) ui.fill(0, 0, Cam.W, Cam.H, alpha(0xFFFFE6FA, view.flash));
        if (rules.safe > 1.2F && rules.slow > 0.6F) ui.fill(0, 0, Cam.W, Cam.H, alpha(0xFFFF4A5A, (rules.slow - 0.6F) * 0.6F));
        if (screen != Screen.INTRO || at > 1.5F) hud.plates(rules, level(), score(), record);
        if (run) pauseButton();
        if (run && !paused) hud.hint(hint());
        hud.pops.draw(ui);
        switch (screen) {
            case INTRO -> intro();
            case CLEAR -> {
                String k = mode != Mode.ORDERS ? "clear.rain" : rules.missed == 0 ? "clear" : "clear.part";
                banner(host.tr(k), host.tr(k + ".sub"), at, CLEAR, GREEN, 60);
            }
            case LOST -> banner(host.tr("lost." + rules.end.ordinal()), host.tr("lost.sub." + rules.end.ordinal()), at, LOST + 0.4F, RED, 60);
            default -> {
                if (at < 0.9F) big(host.tr("go"), at, 0xFFFFE27A);
                else if (said < 2.2F) banner(host.tr("map." + rules.world.ordinal()), host.tr("map.sub." + rules.world.ordinal()), said, 2.2F, 0xFF9A78E0, 60);
            }
        }
    }

    private void intro() {
        if (at < 1.5F) {
            String a = mode == Mode.ORDERS ? host.tr("intro.order", level) : host.tr("mode." + mode.ordinal());
            banner(a, host.tr(mode == Mode.ORDERS ? "intro.order.sub" : "mode.sub." + mode.ordinal(), rules.total), at, 1.5F, MODE_COLOR[mode.ordinal()], 10);
        } else if (count > 0 && count <= 3) big(Integer.toString(count), 0.72F - (INTRO - at - (count - 1) * 0.72F), WHITE);
    }

    /** Большая цифра отсчёта: выпрыгивает и тает. */
    private void big(String s, float t, int color) {
        float k = Math.min(1, t / 0.12F), a = Math.min(1, (0.9F - t) * 4);
        if (a <= 0) return;
        ui.title(s, Cam.W / 2F, 118 - Math.round(Motion.back(k) * 8), 4, alpha(color, a), alpha(INK, a));
    }

    /** Что подсказать внизу экрана (null — ничего). */
    private String hint() {
        boolean fresh = host.number("runs", 0) < 4 || mode == Mode.ORDERS && level <= 2;
        if (!fresh || hintT > 21) return null;
        if (rules.world == World.SPACE && hintT > 5) return host.tr("hint.space");
        if (rules.world == World.SEA && hintT > 5) return host.tr("hint.sea");
        if (hintT < 6) return host.tr("hint.move");
        if (hintT < 12) return host.tr("hint.slide");
        return mode == Mode.CHASE ? host.tr("hint.chase") : mode == Mode.FISHING ? host.tr("hint.rain") : host.tr("hint.client");
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        switch (i) {
            case 0 -> ui.sprite(Art.H_STEER, x + 22 - Art.H_STEER.w() / 2, y + 17 - Art.H_STEER.h() / 2);
            case 1 -> {
                ui.sprite(Art.H_JUMP, x + 22 - Art.H_JUMP.w() / 2, y + 4);
                ui.sprite(Art.H_DOWN, x + 22 - Art.H_DOWN.w() / 2, y + 18);
            }
            case 2 -> {
                ui.sprite(Art.H_ZONE, x + 22 - Art.H_ZONE.w() / 2, y + 22);
                ui.sprite(Art.FOOD[0], x + 22 - Art.FOOD[0].w() / 2, y + 4 - Math.round(2 * Math.abs(sin(time * 4))));
            }
            default -> {
                for (int k = 0; k < 4; k++) {
                    Spr s = Art.BONUS[k];
                    ui.sprite(s, x + 12 + k % 2 * 20 - s.w() / 2, y + 9 + k / 2 * 16 - s.h() / 2);
                }
            }
        }
    }

    // ------------------------------------------------------------------ выбор заезда
    private void wallet(int x, int y) {
        String s = Hud.big(host.number("fish", 0));
        int w = width(s, true) + 30;
        ui.fill(x, y, w, 18, 0xFF3A2A5C);
        ui.sprite(Art.FISH, x + 7, y + 6);
        ui.text(s, x + 23, y + 6, GOLD, SHADE, true);
    }

    /** Карточка-кнопка: подпись рисуем сами. */
    private boolean card(int x, int y, int w, int h, int color, boolean chosen) {
        if (chosen) {
            ui.fill(x - 2, y - 2, w + 4, h + 4, 0xFFFF9A3C);
            ui.fill(x - 3, y - 1, w + 6, h + 2, 0xFFFF9A3C);
        }
        return ui.button(x, y, w, h, "", color, null);
    }

    @Override
    protected void drawSelect() {
        int w = 456, h = 300, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("select"), PINK);
        for (int i = 0; i < 4; i++) {
            int by = y + 34 + i * 46;
            boolean on = mode.ordinal() == i;
            if (card(x + 12, by, 176, 40, on ? MODE_COLOR[i] : mix(MODE_COLOR[i], 0xFF8E82AE, 0.62F), on)) mode = Mode.values()[i];
            Spr s = Art.MODE[i];
            ui.sprite(s, x + 28 - s.w() / 2, by + 19 - s.h() / 2);
            ui.fit(host.tr("mode." + i), x + 114, by + 9, 138, WHITE, 0xFF3A2A5C, true);
            ui.fit(host.tr("mode.info." + i), x + 114, by + 23, 140, 0xFFFFF3FA, 0, false);
        }
        int rx = x + 204, rw = w - 216;
        if (mode == Mode.ORDERS) route(rx, y + 34, rw);
        else for (int i = 0; i < 4; i++) {
            int cx = rx + i % 2 * 124, cy = y + 34 + i / 2 * 92;
            if (card(cx, cy, 114, 86, map.ordinal() == i ? 0xFFFFC94A : 0xFF8C7BD8, map.ordinal() == i)) map = World.values()[i];
            ui.sprite(Art.MAP[i], cx + 3, cy + 2);
            ui.fill(cx + 3, cy + 62, 108, 12, 0xB822183C);
            ui.fit(host.tr("map." + i), cx + 57, cy + 65, 104, Hud.WORLD[i], SHADE, true);
        }
        int best = host.number("best." + MODES[mode.ordinal()], 0);
        ui.center(best > 0 ? host.tr("select.best", Hud.big(best)) : host.tr("select.none"), rx + rw / 2F, y + 224, SOFT, 0, false);
        wallet(x + 12, y + h - 30);
        if (ui.button(x + 100, y + h - 32, 100, 22, host.tr("garage"), AMBER, null)) go(Screen.GARAGE);
        if (ui.button(x + 208, y + h - 32, 84, 22, host.tr("back"), GREY, null)) go(Screen.TITLE);
        if (ui.button(x + 300, y + h - 34, 144, 26, host.tr("select.go"), PINK, Art.PLAY)) {
            host.number("runs", 0, host.number("runs", 0) + 1);
            wipe(this::start);
        }
        ui.oy = 0;
    }

    /** Доставка: какой по счёту заказ и по каким картам дальше. */
    private void route(int x, int y, int w) {
        int top = Math.max(1, host.number("order", 1));
        order = Math.max(1, Math.min(top, order));
        int m = (order - 1) % 4;
        ui.fill(x, y, w, 178, 0xFFF3EAF6);
        ui.fill(x + w / 2F - 56, y + 27, 112, 76, INK);
        ui.sprite(Art.MAP[m], x + w / 2F - 54, y + 29);
        ui.fit(host.tr("intro.order", order), x + w / 2F, y + 10, w - 80, INK, 0, true);
        if (order > 1 && ui.button(x + 8, y + 54, 26, 22, "<", BLUE, null)) order--;
        if (order < top && ui.button(x + w - 34, y + 54, 26, 22, ">", BLUE, null)) order++;
        ui.fill(x + w / 2F - 54, y + 89, 108, 12, 0xB822183C);
        ui.fit(host.tr("map." + m), x + w / 2F, y + 92, 104, Hud.WORLD[m], SHADE, true);
        for (int i = 0; i < 2; i++) {
            Spr s = Art.FOOD[m * 2 + i];
            ui.sprite(s, x + w / 2F - 54 + i * 90 + (i == 0 ? 2 : 0), y + 31);
        }
        ui.center(host.tr("intro.order.sub", Math.min(8, 3 + (order + 1) / 2)), x + w / 2F, y + 112, INK, 0, false);
        for (int i = 0; i < 4; i++) {                             // эта карта и следующие
            int k = (order - 1 + i) % 4, cx = x + 20 + i * 52;
            ui.fill(cx, y + 130, 44, 12, i == 0 ? 0xFF8C7BD8 : 0xFFB4A6DC);
            ui.fit(host.tr("map.short." + k), cx + 22, y + 133, 42, WHITE, 0, false);
            if (i < 3) ui.fill(cx + 46, y + 135, 4, 2, 0xFF9A8CB4);
        }
        String[] tip = host.tr("select.tip").split("\n");
        for (int i = 0; i < tip.length; i++) ui.center(tip[i], x + w / 2F, y + 151 + i * 11, 0xFF6E5F92, 0, false);
    }

    // ------------------------------------------------------------------ гараж
    @Override
    protected void drawGarage() {
        int w = 456, h = 300, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2, money = host.number("fish", 0), cat = cat();
        sheet(w, h, host.tr("garage"), AMBER);
        for (int i = 0; i < 4; i++) {
            int cx = x + 12 + i % 2 * 112, cy = y + 34 + i / 2 * 114;
            boolean own = owned(i), on = own && cat == i, can = money >= CAT_PRICE[i];
            if (card(cx, cy, 104, 106, on ? 0xFFFFC94A : own ? 0xFF8C7BD8 : 0xFFA89CC4, on)) {
                if (own) host.number("cat", 0, i);
                else if (can) {
                    host.number("fish", 0, money - CAT_PRICE[i]);
                    host.number("cats", 1, host.number("cats", 1) | 1 << i);
                    host.number("cat", 0, i);
                    host.sound(Snd.FANFARE, 0.6F, 1.1F);
                    confetti(40);
                } else host.sound(Snd.NOPE, 0.6F, 1);
            }
            Spr s = Art.CAT[i];
            ui.sprite(s, cx + 52 - s.w() / 2, cy + 6, own ? WHITE : 0xFFB8B0D0);
            ui.fit(host.tr("cat." + i), cx + 52, cy + 54, 96, WHITE, 0xFF3A2A5C, true);
            String[] perk = host.tr("cat.info." + i).split("\n");
            for (int k = 0; k < perk.length; k++) ui.fit(perk[k], cx + 52, cy + 66 + k * 9, 98, on ? 0xFF7A4A10 : own ? 0xFFFFFFFF : 0xFFF0EAFA, 0, false);
            if (on) ui.fit(host.tr("cat.on"), cx + 52, cy + 91, 96, 0xFF7A4A10, 0, true);
            else if (own) ui.fit(host.tr("cat.take"), cx + 52, cy + 91, 96, 0xFFE9E0FF, SHADE, true);
            else price(cx + 52, cy + 91, CAT_PRICE[i], can);
        }
        int rx = x + 240, rw = w - 252;
        ui.text(host.tr("up"), rx, y + 38, INK, 0, true);
        for (int i = 0; i < 3; i++) {
            int ry = y + 52 + i * 62, lv = boost(i);
            ui.fill(rx, ry, rw, 56, 0xFFF3EAF6);
            Spr s = Art.BONUS[i == 0 ? 0 : i == 1 ? 2 : 3];
            ui.sprite(s, rx + 14 - s.w() / 2, ry + 14 - s.h() / 2);
            ui.fit(host.tr("up." + i), rx + 26 + (rw - 32) / 2F, ry + 6, rw - 34, INK, 0, true);
            ui.fit(host.tr("up.info." + i), rx + 26 + (rw - 32) / 2F, ry + 18, rw - 34, 0xFF6E5F92, 0, false);
            for (int k = 0; k < UP_PRICE.length; k++) {
                ui.fill(rx + 8 + k * 17, ry + 38, 14, 8, INK);
                ui.fill(rx + 9 + k * 17, ry + 39, 12, 6, k < lv ? 0xFF7CE08C : 0xFFCFC2E0);
            }
            if (lv >= UP_PRICE.length) ui.fit(host.tr("up.max"), rx + rw - 48, ry + 39, 84, GOOD, 0, true);
            else {
                int p = UP_PRICE[lv];
                boolean can = money >= p;
                if (ui.button(rx + rw - 88, ry + 30, 82, 21, "", can ? PINK : 0xFFA89CC4, null)) {
                    if (can) {
                        host.number("fish", 0, money - p);
                        host.number("up." + UPS[i], 0, lv + 1);
                        host.sound(Snd.POWER, 0.7F, 1);
                    } else host.sound(Snd.NOPE, 0.6F, 1);
                }
                price(rx + rw - 47, ry + 37, p, can);
            }
        }
        wallet(x + 12, y + h - 30);
        ui.center(host.tr("garage.tip"), x + 220, y + h - 24, SOFT, 0, false);
        if (ui.button(x + w - 128, y + h - 32, 116, 22, host.tr("back"), GREY, null)) go(Screen.SELECT);
        ui.oy = 0;
    }

    private void price(int cx, int y, int p, boolean can) {
        String s = Integer.toString(p);
        int w = width(s, true) + 16;
        ui.sprite(Art.FISH, cx - w / 2F, y);
        ui.text(s, cx - w / 2F + 16, y, can ? GOLD : 0xFFFFB0B0, SHADE, true);
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {
        float c = counted();
        int all = rules.total;
        summary(host.tr("summary", level), GREEN, score() - Math.round((bonusTime + bonusClean) * (1 - c)), host.tr("sum.next", host.tr("map." + level % 4)), host.tr("sum.go"),
                new Row(host.tr("sum.served"), host.tr("sum.of", rules.served, all), rules.missed == 0 ? GOOD : INK),
                new Row(host.tr("sum.time"), "+" + Math.round(bonusTime * c), GOOD),
                new Row(host.tr("sum.clean"), bonusClean > 0 ? "+" + Math.round(bonusClean * c) : "—", bonusClean > 0 ? GOOD : MUTED));
    }

    @Override
    protected void drawOver() {
        String t = done && mode == Mode.FISHING ? host.tr("over.rain") : host.tr("lost." + rules.end.ordinal());
        over(t, new Row(host.tr("over.metres"), host.tr("hud.metres", Hud.big(level())), INK), new Row(host.tr("over.fish"), "+" + (fish + rules.catches), MONEY),
                new Row(host.tr("over.served"), Integer.toString(served + rules.served), INK));
    }

    // ------------------------------------------------------------------ для проверок
    void jump(Mode m, World w, int lv) {
        bank();
        demo = true;                                            // счёт прошлого заезда уже записан
        mode = m;
        map = w;
        order = lv;
        start();
    }

    void go2(Screen s) {
        go(s);
    }

    Rules rules() {
        return rules;
    }

    Hud hud() {
        return hud;
    }

    Cam cam() {
        return cam;
    }
}
