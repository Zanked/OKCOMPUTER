package com.retrotech.games.tower;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;
import com.retrotech.games.tower.Match.Mode;
import com.retrotech.games.tower.Match.Phase;
import com.retrotech.games.tower.Tower.Cat;
import java.util.List;

/** «Башня котиков»: складывай котиков с хватайки всё выше — от крыш до космоса. Один, с ботами, вдвоём или с друзьями. */
public final class Game extends Shell implements Match.Events {
    /** Карточки выбора: три режима и игра вдвоём. */
    private static final int DUO = 3;
    private static final int[] MODE_COLOR = {0xFFF08A3C, 0xFF5A8CE0, 0xFFE8638C, 0xFF3EA86C};
    /** С каких метров начинаются облака, ночь и космос. */
    private static final int[] ZONES = {25, 60, 110};
    private static final float END = 2.6F;

    private final View view;
    private final Hud hud;
    private final Link link;
    private final Cam right = new Cam();
    private Match g;
    private int seat;
    private boolean demo, saved, online, two;
    private final String[] names = {"", "", "", ""};
    // выбор
    private int card, rivals, wit;
    // забег
    private final float[] eye = new float[Match.SEATS], eyeX = new float[Match.SEATS];
    private float endT, zoneT, toastT, shake, goT;
    private int zone, best, count, lastTick;
    private boolean beaten;
    private String toast, zoneText;

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        view = new View(model);
        hud = new Hud(ui, host);
        link = new Link(host::send, host::receive, this);
        card = Math.floorMod(host.number("mode", 0), 4);
        rivals = 1 + Math.floorMod(host.number("rivals", 1) - 1, 3);
        wit = Math.floorMod(host.number("wit", 1), 3);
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

    /** На заставке башню строит бот. */
    private void attract() {
        demo = true;
        online = two = false;
        seat = 0;
        g = new Match(Mode.RACE, new byte[] {Match.BOT, Match.BOT, Match.NONE, Match.NONE}, 2, rnd.nextLong(), this);
        view.reset();
        hud.reset();
        g.ready = 0;
        for (int i = 0; i < 60 * 14; i++) g.step(1 / 60F);
        settle();
    }

    private void settle() {
        view.reset();
        for (int i = 0; i < Match.SEATS; i++) if (g.towers[i] != null) {
            eye[i] = View.eyeY(g.towers[i].height(), two);
            eyeX[i] = 0;
        }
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
        two = card == DUO;
        seat = 0;
        Mode m = card == 0 ? Mode.CLIMB : card == 1 ? Mode.MINUTE : Mode.RACE;
        byte[] k = {Match.HERE, two ? Match.HERE : Match.NONE, Match.NONE, Match.NONE};
        if (card == 2) for (int i = 1; i <= rivals; i++) k[i] = Match.BOT;
        g = new Match(m, k, wit, rnd.nextLong(), this);
        for (int i = 0; i < Match.SEATS; i++) names[i] = host.tr("cat." + i);
        names[0] = two ? host.tr("p1") : host.player().isEmpty() ? host.tr("you") : host.player();
        if (two) names[1] = host.tr("p2");
        begin();
    }

    private void begin() {
        fresh();
        saved = beaten = false;
        paused = false;
        endT = 0;
        zone = 0;
        zoneT = goT = 9;
        count = 4;
        lastTick = -1;
        shake = 0;
        best = host.number("best." + g.mode.ordinal(), 0);
        flat.clear();
        hud.reset();
        settle();
        host.number("runs", 0, host.number("runs", 0) + 1);
        go(Screen.RUN);
    }

    @Override
    protected void next() {}

    /** Запомнить лучшую высоту этого режима. */
    private void bank() {
        if (demo || saved || g == null) return;
        saved = true;
        String k = "best." + g.mode.ordinal();
        if (!two && g.mode != Mode.RACE) {
            int m = Math.max(0, g.phase == Phase.OVER ? g.result[seat] : g.metres(seat));
            if (g.mode == Mode.CLIMB || g.phase == Phase.OVER) if (m > host.number(k, 0)) host.number(k, 0, m);
        } else if (!two && g.phase == Phase.OVER && g.winner == seat) {
            int t = Math.round(g.clock * 10), was = host.number(k, 0);
            if (was == 0 || t < was) host.number(k, 0, t);
        }
    }

    private void quit() {
        if (link.room != null || link.match != null) link.leave();
        online = false;
    }

    @Override
    protected void stopping() {
        bank();
        quit();
    }

    @Override
    protected int score() {
        return demo || g == null || two ? 0 : g.towers[seat].score;
    }

    @Override
    protected int level() {
        return g == null || g.towers[seat] == null ? 1 : Math.max(1, g.towers[seat].best);
    }

    @Override
    protected boolean freezes() {
        return !online;
    }

    @Override
    protected Screen behind(Screen s) {
        return switch (s) {
            case LOBBY -> {
                link.quiet();
                yield Screen.SELECT;
            }
            case ROOM -> {
                quit();
                attract();
                link.watch();
                yield Screen.LOBBY;
            }
            default -> Screen.TITLE;
        };
    }

    @Override
    protected Host.Track track() {
        if (screen != Screen.RUN) return Host.Track.TOWER;
        if (g.mode == Mode.MINUTE && g.clock < 15 && g.phase == Phase.PLAY) return Host.Track.RUSH;
        return zone >= 2 ? Host.Track.SPACE : g.mode == Mode.CLIMB ? Host.Track.TOWER : Host.Track.PLAY;
    }

    @Override
    protected int pauseY() {
        return two ? 11 : 52;
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected boolean key(int code, boolean live) {
        if (screen != Screen.RUN || paused || !live) return false;
        boolean second = code == Keys.ENTER || code == Keys.PAD_ENTER || code == Keys.UP || code == Keys.DOWN || code == Keys.RIGHT || code == Keys.LEFT;
        if (code == Keys.SPACE || code == 'S' || second || code == 'W' || code == 'A' || code == 'D') {
            drop(two && second ? 1 : seat);
            return true;
        }
        return false;
    }

    @Override
    protected boolean clicked(double x, double y) {
        drop(two && x >= Cam.W / 2 ? 1 : seat);
        return true;
    }

    private void drop(int s) {
        if (g.phase == Phase.PLAY) g.drop(s);
    }

    /** Сколько мышь стоит на месте: лапа-курсор тает и ничего не заслоняет. */
    private float calm, lastX, lastY;

    @Override
    protected float pawSolid() {
        return Math.max(0, Math.min(0.7F, 1.6F - calm));
    }

    // ------------------------------------------------------------------ события
    private boolean mine(int s) {
        return !demo && g.kinds[s] == Match.HERE;
    }

    private void snd(Snd k, float v, float p) {
        if (!demo) host.sound(k, v, p);
    }

    @Override
    public void dropped(int s) {
        if (mine(s)) snd(Snd.TOSS, 0.4F, 1.3F);
    }

    @Override
    public void landed(int s, Cat c, boolean exact, int row) {
        Tower t = g.towers[s];
        if (s == seat) view.landed(t, c, exact);
        if (online && s == seat) link.placed(c, exact);
        if (!mine(s)) {
            if (!demo) snd(Snd.LAND, 0.10F, 1.2F);
            return;
        }
        hud.bump(s);
        snd(Snd.LAND, 0.6F, c.kind == Tower.FAT ? 0.7F : c.kind == Tower.KID ? 1.3F : 1);
        if (c.kind == Tower.FAT) shake = 0.35F;
        if (exact) {
            snd(Snd.STAR, 0.55F, Math.min(2, 0.9F + row * 0.1F));
            hud.shout(s, host.tr("pop.exact"), row > 1 ? host.tr("pop.row", row) : null, 0xFFFFE27A);
        } else if (rnd.nextInt(3) == 0) snd(Snd.MEOW, 0.35F, 0.9F + rnd.nextFloat() * 0.4F);
        if (c.coat == Tower.GOLD) {
            snd(Snd.GOLD, 0.7F, 1);
            hud.shout(s, host.tr("pop.gold"), host.tr("pop.gold.sub"), 0xFFFFC93C);
        }
        if (g.mode != Mode.CLIMB || two) return;
        int m = t.metres();
        if (!beaten && best >= 10 && m > best) {
            beaten = true;
            snd(Snd.FANFARE, 0.6F, 1.1F);
            confetti(50);
            banner(-1);
        } else if (zone < ZONES.length && m >= ZONES[zone]) {
            zone++;
            snd(Snd.POWER, 0.6F, 1);
            banner(zone);
        }
    }

    private void banner(int z) {
        zoneT = 0;
        zoneText = z < 0 ? "record" : "zone." + z;
    }

    @Override
    public void missed(int s, Cat c, int dir) {
        view.fell(s, g.towers[s], c, dir, 0);
        if (online && s == seat) link.missed(c, dir);
        if (!mine(s)) return;
        snd(Snd.YELP, 0.55F, 1.1F);
        hud.shout(s, pick("pop.miss"), null, 0xFFFF9C9C);
    }

    @Override
    public void toppled(int s, List<Cat> fell, int dir) {
        for (int i = 0; i < fell.size(); i++) view.fell(s, g.towers[s], fell.get(i), dir, i);
        if (online && s == seat) link.cut(g.towers[s].cats.size(), dir);
        if (!mine(s)) return;
        shake = 0.6F;
        snd(Snd.SLIDE, 0.6F, 0.8F);
        snd(Snd.YELP, 0.6F, 0.9F);
        hud.shout(s, pick("pop.fall"), host.tr("pop.fall.sub", fell.size()), 0xFFFF9C9C);
    }

    @Override
    public void gust(int from, int to) {
        if (online && from == seat && g.kinds[from] == Match.HERE) link.gust(to);
        if (demo) return;
        if (mine(to)) {
            snd(Snd.WHOOSH, 0.7F, 0.7F);
            hud.shout(to, host.tr("pop.wind"), host.tr("pop.wind.from", names[from]), 0xFF9FE3FF);
        } else if (mine(from)) {
            snd(Snd.WHOOSH, 0.5F, 1.1F);
            hud.shout(from, host.tr("pop.blow"), host.tr("pop.blow.to", names[to]), 0xFF9FE3FF);
        }
    }

    @Override
    public void heart(int s, int by) {
        if (!mine(s)) return;
        hud.heart(s);
        if (by > 0) {
            snd(Snd.POWER, 0.6F, 1.2F);
            hud.shout(s, host.tr("pop.heart"), host.tr("pop.heart.sub"), 0xFFFF9CC4);
        }
    }

    @Override
    public void over() {
        if (demo) return;
        endT = 0;
        boolean solo = g.crowd() == 1, good = solo ? g.mode == Mode.MINUTE || g.result[seat] >= Math.max(10, best) : two || g.winner == seat;
        snd(good ? Snd.FANFARE : Snd.LOSE, 0.7F, 1);
        if (good) confetti(80);
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        calm = Math.abs(mx - lastX) + Math.abs(my - lastY) > 1 ? 0 : calm + dt;
        lastX = mx;
        lastY = my;
        link.poll();
        network();
        toastT = down(toastT, dt);
        zoneT += dt;
        goT += dt;
        shake = down(shake, dt);
        if (demo && screen != Screen.OVER && g.phase == Phase.OVER && (endT += dt) > 3) {
            endT = 0;
            attract();
        }
        boolean frozen = !demo && screen != Screen.RUN && !online;
        if (!frozen) g.step(dt);
        if (online) link.step();
        view.update(dt, g);
        hud.update(dt, g);
        for (int i = 0; i < Match.SEATS; i++) {
            Tower t = g.towers[i];
            if (t == null) continue;
            float y = View.eyeY(t.height(), two);
            if (g.phase == Phase.OVER && !demo && screen == Screen.OVER) y = tour(y);
            eye[i] = chase(eye[i], y, y < eye[i] ? 1.9F : 3.6F, dt);
            eyeX[i] = chase(eyeX[i], view.follow(i), 2.5F, dt);
        }
        if (screen == Screen.RUN && !demo) run(dt);
    }

    /** После игры камера не спеша осматривает башню сверху донизу и обратно. */
    private float tour(float top) {
        float low = two ? 4.6F : 3.75F, k = 0.5F + 0.5F * cos(at * Math.min(0.5F, 5 / Math.max(4, top - low)));
        return low + (top - low) * k;
    }

    private void run(float dt) {
        if (g.phase == Phase.READY) {
            int c = (int) Math.ceil(g.ready / 0.6F);
            if (c < count && c <= 3 && c > 0) snd(Snd.COUNT, 0.6F, 1);
            count = Math.min(count, c);
            goT = -1;
            return;
        }
        if (goT < 0) {
            goT = 0;
            snd(Snd.GO, 0.7F, 1);
        }
        if (g.phase == Phase.PLAY) {
            if (g.mode == Mode.MINUTE) {
                int t = (int) Math.ceil(g.clock);
                if (t != lastTick && t <= 5 && t > 0) snd(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
                lastTick = t;
            }
            return;
        }
        endT += dt;
        if (endT > END) {
            bank();
            submit();
            paused = false;
            go(Screen.OVER);
        }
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
            demo = two = false;
            g = link.match;
            seat = link.seat;
            people();
            begin();
            return;
        }
        if (link.gone > 0) {
            int why = link.gone;
            link.gone = 0;
            if (online || screen == Screen.ROOM) {
                bank();
                attract();
                paused = false;
                go(Screen.LOBBY);
                link.watch();
            }
            if (why > Rooms.LEFT && why <= Rooms.CROWD) say("gone." + why);
        }
        if (link.room != null && screen == Screen.LOBBY) go(Screen.ROOM);
    }

    private void people() {
        for (int i = 0; i < Match.SEATS; i++) names[i] = link.room != null && link.room.here[i] ? link.room.names[i] : host.tr("cat." + i);
    }

    private void say(String key) {
        toast = host.tr(key);
        toastT = 3;
        host.sound(Snd.DING, 0.6F, 1);
    }

    // ------------------------------------------------------------------ сцена
    private void aim(Cam c, int s, int x, int w) {
        c.window(x, 0, w, Cam.H);
        c.zoom(42.5F, 150);
        float q = shake > 0 && s == seat ? shake * shake * 0.5F * sin(time * 55) : 0, menu = screen == Screen.RUN || screen == Screen.OVER ? 0 : 0.6F * sin(orbitT * 0.3F);
        float lift = demo && screen == Screen.TITLE ? 1.2F : 0;
        c.set(eyeX[s] + q + menu, eye[s] + lift + q * 0.6F, View.eyeZ(two) + (demo ? 1.2F : 0), menu * 0.05F, 0);
    }

    @Override
    protected void scene(Stage st) {
        if (two) {
            aim(cam, 0, 0, Cam.W / 2);
            view.draw(st, cam, g, 0, true, false);
            aim(right, 1, Cam.W / 2, Cam.W / 2);
            view.draw(st, right, g, 1, false, true);
            return;
        }
        aim(cam, seat, 0, Cam.W);
        if (pose != null) cam.zoom(pose[0], 150).set(pose[1], pose[2], pose[3], pose[4], pose[5]);
        view.draw(st, cam, g, seat, true, true);
    }

    // ------------------------------------------------------------------ интерфейс игры
    @Override
    protected Spr logo() {
        return host.russian() ? Art.TOWER_LOGO_RU : Art.TOWER_LOGO_EN;
    }

    @Override
    protected void drawPlay() {
        if (bare) return;
        boolean solo = g.crowd() == 1;
        if (two) {
            labels(cam, 0);
            labels(right, 1);
            hud.half(g, 0, 0, names[0], host.tr("key.space"));
            hud.half(g, 1, Cam.W / 2, names[1], host.tr("key.enter"));
            ui.fill(Cam.W / 2F - 1, 0, 2, Cam.H, 0xFF22183C);
        } else {
            labels(cam, seat);
            hud.solo(g, seat, best);
            if (!solo) hud.ladder(g, seat, 462, 74, 268);
            if (host.number("runs", 0) < 12 || g.towers[seat].placed < 3) hud.hint(host.tr("key.space"), host.tr("hint.drop"), 8, 293);
        }
        if (!paused) pauseButton();
        if (g.phase == Phase.READY) ready();
        else if (goT >= 0 && goT < 0.8F && g.phase == Phase.PLAY) big(host.tr("go"), goT, 0xFFFFE27A);
        if (zoneT < 2.4F && g.phase == Phase.PLAY) banner(host.tr(zoneText), host.tr(zoneText + ".sub"), zoneT, 2.4F, zoneText.equals("record") ? AMBER : 0xFF8C6CD8, 226);
        if (g.phase == Phase.OVER) finale(solo);
        if (online && link.waiting()) {
            ui.plate(140, 60, 200, 18, Hud.PANEL);
            ui.fit(host.tr("net.wait"), 240, 66, 190, time * 2 % 1 < 0.6F ? 0xFFFFC94A : WHITE, SHADE, true);
        }
        toast();
    }

    /** Проверочной программе: кадр без надписей и своя камера (угол, место, поворот, наклон) — на обложку. */
    boolean bare;
    float[] pose;

    private void labels(Cam c, int s) {
        Tower t = g.towers[s];
        if (g.phase == Phase.PLAY || g.phase == Phase.OVER) {
            if (g.mode == Mode.RACE) hud.line(c, Tower.FLOOR + Match.GOAL / Tower.METRES, host.tr("line.goal", Match.GOAL), 0xFF9CF27A, t.center());
            else if (best >= 5 && !two && !beaten) hud.line(c, Tower.FLOOR + best / Tower.METRES, host.tr("line.best", best), Hud.YELLOW, t.center());
        }
        hud.tags();
        for (int i = 0; i < Match.SEATS; i++) if (i != s && g.towers[i] != null) hud.rival(c, g, i, s, names[i]);
        hud.shouts(c, s, t.center(), t.height());
    }

    private void ready() {
        float t = Match.READY - g.ready;
        banner(host.tr(two ? "mode.3" : "mode." + g.mode.ordinal()), host.tr(two ? "ready.3" : "ready." + g.mode.ordinal()), t, Match.READY - 0.1F, MODE_COLOR[two ? DUO : g.mode.ordinal()], 84);
        if (count > 0 && count <= 3) big(Integer.toString(count), 0.6F - g.ready % 0.6F, WHITE);
    }

    private void finale(boolean solo) {
        String a, b;
        boolean good = true;
        if (solo) {
            a = host.tr(g.mode == Mode.MINUTE ? "end.time" : "end.hearts");
            b = host.tr("end.metres", g.result[seat]);
            good = g.mode == Mode.MINUTE;
        } else {
            good = two || g.winner == seat;
            a = !two && g.winner == seat ? host.tr("end.win") : host.tr("end.won", names[g.winner]);
            b = host.tr("end.metres", g.result[g.winner]);
        }
        banner(a, b, endT, END, good ? GREEN : RED, 226);
    }

    private void big(String t, float k, int color) {
        float a = Math.min(1, (0.8F - k) * 4);
        if (a <= 0) return;
        ui.title(t, Cam.W / 2F, 158 - Math.round(back(Math.min(1, k / 0.12F)) * 8), 4, alpha(color, a), alpha(INK, a));
    }

    private void toast() {
        if (toastT <= 0 || toast == null) return;
        float a = Math.min(1, toastT * 3);
        int w = Math.min(360, width(toast, true) + 20);
        ui.plate((Cam.W - w) / 2F, 84, w, 18, alpha(0xE022183C, a));
        ui.fit(toast, Cam.W / 2F, 90, w - 10, alpha(0xFFFFE27A, a), 0, true);
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        Spr s = Art.TH[i];
        float k = Math.min(1, Math.min(44F / s.w(), 34F / s.h()));
        ui.scaled(s, x + 22, y + 17, k, WHITE);
    }

    // ------------------------------------------------------------------ выбор игры
    @Override
    protected void drawSelect() {
        int w = 432, h = 252, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("select"), PINK);
        for (int i = 0; i < 4; i++) {
            int by = y + 34 + i * 43;
            boolean on = card == i;
            if (on) {
                ui.fill(x + 10, by - 2, 204, 41, 0xFFFF9A3C);
                ui.fill(x + 9, by - 1, 206, 39, 0xFFFF9A3C);
            }
            if (ui.button(x + 12, by, 200, 37, "", on ? MODE_COLOR[i] : mix(MODE_COLOR[i], 0xFF8E82AE, 0.62F), null)) card = i;
            Spr q = Art.TMODE[i];
            ui.sprite(q, x + 30 - q.w() / 2, by + 17 - q.h() / 2);
            ui.fit(host.tr("mode." + i), x + 128, by + 7, 160, WHITE, 0xFF3A2A5C, true);
            ui.fit(host.tr("mode.info." + i), x + 128, by + 21, 160, 0xFFFFF3FA, 0, false);
        }
        int rx = x + 222, rw = 198;
        ui.fill(rx, y + 32, rw, 171, 0xFFF3EAF6);
        ui.fill(rx, y + 32, rw, 2, MODE_COLOR[card]);
        Spr pic = Art.TH[card == 0 ? 0 : card == 1 ? 1 : card == 2 ? 2 : 3];
        ui.scaled(pic, rx + rw / 2F, y + 62, 1, WHITE);
        String[] t = host.tr("mode.text." + card).split("\n");
        for (int i = 0; i < t.length; i++) ui.fit(t[i], rx + rw / 2F, y + 90 + i * 12, rw - 12, i == 0 ? INK : 0xFF6E5F92, 0, false);
        if (card == 2) {
            if (ui.button(rx + 8, y + 132, rw - 16, 20, host.tr("rivals", rivals), 0xFF8C6CD8, Art.BOT)) rivals = rivals % 3 + 1;
            if (ui.button(rx + 8, y + 156, rw - 16, 20, host.tr("wit", host.tr("wit." + wit)), BLUE, null)) wit = (wit + 1) % 3;
        } else if (card == DUO) {
            keys(rx + 14, y + 140, host.tr("p1"), host.tr("key.space"), View.SEAT[0]);
            keys(rx + 104, y + 140, host.tr("p2"), host.tr("key.enter"), View.SEAT[1]);
        }
        if (card == 0) heights(rx + 12, y + 152, rw - 24, host.number("best.0", 0));
        int b = card == DUO ? 0 : host.number("best." + card, 0);
        String s = card == DUO ? host.tr("select.duo") : b == 0 ? host.tr("select.none") : card == 2 ? host.tr("select.time", Ui.clock(b / 10F)) : host.tr("select.best", b);
        ui.fit(s, rx + rw / 2F, y + 187, rw - 12, b > 0 ? MONEY : SOFT, 0, false);
        if (ui.button(x + 12, y + h - 35, 88, 24, host.tr("back"), GREY, null)) go(Screen.TITLE);
        if (ui.button(x + 106, y + h - 35, 158, 24, host.tr("friends"), 0xFF3EA86C, Art.FRIENDS)) {
            remember();
            if (host.online()) {
                link.watch();
                go(Screen.LOBBY);
            } else say("net.none");
        }
        if (ui.button(x + 270, y + h - 37, 150, 28, host.tr("select.go"), PINK, Art.PLAY)) {
            remember();
            wipe(this::start);
        }
        ui.oy = 0;
        toast();
    }

    /** Полоска высоты: облака, ночь, космос — и докуда уже добирался. */
    private void heights(int x, int y, int w, int m) {
        int[] c = {0xFFFFB490, 0xFFB868BE, 0xFF5A48A8, 0xFF1E1E5A};
        float top = 140;
        for (int i = 0; i < 4; i++) {
            float a = i == 0 ? 0 : ZONES[i - 1] / top * w, b = i == 3 ? w : ZONES[i] / top * w;
            ui.fill(x + a, y, b - a, 9, c[i]);
            if (i > 0) {
                ui.fill(x + a, y - 3, 1, 12, INK);
                ui.center(host.tr("records.level", ZONES[i - 1]), x + a, y + 13, SOFT, 0, false);
            }
        }
        for (int i = 0; i < 5; i++) ui.fill(x + w - 24 + i * 5, y + 2 + i * 3 % 5, 1, 1, WHITE);
        float k = x + Math.min(1, m / top) * (w - 2);
        ui.scaled(Art.THEAD[0], Math.max(x + 8, Math.min(x + w - 8, k)), y - 7 - Math.abs(sin(time * 3)) * 2, 1, WHITE);
    }

    private void keys(int x, int y, String who, String key, int color) {
        ui.fill(x, y, 80, 32, 0xFFFFFFFF);
        ui.fill(x, y, 80, 2, color);
        ui.fit(who, x + 40, y + 7, 74, INK, 0, true);
        ui.fit(key, x + 40, y + 20, 74, SOFT, 0, true);
    }

    private void remember() {
        host.number("mode", 0, card);
        host.number("rivals", 1, rivals);
        host.number("wit", 1, wit);
    }

    // ------------------------------------------------------------------ игра с друзьями
    @Override
    protected void drawLobby() {
        int w = 400, h = 270, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("lobby"), 0xFF3EA86C);
        if (link.list.isEmpty()) {
            String[] t = host.tr(link.heard ? "lobby.empty" : "lobby.wait").split("\n");
            ui.scaled(Art.TH[1], Cam.W / 2F, y + 92 - 3 * Math.abs(sin(time * 3)), 1, WHITE);
            for (int i = 0; i < t.length; i++) ui.center(t[i], Cam.W / 2F, y + 124 + i * 12, i == 0 ? INK : SOFT, 0, false);
        }
        for (int i = 0; i < Math.min(5, link.list.size()); i++) {
            Link.Entry e = link.list.get(i);
            int ry = y + 34 + i * 38, m = e.mode().ordinal();
            ui.fill(x + 12, ry, w - 24, 34, i % 2 == 0 ? 0xFFF3EAF6 : 0xFFFAF3EC);
            ui.fill(x + 12, ry, 3, 34, MODE_COLOR[m]);
            Spr q = Art.TMODE[m];
            ui.sprite(q, x + 30 - q.w() / 2, ry + 17 - q.h() / 2);
            ui.text(cut(e.host(), 130, false), x + 46, ry + 7, INK, 0, false);
            ui.text(host.tr("mode." + m), x + 46, ry + 20, SOFT, 0, false);
            String n = host.tr("lobby.people", e.people());
            ui.text(n, x + w - 108 - width(n, true), ry + 8, INK, 0, true);
            if (e.playing()) {
                String p = host.tr("lobby.playing");
                ui.text(p, x + w - 108 - width(p, false), ry + 20, 0xFFD8483C, 0, false);
            }
            if (e.people() >= Match.SEATS) ui.fit(host.tr("lobby.full"), x + w - 56, ry + 13, 76, MUTED, 0, true);
            else if (ui.button(x + w - 98, ry + 7, 80, 20, host.tr("lobby.join"), PINK, null)) link.join(e.id());
        }
        if (ui.button(x + 12, y + h - 34, 100, 24, host.tr("back"), GREY, null)) go(behind(Screen.LOBBY));
        if (ui.button(x + w - 212, y + h - 36, 200, 26, host.tr("lobby.new"), 0xFF3EA86C, Art.FRIENDS)) link.create(card == DUO ? Mode.RACE : Mode.values()[card]);
        ui.oy = 0;
        toast();
    }

    @Override
    protected void drawRoom() {
        Link.Room r = link.room;
        if (r == null) return;
        boolean boss = r.hosting();
        int w = 400, h = 236, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2, m = r.mode.ordinal();
        sheet(w, h, host.tr("room", r.names[r.host]), 0xFF3EA86C);
        for (int i = 0; i < Match.SEATS; i++) {
            int cx = x + 12 + i * 95;
            ui.fill(cx, y + 34, 91, 96, r.here[i] ? 0xFFF3EAF6 : 0xFFE9E2EF);
            ui.fill(cx, y + 34, 91, 3, View.SEAT[i]);
            if (!r.here[i]) {
                ui.fit(host.tr("room.free"), cx + 45, y + 76, 84, MUTED, 0, false);
                continue;
            }
            ui.scaled(Art.THEAD[i], cx + 45, y + 64 - 3 * Math.abs(sin(time * 3 + i)), 2, WHITE);
            if (i == r.host) ui.sprite(Art.CROWN, cx + 41, y + 41);
            ui.fit(r.names[i], cx + 45, y + 90, 84, i == r.seat ? 0xFFE8638C : INK, 0, true);
            if (i == r.seat) ui.fit(host.tr("room.you"), cx + 45, y + 108, 84, SOFT, 0, false);
            else if (boss && !r.playing && ui.button(cx + 12, y + 106, 67, 18, host.tr("room.kick"), 0xFFB04A5C, null)) link.kick(i);
        }
        int by = y + 138;
        if (boss && !r.playing) {
            if (ui.button(x + 12, by, 186, 24, host.tr("mode." + m), MODE_COLOR[m], Art.TMODE[m])) link.setup(Mode.values()[(m + 1) % Rooms.MODES]);
        } else {
            ui.fill(x + 12, by, 186, 24, mix(MODE_COLOR[m], 0xFFFFFFFF, 0.35F));
            ui.fit(host.tr("mode." + m), x + 105, by + 9, 176, INK, 0, true);
        }
        if (ui.button(x + 204, by, 184, 24, host.tr("room.call"), AMBER, Art.BELL)) link.invite();
        ui.fit(host.tr("mode.info." + m), Cam.W / 2F, by + 33, w - 30, SOFT, 0, false);
        if (ui.button(x + 12, y + h - 36, 100, 24, host.tr("room.exit"), GREY, null)) go(behind(Screen.ROOM));
        if (link.room == null) return;
        if (r.playing) ui.fit(host.tr("room.playing"), x + w - 114, y + h - 27, 200, 0xFFD8483C, 0, true);
        else if (!boss) ui.fit(host.tr("room.soon"), x + w - 114, y + h - 27, 200, SOFT, 0, true);
        else if (r.people() < 2) ui.fit(host.tr("room.few"), x + w - 114, y + h - 27, 200, 0xFFD8483C, 0, false);
        else if (ui.button(x + w - 192, y + h - 38, 180, 28, host.tr("room.start"), PINK, Art.PLAY)) link.start();
        ui.oy = 0;
        toast();
    }

    // ------------------------------------------------------------------ итоги
    @Override
    protected void drawSummary() {}

    @Override
    protected void drawOver() {
        Tower t = g.towers[seat];
        if (g.crowd() == 1) {
            over(host.tr("over"), new Row(host.tr("over.height"), host.tr("records.level", g.result[seat]), GOOD), new Row(host.tr("over.cats"), Integer.toString(t.placed), INK),
                    new Row(host.tr("over.row"), Integer.toString(t.bestRow), 0xFFE8638C));
            return;
        }
        int w = 320, h = 210, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        String s = !two && g.winner == seat ? host.tr("end.win") : host.tr("end.won", names[g.winner]);
        sheet(w, h, s, two || g.winner == seat ? GREEN : RED);
        int row = 0;
        for (int r = 0; r < Match.SEATS; r++) for (int i = 0; i < Match.SEATS; i++) {
            if (g.towers[i] == null || g.rank[i] != r) continue;
            int ry = y + 34 + row++ * 31;
            boolean me = g.kinds[i] == Match.HERE;
            ui.fill(x + 12, ry, w - 24, 27, me ? 0xFFFFF0C8 : 0xFFF3EAF6);
            ui.fill(x + 12, ry, 3, 27, View.SEAT[i]);
            ui.text(Integer.toString(r + 1), x + 24, ry + 10, INK, 0, true);
            ui.scaled(Art.THEAD[i], x + 48, ry + 13, 1, WHITE);
            ui.text(cut(names[i], 120, true), x + 64, ry + 10, INK, 0, true);
            String v = host.tr("records.level", Math.max(0, g.result[i]));
            ui.text(v, x + w - 22 - width(v, true), ry + 10, MONEY, 0, true);
            if (r == 0) ui.sprite(Art.CROWN, x + w - 38 - width(v, true), ry + 11);
        }
        int by = y + h - 36;
        if (online) {
            if (ui.button(x + 12, by, 184, 24, host.tr("over.room"), PINK, Art.FRIENDS)) go(link.room == null ? Screen.LOBBY : Screen.ROOM);
            if (ui.button(x + w - 118, by, 106, 24, host.tr("menu"), GREY, null)) wipe(this::title);
        } else {
            if (ui.button(x + 12, by, 124, 24, host.tr("over.again"), PINK, null)) wipe(this::start);
            if (ui.button(x + 142, by, 84, 24, host.tr("select.other"), BLUE, null)) wipe(() -> {
                attract();
                go(Screen.SELECT);
            });
            if (ui.button(x + 232, by, 76, 24, host.tr("menu"), GREY, null)) wipe(this::title);
        }
        ui.oy = 0;
    }

    // ------------------------------------------------------------------ для проверок
    Match match() {
        return g;
    }

    Link link() {
        return link;
    }

    int seat() {
        return seat;
    }

    void jump(int c, int n, int w) {
        bank();
        demo = true;
        card = c;
        rivals = n;
        wit = w;
        start();
    }

    void go2(Screen s) {
        go(s);
    }

    void still() {
        settle();
    }
}
