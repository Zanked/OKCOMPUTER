package com.retrotech.games.pinball;

import static com.retrotech.games.engine.Motion.*;
import static com.retrotech.games.engine.Ui.*;

import com.retrotech.games.engine.*;
import com.retrotech.games.engine.Host.Snd;
import com.retrotech.games.pinball.Rules.Mode;

/** «Мурбол»: пинбол с лапами-флипперами, котиками-грибками, обжорой и заданиями. Три стола и три режима. */
public final class Game extends Shell implements Rules.Show {
    static final int TABLES = 3;
    private static final int[] MODE_COLOR = {0xFFE8638C, 0xFFE8A02E, 0xFF5A8CE0}, TABLE_COLOR = {0xFF2F7FC8, 0xFF7A5AE0, 0xFFE0663A};
    private static final int SHIFT_L = 340, CTRL_L = 341, SHIFT_R = 344, CTRL_R = 345, SLASH = 47;
    private static final float END = 2.4F;

    private final View view;
    private final Hud hud;
    private Rules r;
    private Auto auto;
    private int mode, table;
    private boolean demo, charging, ownPaw;
    private float endT, shake, flash, tapL, tapR, wallT, bannerT = 9, bannerLife;
    private String bannerBig, bannerSmall;
    private int bannerColor, lastTick;

    public Game(Model model, Host host, long seed) {
        super(host, seed);
        view = new View(model);
        hud = new Hud(ui, host);
        mode = Math.floorMod(host.number("mode", 0), 3);
        table = Math.floorMod(host.number("table", 0), TABLES);
        title();
    }

    // ------------------------------------------------------------------ переходы между экранами
    @Override
    protected void title() {
        paused = false;
        flat.clear();
        attract();
        go(Screen.TITLE);
    }

    /** На заставке играет котик-автомат. */
    private void attract() {
        demo = true;
        r = new Rules(Mode.TIMED, table, rnd.nextLong(), this);
        auto = new Auto(rnd.nextLong(), 0.95F);
        view.reset(table);
        hud.reset();
        for (int i = 0; i < 60 * 4; i++) {
            auto.step(r.t, 1 / 60F);
            r.step(1 / 60F);
        }
    }

    @Override
    protected void play() {
        go(Screen.SELECT);
    }

    @Override
    protected void start() {
        demo = false;
        auto = null;
        fresh();
        paused = charging = false;
        endT = shake = flash = tapL = tapR = 0;
        bannerT = 9;
        lastTick = -1;
        flat.clear();
        view.reset(table);
        hud.reset();
        r = new Rules(Mode.values()[mode], table, rnd.nextLong(), this);
        host.number("runs", 0, host.number("runs", 0) + 1);
        hud.say(host.tr("table." + table), host.tr("mode." + mode), 2);
        go(Screen.RUN);
    }

    @Override
    protected void next() {}

    @Override
    protected int score() {
        return demo ? 0 : r.coins();
    }

    @Override
    protected int level() {
        return Math.max(1, r.jobsDone);
    }

    @Override
    protected Host.Track track() {
        return screen == Screen.RUN && (r.multiball || r.party > 0) ? Host.Track.RUSH : Host.Track.PINBALL;
    }

    @Override
    protected int pauseY() {
        return 138;
    }

    // ------------------------------------------------------------------ ввод
    private void paw(int i, boolean on) {
        if (r.t.press[i] == on) return;
        r.t.press[i] = on;
        if (!on || r.t.dead) return;
        snd(Snd.FLIP, 0.5F, i == 0 ? 1 : 1.06F);
        r.shift(i == 0 ? -1 : 1);
    }

    private static int side(int code) {
        return switch (code) {
            case Keys.LEFT, 'A', 'Z', SHIFT_L, CTRL_L -> 0;
            case Keys.RIGHT, 'D', SHIFT_R, CTRL_R, SLASH -> 1;
            default -> -1;
        };
    }

    @Override
    protected boolean key(int code, boolean live) {
        if (screen != Screen.RUN || !live) return false;
        int s = side(code);
        if (s >= 0) {
            paw(s, true);
            return true;
        }
        switch (code) {
            case Keys.SPACE, Keys.DOWN, 'S', Keys.ENTER, Keys.PAD_ENTER -> {
                if (r.t.waiting() != null) charging = true;
                else {                                           // шарик в игре — пробел бьёт обеими лапами
                    paw(0, true);
                    paw(1, true);
                    ownPaw = true;
                }
            }
            case Keys.UP, 'W' -> r.nudge(rnd.nextBoolean() ? 1 : -1);
            case 'Q' -> r.nudge(-1);
            case 'E' -> r.nudge(1);
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    protected void released(int code) {
        if (screen != Screen.RUN || demo) return;
        int s = side(code);
        if (s >= 0) paw(s, false);
        else if (code == Keys.SPACE || code == Keys.DOWN || code == 'S' || code == Keys.ENTER || code == Keys.PAD_ENTER) {
            if (charging) shoot();
            if (ownPaw) {
                paw(0, false);
                paw(1, false);
                ownPaw = false;
            }
        }
    }

    private void shoot() {
        charging = false;
        r.launch(r.t.pull);
        r.t.pull = 0;
    }

    @Override
    protected boolean clicked(double x, double y) {
        if (r.t.waiting() != null) {
            r.launch(0.4F + 0.5F * rnd.nextFloat());
            return true;
        }
        if (x < Cam.W / 2) {
            paw(0, true);
            tapL = 0.18F;
        } else {
            paw(1, true);
            tapR = 0.18F;
        }
        return true;
    }

    /** Сколько мышь стоит на месте: лапа-курсор тает и ничего не заслоняет. */
    private float calm, lastX, lastY;

    @Override
    protected float pawSolid() {
        return Math.max(0, Math.min(0.7F, 1.6F - calm));
    }

    // ------------------------------------------------------------------ события правил
    private void snd(Snd k, float v, float p) {
        if (!demo) host.sound(k, v, p);
    }

    @Override
    public void points(int v, float x, float z) {
        if (demo) return;
        cam.project(x, 1.3F, z);
        hud.pops.add("+" + v, Math.max(130, Math.min(350, cam.sx)), Math.max(60, cam.sy), v >= 5000 ? 0xFFFFC93C : 0xFFFFE27A, true);
    }

    @Override
    public void bumped(int i) {
        view.bumped(i);
        snd(Snd.BUMP, 0.55F, 0.9F + i * 0.12F);
        shake = Math.max(shake, 0.12F);
    }

    @Override
    public void slung(int s) {
        view.slung(s);
        snd(Snd.SLING, 0.45F, 1 + s * 0.08F);
    }

    @Override
    public void fished(int i) {
        view.fished(i);
        snd(Snd.TARGET, 0.6F, 0.9F + 0.12F * r.fishDown());
    }

    @Override
    public void swallowed() {
        view.swallowed();
        snd(Snd.YUM, 0.8F, 1);
    }

    @Override
    public void sound(String what, float k) {
        switch (what) {
            case "wall" -> {
                if (wallT > 0) return;
                wallT = 0.05F;
                snd(Snd.BONK, 0.08F + 0.22F * k, 1.5F);
            }
            case "paw" -> {
                if (wallT > 0) return;
                wallT = 0.05F;
                snd(Snd.BONK, 0.10F + 0.2F * k, 1.1F);
            }
            case "lamp" -> snd(Snd.DING, 0.35F, 1 + 0.5F * k);
            case "lane" -> snd(Snd.DING, 0.45F, 0.8F + k);
            case "launch" -> snd(Snd.LAUNCH, 0.7F, 1);
            case "climb" -> snd(Snd.WHOOSH, 0.4F, 1.3F);
            case "ramp" -> snd(Snd.RAMP, 0.6F, 1);
            case "spit" -> snd(Snd.POP, 0.7F, 0.7F);
            case "bowl" -> {
                view.splash();
                snd(Snd.SPLASH, 0.5F, 1.2F);
            }
            case "nudge" -> {
                shake = 0.3F;
                snd(Snd.THUD, 0.5F, 1.2F);
            }
            case "tilt" -> snd(Snd.LOSE, 0.7F, 1);
            case "fish" -> snd(Snd.SWITCH, 0.4F, 1);
            default -> {}
        }
    }

    @Override
    public void shout(String key, int n) {
        if (demo) return;
        String sub = n > 0 && !key.equals("combo") && !key.equals("lanes") && !key.equals("time") ? Hud.big(n) : key.equals("combo") || key.equals("lanes") ? "x" + n : key.equals("time") ? host.tr("dmd.time.sub", n) : host.tr("dmd." + key + ".sub");
        hud.say(host.tr("dmd." + key), sub, key.equals("yum") || key.equals("loop") || key.equals("combo") ? 1.3F : 2);
        switch (key) {
            case "jackpot", "super", "moon", "extra", "party" -> {
                snd(Snd.JACKPOT, 0.8F, key.equals("super") ? 1.12F : 1);
                flash = 1;
                view.party();
                if (!key.equals("jackpot")) confetti(40);
                banner(host.tr("dmd." + key), sub, 1.7F, key.equals("super") ? AMBER : PINK);
            }
            case "multi" -> {
                snd(Snd.HORN, 0.6F, 1);
                banner(host.tr("dmd.multi"), host.tr("dmd.multi.sub"), 1.8F, 0xFF8C6CD8);
            }
            case "hungry" -> {
                snd(Snd.MEOW, 0.8F, 0.8F);
                banner(host.tr("dmd.hungry"), host.tr("dmd.hungry.sub"), 1.8F, AMBER);
            }
            case "tilt" -> banner(host.tr("dmd.tilt"), host.tr("dmd.tilt.sub"), 2, RED);
            default -> {}
        }
    }

    private void banner(String big, String small, float life, int color) {
        bannerBig = big;
        bannerSmall = small;
        bannerLife = life;
        bannerColor = color;
        bannerT = 0;
    }

    @Override
    public void job(int done, int next) {
        if (demo) return;
        snd(Snd.FANFARE, 0.6F, 1.1F);
        confetti(30);
        hud.say(host.tr("dmd.job"), host.tr("prize." + done), 2);
        if (bannerT > 0.2F) banner(host.tr("dmd.job"), host.tr("job.next", host.tr("job." + next)), 2, GREEN);
    }

    @Override
    public void ballOver(boolean saved, int bonus) {
        if (demo) return;
        if (saved) {
            snd(Snd.POWER, 0.6F, 1);
            hud.say(host.tr("dmd.saved"), host.tr("dmd.saved.sub"), 1.6F);
            banner(host.tr("dmd.saved"), host.tr("dmd.saved.sub"), 1.4F, GREEN);
            return;
        }
        snd(Snd.DRAIN, 0.7F, 1);
        hud.say(host.tr("dmd.bonus"), Hud.big(bonus), 2);
        if (!r.over && r.ballsLeft > 0) banner(host.tr("dmd.bonus"), Hud.big(bonus), 1.6F, 0xFF8C6CD8);
    }

    @Override
    public void over() {
        if (demo) return;
        endT = 0;
        snd(r.mode == Mode.TIMED ? Snd.BELL : Snd.LOSE, 0.7F, 1);
    }

    // ------------------------------------------------------------------ ход времени
    @Override
    protected void tick(float dt) {
        calm = Math.abs(mx - lastX) + Math.abs(my - lastY) > 1 ? 0 : calm + dt;
        lastX = mx;
        lastY = my;
        shake = down(shake, dt);
        flash = down(flash, dt * 2.5F);
        wallT = down(wallT, dt);
        bannerT += dt;
        if (demo) {
            auto.step(r.t, dt);
            if (r.over && screen != Screen.OVER) attract();
        } else if (screen != Screen.RUN) {
            view.update(dt, r);
            return;
        } else {
            if (tapL > 0 && (tapL -= dt) <= 0) paw(0, false);
            if (tapR > 0 && (tapR -= dt) <= 0) paw(1, false);
            if (charging) {
                if (r.t.waiting() == null) charging = false;
                r.t.pull = Math.min(1, r.t.pull + dt * 1.15F);
            }
            if (r.mode == Mode.TIMED && !r.over) {
                int t = (int) Math.ceil(r.clock);
                if (t != lastTick && t <= 5 && t > 0) snd(Snd.TICK, 0.5F, t <= 3 ? 1.4F : 1);
                lastTick = t;
            }
        }
        r.step(dt);
        view.update(dt, r);
        hud.update(dt, r);
        if (!demo && r.over && (endT += dt) > END) {
            submit();
            paused = false;
            if (score() > 0 && place == 1) {
                snd(Snd.FANFARE, 0.8F, 1);
                confetti(100);
            }
            String k = "best." + mode + "." + table;
            if (score() > host.number(k, 0)) host.number(k, 0, score());
            go(Screen.OVER);
        }
    }

    // ------------------------------------------------------------------ сцена
    @Override
    protected void scene(Stage st) {
        float q = shake > 0 ? shake * 0.55F * sin(time * 70) : 0, sway = screen == Screen.RUN || screen == Screen.OVER ? 0 : sin(orbitT * 0.35F), in = screen == Screen.RUN ? ease(at / 0.9F) : 1;
        cam.look(sway * 2.2F + q, 19.6F + (1 - in) * 3, 7.6F + (1 - in) * 2 - (screen == Screen.TITLE ? 0.4F : 0), q * 0.6F, 0, screen == Screen.TITLE ? -7.4F : -6.35F);
        cam.zoom(40.5F, 120);
        if (pose != null) cam.zoom(pose[0], 120).look(pose[1], pose[2], pose[3], pose[4], pose[5], pose[6]);
        view.draw(st, cam, r);
    }

    @Override
    protected Spr logo() {
        return host.russian() ? Art.PIN_LOGO_RU : Art.PIN_LOGO_EN;
    }

    // ------------------------------------------------------------------ интерфейс
    /** Проверочной программе: кадр без надписей и своя камера (угол, откуда, куда) — на обложку. */
    boolean bare;
    float[] pose;

    @Override
    protected void drawPlay() {
        if (bare) return;
        if (flash > 0) ui.fill(0, 0, Cam.W, Cam.H, alpha(0xFFFFF0C0, flash * 0.22F));
        String b = r.mode == Mode.ONE ? host.tr("hud.one") : host.tr("hud.ball", r.ballNo);
        hud.draw(r, host.records(), true, b);
        if (!paused) pauseButton();
        if (r.over) banner(host.tr(r.mode == Mode.TIMED ? "end.time" : "end.balls"), host.tr("end.score", Hud.big(r.score)), endT, END, 0xFF8C6CD8, 150);
        else if (bannerT < bannerLife) words();
        else if (r.t.waiting() != null && at > 2 && !paused && !charging && r.t.queue == 0 && r.save <= 0 && time * 1.5 % 1 < 0.7F) {
            String s = host.tr("hint.launch");
            int w = width(s, false) + 14;
            ui.plate(240 - w / 2F, 262, w, 15, Hud.PANEL);
            ui.center(s, 240, 266, 0xFFFFE27A, SHADE, false);
        }
    }

    /** Большие слова поверх стола — без плашки, чтобы не терять шарик из виду. */
    private void words() {
        float in = back(Math.min(1, bannerT / 0.18F)), a = Math.min(1, (bannerLife - bannerT) * 4);
        int k = width(bannerBig, true) * 2 < 300 ? 2 : 1, y = 132 - Math.round(in * 10), edge = alpha(mix(bannerColor, 0xFF1A0E34, 0.62F), a);
        ui.title(bannerBig, 240, y, k, alpha(mix(bannerColor, WHITE, 0.72F), a), edge);
        if (bannerSmall == null) return;
        for (int i = 0; i < 4; i++) ui.center(bannerSmall, 240 + (i == 0 ? -1 : i == 1 ? 1 : 0), y + 23 + (i == 2 ? -1 : i == 3 ? 1 : 0), edge, 0, false);
        ui.center(bannerSmall, 240, y + 23, alpha(0xFFFFE27A, a), 0, false);
    }

    @Override
    protected void helpIcon(int i, int x, int y) {
        Spr s = Art.PH[i];
        ui.scaled(s, x + 22, y + 17, s.w() * 2 <= 42 && s.h() * 2 <= 32 ? 2 : 1, WHITE);
    }

    private boolean pick(int x, int y, int w, int h, int color, boolean on) {
        if (on) {
            ui.fill(x - 2, y - 2, w + 4, h + 4, 0xFFFF9A3C);
            ui.fill(x - 3, y - 1, w + 6, h + 2, 0xFFFF9A3C);
        }
        return ui.button(x, y, w, h, "", on ? color : mix(color, 0xFF8E82AE, 0.6F), null);
    }

    @Override
    protected void drawSelect() {
        int w = 432, h = 256, x = (Cam.W - w) / 2, y = (Cam.H - h) / 2;
        sheet(w, h, host.tr("select"), PINK);
        for (int i = 0; i < TABLES; i++) {
            int cx = x + 12 + i * 138, cy = y + 34;
            if (pick(cx, cy, 132, 90, TABLE_COLOR[i], table == i)) {
                table = i;
                r.t.press[0] = r.t.press[1] = false;
                attract();
            }
            ui.sprite(Art.TABLE[i], cx + 6, cy + 5, table == i ? WHITE : 0xFFC8C0D8);
            ui.fit(host.tr("table." + i), cx + 66, cy + 65, 124, WHITE, 0xFF2A1A4C, true);
            ui.fit(host.tr("table.info." + i), cx + 66, cy + 77, 124, 0xFFFFF3FA, 0, false);
        }
        for (int i = 0; i < 3; i++) {
            int cx = x + 12 + i * 138, cy = y + 132;
            if (pick(cx, cy, 132, 38, MODE_COLOR[i], mode == i)) mode = i;
            Spr q = Art.PMODE[i];
            ui.sprite(q, cx + 15 - q.w() / 2, cy + 18 - q.h() / 2);
            ui.fit(host.tr("mode." + i), cx + 78, cy + 8, 102, WHITE, 0xFF3A2A5C, true);
            ui.fit(host.tr("mode.info." + i), cx + 78, cy + 22, 102, 0xFFFFF3FA, 0, false);
        }
        int b = host.number("best." + mode + "." + table, 0);
        ui.fit(host.tr("mode.text." + mode), Cam.W / 2F, y + 182, w - 30, INK, 0, false);
        ui.fit(b > 0 ? host.tr("select.best", Hud.big(b)) : host.tr("select.none"), Cam.W / 2F, y + 197, w - 30, b > 0 ? MONEY : SOFT, 0, false);
        if (ui.button(x + 12, y + h - 36, 110, 24, host.tr("back"), GREY, null)) go(Screen.TITLE);
        if (ui.button(x + w - 212, y + h - 38, 200, 28, host.tr("select.go"), PINK, Art.PLAY)) {
            host.number("mode", 0, mode);
            host.number("table", 0, table);
            wipe(this::start);
        }
        ui.oy = 0;
    }

    @Override
    protected void drawSummary() {}

    @Override
    protected void drawOver() {
        over(host.tr("over"), new Row(host.tr("over.jobs"), Integer.toString(r.jobsDone), GOOD), new Row(host.tr("over.combo"), "x" + Math.max(1, r.longest), 0xFFE8638C), new Row(host.tr("over.table"), host.tr("table." + table), INK));
    }

    // ------------------------------------------------------------------ для проверок
    Rules rules() {
        return r;
    }

    void jump(int m, int t) {
        demo = true;
        mode = m;
        table = t;
        start();
    }

    void go2(Screen s) {
        go(s);
    }
}
