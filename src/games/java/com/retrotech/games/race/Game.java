package com.retrotech.games.race;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;
import static com.retrotech.games.race.Race.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;
import com.retrotech.games.race.Course.Hazard;
import java.util.HashSet;
import java.util.Set;

/** «Кото-ралли»: шесть трасс, шесть режимов, занос с искрами, предметы и гараж. Против ботов, вдвоём за одной клавиатурой или с друзьями на сервере. */
public final class Game extends Shell implements Race.Events {
    static final int[][] PRICE = {{0, 0, 0, 0, 0, 0}, {0, 60, 90, 140, 200, 260, 320, 450}, {0, 50, 80, 110, 170, 260}, {0, 0, 80, 120, 150, 90, 110, 300}, {0, 0, 0, 0, 0, 0, 40, 40, 60, 60, 60, 90}};
    private static final String[] PART = {"coat", "body", "wheels", "hat", "paint"};
    private static final int[] MODE_COLOR = {0xFFE8A02E, 0xFFE8638C, 0xFFD8483C, 0xFF3E9CD8, 0xFF8C6CD8, 0xFF3EA86C}, MAP_COLOR = {0xFF9FE88A, 0xFFFFC4CC, 0xFFCDE8FF, 0xFFFF9CE0, 0xFFFFB070, 0xFFC4B2FF}, CUP_COLOR = {0xFF5AB4E8, 0xFF9C6CE8, 0xFFE8A02E};
    /** Призы рыбками за место: за заезд и за кубок. */
    private static final int[] PRIZE = {30, 20, 14, 8, 5, 3}, CUP_PRIZE = {80, 50, 32, 18, 12, 8}, SCORE = {100, 70, 50, 35, 20, 10};
    /** Время на медали: золото, серебро, бронза — в шагах; считает проверочная программа по ботам. */
    static final int[][] MEDAL = {{4080, 4380, 4860}, {3780, 4080, 4560}, {4080, 4320, 4740}, {3900, 4260, 4860}, {3840, 4080, 4680}, {4320, 5040, 6000}};
    private static final int[] METAL = {0xFFFFD23F, 0xFFDCE6F6, 0xFFE8A468};
    private static final int P1 = 0, P2 = 3, SHIFT_L = 340, CTRL_L = 341, SHIFT_R = 344, CTRL_R = 345, SLASH = 47, DOT = 46, PAD_DOT = 330, PAD_PLUS = 334;

    private final View view;
    private final Hud hud;
    private final Link link;
    private final Chase[] eyes = {new Chase(), new Chase()};
    private final Cam cam2 = new Cam();
    private Session s;
    private boolean demo, saved, online, duo;
    // выбор
    private Mode mode = Mode.CUP;
    private int map, cup, bots = 1, laps = 3;
    private Screen from = Screen.SELECT;
    // заезд
    private final int[] looks = new int[SEATS];
    private final String[] names = {"", "", "", "", "", ""};
    private final Set<Integer> keys = new HashSet<>();
    private int count, earned, round, lapShown, lastTick, watch = -1;
    private float goT = 9, lapT = 9, calm, lastX, lastY, toastT, doneT, demoT, outT, siren;
    private boolean fast, finished;
    private String toast, lapText = "", lapSub = "";
    private int lapColor = WHITE;
    /** Заезд на время: сколько прошло к концу каждого круга. */
    private final int[] split = new int[5];
    private final View.Actor[] cast = new View.Actor[SEATS];
    private Ghost record, best;
    private int medal = -1;
    private boolean newBest;

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        Course.warm();
        view = new View(model, host);
        hud = new Hud(ui, host);
        link = new Link(host::send, host::receive, this);
        mode = Mode.values()[Math.floorMod(host.number("mode", 0), 6)];
        map = Math.floorMod(host.number("map", 0), 6);
        cup = Math.floorMod(host.number("cup", 0), 3);
        bots = Math.floorMod(host.number("bots", 1), 3);
        laps = Math.max(1, Math.min(5, host.number("laps", 3)));
        title();
    }

    // ------------------------------------------------------------------ переходы между экранами
    @Override
    protected void title() {
        paused = false;
        flat.clear();
        bank();
        quit();
        attract();
        go(Screen.TITLE);
    }

    /** На заставке гоняются боты. */
    private void attract() {
        demo = true;
        online = false;
        int c = rnd.nextInt(Course.IDS.length);
        java.util.Arrays.fill(looks, -1);
        looks[0] = look();
        System.arraycopy(Look.cast(looks, rnd), 0, looks, 0, SEATS);
        s = new Session.Local(new Match.Setup(Mode.RACE, c, new byte[] {2, 2, 2, 2, 2, 2}, looks.clone(), 2, 9, rnd.nextLong()), new int[0], this);
        s.match.t = 1;
        roll = 420;
        view.reset();
        hud.reset();
        view.ghost = null;
        view.want(c);
    }

    /** Сколько шагов боты на заставке ещё проедут за кулисами, чтобы не стоять на старте. */
    private int roll;

    /** За кулисами едут понемногу: семь секунд гонки за один кадр были бы заметным рывком. */
    private void roll() {
        long t = System.nanoTime();
        while (roll > 0 && (roll % 8 != 0 || System.nanoTime() - t < 1_500_000L)) {
            s.advance(1F / HZ);
            roll--;
        }
        if (roll > 0) return;
        view.reset();
        hud.reset();
        demoT = 0;
    }

    @Override
    protected void play() {
        go(Screen.SELECT);
        warm();
    }

    /** Прочитать выбранную трассу заранее. */
    private void warm() {
        view.want(mode == Mode.CUP ? Match.CUPS[cup][0] : map);
    }

    @Override
    protected void start() {
        bank();
        quit();
        demo = online = false;
        roll = 0;
        boolean trial = mode == Mode.TRIAL, two = duo && !trial;
        java.util.Arrays.fill(looks, -1);
        looks[P1] = look();
        if (two) looks[P2] = Look.of((Look.coat(look()) + 3) % Look.COATS, (Look.body(look()) + 1) % Kart.BODIES.length, 0, 0, (Look.paint(look()) + 1) % 6);
        System.arraycopy(Look.cast(looks, rnd), 0, looks, 0, SEATS);
        byte[] kinds = new byte[SEATS];
        for (int i = 0; i < SEATS; i++) kinds[i] = (byte) (i == P1 || two && i == P2 ? 1 : trial ? 0 : 2);
        s = new Session.Local(new Match.Setup(mode, mode == Mode.CUP ? cup : map, kinds, looks.clone(), trial ? 1 : bots, trial ? 3 : laps, rnd.nextLong()), two ? new int[] {P1, P2} : new int[] {P1}, this);
        for (int i = 0; i < SEATS; i++) names[i] = host.tr("cat." + Look.coat(looks[i]));
        if (!host.player().isEmpty()) names[P1] = host.player();
        if (two) names[P2] = host.tr("p2");
        view.ghost = null;
        best = trial ? Ghost.load(host.note("ghost." + map)) : null;
        begin();
    }

    private void begin() {
        fresh();
        saved = paused = fast = finished = false;
        earned = round = 0;
        lastTick = count = watch = -1;
        goT = lapT = 9;
        doneT = outT = siren = 0;
        medal = -1;
        newBest = false;
        flat.clear();
        keys.clear();
        letGo();
        hud.reset();
        host.number("runs", 0, host.number("runs", 0) + 1);
        go(Screen.RUN);
    }

    @Override
    protected void next() {}

    /** Игра кончилась или её бросили: рыбки — в кошелёк, один раз. */
    private void bank() {
        if (demo || saved || s == null || s.match == null) return;
        saved = true;
        Match m = s.match;
        int me = s.seat;
        earned = m.total[me] + (m.phase == Match.Phase.RACE ? m.race.karts[me].fish : 0);
        if (m.over() && m.set.mode() != Mode.TRIAL) earned += (m.set.mode() == Mode.CUP ? CUP_PRIZE : PRIZE)[m.place(me)] * (m.rounds() > 3 ? 2 : 1);
        earned += bonus;
        bonus = 0;
        host.number("fish", 0, host.number("fish", 0) + earned);
        String key = "best." + m.set.mode().ordinal();
        if (m.over() && points() > host.number(key, 0)) host.number(key, 0, points());
    }

    private int bonus;

    /** Выйти из сетевой игры, если мы в ней. */
    private void quit() {
        if (link.room != null || link.match != null) link.leave();
        online = false;
    }

    @Override
    protected void stopping() {
        bank();
        quit();
        host.motor(0, 1);
    }

    /** Очки для таблицы рекордов: место, сила ботов и рыбки. */
    private int points() {
        if (demo || s == null || s.match == null) return 0;
        Match m = s.match;
        int me = s.seat, f = m.total[me], hard = 2 + m.set.level();
        if (!m.over()) return 0;
        return switch (m.set.mode()) {
            case CUP -> m.points[me] * 10 * hard / 2 + f * 2;
            case FISH -> f * 5;
            case TRIAL -> medal < 0 ? 10 : new int[] {300, 200, 100}[medal];
            default -> SCORE[m.place(me)] * hard / 2 + f * 2;
        };
    }

    @Override
    protected int score() {
        return points();
    }

    @Override
    protected int level() {
        return s == null || s.match == null ? 1 : s.match.place(s.seat) + 1;
    }

    @Override
    protected boolean freezes() {
        return !online;
    }

    @Override
    protected Screen behind(Screen sc) {
        return switch (sc) {
            case GARAGE -> from == Screen.ROOM && link.room == null ? Screen.SELECT : from;
            case LOBBY -> {
                link.quiet();
                yield Screen.SELECT;
            }
            case ROOM -> {
                quit();
                attract();
                link.watch(look());
                yield Screen.LOBBY;
            }
            default -> Screen.TITLE;
        };
    }

    // ------------------------------------------------------------------ свой карт
    int look() {
        int l = Look.safe(host.number("look", 0));
        int[] v = parts(l);
        for (int i = 0; i < 5; i++) if (!owned(i, v[i])) v[i] = 0;
        return Look.of(v[0], v[1], v[2], v[3], v[4]);
    }

    private static int[] parts(int l) {
        return new int[] {Look.coat(l), Look.body(l), Look.wheels(l), Look.hat(l), Look.paint(l)};
    }

    private static int with(int l, int tab, int v) {
        int[] p = parts(l);
        p[tab] = v;
        return Look.of(p[0], p[1], p[2], p[3], p[4]);
    }

    private boolean owned(int tab, int i) {
        return PRICE[tab][i] == 0 || (host.number("own." + PART[tab], 0) >> i & 1) == 1;
    }

    @Override
    protected Host.Track track() {
        if (screen != Screen.RUN || s.match == null) return Host.Track.RALLY;
        Match m = s.match;
        Race r = m.race;
        if (m.phase == Match.Phase.TABLE) return Host.Track.RALLY;
        if (m.phase == Match.Phase.RACE && r.tick > 0 && (lastLap() || r.mode == Mode.FISH && FISH_TIME - r.tick < 15 * HZ || (r.mode == Mode.KNOCK || r.mode == Mode.BOMB) && r.alive() <= 2)) return Host.Track.DASH;
        return switch (r.course.index) {
            case 2 -> Host.Track.SNOW;
            case 3 -> Host.Track.NEON;
            case 4 -> Host.Track.MINE;
            case 5 -> Host.Track.SPACE;
            default -> Host.Track.DRIVE;
        };
    }

    private boolean lastLap() {
        Race r = s.match.race;
        Kart k = r.karts[s.seat];
        return r.laps() && r.laps > 1 && !k.done && k.prog > (r.laps - 1) * r.course.len;
    }

    // ------------------------------------------------------------------ ввод
    private int bits(boolean second) {
        int b = 0;
        boolean two = !online && duo && s.match.set.mode() != Mode.TRIAL;
        for (int c : keys) {
            boolean arrow = c >= Keys.RIGHT && c <= Keys.UP;
            if (two && second != (arrow || c == SHIFT_R || c == DOT || c == Keys.PAD_0)) continue;
            if (!two && second) continue;
            b |= switch (c) {
                case 'A', Keys.LEFT -> LEFT;
                case 'D', Keys.RIGHT -> RIGHT;
                case 'W', Keys.UP -> GAS;
                case 'S', Keys.DOWN -> BRAKE;
                case Keys.SPACE, SHIFT_R, DOT, Keys.PAD_0 -> DRIFT;
                default -> 0;
            };
        }
        if (host.flag("autogas", false) && (b & BRAKE) == 0 && s.match.race.tick >= 0) b |= GAS;
        return b;
    }

    private void steer() {
        if (s == null || s.match == null) return;
        if (screen != Screen.RUN || paused) {
            letGo();
            return;
        }
        s.hold(online ? s.seat : P1, bits(false));
        if (twin()) s.hold(P2, bits(true));
        eyes[0].behind = keys.contains((int) 'C');
    }

    /** Играют ли сейчас вдвоём за одним экраном. */
    private boolean twin() {
        return !online && !demo && s != null && s.match != null && s.match.set.kinds()[P2] == 1;
    }

    private void letGo() {
        if (s != null && s.match != null) for (int i = 0; i < SEATS; i++) s.hold(i, 0);
    }

    private static boolean drives(int c) {
        return switch (c) {
            case 'W', 'A', 'S', 'D', 'C', Keys.UP, Keys.DOWN, Keys.LEFT, Keys.RIGHT, Keys.SPACE, SHIFT_R, DOT, Keys.PAD_0 -> true;
            default -> false;
        };
    }

    @Override
    protected boolean key(int code, boolean live) {
        if (screen != Screen.RUN || paused || s.match == null) return false;
        boolean two = twin();
        int me = online ? s.seat : P1;
        boolean waits = s.match.phase != Match.Phase.RACE || gone();
        if (waits && (code == Keys.SPACE || code == Keys.ENTER || code == Keys.PAD_ENTER || code == 'E')) {
            hurry();
            return true;
        }
        if (drives(code)) {
            keys.add(code);
            steer();
            return true;
        }
        switch (code) {
            case 'E', 'X', SHIFT_L, CTRL_L -> s.press(me, USE);
            case 'Q', 'H' -> s.press(me, HORN);
            case Keys.ENTER, Keys.PAD_ENTER, SLASH -> s.press(two ? P2 : me, USE);
            case CTRL_R, PAD_DOT, PAD_PLUS -> s.press(two ? P2 : me, HORN);
            default -> {
                return false;
            }
        }
        return true;
    }

    /** «Дальше»: пропустить облёт или таблицу, а если уже вылетел — промотать заезд. */
    void hurry() {
        if (s.match.phase == Match.Phase.RACE) {
            if (!online && gone()) fast = true;
            return;
        }
        s.press(online ? s.seat : P1, USE);
        if (twin()) s.press(P2, USE);
    }

    /** Людей за этим экраном в заезде больше нет: вылетели. */
    private boolean gone() {
        Race r = s.match.race;
        return !demo && s.match.phase == Match.Phase.RACE && r.karts[s.seat].out && (!twin() || r.karts[P2].out);
    }

    @Override
    protected void released(int code) {
        keys.remove(code);
        if (screen == Screen.RUN) steer();
    }

    @Override
    protected boolean clicked(double x, double y) {
        if (s.match == null) return true;
        if (s.match.phase != Match.Phase.RACE || gone()) hurry();
        else s.press(online ? s.seat : P1, USE);
        return true;
    }

    // ------------------------------------------------------------------ события гонки
    private void snd(Snd k, float v, float p) {
        if (!demo && !fast) host.sound(k, v, p);
    }

    /** Чем дальше от своего карта, тем тише; 0 — не слышно. */
    private float near(float x, float z) {
        float best = 0;
        for (int i = 0; i < SEATS; i++) if (s.mine(i)) {
            Kart k = s.match.race.karts[i];
            float a = k.x - x, b = k.z - z, d = (float) Math.sqrt(a * a + b * b);
            best = Math.max(best, 1 - d / 26);
        }
        return best;
    }

    private void at(Snd q, float x, float z, float v, float p) {
        float n = near(x, z);
        if (n > 0.05F) snd(q, v * n, p);
    }

    /** Надпись над своим картом. */
    private void pop(Kart k, String t, int color, boolean big) {
        if (demo || fast || !s.mine(k.seat)) return;
        hud.shout(twin() && k.seat == P2 ? 1 : 0, t, color, twin() ? 2 : 3);
    }

    private boolean me(Kart k) {
        return !demo && s.mine(k.seat);
    }

    @Override
    public void hop(Kart k) {
        view.hop(k);
        if (me(k)) snd(Snd.JUMP, 0.30F, 1.25F);
    }

    @Override
    public void land(Kart k, float force) {
        view.land(k, force);
        at(Snd.LAND, k.x, k.z, Math.min(0.7F, 0.15F + force * 0.05F), 1);
        if (me(k) && force > 6) eye(k).jolt(0.7F);
    }

    private Chase eye(Kart k) {
        return eyes[twin() && k.seat == P2 ? 1 : 0];
    }

    @Override
    public void trick(Kart k) {
        view.trick(k);
        if (!me(k)) return;
        snd(Snd.STAR, 0.5F, 1.2F);
        pop(k, pick("pop.trick"), 0xFFFFE27A, true);
    }

    @Override
    public void spark(Kart k, int level) {
        view.spark(k, level);
        if (me(k)) snd(Snd.SPARK, 0.5F, 0.8F + 0.25F * level);
    }

    @Override
    public void boost(Kart k, int why) {
        view.boost(k, why);
        if (!me(k)) return;
        snd(Snd.TURBO, why == 3 || why == 4 ? 0.75F : 0.55F, why == 1 ? 1.25F : why == 2 ? 1.1F : 1);
        if (why == 6) pop(k, host.tr("pop.start"), 0xFFFFE27A, true);
        else if (why == 7) pop(k, host.tr("pop.draft"), 0xFFBFF0FF, true);
        else if (why == 3) pop(k, host.tr("pop.ultra"), 0xFFF0A8FF, true);
    }

    @Override
    public void bump(Kart a, Kart b, float force) {
        view.bump(a, b, force);
        at(Snd.THUD, a.x, a.z, Math.min(0.6F, 0.15F + force * 0.05F), 1.2F);
        for (Kart k : new Kart[] {a, b}) if (me(k) && force > 3) eye(k).jolt(0.5F);
    }

    @Override
    public void wall(Kart k, float force) {
        view.wall(k, force);
        if (force > 5) {
            at(Snd.CRASH, k.x, k.z, 0.45F, 1.1F);
            if (me(k)) eye(k).jolt(0.9F);
        } else if (me(k) && time - scraped > 0.25F) {
            scraped = time;
            snd(Snd.SLIDE, 0.25F, 1.3F);
        }
    }

    private float scraped;

    @Override
    public void hurt(Kart k, int type, int by, boolean blocked) {
        view.hurt(k, type, blocked);
        Race r = s.match.race;
        boolean mine = me(k), byMe = !demo && by >= 0 && by != k.seat && s.mine(by);
        if (blocked) {
            at(Snd.BOX, k.x, k.z, 0.7F, 0.8F);
            if (mine) pop(k, host.tr("pop.saved"), 0xFFFFD8A0, true);
            return;
        }
        if (type == Kart.FALL) {
            if (mine) {
                snd(Snd.YELP, 0.6F, 0.9F);
                pop(k, pick("pop.fall"), 0xFF9FD8FF, true);
            }
            return;
        }
        at(type == Kart.SQUASH ? Snd.SLAM : Snd.BONK, k.x, k.z, 0.8F, type == Kart.SPIN ? 1 : 0.8F);
        if (mine) {
            snd(Snd.YELP, 0.5F, 1);
            eye(k).jolt(1.1F);
            pop(k, pick("pop.ouch"), 0xFFFF7A7A, true);
        } else if (byMe) {
            snd(Snd.STAR, 0.55F, 1.1F);
            pop(r.karts[by], host.tr("pop.hit", names[k.seat]), 0xFFFFE27A, true);
        }
    }

    @Override
    public void box(Kart k, int index) {
        view.box(s.match.race.course, index);
        if (me(k)) snd(Snd.POP, 0.55F, 1);
    }

    @Override
    public void got(Kart k, Item i) {
        if (!me(k)) return;
        snd(Snd.POWER, 0.5F, 1.1F);
        pop(k, host.tr("item." + Hud.icon(i)), 0xFFBFF0FF, true);
    }

    @Override
    public void use(Kart k, Item i) {
        switch (i) {
            case YARN, YARN3, MOUSE -> at(Snd.TOSS, k.x, k.z, 0.6F, i == Item.MOUSE ? 1.3F : 1);
            case MILK -> at(Snd.SPLASH, k.x, k.z, 0.5F, 1);
            case BOX -> at(Snd.BOX, k.x, k.z, 0.6F, 1);
            case MEOW -> {
                view.meow(k);
                at(Snd.MEOW, k.x, k.z, 1, 0.8F);
            }
            case LASER -> {
                at(Snd.ZAP, k.x, k.z, 0.6F, 1);
                Kart o = s.match.race.prey(k);
                if (o != null && me(o)) {
                    snd(Snd.ZAP, 0.6F, 0.8F);
                    pop(o, host.tr("pop.laser"), 0xFFFF7A7A, true);
                }
            }
            case VAC -> at(Snd.VACUUM, k.x, k.z, 0.8F, 1);
            default -> {}
        }
    }

    @Override
    public void fish(Kart k, int index) {
        view.took(k);
        if (me(k)) snd(Snd.FISH, 0.35F, 0.95F + 0.03F * Math.min(10, k.fish % 11));
    }

    @Override
    public void lost(Kart k, int n) {
        view.lost(k, n);
    }

    @Override
    public void back(Kart k) {
        view.back(k);
        if (me(k)) snd(Snd.BUBBLE, 0.6F, 1);
    }

    @Override
    public void lap(Kart k, int lap) {
        if (!me(k)) return;
        Race r = s.match.race;
        if (!r.laps()) {
            snd(Snd.BELL, 0.4F, 1.2F);
            return;
        }
        boolean end = lap == r.laps;
        snd(end ? Snd.HORN : Snd.BELL, 0.6F, 1.1F);
        if (twin()) {
            pop(k, end ? host.tr("lap.last") : host.tr("lap", lap), end ? 0xFFFF9AC0 : 0xFF8CF2A4, true);
            return;
        }
        lapT = 0;
        lapText = end ? host.tr("lap.last") : host.tr("lap", lap);
        lapSub = end ? host.tr("lap.last.sub") : host.tr("lap.sub", Hud.clock(r.tick));
        lapColor = WHITE;
        if (r.mode != Mode.TRIAL) return;
        split[lap - 2] = r.tick;
        int was = host.number("split." + r.course.index + "." + (lap - 2), 0), d = r.tick - was;
        lapSub = Hud.clock(r.tick);
        if (was == 0) return;                                    // сравнение с рекордом: на сколько впереди или позади
        lapSub += "  " + (d <= 0 ? "−" : "+") + Hud.clock(Math.abs(d));
        lapColor = d <= 0 ? 0xFF8CF2A4 : 0xFFFFB0A0;
    }

    @Override
    public void finish(Kart k) {
        view.finish(k);
        if (!me(k)) return;
        boolean good = k.place < 3 || s.match.set.mode() == Mode.TRIAL;
        snd(good ? Snd.FANFARE : Snd.YUM, 0.75F, 1);
        if (good) confetti(80);
        doneT = 0;
        finished = true;
        if (s.match.set.mode() == Mode.TRIAL) timed(k.finish);
    }

    /** Заезд на время окончен: медаль, рекорд, призрак. */
    private void timed(int t) {
        int c = s.match.race.course.index, had = host.number("medal." + c, 0);
        medal = -1;
        for (int i = 2; i >= 0; i--) if (t <= MEDAL[c][i]) medal = i;
        int now = medal < 0 ? 0 : 3 - medal;
        if (now > had) {
            bonus += (now - had) * 25;
            host.number("medal." + c, 0, now);
        }
        int old = host.number("time." + c, 0);
        newBest = old == 0 || t < old;
        split[s.match.race.laps - 1] = t;
        if (newBest) {
            host.number("time." + c, 0, t);
            for (int i = 0; i < s.match.race.laps - 1; i++) host.number("split." + c + "." + i, 0, split[i]);
            if (record != null) {
                record.time = t;
                host.note("ghost." + c, record.save());
            }
        }
    }

    @Override
    public void out(Kart k) {
        view.boom(k);
        at(Snd.PUFF, k.x, k.z, 0.7F, 1);
        if (!me(k)) return;
        snd(Snd.OUT, 0.7F, 1);
        outT = 0;
    }

    @Override
    public void bounce(Shot q) {
        at(Snd.BONK, q.x, q.z, 0.3F, 1.4F);
    }

    @Override
    public void gone(Shot q) {
        view.gone(q);
        if (q.kind == Item.YARN) for (Kart k : s.match.race.karts) if (k.hurt == Kart.SPIN && k.hurtT > SPIN_T - 3 && Math.abs(k.x - q.x) + Math.abs(k.z - q.z) < 3) view.tangled(k);
    }

    @Override
    public void splash(Puddle p) {
        view.splash(p.x, p.y, p.z);
        at(Snd.SPLASH, p.x, p.z, 0.7F, 1);
    }

    @Override
    public void slam(Hazard h, boolean hit) {
        Race r = s.match.race;
        if (!hit) return;
        float lat = h.lat(r.tick);
        view.slam(r.course, h, true, lat);
        Course.Way w = r.course.ways[h.way];
        float x = w.px(h.s / w.ds, lat), z = w.pz(h.s / w.ds, lat), n = near(x, z);
        if (n <= 0.05F) return;
        snd(h.kind == 5 ? Snd.OVEN : Snd.SLAM, 0.9F * n, h.kind == 7 ? 0.8F : 1);
        if (!demo) for (Chase c : eyes) c.jolt(n * 0.9F);
    }

    @Override
    public void horn(Kart k) {
        view.horn(k);
        at(Snd.HONK, k.x, k.z, 0.6F, 0.9F + 0.07F * k.seat);
    }

    @Override
    public void pass(Kart a, Kart to) {
        if (demo) return;
        if (me(to)) {
            snd(Snd.FUSE, 0.7F, 1);
            pop(to, host.tr("pop.bomb"), 0xFFFF7A7A, true);
        } else if (a != null && me(a)) {
            snd(Snd.KICK, 0.6F, 1);
            pop(a, host.tr("pop.passed"), 0xFF8CF2A4, true);
        }
    }

    @Override
    public void boom(Kart k) {
        at(Snd.BOOM, k.x, k.z, 1, 0.9F);
        if (near(k.x, k.z) > 0.3F && !demo) for (Chase c : eyes) c.jolt(1.4F);
    }

    @Override
    public void tube(Kart k, boolean in) {
        if (me(k)) snd(Snd.PORTAL, 0.8F, in ? 1 : 1.3F);
    }

    @Override
    public void go() {
        if (demo) return;
        goT = 0;
        host.sound(Snd.GO, 0.7F, 1);
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        link.poll();
        network();
        goT += dt;
        lapT += dt;
        doneT += dt;
        outT += dt;
        demoT += dt;
        toastT = down(toastT, dt);
        calm = Math.abs(mx - lastX) + Math.abs(my - lastY) > 1 ? 0 : calm + dt;
        lastX = mx;
        lastY = my;
        if (screen == Screen.ROOM || screen == Screen.GARAGE || screen == Screen.OVER) {
            if (online) s.advance(dt);
            view.idle(dt);
            motor(null);
            return;
        }
        if (s.match == null) return;
        if (roll > 0) roll();
        if ((roll > 0 || !view.ready(course())) && !online) {
            view.idle(dt);
            motor(null);
            return;
        }
        steer();
        s.advance(dt * (fast ? 8 : 1));
        if (s.match == null) return;
        if (demo && s.match.phase != Match.Phase.RACE) {
            attract();
            return;
        }
        if (screen == Screen.RUN) run();
        if (!view.ready(course())) {
            view.idle(dt);
            return;
        }
        view.update(dt, s);
        hud.update(dt, s);
        look(dt);
    }

    private int course() {
        return s.match.race.course.index;
    }

    /** Гул своего мотора. */
    private void motor(Kart k) {
        if (k == null || demo || paused) {
            host.motor(0, 1);
            return;
        }
        float v = Math.abs(k.v) / TOP;
        host.motor(s.match.phase == Match.Phase.RACE && !fast ? 0.20F + 0.16F * Math.min(1.3F, v) : 0, 0.62F + 0.62F * v + (k.boost > 0 ? 0.18F : 0) + (k.air ? 0.12F : 0));
    }

    /** Что случилось в сети с прошлого шага. */
    private void network() {
        if (link.called) {
            link.called = false;
            say("room.called");
        }
        if (link.started) {
            link.started = false;
            online = true;
            demo = false;
            roll = 0;
            s = link;
            view.ghost = null;
            System.arraycopy(link.match.set.looks(), 0, looks, 0, SEATS);
            seats();
            begin();
            return;
        }
        if (link.gone > 0) {
            int why = link.gone;
            link.gone = 0;
            if (online || screen == Screen.ROOM) {
                attract();
                paused = false;
                go(Screen.LOBBY);
                link.watch(look());
            }
            if (why != Rooms.LEFT) say("gone." + why);
        }
        if (link.room != null) {
            if (screen == Screen.LOBBY) go(Screen.ROOM);
            if (online && screen != Screen.OVER) seats();           // на пьедестале имена те, с кем ехали, даже если кто-то уже ушёл
        }
    }

    /** Кто за какими местами в сетевой игре. */
    private void seats() {
        Link.Room r = link.room;
        for (int i = 0; i < SEATS; i++) names[i] = r != null && r.kinds[i] == 1 ? r.names[i] : host.tr("cat." + Look.coat(looks[i]));
    }

    private void say(String key) {
        toast = host.tr(key);
        toastT = 3;
        host.sound(Snd.DING, 0.6F, 1);
    }

    private void run() {
        Match m = s.match;
        if (online && link.loaded() < 1) return;
        Race r = m.race;
        if (m.round != round) {                                  // новая трасса
            round = m.round;
            count = 4;
            lastTick = -1;
            lapT = goT = 9;
            fast = finished = false;
            watch = -1;
            view.reset();
            hud.reset();
            for (Chase c : eyes) c.reset();
            record = m.set.mode() == Mode.TRIAL ? new Ghost(looks[s.seat]) : null;
            view.ghost = best;
        }
        switch (m.phase) {
            case RACE -> {
                if (r.tick < 0) {
                    int c = (-r.tick + HZ - 1) / HZ;
                    if (c < count && c <= 3) host.sound(Snd.COUNT, 0.6F, 1);
                    count = Math.min(count, c);
                }
                if (record != null && !finished) record.add(r.tick, r.karts[s.seat]);
                int left = r.mode == Mode.FISH ? FISH_TIME - r.tick : r.mode == Mode.KNOCK ? r.knock : r.mode == Mode.BOMB && r.holder >= 0 ? r.fuse : 9999, t = (left + HZ - 1) / HZ;
                if (t != lastTick && t <= 5 && t > 0 && r.tick > 0) snd(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
                lastTick = t;
                bells(r);
                Kart k = r.karts[s.seat];
                if (k.out && watch < 0) watch = r.order[0];
                if (k.out && watch >= 0 && (r.karts[watch].out || time % 9 < 0.02F)) watch = r.order[0];
            }
            case TABLE -> {
                fast = false;
                if (m.round < m.rounds()) view.want(m.course(m.round));
            }
            case OVER -> {
                bank();
                submit();
                podium();
                if (m.place(s.seat) < 3) {
                    confetti(110);
                    host.sound(Snd.FANFARE, 0.8F, 1);
                } else host.sound(Snd.YUM, 0.6F, 1);
                paused = false;
                go(Screen.OVER);
            }
            default -> {}
        }
        motor(m.phase == Match.Phase.RACE && !r.karts[s.seat].out ? s.kart(s.seat) : null);
    }

    /** Звонок у переезда, пока едет поезд. */
    private void bells(Race r) {
        for (Hazard h : r.course.hazards) if (h.kind == 4) {
            int c = h.clock(r.tick);
            if ((c < 150 || c > h.period - 60) && time - siren > 0.5F) {
                siren = time;
                Course.Way w = r.course.ways[h.way];
                float n = near(w.px(h.s / w.ds, 0), w.pz(h.s / w.ds, 0));
                if (n > 0.05F) snd(Snd.BELL, 0.35F * n, 1.5F);
            }
        }
    }

    // ------------------------------------------------------------------ камера и сцена
    private final Session.Pose pose = new Session.Pose();

    private void look(float dt) {
        Match m = s.match;
        Race r = m.race;
        float farthest = view.world().far;
        boolean two = twin();
        for (int i = 0; i < (two ? 2 : 1); i++) {
            Cam c = i == 0 ? cam : cam2;
            if (two) c.window(0, i == 0 ? 0 : 161, Cam.W, 159);
            else c.window(0, 0, Cam.W, Cam.H);
            Chase e = eyes[i];
            e.fov = two ? 40 : 56;
            int seat = demo ? r.order[(int) (demoT / 7) % 4] : i == 1 ? P2 : watch >= 0 ? watch : s.seat;
            Kart k = s.kart(seat);
            s.pose(seat, pose);
            if (m.phase == Match.Phase.INTRO) e.intro(c, r.course, pose, 1 - (m.t - s.part) / Match.INTRO, farthest);
            else if (k.done && !demo && (doneT > 1.2F || m.phase != Match.Phase.RACE)) e.circle(c, pose, doneT, farthest);
            else if (demo && (int) (demoT / 7) % 2 == 1) side(c, k, r.course, farthest, dt);
            else e.follow(c, pose, k, r.course, farthest, dt, time);
        }
    }

    private int post = -1;

    /** На заставке: камера у обочины, карты проносятся мимо. */
    private void side(Cam c, Kart k, Course co, float farthest, float dt) {
        Course.Way w = co.main;
        float t = w.wrap(co.along(k.way, k.t) / w.ds);
        int step = Math.round(30 / w.ds);
        int p = (int) (t / step) * step + step / 2;
        post = p;
        float u = w.wrap(p), lat = w.bend[w.at(p)] > 0 ? w.hw[w.at(p)] + 0.9F : -w.hw[w.at(p)] - 0.9F, x = w.px(u, lat), z = w.pz(u, lat), y = w.mix(w.y, u) + 1.15F;
        c.look(x, y, z, pose.x, pose.y + 0.7F, pose.z);
        c.zoom(42, farthest);
    }

    @Override
    protected void scene(Stage st) {
        if (screen == Screen.ROOM || screen == Screen.GARAGE || screen == Screen.OVER) {
            theatre(st);
            return;
        }
        if (s.match == null || roll > 0 || online && link.loaded() < 1 || !view.ready(course()) || cam.far < 1) {
            cam.window(0, 0, Cam.W, Cam.H);
            cam.set(1.4F, 2.2F, 6.4F, 0.10F, -0.16F).zoom(46, 60);
            view.show(st, cam, View.Set.GARAGE, new View.Actor[] {new View.Actor(look(), -1.35F, 0.16F, 0, Trig.PI + 0.7F + time, 1, false, false)});
            return;
        }
        if (cam.vh == 0) look(0);
        if (stale != s.match.race) {                             // первый кадр новой трассы: камера ещё не там
            stale = s.match.race;
            look(0);
        }
        view.draw(st, cam, s, looks, true);
        if (twin()) view.draw(st, cam2, s, looks, false);
        st.end();
    }

    private Race stale;

    private void theatre(Stage st) {
        cam.window(0, 0, Cam.W, Cam.H);
        switch (screen) {
            case GARAGE -> {
                cam.set(1.15F, 1.95F, 5.7F, 0.06F, -0.14F).zoom(46, 60);
                view.show(st, cam, View.Set.GARAGE, new View.Actor[] {new View.Actor(shown(), -1.30F, 0.16F, 0, Trig.PI + 0.55F + time * 0.55F, 1, false, false)});
            }
            case ROOM -> {
                cam.set(0, 3.3F, 11.3F, 0, -0.25F).zoom(46, 60);
                Link.Room r = link.room;
                for (int i = 0; i < SEATS; i++) {
                    int kind = r == null ? 0 : r.kinds[i];
                    cast[i] = new View.Actor(kind == 1 ? r.looks[i] : Look.of(i, i, 0, 0, i), -5.6F + 2.24F * i, 0, 0.4F, Trig.PI + (2.5F - i) * -0.09F, 1, kind == 1 && i == r.seat, kind == 0);
                }
                view.show(st, cam, View.Set.ROOM, cast);
            }
            default -> {
                float k = ease(at / 1.4F);
                cam.set(0, 2.9F + 0.35F * k, 6.8F + 2.2F * k, 0.10F * (1 - k), -0.17F - 0.085F * k).zoom(46, 60);
                view.show(st, cam, View.Set.PODIUM, cast);
            }
        }
    }

    /** Кто где стоит на пьедестале. */
    private void podium() {
        Match m = s.match;
        float[] x = {0, -2.45F, 2.45F, -4.35F, 4.35F, 0}, y = {1.15F, 0.74F, 0.44F, 0, 0, 0}, z = {0, 0, 0, 0.9F, 0.9F, -3};
        for (int i = 0; i < SEATS; i++) cast[i] = null;
        for (int i = 0; i < SEATS; i++) {
            int p = m.set.mode() == Mode.TRIAL ? medal < 0 ? 3 : medal : m.place(i);                      // один на время — ступенька по медали
            if (m.kinds[i] == 0 || p > 4) continue;
            cast[p] = new View.Actor(looks[i], x[p], y[p], z[p], Trig.PI + (p == 1 ? 0.18F : p == 2 ? -0.18F : p == 3 ? 0.35F : p == 4 ? -0.35F : 0), p > 2 ? 0.85F : 1, p < 3, false);
        }
    }

    // ------------------------------------------------------------------ интерфейс заезда
    @Override
    protected Spr logo() {
        return host.russian() ? Art.RACE_LOGO_RU : Art.RACE_LOGO_EN;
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
        return Math.max(0, Math.min(1, 1.8F - calm));
    }

    @Override
    protected void drawPlay() {
        Match m = s.match;
        if (m == null) return;
        boolean late = online && link.loaded() < 1;
        if (late || !view.ready(course())) {                      // нагоняем идущую игру или читаем трассу
            ui.plate(140, 268, 200, 32);
            ui.fit(host.tr(late ? "net.join" : "load"), 240, 274, 190, WHITE, SHADE, true);
            ui.fill(160, 288, 160, 5, 0xFF5A4878);
            float k = late ? link.loaded() : time * 0.8F % 1;
            ui.fill(late ? 160 : 160 + 120 * k, 288, late ? 160 * k : 40, 5, 0xFF7CE08C);
            return;
        }
        Race r = m.race;
        if (view.flash() > 0.5F) ui.fill(0, 0, Cam.W, Cam.H, alpha(0xFFFFF6E0, (view.flash() - 0.5F) * 1.4F));
        switch (m.phase) {
            case INTRO -> intro(m);
            case RACE -> {
                if (twin()) halves(r);
                else single(r);
            }
            case TABLE -> {
                hud.table(m, s, looks, names, (Match.TABLE - m.t) / (float) HZ);
                if (m.set.mode() == Mode.TRIAL) verdict(r);
            }
            default -> {}
        }
        if (online && link.silent() > 1.2F) {
            ui.plate(170, 40, 140, 16);
            ui.fit(host.tr("net.wait"), 240, 45, 130, time * 2 % 1 < 0.6F ? 0xFFFFC94A : WHITE, SHADE, true);
        }
        toast();
    }

    /** Облёт трассы: название, что здесь интересного и как пропустить. */
    private void intro(Match m) {
        int c = m.race.course.index;
        float t = (Match.INTRO - m.t) / (float) HZ;
        banner(host.tr("map." + c), host.tr("map.sub." + c), t, 5.0F, MODE_COLOR[m.set.mode().ordinal()], 214);
        if (t > 0.4F) {
            String a = m.set.mode() == Mode.CUP ? host.tr("intro.cup", host.tr("cup." + m.set.map()), m.round, m.rounds()) : host.tr("mode." + m.set.mode().ordinal());
            int w = Math.max(width(a, true), width(host.tr("mode.sub." + m.set.mode().ordinal()), false)) + 20;
            ui.plate(240 - w / 2F, 12, w, 30);
            ui.center(a, 240, 18, 0xFFFFE27A, SHADE, true);
            ui.center(host.tr("mode.sub." + m.set.mode().ordinal()), 240, 30, WHITE, SHADE, false);
        }
        if (t > 1) ui.center(host.tr("skip"), 240, 296, m.skipped(s.seat) ? MUTED : time % 1 < 0.6F ? WHITE : 0xFFCFC2E8, SHADE, false);
    }

    private void single(Race r) {
        int me = s.seat;
        Kart k = r.karts[me];
        boolean trial = r.mode == Mode.TRIAL;
        if (s.kart(me).boost > 0 && !k.out) hud.rush(time, 0.55F, 0, Cam.H);
        tags(cam, r, me);
        if (!trial) hud.place(s, me, 6, 5);
        if (!paused) pauseButton();
        hud.middle(s, me, 5);
        hud.map(s, looks, Cam.W - 80, 5);
        if (!trial) hud.order(s, looks, names, 6, 54);
        else target(r);
        if (!k.out) {
            hud.item(s, me, 6, 278);
            hud.fish(s, me, 46, 296);
            hud.speed(s, me, Cam.W - 6, 284);
            hud.danger(s, me, 240);
        }
        hud.shouts(0, r.holder == me ? 70 : 100);                 // бомба над головой высокая — надпись над ней
        if (r.tick < 0) countdown(r);
        else if (goT < 0.9F) big(host.tr("go"), goT, 0xFF8CF2A4);
        if (r.tick < 0) return;
        if (k.out) {
            String who = names[watch >= 0 ? watch : r.order[0]];
            if (outT < 2.2F) banner(host.tr("out"), host.tr("out.sub", k.place + 1), outT, 2.2F, RED, 110);
            hud.hint(host.tr(online ? "watch.net" : "watch", who), 296);
        } else if (k.done) {
            if (doneT < 3.4F) banner(host.tr(trial ? "finish" : "finish.place", k.place + 1), trial ? Hud.clock(k.finish) : host.tr("finish.sub." + Math.min(3, k.place)), doneT, 3.4F, k.place == 0 || trial ? AMBER : k.place < 3 ? GREEN : BLUE, 110);
        } else if (lapT < 1.8F) {
            float a = Math.min(1, (1.8F - lapT) * 3);
            int up = Math.round((1 - Motion.back(Math.min(1, lapT / 0.22F))) * 16);
            ui.title(lapText, 240, 42 - up, 2, alpha(lastLap() ? 0xFFFF9AC0 : 0xFF8CF2A4, a), alpha(INK, a));
            ui.center(lapSub, 240, 62 - up, alpha(lapColor, a), alpha(SHADE, a), true);
        } else if (k.wrong > 45) wrong(120);
        else hud.hint(hint(r, k), 296);
    }

    private void wrong(int y) {
        if (time * 3 % 1 > 0.62F) return;
        ui.plate(150, y, 180, 28, 0xE0D8405C);
        ui.sprite(Art.TURN, 162, y + 9);
        ui.fit(host.tr("wrong"), 250, y + 10, 140, WHITE, SHADE, true);
    }

    /** Заезд на время: рекорд, призрак и ближайшая медаль. */
    private void target(Race r) {
        int c = r.course.index, had = host.number("time." + c, 0);
        String a = had > 0 ? host.tr("trial.best", Hud.clock(had)) : host.tr("trial.none");
        int i = 2;
        while (i > 0 && r.tick < MEDAL[c][i - 1]) i--;
        if (r.tick > MEDAL[c][2]) i = -1;
        int w = Math.max(width(a, false), 60) + 14;
        ui.plate(6, 54, w, i >= 0 ? 32 : 16);
        ui.text(a, 12, 58, WHITE, SHADE, false);
        if (i >= 0) {
            ui.sprite(Art.MEDAL, 12, 70, METAL[i]);
            ui.text(Hud.clock(MEDAL[c][i]), 24, 72, METAL[i], SHADE, false);
        }
    }

    private void verdict(Race r) {
        int c = r.course.index, fast = 0;
        ui.sprite(medal >= 0 ? Art.MEDAL : Art.CLOCK, 94, 80, medal >= 0 ? mix(METAL[medal], 0xFF000000, 0.12F) : SOFT);
        float step = 318F / r.laps;
        for (int i = 1; i < r.laps; i++) if (circle(i) < circle(fast)) fast = i;
        for (int i = 0; i < r.laps; i++) {
            int x = Math.round(83 + i * step), w = Math.round(83 + (i + 1) * step) - 4 - x;
            float mid = x + w / 2F;
            ui.fill(x, 104, w, 30, i == fast ? 0xFFDDF4DC : 0xFFF3EAF6);
            ui.fit(host.tr("lap", i + 1), mid, 109, w - 6, SOFT, 0, false);
            ui.fit(Hud.clock(circle(i)), mid, 121, w - 6, i == fast ? 0xFF2F8A4A : INK, 0, true);
        }
        for (int i = 0; i < 3; i++) {
            int x = 83 + i * 106;
            boolean got = medal >= 0 && i >= medal;
            ui.fill(x, 140, 102, 20, got ? 0xFFFFE9B0 : 0xFFEFE4F4);
            ui.sprite(Art.MEDAL, x + 8, 144, got ? mix(METAL[i], 0xFF000000, 0.12F) : 0xFFC4B6D4);
            ui.fit(Hud.clock(MEDAL[c][i]), x + 58, 147, 76, got ? 0xFF7A4A10 : MUTED, 0, true);
        }
        String a = medal >= 0 ? host.tr("medal." + medal) : host.tr("medal.none"), b = newBest ? host.tr("trial.new") : host.tr("trial.best", Hud.clock(host.number("time." + c, 0)));
        ui.plate(120, 172, 240, 62, 0xF022183C);
        if (medal >= 0) ui.sprite(Art.RMEDAL[medal], 134, 203 - Art.RMEDAL[medal].h() / 2 - Math.round(1.5F * sin(time * 3)));
        int at = medal >= 0 ? 262 : 240;
        ui.fit(a, at, 188, 170, medal >= 0 ? METAL[medal] : WHITE, SHADE, true);
        ui.fit(b, at, 208, 170, newBest ? 0xFFFFE27A : 0xFFCFC2E8, SHADE, false);
    }

    private int circle(int i) {
        return split[i] - (i == 0 ? 0 : split[i - 1]);
    }

    /** Вдвоём: у каждого своя половина. */
    private void halves(Race r) {
        ui.fill(0, 159, Cam.W, 2, INK);
        for (int i = 0; i < 2; i++) {
            int seat = i == 0 ? P1 : P2, y = i * 161;
            Kart k = r.karts[seat];
            if (k.boost > 0 && !k.out) hud.rush(time + i, 0.5F, y, 159);
            tags(i == 0 ? cam : cam2, r, seat);
            hud.place(s, seat, i == 0 ? 6 : 6, y + 5);
            if (!k.out) {
                hud.item(s, seat, 6, y + 118);
                hud.fish(s, seat, 46, y + 136);
                hud.speed(s, seat, Cam.W - 6, y + 124);
                hud.danger(s, seat, y + 100);
            }
            if (r.laps()) {
                int lap = Math.max(1, Math.min(r.laps, (int) Math.floor(k.prog / r.course.len) + 1));
                String t = k.done ? host.tr("finish.place", k.place + 1) : host.tr("hud.lap", lap, r.laps);
                int w = width(t, true) + 12;
                ui.plate(Cam.W - 6 - w - (i == 0 ? 0 : 0), y + 5, w, 15);
                ui.text(t, Cam.W - w, y + 9, k.done ? 0xFFFFE27A : WHITE, SHADE, true);
            }
            if (k.out) hud.hint(host.tr("out"), y + 70);
            else if (k.wrong > 45) wrong(y + 60);
        }
        if (!r.laps()) for (int i = 0; i < 2; i++) hud.middle(s, i == 0 ? P1 : P2, 5 + i * 161);
        hud.map(s, looks, 298, 131);
        if (!paused) pauseButton();
        for (int i = 0; i < 2; i++) hud.shouts(i, i * 161 + 49);
        if (r.tick < 0) countdown(r);
        else if (goT < 0.9F) big(host.tr("go"), goT, 0xFF8CF2A4);
        else if (gone()) hud.hint(host.tr("watch", names[watch >= 0 ? watch : r.order[0]]), 296);
        else if (host.number("runs", 0) < 9 && r.tick < 8 * HZ) {
            hud.hint(host.tr("hint.duo1"), 24);
            hud.hint(host.tr("hint.duo2"), 186);
        }
    }

    private void countdown(Race r) {
        int c = (-r.tick + HZ - 1) / HZ;
        if (c <= 3 && c > 0) big(Integer.toString(c), 1 - (-r.tick % HZ == 0 ? 0 : -r.tick % HZ) / (float) HZ, 0xFFFF7A8A);
        if (host.number("runs", 0) <= 6 && !twin()) hud.hint(host.tr("hint.start"), 296);
    }

    /** Имена друзей над картами и «это ты» перед стартом. */
    private void tags(Cam c, Race r, int me) {
        for (int i = 0; i < SEATS; i++) {
            Kart k = r.karts[i];
            if (i == me || k.out || r.kinds[i] != 1 || k.hurt == Kart.FALL) continue;
            s.pose(i, pose);
            float dx = pose.x - c.x, dz = pose.z - c.z, d = (float) Math.sqrt(dx * dx + dz * dz);
            if (d > 40 || d < 3 || !c.sees(pose.x, pose.y + 1.8F, pose.z, 0.2F)) continue;
            c.project(pose.x, pose.y + 1.95F, pose.z);
            String n = cut(names[i], 90, false);
            int w = width(n, false) + 8;
            float x = Math.max(w / 2F + 2, Math.min(Cam.W - w / 2F - 2, c.sx)), y = Math.max(c.vy + 2, Math.min(c.vy + c.vh - 14, c.sy - 12));
            float a = Math.min(1, (42 - d) / 12);
            ui.plate(x - w / 2F, y, w, 11, alpha(0xB022183C, a * 0.7F));
            ui.fill(x - w / 2F + 2, y + 10, w - 4, 1, alpha(View.PAINT[Look.paint(looks[i])], a));
            ui.center(n, x, y + 2, alpha(WHITE, a), 0, false);
        }
    }

    /** Большая цифра отсчёта: выпрыгивает и тает. */
    private void big(String t, float k, int color) {
        float a = Math.min(1, (0.9F - k) * 4);
        if (a <= 0) return;
        ui.title(t, Cam.W / 2F, 138 - Math.round(Motion.back(Math.min(1, k / 0.12F)) * 8), 4, alpha(color, a), alpha(INK, a));
    }

    /** Подсказки новичку в первых заездах (null — ничего). */
    private String hint(Race r, Kart k) {
        int runs = host.number("runs", 0), t = r.tick / HZ;
        if (k.item != Item.NONE && k.roulette == 0 && runs <= 10) return host.tr("tip.item." + Hud.icon(k.item));
        if (runs > 5) return null;
        if (k.drift != 0 && k.spark > 0) return host.tr("hint.release");
        if (t < 5) return host.tr(host.flag("autogas", false) ? "hint.auto" : "hint.gas");
        if (t < 13) return host.tr("hint.drift");
        if (t < 19) return host.tr("map.tip." + r.course.index);
        if (t < 25) return host.tr("mode.tip." + r.mode.ordinal());
        if (t < 31) return host.tr("hint.trick");
        if (t < 36) return host.tr("hint.back");
        return null;
    }

    private void toast() {
        if (toastT <= 0 || toast == null) return;
        float a = Math.min(1, toastT * 3);
        int w = Math.min(320, width(toast, true) + 20);
        ui.plate((Cam.W - w) / 2F, 60, w, 18, alpha(0xE022183C, a));
        ui.fit(toast, Cam.W / 2F, 66, w - 10, alpha(0xFFFFE27A, a), 0, true);
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        switch (i) {
            case 0 -> ui.sprite(Art.H_WASD, x + 5, y + 4);
            case 1 -> ui.scaled(Art.H_DRIFT, x + 22, y + 17 - Math.abs(sin(time * 4)) * 2, 2, WHITE);
            case 2 -> {
                Spr q = Art.RITEM[1 + (int) (time * 1.2F) % 8];
                ui.sprite(Art.H_E, x + 4, y + 11);
                ui.sprite(q, x + 17, y + 17 - q.h() / 2);
            }
            default -> {
                ui.sprite(Art.H_JUMP, x + 9, y + 18);
                ui.scaled(Art.RFACE[0], x + 22, y + 11 - Math.abs(sin(time * 4)) * 4, 1, WHITE);
            }
        }
    }

    // ------------------------------------------------------------------ выбор игры
    private void wallet(int x, int y) {
        String t = Integer.toString(host.number("fish", 0));
        int w = width(t, true) + 30;
        ui.fill(x, y, w, 18, 0xFF3A2A5C);
        ui.sprite(Art.FISH, x + 7, y + 6);
        ui.text(t, x + 23, y + 6, GOLD, SHADE, true);
    }

    /** Карточка-кнопка: подпись рисуем сами. */
    private boolean card(int x, int y, int w, int h, int color, boolean chosen) {
        if (chosen) {
            ui.fill(x - 2, y - 2, w + 4, h + 4, 0xFFFF9A3C);
            ui.fill(x - 3, y - 1, w + 6, h + 2, 0xFFFF9A3C);
        }
        return ui.button(x, y, w, h, "", color, null);
    }

    private void remember() {
        host.number("mode", 0, mode.ordinal());
        host.number("map", 0, map);
        host.number("cup", 0, cup);
        host.number("bots", 1, bots);
        host.number("laps", 3, laps);
    }

    @Override
    protected void drawSelect() {
        int w = 462, h = 300, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("select"), PINK);
        for (int i = 0; i < 6; i++) {
            int by = y + 31 + i * 33;
            boolean on = mode.ordinal() == i;
            if (card(x + 12, by, 168, 29, on ? MODE_COLOR[i] : mix(MODE_COLOR[i], 0xFF8E82AE, 0.62F), on)) {
                mode = Mode.values()[i];
                warm();
            }
            Spr q = Art.RMODE[i];
            ui.sprite(q, x + 27 - q.w() / 2, by + 13 - q.h() / 2);
            ui.fit(host.tr("mode." + i), x + 109, by + 4, 130, WHITE, 0xFF3A2A5C, true);
            ui.fit(host.tr("mode.info." + i), x + 109, by + 16, 134, 0xFFFFF3FA, 0, false);
        }
        int rx = x + 190;
        if (mode == Mode.CUP) cups(rx, y + 33);
        else maps(rx, y + 33);
        int ry = y + 165;
        if (mode == Mode.TRIAL) {
            int best = host.number("time." + map, 0);
            ui.fill(rx, ry, 260, 45, 0xFFEFE4F4);
            ui.fit(best > 0 ? host.tr("trial.best", Hud.clock(best)) : host.tr("trial.none"), rx + 130, ry + 5, 250, INK, 0, true);
            for (int i = 0; i < 3; i++) {
                ui.sprite(Art.MEDAL, rx + 21 + i * 80, ry + 20, mix(METAL[i], 0xFF000000, 0.12F));
                ui.text(Hud.clock(MEDAL[map][i]), rx + 34 + i * 80, ry + 22, 0xFF6E5F92, 0, false);
            }
            ui.center(host.tr("trial.info"), rx + 130, ry + 34, SOFT, 0, false);
        } else {
            if (ui.button(rx, ry, 128, 20, host.tr("bots", host.tr("bots." + bots)), BLUE, Art.BOT)) bots = (bots + 1) % 3;
            if (mode == Mode.CUP || mode == Mode.RACE) {
                if (ui.button(rx + 134, ry, 126, 20, host.tr("laps", laps), 0xFF8C6CD8, null)) laps = laps == 2 ? 3 : laps == 3 ? 5 : 2;
            } else ui.fit(host.tr("select.time." + mode.ordinal()), rx + 198, ry + 7, 124, SOFT, 0, false);
            if (ui.button(rx, ry + 25, 128, 20, host.tr(duo ? "duo.on" : "duo.off"), duo ? 0xFF3EA86C : GREY, null)) duo = !duo;
            boolean g = host.flag("autogas", false);
            if (ui.button(rx + 134, ry + 25, 126, 20, host.tr(g ? "gas.auto" : "gas.hand"), g ? 0xFF3EA86C : GREY, null)) host.flag("autogas", false, !g);
        }
        ui.fit(host.tr(mode == Mode.CUP ? "cup.info." + cup : "map.info." + map), rx + 130, y + 218, 256, INK, 0, false);
        int best = host.number("best." + mode.ordinal(), 0);
        ui.center(best > 0 ? host.tr("select.best", best) : host.tr("select.none"), rx + 130, y + 231, SOFT, 0, false);
        wallet(x + 12, y + h - 29);
        if (ui.button(x + 84, y + h - 31, 84, 22, host.tr("garage"), AMBER, null)) garage(Screen.SELECT);
        if (ui.button(x + 173, y + h - 31, 62, 22, host.tr("back"), GREY, null)) go(Screen.TITLE);
        if (ui.button(x + 240, y + h - 33, 106, 26, host.tr("friends"), 0xFF3EA86C, Art.FRIENDS)) {
            remember();
            if (host.online()) {
                link.watch(look());
                go(Screen.LOBBY);
            } else say("net.none");
        }
        if (ui.button(x + 351, y + h - 33, 99, 26, host.tr("select.go"), PINK, Art.PLAY)) {
            remember();
            warm();
            wipe(this::start);
        }
        ui.oy = 0;
        toast();
    }

    private void maps(int rx, int ry) {
        for (int i = 0; i < 6; i++) {
            int cx = rx + i % 3 * 88, cy = ry + i / 3 * 64;
            if (card(cx, cy, 84, 60, map == i ? 0xFFFFC94A : 0xFF8C7BD8, map == i)) {
                map = i;
                warm();
            }
            ui.sprite(Art.RMAP[i], cx, cy + 1);
            ui.fill(cx + 1, cy + 45, 82, 12, 0xC022183C);
            ui.fit(host.tr("map." + i), cx + 42, cy + 48, 80, MAP_COLOR[i], SHADE, false);
            int m = host.number("medal." + i, 0);
            if (mode == Mode.TRIAL && m > 0) ui.sprite(Art.MEDAL, cx + 72, cy + 3, METAL[3 - m]);
        }
    }

    private void cups(int rx, int ry) {
        for (int i = 0; i < 3; i++) {
            int cx = rx + i * 88;
            if (card(cx, ry, 84, 124, cup == i ? 0xFFFFC94A : CUP_COLOR[i], cup == i)) {
                cup = i;
                warm();
            }
            int[] c = Match.CUPS[i];
            ui.fit(host.tr("cup." + i), cx + 42, ry + 5, 80, WHITE, mix(CUP_COLOR[i], 0xFF2A1040, 0.6F), true);
            for (int j = 0; j < c.length; j++) {
                Spr p = Art.RMAP[c[j]];
                int two = c.length > 3 ? 2 : 1, pw = two == 2 ? 38 : 76, px = cx + 4 + j % two * 39, py = ry + 16 + j / two * 35;
                ui.st.glyph(p.u() + (84 - pw) / 2, p.v() + 12, pw, 33, px + ui.ox, py + ui.oy, pw, 33, WHITE);
            }
        }
    }

    // ------------------------------------------------------------------ гараж
    private int tab, tried = -1;

    private void garage(Screen back) {
        from = back;
        tried = -1;
        go(Screen.GARAGE);
    }

    /** Карт на подставке: свой или с примеряемой деталью. */
    private int shown() {
        return tried < 0 ? look() : with(look(), tab, tried);
    }

    @Override
    protected void drawGarage() {
        int money = host.number("fish", 0), x = 218, y = 8, now = look();
        ui.card(x, y, 256, 304, PAPER);
        ui.fill(x + 3, y + 3, 250, 19, AMBER);
        ui.fit(host.tr("garage"), x + 128, y + 9, 240, WHITE, mix(AMBER, 0xFF2A1040, 0.5F), true);
        for (int i = 0; i < 5; i++) {
            if (ui.button(x + 7 + i * 49, y + 27, 46, 18, "", tab == i ? PINK : 0xFF8C7BD8, null)) {
                tab = i;
                tried = -1;
            }
            ui.fit(host.tr("tab." + i), x + 30 + i * 49, y + 32, 42, WHITE, 0xFF3A2A5C, false);
        }
        int n = PRICE[tab].length, cols = 4, ch = tab == 1 ? 62 : 58;
        boolean over = false;
        for (int i = 0; i < n; i++) {
            int cx = x + 8 + i % cols * 61, cy = y + 51 + i / cols * (ch + 4);
            boolean own = owned(tab, i), on = parts(now)[tab] == i, can = money >= PRICE[tab][i];
            if (ui.over(cx, cy, 57, ch)) {
                tried = i;
                over = true;
            }
            if (card(cx, cy, 57, ch, on ? 0xFFFFC94A : own ? 0xFF8C7BD8 : 0xFFA89CC4, on)) {
                if (!own && can) {
                    host.number("fish", 0, money - PRICE[tab][i]);
                    host.number("own." + PART[tab], 0, host.number("own." + PART[tab], 0) | 1 << i);
                    host.sound(Snd.FANFARE, 0.6F, 1.1F);
                    confetti(40);
                    own = true;
                } else if (!own) host.sound(Snd.NOPE, 0.6F, 1);
                if (own) {
                    host.number("look", 0, with(now, tab, i));
                    if (link.room != null) link.look(look());
                }
            }
            int mx = cx + 28, my = cy + (tab == 1 ? 21 : 19);
            int shade = own ? WHITE : 0xFFD8D0E8;
            switch (tab) {
                case 0 -> ui.scaled(Art.RFACE[i], mx, my, 2, shade);
                case 1 -> {
                    Spr p = Art.RBODYP[i];
                    ui.sprite(Art.RBODYT[i], mx - p.w() / 2, my - p.h() / 2, shade);
                    ui.sprite(p, mx - p.w() / 2, my - p.h() / 2, View.PAINT[Look.paint(now)]);
                }
                case 2 -> ui.sprite(Art.RWHEEL[i], mx - Art.RWHEEL[i].w() / 2, my - Art.RWHEEL[i].h() / 2, shade);
                case 3 -> ui.sprite(Art.RHAT[i], mx - Art.RHAT[i].w() / 2, my - Art.RHAT[i].h() / 2, shade);
                default -> {
                    ui.fill(mx - 14, my - 13, 28, 26, INK);
                    ui.fill(mx - 13, my - 12, 26, 24, View.PAINT[i]);
                    ui.fill(mx - 13, my - 12, 26, 3, mix(View.PAINT[i], WHITE, 0.5F));
                }
            }
            ui.fit(host.tr(PART[tab] + "." + i), mx, cy + ch - 21, 54, on ? 0xFF7A4A10 : WHITE, 0, false);
            if (on) ui.fit(host.tr("part.on"), mx, cy + ch - 11, 53, 0xFF7A4A10, 0, false);
            else if (own) ui.fit(host.tr("part.take"), mx, cy + ch - 11, 53, 0xFFE9E0FF, 0, false);
            else {
                String p = Integer.toString(PRICE[tab][i]);
                int pw = width(p, true) + 10;
                ui.sprite(Art.FISH_S, mx - pw / 2, cy + ch - 11);
                ui.text(p, mx + 10 - pw / 2, cy + ch - 12, can ? GOLD : 0xFFFFB0B0, SHADE, true);
            }
        }
        if (!over && calm < 0.1F) tried = -1;
        if (tab == 1) {                                          // чем кузов отличается
            Kart.Body b = Kart.BODIES[Look.body(shown())];
            int[] v = {b.speed(), b.accel(), b.turn(), b.weight()};
            for (int i = 0; i < 4; i++) {
                int sx = x + 10 + i % 2 * 122, sy = y + 189 + i / 2 * 18;
                ui.text(host.tr("stat." + i), sx, sy, INK, 0, false);
                for (int j = 0; j < 7; j++) ui.fill(sx + 54 + j * 8, sy + 1, 6, 6, j < 4 + v[i] ? new int[] {0xFFE8638C, 0xFFE8A02E, 0xFF3EA86C, 0xFF5A8CE0}[i] : 0xFFDDD0E4);
            }
            ui.fit(host.tr("body.info." + Look.body(shown())), x + 128, y + 232, 240, SOFT, 0, false);
        } else ui.fit(host.tr("garage.tip"), x + 128, y + 246, 240, SOFT, 0, false);
        wallet(x + 10, y + 274);
        if (ui.button(x + 146, y + 273, 100, 22, host.tr("back"), GREY, null)) go(behind(Screen.GARAGE));
        ui.plate(8, 284, 202, 22);
        ui.fit(host.tr("garage.fish"), 109, 292, 194, WHITE, SHADE, false);
        toast();
    }

    // ------------------------------------------------------------------ игра с друзьями: список комнат
    private String place(Mode m, int i) {
        return host.tr((m == Mode.CUP ? "cup." : "map.") + (m == Mode.CUP ? i % 3 : i));
    }

    @Override
    protected void drawLobby() {
        int w = 420, h = 284, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("lobby"), 0xFF3EA86C);
        if (link.list.isEmpty()) {
            String[] t = host.tr(link.heard ? "lobby.empty" : "lobby.wait").split("\n");
            ui.scaled(Art.EMO[link.heard ? 0 : 4], Cam.W / 2F, y + 84 - 3 * Math.abs(sin(time * 3)), 2, WHITE);
            for (int i = 0; i < t.length; i++) ui.center(t[i], Cam.W / 2F, y + 118 + i * 12, i == 0 ? INK : SOFT, 0, false);
        }
        for (int i = 0; i < Math.min(6, link.list.size()); i++) {
            Link.Entry e = link.list.get(i);
            int ry = y + 34 + i * 34, m = e.mode().ordinal();
            ui.fill(x + 12, ry, w - 24, 30, i % 2 == 0 ? 0xFFF3EAF6 : 0xFFFAF3EC);
            ui.fill(x + 12, ry, 3, 30, MODE_COLOR[m]);
            Spr q = Art.RMODE[m];
            ui.sprite(q, x + 30 - q.w() / 2, ry + 15 - q.h() / 2);
            ui.text(cut(e.host(), 150, false), x + 46, ry + 5, INK, 0, false);
            ui.text(host.tr("lobby.what", host.tr("mode." + m), place(e.mode(), e.map())), x + 46, ry + 17, SOFT, 0, false);
            String n = host.tr("lobby.people", e.people());
            ui.text(n, x + w - 108 - width(n, true), ry + 7, INK, 0, true);
            if (e.playing()) {
                String p = host.tr("lobby.playing");
                ui.text(p, x + w - 108 - width(p, false), ry + 18, 0xFFD8483C, 0, false);
            }
            if (e.free() == 0) ui.fit(host.tr("lobby.full"), x + w - 56, ry + 11, 76, MUTED, 0, true);
            else if (ui.button(x + w - 98, ry + 5, 80, 20, host.tr("lobby.join"), PINK, null)) link.join(e.id(), look());
        }
        if (ui.button(x + 12, y + h - 32, 110, 22, host.tr("back"), GREY, null)) go(behind(Screen.LOBBY));
        if (ui.button(x + w - 212, y + h - 34, 200, 26, host.tr("lobby.new"), 0xFF3EA86C, Art.FRIENDS)) {
            Mode m = mode == Mode.TRIAL ? Mode.RACE : mode;
            link.create(m, m == Mode.CUP ? cup : map, bots, laps, look());
        }
        ui.oy = 0;
        toast();
    }

    // ------------------------------------------------------------------ комната
    @Override
    protected void drawRoom() {
        Link.Room r = link.room;
        if (r == null) return;
        boolean boss = r.hosting(), set = boss && !r.playing;
        ui.plate(100, 5, 280, 34, 0xD022183C);
        ui.fit(host.tr("room", r.names[r.host]), 240, 11, 268, WHITE, SHADE, true);
        ui.fit(host.tr(r.playing ? "room.busy" : boss ? "room.boss" : "room.wait"), 240, 26, 270, 0xFFE9E0FF, SHADE, false);
        for (int i = 0; i < SEATS; i++) {
            int cx = 45 + i * 78, x = cx - 37, y = 200, k = r.kinds[i];
            ui.plate(x, y, 74, 44, 0xE022183C);
            ui.fill(x + 2, y, 70, 2, k == 1 ? View.PAINT[Look.paint(r.looks[i])] : 0xFF5A4878);
            ui.fit(k == 1 ? r.names[i] : k == 2 ? host.tr("room.robot") : host.tr("room.free"), cx, y + 7, 70, i == r.seat ? 0xFFFFE27A : k == 0 ? 0xFF9A8CB4 : WHITE, SHADE, false);
            if (i == r.host) ui.sprite(Art.CROWN, cx - 4, y - 8);
            else if (k == 2) ui.sprite(Art.BOT, cx - 4, y - 9);
            if (i == r.seat) {
                ui.fit(host.tr("room.you"), cx, y + 25, 68, 0xFFB9A6FF, SHADE, true);
                continue;
            }
            if (r.playing) continue;
            if (k == 1) {
                if (boss && ui.button(x + 4, y + 20, 66, 18, host.tr("room.kick"), 0xFFB04A5C, null)) link.seat(i, 2);
            } else {
                if (ui.button(x + 3, y + 20, boss ? 33 : 68, 18, host.tr("room.sit"), 0xFF5A8CE0, null)) link.move(i);
                if (boss && ui.button(x + 38, y + 20, 33, 18, host.tr(k == 2 ? "room.nobot" : "room.bot"), GREY, null)) link.seat(i, k == 2 ? 0 : 2);
            }
        }
        ui.plate(6, 250, 468, 64, 0xE022183C);
        int y = 255, mo = r.mode.ordinal(), maps = r.mode == Mode.CUP ? 3 : 6;
        choice(12, y, 128, host.tr("mode." + mo), MODE_COLOR[mo], Art.RMODE[mo], set, () -> link.setup(Mode.values()[(mo + 1) % Rooms.MODES], r.map % 3, r.level, r.laps));
        choice(144, y, 116, place(r.mode, r.map), 0xFF8C6CD8, null, set, () -> link.setup(r.mode, (r.map + 1) % maps, r.level, r.laps));
        choice(264, y, 112, host.tr("bots", host.tr("bots." + r.level)), BLUE, Art.BOT, set, () -> link.setup(r.mode, r.map, (r.level + 1) % 3, r.laps));
        if (r.mode == Mode.CUP || r.mode == Mode.RACE) choice(380, y, 88, host.tr("laps", r.laps), 0xFF8C6CD8, null, set, () -> link.setup(r.mode, r.map, r.level, r.laps == 2 ? 3 : r.laps == 3 ? 5 : 2));
        else ui.fit(host.tr("select.time." + mo), 424, y + 8, 88, 0xFFCFC2E8, SHADE, false);
        y = 283;
        if (ui.button(12, y, 74, 24, host.tr("room.exit"), GREY, null)) go(behind(Screen.ROOM));
        if (link.room == null) return;
        if (ui.button(90, y, 88, 24, host.tr("garage"), AMBER, null)) garage(Screen.ROOM);
        if (ui.button(182, y, 128, 24, host.tr("room.call"), 0xFF3EA86C, Art.BELL)) link.invite();
        byte[] kinds = new byte[SEATS];
        for (int i = 0; i < SEATS; i++) kinds[i] = (byte) r.kinds[i];
        if (r.playing) ui.fit(host.tr("room.playing"), 391, y + 9, 150, time * 2 % 1 < 0.6F ? 0xFFFFC94A : WHITE, SHADE, true);
        else if (!boss) ui.fit(host.tr("room.soon"), 391, y + 9, 150, 0xFFCFC2E8, SHADE, true);
        else if (!Rooms.ready(kinds)) ui.fit(host.tr("room.few"), 391, y + 9, 150, 0xFFFFB0B0, SHADE, false);
        else if (ui.button(314, y - 1, 154, 26, host.tr("room.start"), PINK, Art.PLAY)) link.start();
        toast();
    }

    /** Настройка комнаты: у хозяина — кнопка, у остальных — просто надпись. */
    private void choice(int x, int y, int w, String t, int color, Spr icon, boolean on, Runnable r) {
        if (on) {
            if (ui.button(x, y, w, 22, t, color, icon)) r.run();
            return;
        }
        ui.fill(x, y, w, 22, mix(color, 0xFF22183C, 0.55F));
        int iw = icon == null ? 0 : icon.w() + 5;
        if (icon != null) ui.sprite(icon, x + 6, y + 11 - icon.h() / 2);
        ui.fit(t, x + (w + iw) / 2F, y + 8, w - 8 - iw, WHITE, SHADE, true);
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {}

    @Override
    protected void drawOver() {
        Match m = s.match;
        if (m == null) {
            title();
            return;
        }
        int me = m.place(s.seat);
        boolean trial = m.set.mode() == Mode.TRIAL;
        int first = 0;
        for (int i = 0; i < SEATS; i++) if (m.place(i) == 0) first = i;
        String big = trial ? medal >= 0 ? host.tr("medal." + medal) : host.tr("finish") : me == 0 ? host.tr("over.you") : host.tr("over.win", names[first]);
        int w = Math.min(440, Math.max(240, width(big, true) * 2 + 30));
        ui.plate((Cam.W - w) / 2F, 8, w, 30, 0xD022183C);
        ui.title(big, 240, 14, width(big, true) * 2 < 410 ? 2 : 1, 0xFFFFE27A, INK);
        ui.plate(6, 232, 468, 82, 0xE022183C);
        for (int i = 0; i < SEATS; i++) {
            if (m.kinds[i] == 0) continue;
            int p = m.place(i), x = 11 + p * 77, y = 236;
            boolean my = s.mine(i);
            ui.fill(x, y, 73, 42, my ? 0xFF4A3A8C : 0xFF33265A);
            ui.fill(x, y, 73, 2, View.PAINT[Look.paint(looks[i])]);
            if (!trial) ui.text(Integer.toString(p + 1), x + 4, y + 8, Hud.PLACE[p], SHADE, true);
            else if (medal >= 0) ui.sprite(Art.MEDAL, x + 3, y + 6, METAL[medal]);
            ui.sprite(Art.RFACE[Look.coat(looks[i])], x + 14, y + 5);
            String v = trial ? Hud.clock(m.race.karts[i].finish) : m.set.mode() == Mode.CUP ? Integer.toString(m.points[i]) : "+" + m.gain[i];
            ui.text(cut(v, 40, !trial), x + 34, y + 8, GOLD, SHADE, !trial);
            ui.fit(names[i], x + 36, y + 22, 69, my ? 0xFFFFE27A : WHITE, SHADE, false);
            ui.sprite(Art.FISH_S, x + 22, y + 33);
            ui.text(Integer.toString(m.total[i]), x + 33, y + 32, 0xFFCFC2E8, 0, false);
        }
        if (trial) for (int i = 0; i < 6; i++) {                 // коллекция медалей по всем трассам
            int x = 92 + i * 63, y = 236, had = host.number("medal." + i, 0), time = host.number("time." + i, 0);
            boolean here = i == m.race.course.index;
            Spr q = Art.RMAP[i];
            ui.fill(x, y, 60, 42, here ? 0xFFFFC94A : 0xFF33265A);
            ui.st.glyph(q.u() + 14, q.v() + 14, 56, 24, x + 2, y + 2, 56, 24, here || time > 0 ? WHITE : 0xFF8A80A8);
            ui.fill(x + 2, y + 26, 56, 14, here ? 0xFF4A3A8C : 0xFF2A1F4C);
            ui.sprite(Art.MEDAL, x + 5, y + 28, had > 0 ? METAL[3 - had] : 0xFF5A4C80);
            ui.fit(time > 0 ? Hud.clock(time) : "—", x + 37, y + 30, 40, time > 0 ? 0xFFE9E0FF : 0xFF7A6C9C, 0, false);
        }
        int y = 286;
        ui.sprite(Art.FISH, 14, y + 9);
        ui.text("+" + Math.round(earned * counted()), 30, y + 9, GOLD, SHADE, true);
        boolean top = place <= 5 && score() > 0;
        if (top) ui.fit(host.tr(place == 1 ? "over.best" : "over.top", place), 142, y + 9, 144, time * 2 % 1 < 0.5F ? 0xFFFF9CC0 : 0xFFFFC94A, SHADE, true);
        if (online) {
            if (ui.button(222, y, 152, 24, host.tr("over.room"), PINK, Art.FRIENDS)) go(Screen.ROOM);
            if (ui.button(380, y, 88, 24, host.tr("room.exit"), GREY, null)) wipe(this::title);
        } else {
            if (ui.button(222, y, 118, 24, host.tr("over.again"), PINK, Art.PLAY)) wipe(this::start);
            if (ui.button(346, y, 60, 24, host.tr("select.other"), BLUE, null)) wipe(() -> {
                attract();
                go(Screen.SELECT);
            });
            if (ui.button(410, y, 58, 24, host.tr("menu"), GREY, null)) wipe(this::title);
        }
    }

    /** Шторка: клетчатый флаг пробегает по экрану. */
    @Override
    protected void drawWipe(float t) {
        float a = ease(t / 0.48F), b = ease((t - 0.52F) / 0.48F);
        int q = 20;
        for (int y = 0; y < Cam.H; y += q) for (int x = -q; x < Cam.W + q; x += q) {
            float lag = (x + y * 0.6F) / (Cam.W + Cam.H * 0.6F) * 0.55F, in = Math.min(1, Math.max(0, (a - lag) / 0.45F)), out = Math.min(1, Math.max(0, (b - lag) / 0.45F)), k = in * (1 - out);
            if (k <= 0) continue;
            int n = Math.round(q * k);
            if (n <= 0) continue;
            ui.fill(x + (q - n) / 2F, y + (q - n) / 2F, n, n, (x / q + y / q & 1) == 0 ? 0xFFF6F0FF : 0xFF2A2148);
        }
    }

    // ------------------------------------------------------------------ для проверок
    Session session() {
        return s;
    }

    Link link() {
        return link;
    }

    View view() {
        return view;
    }

    void jump(Mode m, int where, int level, int circles, boolean two) {
        bank();
        demo = true;
        mode = m;
        if (m == Mode.CUP) cup = where;
        else map = where;
        bots = level;
        laps = circles;
        duo = two;
        start();
    }

    void go2(Screen q) {
        go(q);
    }

    void tab(int t) {
        tab = t;
        tried = -1;
    }
}
