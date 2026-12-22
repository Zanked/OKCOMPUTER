package com.retrotech.games.bombers;

import static com.retrotech.games.bombers.Arena.*;
import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.bombers.Arena.Bomb;
import com.retrotech.games.bombers.Arena.Bug;
import com.retrotech.games.bombers.Arena.Cat;
import com.retrotech.games.bombers.Arena.Item;
import com.retrotech.games.bombers.Arena.Mode;
import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;

/** «Бомберы»: котики, котобомбы и пять арен. Против умных ботов, вдвоём за одной клавиатурой или с друзьями на сервере. */
public final class Game extends Shell implements Arena.Events {
    static final int[] HAT_PRICE = {0, 60, 90, 120, 150, 200, 250, 300, 350, 450, 600, 750};
    private static final int[] MODE_COLOR = {0xFFE8638C, 0xFF5A8CE0, 0xFFE8A02E, 0xFFA86CE0, 0xFF3EA86C}, MAP_COLOR = {0xFFB6F28A, 0xFFBFEAFF, 0xFFFF9CE0, 0xFFC4B2FF, 0xFFFFD0A8};
    private static final int RANDOM = 5, P1 = 0, P2 = 2;
    private static final int SHIFT_L = 340, CTRL_L = 341, SHIFT_R = 344, CTRL_R = 345, SLASH = 47;

    private final View view;
    private final Hud hud;
    private final Link link;
    private final Cam free = new Cam();
    private Session s;
    private boolean demo, saved, online;
    // выбор
    private Mode mode = Mode.BATTLE;
    private int map, bots = 1, wins = 3, preview;
    private boolean duo;
    /** Куда вернуться из гардероба. */
    private Screen from = Screen.SELECT;
    // матч
    private final int[] hats = new int[SEATS];
    private final String[] names = {"", "", "", ""};
    private final java.util.ArrayDeque<Integer> held1 = new java.util.ArrayDeque<>(), held2 = new java.util.ArrayDeque<>();
    private int count, earned, lastTick, round;
    private float hurryT = 9, goT = 9, calm, lastX, lastY, toastT;
    private String toast;
    private final View.Actor[] cast = new View.Actor[SEATS];

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        view = new View(model);
        hud = new Hud(ui, host);
        link = new Link(host::send, host::receive, this);
        mode = Mode.values()[Math.floorMod(host.number("mode", 0), 5)];
        map = Math.floorMod(host.number("map", 0), 6);
        bots = Math.floorMod(host.number("bots", 1), 3);
        wins = Math.max(1, Math.min(5, host.number("wins", 3)));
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

    /** На заставке играют боты. */
    private void attract() {
        demo = true;
        online = false;
        s = new Session.Local(new Match.Setup(rnd.nextInt(3) == 0 ? Mode.PAINT : Mode.BATTLE, Arena.Stage.values()[rnd.nextInt(5)], new byte[] {2, 2, 2, 2}, 2, 1, rnd.nextLong()), new int[0], this);
        hats[0] = hat();
        for (int i = 1; i < SEATS; i++) hats[i] = rnd.nextInt(View.HATS);
        view.reset();
        hud.reset();
        for (int i = 0; i < 170; i++) s.advance(1F / HZ);
    }

    @Override
    protected void play() {
        go(Screen.SELECT);
    }

    @Override
    protected void start() {
        bank();
        quit();
        demo = online = false;
        int[] people = duo ? new int[] {P1, P2} : new int[] {P1};
        byte[] kinds = {1, 2, (byte) (duo ? 1 : 2), 2};
        int m = map == RANDOM ? rnd.nextInt(5) : map;
        s = new Session.Local(new Match.Setup(mode, Arena.Stage.values()[m], kinds, bots, wins, rnd.nextLong()), people, this);
        for (int i = 0; i < SEATS; i++) {
            hats[i] = i == P1 ? hat() : 1 + rnd.nextInt(View.HATS - 1);
            names[i] = host.tr("cat." + i);
        }
        if (host.player().length() > 0) names[P1] = host.player();
        if (duo) names[P2] = host.tr("p2");
        begin();
    }

    private void begin() {
        fresh();
        saved = false;
        paused = false;
        earned = 0;
        round = 0;
        lastTick = count = -1;
        hurryT = goT = 9;
        flat.clear();
        letGo();
        view.reset();
        hud.reset();
        host.number("runs", 0, host.number("runs", 0) + 1);
        go(Screen.RUN);
    }

    @Override
    protected void next() {}

    /** Матч кончился или его бросили: рыбки — в кошелёк, один раз. */
    private void bank() {
        if (demo || saved || s == null || s.match == null) return;
        saved = true;
        Match m = s.match;
        int me = s.seat, wave = m.set.mode() == Mode.RAID ? m.round - 1 : 0;
        earned = m.won[me] * 5 + kills(m, me) + wave * 3 + (m.phase == Match.Phase.OVER ? 3 + (top(m, me) && m.set.mode() != Mode.RAID ? 10 : 0) : 0);
        if (m.phase != Match.Phase.OVER && m.round < 2) earned = Math.min(earned, 3);
        host.number("fish", 0, host.number("fish", 0) + earned);
        String key = "best." + m.set.mode().ordinal();
        if (points() > host.number(key, 0)) host.number(key, 0, points());
    }

    private static int kills(Match m, int seat) {
        return m.kills[seat] + (m.phase == Match.Phase.PLAY ? m.arena.cats[seat].kills : 0);
    }

    /** Выйти из сетевой игры, если мы в ней. */
    private void quit() {
        if (link.room != null || link.match != null) link.leave();
        online = false;
    }

    @Override
    protected void stopping() {
        bank();
        quit();
    }

    private int points() {
        return demo || s.match == null ? 0 : s.match.points(s.seat);
    }

    @Override
    protected int score() {
        return points();
    }

    @Override
    protected int level() {
        return s == null || s.match == null ? 1 : Math.max(1, s.match.round);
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
                link.watch(hat());
                yield Screen.LOBBY;
            }
            default -> Screen.TITLE;
        };
    }

    int hat() {
        int h = host.number("hat", 0);
        return h < 0 || h >= View.HATS || !owned(h) ? 0 : h;
    }

    private boolean owned(int h) {
        return h == 0 || (host.number("hats", 1) >> h & 1) == 1;
    }

    @Override
    protected Host.Track track() {
        if (screen != Screen.RUN || s.match == null) return Host.Track.TITLE;
        Arena a = s.match.arena;
        boolean timed = a.mode == Mode.FISH || a.mode == Mode.PAINT, rush = a.hurry || timed && a.limit - a.tick < 15 * HZ || a.mode == Mode.RAID && a.wave % 5 == 0;
        if (rush && s.match.phase == Match.Phase.PLAY) return Host.Track.RUSH;
        return switch (a.stage) {
            case ICE -> Host.Track.SNOW;
            case NEON, ORBIT -> Host.Track.NEON;
            default -> Host.Track.PLAY;
        };
    }

    // ------------------------------------------------------------------ ввод
    private static int way(int code) {
        return switch (code) {
            case 'W', Keys.UP -> 1;
            case 'S', Keys.DOWN -> 2;
            case 'A', Keys.LEFT -> 3;
            case 'D', Keys.RIGHT -> 4;
            default -> 0;
        };
    }

    private boolean second(int code) {
        return !online && duo && (code == Keys.UP || code == Keys.DOWN || code == Keys.LEFT || code == Keys.RIGHT);
    }

    private void steer() {
        Integer a = held1.peek(), b = held2.peek();
        s.hold(online ? s.seat : P1, a == null ? 0 : way(a));
        if (!online && duo) s.hold(P2, b == null ? 0 : way(b));
    }

    private void letGo() {
        held1.clear();
        held2.clear();
        if (s != null && s.match != null) for (int i = 0; i < SEATS; i++) s.hold(i, 0);
    }

    @Override
    protected boolean key(int code, boolean live) {
        if (screen != Screen.RUN || paused || s.match == null) return false;
        int me = online ? s.seat : P1;
        if (way(code) > 0) {
            var q = second(code) ? held2 : held1;
            q.remove(code);
            q.push(code);
            steer();
            return true;
        }
        boolean two = !online && duo;
        switch (code) {
            case Keys.SPACE -> bomb(me);
            case 'E', 'Q', SHIFT_L, CTRL_L -> s.press(me, IN_GRAB);
            case Keys.ENTER, Keys.PAD_ENTER, Keys.PAD_0 -> {
                if (two) s.press(P2, IN_BOMB);
                else bomb(me);
            }
            case SHIFT_R, CTRL_R, SLASH -> s.press(two ? P2 : me, IN_GRAB);
            default -> {
                if (code < '1' || code > '6') return false;
                s.press(me, IN_EMOTE * (code - '0'));
            }
        }
        return true;
    }

    /** Бомба; по сети она появится через мгновение, поэтому сразу показываем будущую. */
    private void bomb(int seat) {
        s.press(seat, IN_BOMB);
        if (!online || s.match.phase != Match.Phase.PLAY) return;
        Arena a = s.match.arena;
        Cat c = a.cats[seat];
        int cell = at(clampX(Math.round(s.x(c))), clampY(Math.round(s.y(c))));
        if (!c.alive || c.ghost || c.respawn > 0 || c.stun > 0 || c.placed >= c.bombs || a.holds(c) != null || a.tile[cell] != FLOOR || a.tele[cell] >= 0 || a.bombAt(cell) != null) return;
        view.hint = cell;
        view.hintT = 0.45F;
    }

    @Override
    protected void released(int code) {
        held1.remove(code);
        held2.remove(code);
        if (screen == Screen.RUN && s.match != null) steer();
    }

    @Override
    protected boolean clicked(double x, double y) {
        bomb(online ? s.seat : P1);
        return true;
    }

    // ------------------------------------------------------------------ события матча
    private void snd(Snd k, float v, float p) {
        if (!demo) host.sound(k, v, p);
    }

    /** Чем дальше от своего котика, тем тише. */
    private float near(int cell) {
        Cat c = s.match.arena.cats[s.seat];
        float d = Math.abs(c.x - cell % W) + Math.abs(c.y - cell / W);
        return Math.max(0.45F, 1 - d * 0.05F);
    }

    private void pop(Cat c, String t, int color, boolean big, float up) {
        if (demo) return;
        cam.project(View.wx(s.x(c)), 1.6F + up, View.wz(s.y(c)) - 0.8F);
        hud.pops.add(t, Math.max(60, Math.min(Cam.W - 60, cam.sx)), Math.max(66, cam.sy), color, big);
    }

    @Override
    public void placed(Bomb b) {
        view.placed(b);
        snd(Snd.FUSE, 0.40F * near(b.cell()), b.mega ? 0.8F : 1);
    }

    @Override
    public void boom(int cell, int owner, boolean mega) {
        view.boom(s.match.arena, cell, mega);
        snd(Snd.BOOM, (mega ? 0.95F : 0.65F) * near(cell), (mega ? 0.75F : 0.95F) + rnd.nextFloat() * 0.12F);
    }

    @Override
    public void crate(int cell) {
        view.crate(s.match.arena, cell);
    }

    @Override
    public void took(Cat c, Item i, int cell) {
        view.took(c, i);
        if (demo) return;
        if (s.mine(c.seat)) {
            host.sound(i == Item.FISH ? Snd.FISH : Snd.POWER, 0.6F, i == Item.CATNIP ? 0.8F : 1);
            pop(c, host.tr("item." + i.ordinal()), i == Item.FISH ? GOLD : 0xFFBFF0FF, true, 0);
        }
        if (i == Item.CATNIP) for (Cat o : s.match.arena.cats) if (o.dizzy > 0 && s.mine(o.seat)) pop(o, host.tr("pop.dizzy"), 0xFF9CF27A, true, 0.2F);
    }

    @Override
    public void hurt(Cat c, int by, boolean dead) {
        view.hurt(c, dead);
        if (demo) return;
        boolean mine = s.mine(c.seat);
        if (!dead) {
            snd(Snd.BUBBLE, 0.7F, 0.8F);
            if (mine) pop(c, host.tr("pop.shield"), 0xFF9FE3FF, true, 0);
            return;
        }
        snd(mine ? Snd.OUT : Snd.YELP, mine ? 0.8F : 0.45F, mine ? 1 : 0.9F + 0.1F * c.seat);
        if (mine) pop(c, pick(by == c.seat ? "pop.self" : "pop.ouch"), 0xFFFF7A7A, true, 0);
        else if (by >= 0 && s.mine(by) && by != c.seat) {
            pop(c, pick("pop.got"), 0xFFFFE27A, true, 0);
            host.sound(Snd.STAR, 0.6F, 1 + 0.12F * Math.min(4, s.match.arena.cats[by].streak));
        }
    }

    @Override
    public void kick(Bomb b) {
        view.kick(b);
        snd(Snd.KICK, 0.55F, 1);
    }

    @Override
    public void grab(Cat c) {
        if (s.mine(c.seat)) snd(Snd.JUMP, 0.4F, 1.2F);
    }

    @Override
    public void toss(Cat c) {
        snd(Snd.TOSS, 0.5F, 1);
    }

    @Override
    public void bounce(Bomb b) {
        view.bounce(b);
        snd(Snd.BONK, 0.30F, b.state == FLY ? 1.2F : 0.9F);
    }

    @Override
    public void stun(Cat c) {
        view.stun(c);
        snd(Snd.BONK, 0.6F, 0.7F);
        if (s.mine(c.seat)) pop(c, host.tr("pop.stun"), 0xFFFFE27A, true, 0);
    }

    @Override
    public void teleport(Cat c, int from) {
        view.teleport(c, from);
        snd(Snd.PORTAL, s.mine(c.seat) ? 0.6F : 0.25F, 1.4F);
    }

    @Override
    public void back(Cat c) {
        view.back(c);
        if (s.mine(c.seat)) snd(Snd.POWER, 0.5F, 0.8F);
    }

    @Override
    public void fall(int cell) {
        view.fall(s.match.arena, cell);
        if (s.match.arena.tile[cell] == BLOCK && cell % W <= W / 2 && cell / W <= H / 2) snd(Snd.THUD, 0.45F, 0.9F + rnd.nextFloat() * 0.2F);
    }

    @Override
    public void oven(int row, boolean fire) {
        if (fire) view.oven();
        snd(fire ? Snd.OVEN : Snd.TICK, fire ? 0.8F : 0.6F, fire ? 1 : 0.8F);
    }

    @Override
    public void bug(Bug b, boolean dead) {
        view.bug(b, dead);
        snd(dead ? Snd.CRASH : Snd.BONK, 0.5F, dead ? 1.2F : 1);
    }

    @Override
    public void emote(Cat c, int kind) {
        if (s.mine(c.seat) || c.streak > 0) snd(Snd.EMOTE, 0.45F, 0.9F + 0.08F * kind);
    }

    @Override
    public void hurry() {
        if (demo) return;
        hurryT = 0;
        host.sound(Snd.HORN, 0.6F, 1);
    }

    @Override
    public void over() {
        if (demo) return;
        Arena a = s.match.arena;
        boolean good = a.mode == Mode.RAID ? a.winner >= 0 : a.winner >= 0 && (s.mine(a.winner) || a.mode == Mode.TEAMS && s.mine(a.winner ^ 2));
        host.sound(good ? Snd.FANFARE : a.winner < 0 ? Snd.LOSE : Snd.BELL, 0.7F, 1);
        if (good) confetti(50);
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        link.poll();
        network();
        hurryT += dt;
        goT += dt;
        toastT = down(toastT, dt);
        calm = Math.abs(mx - lastX) + Math.abs(my - lastY) > 1 ? 0 : calm + dt;
        lastX = mx;
        lastY = my;
        if (s.match == null) return;
        if (paused) letGo();
        if (screen != Screen.OVER && screen != Screen.ROOM && screen != Screen.GARAGE) s.advance(dt);
        else if (online) s.advance(dt);
        if (s.match == null) return;
        if (demo && s.match.phase == Match.Phase.OVER) attract();
        if (screen == Screen.RUN) run();
        view.update(dt, s);
        if (screen == Screen.RUN) hud.update(dt, s.match);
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
            s = link;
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
                link.watch(hat());
            }
            if (why != Rooms.LEFT) say("gone." + why);
        }
        if (link.room != null) {
            if (screen == Screen.LOBBY) go(Screen.ROOM);
            if (online && screen != Screen.OVER) seats();           // на пьедестале имена те, с кем играли, даже если кто-то уже ушёл
        }
    }

    /** Кто за какими местами в сетевом матче. */
    private void seats() {
        Link.Room r = link.room;
        for (int i = 0; i < SEATS; i++) {
            boolean man = r != null && r.kinds[i] == 1;
            names[i] = man ? r.names[i] : host.tr("cat." + i);
            hats[i] = man ? Math.min(View.HATS - 1, r.looks[i]) : 1 + (i * 5 + (int) (s.match.set.seed() & 7)) % (View.HATS - 1);
        }
    }

    private void say(String key) {
        toast = host.tr(key);
        toastT = 3;
        host.sound(Snd.DING, 0.6F, 1);
    }

    private void run() {
        Match m = s.match;
        if (online && link.loaded() < 1) return;
        if (m.round != round) {                                  // новый раунд
            round = m.round;
            count = 4;
            lastTick = -1;
            hurryT = 9;
            view.reset();
            hud.pops.clear();
        }
        switch (m.phase) {
            case READY -> {
                int c = (m.t + 29) / 30;
                if (c < count && c <= 3 && c > 0) host.sound(Snd.COUNT, 0.6F, 1);
                count = Math.min(count, c);
                if (goT > 1) goT = -1;
            }
            case PLAY -> {
                if (goT < 0) {
                    goT = 0;
                    host.sound(Snd.GO, 0.7F, 1);
                }
                Arena a = m.arena;
                if (a.mode == Mode.FISH || a.mode == Mode.PAINT) {
                    int t = (a.limit - a.tick + HZ - 1) / HZ;
                    if (t != lastTick && t <= 5 && t > 0) host.sound(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
                    lastTick = t;
                }
            }
            case OVER -> {
                bank();
                submit();
                podium();
                if (top(m, s.seat) || m.set.mode() == Mode.RAID && m.round > 5) {
                    confetti(110);
                    host.sound(Snd.FANFARE, 0.8F, 1);
                } else host.sound(Snd.YUM, 0.6F, 1);
                paused = false;
                go(Screen.OVER);
            }
            default -> {}
        }
    }

    // ------------------------------------------------------------------ места после матча
    private final int[] rank = new int[SEATS];

    /** Место каждого: по победам, потом по подорванным. */
    private void podium() {
        Match m = s.match;
        for (int i = 0; i < SEATS; i++) {
            rank[i] = m.kinds[i] == 0 ? 9 : 0;
            if (m.kinds[i] != 0) for (int k = 0; k < SEATS; k++) if (k != i && m.kinds[k] != 0 && (key(m, k) > key(m, i) || key(m, k) == key(m, i) && k < i)) rank[i]++;
        }
        boolean raid = m.set.mode() == Mode.RAID;
        float[] x = raid ? new float[] {-0.95F, 0.95F, -2.8F, 2.8F} : new float[] {0, -1.9F, 1.9F, 3.75F}, y = {1.30F, 0.86F, 0.56F, 0};
        for (int i = 0; i < SEATS; i++) {
            if (rank[i] > 3) {
                cast[i] = null;
                continue;
            }
            int r = rank[i];
            boolean glad = raid ? m.round > 3 : top(m, i);
            cast[i] = new View.Actor(i, hats[i], glad ? View.CHEER : r == 3 ? View.SAD : r == 1 ? View.WAVE : View.STAND, x[r], raid ? 0 : y[r], raid ? 0.5F : r == 3 ? 0.7F : 0, (float) Math.PI + (r == 1 ? 0.2F : r == 2 ? -0.2F : r == 3 ? -0.35F : 0), 1, false);
        }
    }

    private static int key(Match m, int i) {
        return m.won[i] * 10000 + m.kills[i] * 10 + (m.total[i] > 0 ? 1 : 0);
    }

    /** Победил ли этот игрок (или его команда) в матче. */
    private static boolean top(Match m, int seat) {
        return m.champion >= 0 && (m.champion == seat || m.set.mode() == Mode.TEAMS && (m.champion & 1) == (seat & 1));
    }

    // ------------------------------------------------------------------ сцена
    private float camK, camX, camZ;

    @Override
    protected void scene(com.retrotech.games.engine.Stage st) {
        if (screen == Screen.ROOM || screen == Screen.GARAGE || screen == Screen.OVER) {
            theatre(st);
            return;
        }
        Match m = s.match;
        if (m == null) {
            st.begin(cam);
            st.end();
            return;
        }
        float k = 0, turn = 0;
        if (screen != Screen.RUN) {
            turn = 0.34F * sin(orbitT * 0.21F);
            k = 0.10F + 0.06F * sin(orbitT * 0.33F);
            camX = camZ = 0;
        } else if (m.phase == Match.Phase.READY) {               // сперва — на своего котика, потом отъезд
            Cat c = m.arena.cats[s.seat];
            camX = View.wx(c.x);
            camZ = View.wz(c.y);
            k = 0.62F * ease((m.t - 60) / 70F);
        } else if (m.phase == Match.Phase.END && m.arena.winner >= 0 && m.arena.winner < SEATS) {
            Cat c = m.arena.cats[m.arena.winner];
            camX = View.wx(c.x);
            camZ = View.wz(c.y);
            k = 0.62F * ease((Match.END - m.t) / 50F) * ease(m.t / 40F);
        }
        camK = k;
        view.aim(cam, camX, camZ, camK, turn);
        view.draw(st, cam, s, hats);
    }

    private void theatre(com.retrotech.games.engine.Stage st) {
        switch (screen) {
            case GARAGE -> {
                free.set(0.6F, 2.1F, 5.6F, 0.10F, -0.10F);
                View.Actor a = new View.Actor(preview, tried >= 0 ? tried : hat(), View.WAVE, -1.35F, 0, 0.9F, (float) Math.PI + 0.75F * sin(time * 0.8F), 1.25F, false);
                free.zoom(46, 60);
                cam.mix(free, free, 0);
                cam.zoom(46, 60);
                view.stage(st, cam, new View.Actor[] {a}, false);
            }
            case ROOM -> {
                cam.set(0, 3.5F, 8.9F, 0, -0.35F);
                cam.zoom(46, 60);
                Link.Room r = link.room;
                for (int i = 0; i < SEATS; i++) {
                    int kind = r == null ? 0 : r.kinds[i];
                    int hat = kind == 1 ? Math.min(View.HATS - 1, r.looks[i]) : 0;
                    cast[i] = new View.Actor(i, hat, kind == 1 ? i == r.seat ? View.WAVE : View.STAND : View.SIT, -3.3F + 2.2F * i, 0, kind == 1 ? 1.2F : 0.9F, (float) Math.PI + (1.5F - i) * -0.12F, kind == 1 ? 1.12F : 1, kind == 0);
                }
                view.stage(st, cam, cast, false);
            }
            default -> {
                float k = ease(at / 1.4F);
                cam.set(0, 2.9F + 0.6F * k, 6.6F + 2.3F * k, 0.10F * (1 - k), -0.16F - 0.13F * k);
                cam.zoom(46, 60);
                view.stage(st, cam, cast, s.match != null && s.match.set.mode() != Mode.RAID);
            }
        }
    }

    // ------------------------------------------------------------------ интерфейс матча
    @Override
    protected Spr logo() {
        return host.russian() ? Art.BOMBERS_LOGO_RU : Art.BOMBERS_LOGO_EN;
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
        if (online && link.loaded() < 1) {                       // нагоняем идущий матч
            ui.fill(0, 0, Cam.W, Cam.H, 0xA022183C);
            ui.fit(host.tr("net.join"), 240, 140, 300, WHITE, SHADE, true);
            ui.fill(160, 158, 160, 6, 0xFF5A4878);
            ui.fill(160, 158, 160 * link.loaded(), 6, 0xFF7CE08C);
            return;
        }
        hud.plates(s, names);
        if (!paused) pauseButton();
        Cat c = m.arena.cats[s.seat];
        if (m.set.mode() != Mode.RAID || c.lives > 0) hud.stats(c, 6);
        if (!online && duo) hud.stats(m.arena.cats[P2], Cam.W - 6 - 81);
        hud.emotes(s, cam);
        hud.pops.draw(ui);
        Arena a = m.arena;
        switch (m.phase) {
            case READY -> {
                float t = (Match.READY - m.t) / 60F;
                if (t < 1.25F) {
                    String big = m.set.mode() == Mode.RAID ? host.tr(m.round % 5 == 0 ? "ready.boss" : "hud.wave", m.round) : host.tr("ready.round", m.round);
                    banner(big, host.tr(m.round == 1 ? "mode.sub." + m.set.mode().ordinal() : "map.sub." + a.stage.ordinal()), t, 1.25F, MODE_COLOR[m.set.mode().ordinal()], 110);
                } else {
                    names();
                    if (count > 0 && count <= 3) big(Integer.toString(count), 0.5F - m.t % 30 / 60F, WHITE);
                }
            }
            case PLAY -> {
                if (goT >= 0 && goT < 0.9F) big(host.tr("go"), goT, 0xFFFFE27A);
                else if (hurryT < 2.2F) banner(host.tr("hurry"), host.tr("hurry.sub"), hurryT, 2.2F, RED, 110);
                else if (c.ghost && !paused) hud.hint(c.cool == 0 ? host.tr("hint.ghost") : null);
                else if (!paused) hud.hint(hint(a));
            }
            case END -> {
                float t = (Match.END - m.t) / 60F;
                if (t > 0.45F) result(m, a, t - 0.45F);
            }
            default -> {}
        }
        if (online && link.silent() > 1.2F) {
            ui.plate(170, 40, 140, 16);
            ui.fit(host.tr("net.wait"), 240, 45, 130, time * 2 % 1 < 0.6F ? 0xFFFFC94A : WHITE, SHADE, true);
        }
        toast();
    }

    /** Имена над котиками, пока идёт отсчёт. */
    private void names() {
        for (Cat c : s.match.arena.cats) {
            if (!c.here || c.ghost) continue;
            cam.project(View.wx(c.x), 1.75F, View.wz(c.y) - 0.9F);
            String n = names[c.seat];
            int w = Math.min(120, width(n, false)) + 8;
            float x = Math.max(w / 2F + 2, Math.min(Cam.W - w / 2F - 2, cam.sx)), y = Math.max(40, cam.sy - 14);
            ui.plate(x - w / 2F, y, w, 12, 0xC022183C);
            ui.fill(x - w / 2F + 2, y + 11, w - 4, 1, View.SEAT[c.seat]);
            ui.fit(n, x, y + 2, 120, s.mine(c.seat) ? 0xFFFFE27A : WHITE, SHADE, false);
        }
    }

    private void result(Match m, Arena a, float t) {
        float life = (Match.END - 27) / 60F;
        if (m.set.mode() == Mode.RAID) {
            banner(host.tr(a.winner >= 0 ? "raid.clear" : "raid.lost"), host.tr(a.winner >= 0 ? m.round % 5 == 0 ? "raid.life" : "raid.clear.sub" : "raid.lost.sub"), t, life, a.winner >= 0 ? GREEN : RED, 226);
            return;
        }
        if (a.winner < 0) {
            banner(host.tr("draw"), host.tr("draw.sub"), t, life, GREY, 226);
            return;
        }
        boolean team = a.mode == Mode.TEAMS;
        String who = team ? host.tr("win.team." + (a.winner & 1)) : host.tr("win", names[a.winner]);
        String sub = m.champion >= 0 ? host.tr("win.match") : host.tr("win.score", m.won[a.winner], m.set.wins());
        banner(who, sub, t, life, team ? Hud.TEAM[a.winner & 1] : View.SEAT[a.winner], 226);
    }

    /** Большая цифра отсчёта: выпрыгивает и тает. */
    private void big(String t, float k, int color) {
        float a = Math.min(1, (0.9F - k) * 4);
        if (a <= 0) return;
        ui.title(t, Cam.W / 2F, 138 - Math.round(Motion.back(Math.min(1, k / 0.12F)) * 8), 4, alpha(color, a), alpha(INK, a));
    }

    /** Подсказки новичку в первых матчах (null — ничего). */
    private String hint(Arena a) {
        if (host.number("runs", 0) > 5 && s.match.round > 1 || host.number("runs", 0) > 8) return null;
        int t = a.tick / HZ;
        if (t < 7) return host.tr(!online && duo ? "hint.duo1" : "hint.move");
        if (t < 13) return host.tr(!online && duo ? "hint.duo2" : "hint.throw");
        if (t < 19) return host.tr("map.tip." + a.stage.ordinal());
        if (t < 25) return host.tr("mode.tip." + a.mode.ordinal());
        if (t < 30 && !duo) return host.tr("hint.emote");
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
            case 1 -> {
                ui.sprite(Art.H_JUMP, x + 9, y + 18);
                ui.scaled(Art.STAT[0], x + 22, y + 9 - Math.abs(sin(time * 4)) * 2, 1, WHITE);
            }
            case 2 -> {
                ui.sprite(Art.H_E, x + 6, y + 11);
                ui.sprite(Art.BMODE[0], x + 23, y + 10 - Math.round(3 * Math.abs(sin(time * 3))));
            }
            default -> {
                for (int k = 0; k < 6; k++) {
                    Spr q = Art.STAT[k];
                    ui.sprite(q, x + 9 + k % 3 * 13 - q.w() / 2, y + 10 + k / 3 * 14 - q.h() / 2);
                }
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
        host.number("bots", 1, bots);
        host.number("wins", 3, wins);
    }

    @Override
    protected void drawSelect() {
        int w = 462, h = 300, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("select"), PINK);
        for (int i = 0; i < 5; i++) {
            int by = y + 33 + i * 38;
            boolean on = mode.ordinal() == i;
            if (card(x + 12, by, 168, 33, on ? MODE_COLOR[i] : mix(MODE_COLOR[i], 0xFF8E82AE, 0.62F), on)) mode = Mode.values()[i];
            Spr q = Art.BMODE[i];
            ui.sprite(q, x + 27 - q.w() / 2, by + 15 - q.h() / 2);
            ui.fit(host.tr("mode." + i), x + 109, by + 6, 130, WHITE, 0xFF3A2A5C, true);
            ui.fit(host.tr("mode.info." + i), x + 109, by + 19, 134, 0xFFFFF3FA, 0, false);
        }
        int rx = x + 190;
        for (int i = 0; i < 6; i++) {
            int cx = rx + i % 3 * 88, cy = y + 33 + i / 3 * 64;
            if (card(cx, cy, 84, 60, map == i ? 0xFFFFC94A : 0xFF8C7BD8, map == i)) map = i;
            if (i < 5) ui.sprite(Art.ARENA[i], cx, cy + 1);
            else {
                ui.fill(cx + 1, cy + 2, 82, 54, 0xFF4A3A8C);
                ui.title("?", cx + 42, cy + 14, 2, GOLD, INK);
            }
            ui.fill(cx + 1, cy + 45, 82, 12, 0xC022183C);
            ui.fit(host.tr("map." + i), cx + 42, cy + 48, 80, i < 5 ? MAP_COLOR[i] : WHITE, SHADE, true);
        }
        int ry = y + 165;
        if (ui.button(rx, ry, 128, 20, host.tr("bots", host.tr("bots." + bots)), BLUE, Art.BOT)) bots = (bots + 1) % 3;
        if (mode == Mode.RAID) ui.fit(host.tr("raid.endless"), rx + 198, ry + 7, 124, SOFT, 0, false);
        else if (ui.button(rx + 134, ry, 126, 20, host.tr("wins", wins), 0xFF8C6CD8, null)) wins = wins == 1 ? 2 : wins == 2 ? 3 : wins == 3 ? 5 : 1;
        if (ui.button(rx, ry + 25, 260, 20, host.tr(duo ? "duo.on" : "duo.off"), duo ? 0xFF3EA86C : GREY, Art.FRIENDS)) duo = !duo;
        ui.fit(host.tr("map.info." + map), rx + 130, y + 218, 256, INK, 0, false);
        int best = host.number("best." + mode.ordinal(), 0);
        ui.center(best > 0 ? host.tr("select.best", best) : host.tr("select.none"), rx + 130, y + 231, SOFT, 0, false);
        wallet(x + 12, y + h - 29);
        if (ui.button(x + 84, y + h - 31, 84, 22, host.tr("garage"), AMBER, null)) {
            from = Screen.SELECT;
            tried = -1;
            go(Screen.GARAGE);
        }
        if (ui.button(x + 173, y + h - 31, 62, 22, host.tr("back"), GREY, null)) go(Screen.TITLE);
        if (ui.button(x + 240, y + h - 33, 106, 26, host.tr("friends"), 0xFF3EA86C, Art.FRIENDS)) {
            remember();
            if (host.online()) {
                link.watch(hat());
                go(Screen.LOBBY);
            } else say("net.none");
        }
        if (ui.button(x + 351, y + h - 33, 99, 26, host.tr("select.go"), PINK, Art.PLAY)) {
            remember();
            wipe(this::start);
        }
        ui.oy = 0;
        toast();
    }

    // ------------------------------------------------------------------ гардероб
    private int tried = -1;

    @Override
    protected void drawGarage() {
        int money = host.number("fish", 0), x = 214, y = 8;
        ui.card(x, y, 260, 304, PAPER);
        ui.fill(x + 3, y + 3, 254, 19, AMBER);
        ui.fit(host.tr("garage"), x + 130, y + 9, 240, WHITE, mix(AMBER, 0xFF2A1040, 0.5F), true);
        for (int i = 0; i < View.HATS; i++) {
            int cx = x + 10 + i % 4 * 61, cy = y + 29 + i / 4 * 78;
            boolean own = owned(i), on = hat() == i, can = money >= HAT_PRICE[i];
            if (ui.over(cx, cy, 57, 73)) tried = i;
            if (card(cx, cy, 57, 73, on ? 0xFFFFC94A : own ? 0xFF8C7BD8 : 0xFFA89CC4, on)) {
                tried = i;
                if (own) host.number("hat", 0, i);
                else if (can) {
                    host.number("fish", 0, money - HAT_PRICE[i]);
                    host.number("hats", 1, host.number("hats", 1) | 1 << i);
                    host.number("hat", 0, i);
                    host.sound(Snd.FANFARE, 0.6F, 1.1F);
                    confetti(40);
                } else host.sound(Snd.NOPE, 0.6F, 1);
                if (link.room != null) link.look(hat());
            }
            Spr q = Art.HAT[i];
            ui.sprite(q, cx + 28 - q.w() / 2, cy + 26 - q.h() / 2, own ? WHITE : 0xFFD8D0E8);
            ui.fit(host.tr("hat." + i), cx + 28, cy + 47, 53, on ? 0xFF7A4A10 : WHITE, 0, false);
            if (on) ui.fit(host.tr("hat.on"), cx + 28, cy + 59, 53, 0xFF7A4A10, 0, true);
            else if (own) ui.fit(host.tr("hat.take"), cx + 28, cy + 59, 53, 0xFFE9E0FF, 0, false);
            else {
                String p = Integer.toString(HAT_PRICE[i]);
                int pw = width(p, true) + 10;
                ui.sprite(Art.FISH_S, cx + 28 - pw / 2, cy + 60);
                ui.text(p, cx + 38 - pw / 2, cy + 59, can ? GOLD : 0xFFFFB0B0, SHADE, true);
            }
        }
        wallet(x + 10, y + 271);
        if (ui.button(x + 146, y + 270, 104, 22, host.tr("back"), GREY, null)) go(behind(Screen.GARAGE));
        ui.plate(8, 270, 196, 30);
        ui.fit(host.tr("garage.tip"), 106, 276, 186, WHITE, SHADE, false);
        ui.fit(host.tr("garage.tip2"), 106, 287, 186, 0xFFCFC2E8, SHADE, false);
        for (int i = 0; i < 4; i++) {
            Spr q = Art.BFACE[i];
            if (ui.button(20 + i * 44, 10, 38, 24, "", preview == i ? View.SEAT[i] : 0xFF6A5C9A, null)) preview = i;
            ui.sprite(q, 31 + i * 44, 14);
        }
        toast();
    }

    // ------------------------------------------------------------------ игра с друзьями: список комнат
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
            Spr q = Art.BMODE[m];
            ui.sprite(q, x + 30 - q.w() / 2, ry + 15 - q.h() / 2);
            ui.text(cut(e.host(), 150, false), x + 46, ry + 5, INK, 0, false);
            ui.text(host.tr("lobby.what", host.tr("mode." + m), host.tr("map." + e.stage().ordinal())), x + 46, ry + 17, SOFT, 0, false);
            String n = host.tr("lobby.people", e.people());
            ui.text(n, x + w - 108 - width(n, true), ry + 7, INK, 0, true);
            if (e.playing()) {
                String p = host.tr("lobby.playing");
                ui.text(p, x + w - 108 - width(p, false), ry + 18, 0xFFD8483C, 0, false);
            }
            if (e.free() == 0) ui.fit(host.tr("lobby.full"), x + w - 56, ry + 11, 76, MUTED, 0, true);
            else if (ui.button(x + w - 98, ry + 5, 80, 20, host.tr("lobby.join"), PINK, null)) link.join(e.id(), hat());
        }
        if (ui.button(x + 12, y + h - 32, 110, 22, host.tr("back"), GREY, null)) go(behind(Screen.LOBBY));
        if (ui.button(x + w - 212, y + h - 34, 200, 26, host.tr("lobby.new"), 0xFF3EA86C, Art.FRIENDS)) link.create(mode, Arena.Stage.values()[map == RANDOM ? rnd.nextInt(5) : map], bots, wins, hat());
        ui.oy = 0;
        toast();
    }

    // ------------------------------------------------------------------ комната
    @Override
    protected void drawRoom() {
        Link.Room r = link.room;
        if (r == null) return;
        boolean boss = r.hosting(), teams = r.mode == Mode.TEAMS;
        ui.plate(110, 6, 260, 22);
        ui.fit(host.tr("room", r.names[r.host]), 240, 13, 250, WHITE, SHADE, true);
        ui.fit(host.tr(r.playing ? "room.busy" : boss ? "room.boss" : "room.wait"), 240, 34, 300, 0xFFE9E0FF, SHADE, false);
        for (int i = 0; i < SEATS; i++) {
            cam.project(-3.3F + 2.2F * i, 0, 1.6F);
            int cx = Math.round(cam.sx), x = cx - 50, y = 200, k = r.kinds[i];
            ui.plate(x, y, 100, 44, 0xE022183C);
            ui.fill(x + 2, y, 96, 2, teams ? Hud.TEAM[i & 1] : View.SEAT[i]);
            ui.fit(k == 1 ? r.names[i] : k == 2 ? host.tr("cat." + i) : host.tr("room.free"), cx, y + 7, 92, i == r.seat ? 0xFFFFE27A : k == 0 ? 0xFF9A8CB4 : WHITE, SHADE, true);
            if (i == r.host) ui.sprite(Art.CROWN, cx - 4, y - 8);
            else if (k == 2) ui.sprite(Art.BOT, cx - 4, y - 9);
            if (i == r.seat) {
                ui.fit(teams ? host.tr("team." + (i & 1)) : host.tr("room.you"), cx, y + 25, 92, teams ? Hud.TEAM[i & 1] : 0xFFB9A6FF, SHADE, true);
                continue;
            }
            if (r.playing) continue;
            if (k == 1) {
                if (boss && ui.button(x + 14, y + 20, 72, 18, host.tr("room.kick"), 0xFFB04A5C, null)) link.seat(i, 2);
            } else {
                if (ui.button(x + 4, y + 20, boss ? 45 : 92, 18, host.tr("room.sit"), 0xFF5A8CE0, null)) link.move(i);
                if (boss && ui.button(x + 51, y + 20, 45, 18, host.tr(k == 2 ? "room.nobot" : "room.bot"), GREY, null)) link.seat(i, k == 2 ? 0 : 2);
            }
        }
        ui.plate(6, 250, 468, 64, 0xE022183C);
        int y = 255;
        choice(12, y, 128, host.tr("mode." + r.mode.ordinal()), MODE_COLOR[r.mode.ordinal()], Art.BMODE[r.mode.ordinal()], boss && !r.playing, () -> link.setup(Mode.values()[(r.mode.ordinal() + 1) % 5], r.stage, r.level, r.wins));
        choice(144, y, 104, host.tr("map." + r.stage.ordinal()), 0xFF8C6CD8, null, boss && !r.playing, () -> link.setup(r.mode, Arena.Stage.values()[(r.stage.ordinal() + 1) % 5], r.level, r.wins));
        choice(252, y, 116, host.tr("bots", host.tr("bots." + r.level)), BLUE, Art.BOT, boss && !r.playing, () -> link.setup(r.mode, r.stage, (r.level + 1) % 3, r.wins));
        if (r.mode != Mode.RAID) choice(372, y, 96, host.tr("wins", r.wins), 0xFF8C6CD8, null, boss && !r.playing, () -> link.setup(r.mode, r.stage, r.level, r.wins == 1 ? 2 : r.wins == 2 ? 3 : r.wins == 3 ? 5 : 1));
        else ui.fit(host.tr("raid.endless"), 420, y + 8, 94, 0xFFCFC2E8, SHADE, false);
        y = 283;
        if (ui.button(12, y, 74, 24, host.tr("room.exit"), GREY, null)) go(behind(Screen.ROOM));
        if (link.room == null) return;
        if (ui.button(90, y, 88, 24, host.tr("garage"), AMBER, null)) {
            from = Screen.ROOM;
            tried = -1;
            go(Screen.GARAGE);
        }
        if (ui.button(182, y, 128, 24, host.tr("room.call"), 0xFF3EA86C, Art.BELL)) link.invite();
        byte[] kinds = new byte[SEATS];
        for (int i = 0; i < SEATS; i++) kinds[i] = (byte) r.kinds[i];
        if (r.playing) ui.fit(host.tr("room.playing"), 391, y + 9, 150, time * 2 % 1 < 0.6F ? 0xFFFFC94A : WHITE, SHADE, true);
        else if (!boss) ui.fit(host.tr("room.soon"), 391, y + 9, 150, 0xFFCFC2E8, SHADE, true);
        else if (!Rooms.ready(r.mode, kinds)) ui.fit(host.tr("room.few"), 391, y + 9, 150, 0xFFFFB0B0, SHADE, false);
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
        boolean raid = m.set.mode() == Mode.RAID;
        String big = raid ? host.tr("over.raid", m.round - 1) : m.champion < 0 ? host.tr("draw") : m.set.mode() == Mode.TEAMS ? host.tr("win.team." + (m.champion & 1)) : host.tr("win", names[m.champion]);
        int w = Math.min(440, Math.max(240, width(big, true) * 2 + 30));
        ui.plate((Cam.W - w) / 2F, 8, w, 30, 0xD022183C);
        ui.title(big, 240, 14, width(big, true) * 2 < 410 ? 2 : 1, 0xFFFFE27A, INK);
        ui.plate(6, 226, 468, 88, 0xE022183C);
        int col = 0;
        for (int r = 0; r < SEATS; r++) for (int i = 0; i < SEATS; i++) {
            if (rank[i] != r || m.kinds[i] == 0) continue;
            int x = 12 + col++ * 114, y = 231;
            boolean me = s.mine(i);
            ui.fill(x, y, 110, 42, me ? 0xFF4A3A8C : 0xFF33265A);
            ui.fill(x, y, 110, 2, m.set.mode() == Mode.TEAMS ? Hud.TEAM[i & 1] : View.SEAT[i]);
            ui.sprite(Art.BFACE[i], x + 5, y + 8);
            ui.fit(names[i], x + 66, y + 7, 82, me ? 0xFFFFE27A : WHITE, SHADE, true);
            ui.sprite(raid ? Art.STAT[1] : Art.WIN_ON, x + 28, raid ? y + 19 : y + 21);
            ui.text(raid ? Integer.toString(m.kills[i]) : m.won[i] + "", x + 39, y + 20, GOLD, SHADE, true);
            if (!raid) {
                ui.sprite(Art.STAT[0], x + 58, y + 20);
                ui.text(Integer.toString(m.kills[i]), x + 70, y + 20, 0xFFFFB0B0, SHADE, true);
            }
            ui.fit(host.tr("over.points", m.points(i)), x + 55, y + 32, 104, 0xFFCFC2E8, 0, false);
        }
        int y = 284;
        ui.sprite(Art.FISH, 14, y + 8);
        ui.text("+" + Math.round(earned * counted()), 30, y + 8, GOLD, SHADE, true);
        boolean best = place <= 5 && score() > 0;
        if (best) ui.fit(host.tr(place == 1 ? "over.best" : "over.top", place), 142, y + 8, 144, time * 2 % 1 < 0.5F ? 0xFFFF9CC0 : 0xFFFFC94A, SHADE, true);
        if (online) {
            if (ui.button(222, y - 1, 152, 24, host.tr("over.room"), PINK, Art.FRIENDS)) go(Screen.ROOM);
            if (ui.button(380, y - 1, 88, 24, host.tr("room.exit"), GREY, null)) wipe(this::title);
        } else {
            if (ui.button(222, y - 1, 118, 24, host.tr("over.again"), PINK, Art.PLAY)) wipe(this::start);
            if (ui.button(346, y - 1, 60, 24, host.tr("select.other"), BLUE, null)) wipe(() -> {
                attract();
                go(Screen.SELECT);
            });
            if (ui.button(410, y - 1, 58, 24, host.tr("menu"), GREY, null)) wipe(this::title);
        }
    }

    /** Шторка: круг сжимается к середине и снова раскрывается. */
    @Override
    protected void drawWipe(float t) {
        float r = t < 0.5F ? (1 - ease(t / 0.48F)) * 300 : ease((t - 0.52F) / 0.48F) * 300;
        int c = 0xFF22183C, e = 0xFFFF9A3C;
        for (int y = 0; y < Cam.H; y += 2) {
            float d = y + 1 - Cam.H / 2F, q = r * r - d * d, a = q <= 0 ? 0 : (float) Math.sqrt(q), g = r + 5, h = g * g - d * d, b = h <= 0 ? 0 : (float) Math.sqrt(h);
            float l = Cam.W / 2F - a, o = Cam.W / 2F - b;
            if (r <= 0) {
                ui.fill(0, y, Cam.W, 2, c);
                continue;
            }
            ui.fill(0, y, Math.max(0, o), 2, c);
            ui.fill(Cam.W - Math.max(0, o), y, Math.max(0, o), 2, c);
            if (l > o) {
                ui.fill(Math.max(0, o), y, l - Math.max(0, o), 2, e);
                ui.fill(Cam.W - l, y, l - Math.max(0, o), 2, e);
            }
        }
    }

    // ------------------------------------------------------------------ для проверок
    Session session() {
        return s;
    }

    Link link() {
        return link;
    }

    Cam cam() {
        return cam;
    }

    void jump(Mode m, int stage, int level, int toWins, boolean two) {
        bank();
        demo = true;
        mode = m;
        map = stage;
        bots = level;
        wins = toWins;
        duo = two;
        start();
    }

    void go2(Screen q) {
        go(q);
    }
}
