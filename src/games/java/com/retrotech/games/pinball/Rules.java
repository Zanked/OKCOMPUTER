package com.retrotech.games.pinball;

import com.retrotech.games.pinball.Table.Ball;
import java.util.Arrays;

/** Очки, задания, спасение шарика, несколько шариков сразу и конец игры. */
final class Rules implements Table.Events {
    enum Mode { CLASSIC, TIMED, ONE }

    /** Задания по кругу. */
    static final int FEED = 0, MOON = 1, HILL = 2, PETS = 3, TANK = 4, LOOP = 5, JOBS = 6;
    static final int[] NEED = {1, 10, 3, 25, 3, 2};
    static final int[] PRIZE = {0, 100_000, 0, 150_000, 0, 200_000};
    static final int TIME = 180, BALLS = 3, PARTY = 40;

    /** Что показать и сыграть. */
    interface Show {
        default void points(int v, float x, float z) {}

        /** Большая надпись: ключ и число. */
        default void shout(String key, int number) {}

        default void sound(String what, float power) {}

        default void bumped(int i) {}

        default void slung(int side) {}

        default void fished(int i) {}

        default void swallowed() {}

        default void job(int done, int next) {}

        default void ballOver(boolean saved, int bonus) {}

        default void over() {}
    }

    final Table t;
    final Mode mode;
    private final Show show;
    long score;
    int multi = 1, ballsLeft, ballNo = 1, job, jobsDone, extra, combo;
    /** Сделано по каждому заданию; огни луны; дорожки. */
    final int[] count = new int[JOBS];
    final boolean[] lamps = new boolean[10], lanes = new boolean[4];
    /** Сердечко-спасатель: сколько секунд улетевший шарик вернётся сам. */
    float save, clock = TIME, party, tilt, end, comboT, autoT = -1, resetFish = -1;
    /** Сколько шариков ещё выплюнет обжора; что накоплено за шарик. */
    private int spit, hits, hills;
    private float spitT;
    boolean tilted, over, multiball;
    int longest;

    Rules(Mode mode, int table, long seed, Show show) {
        this.mode = mode;
        this.show = show;
        t = new Table(seed);
        t.ev = this;
        t.gravity = table == 1 ? 0.72F : table == 2 ? 1.22F : 1;
        t.punch = table == 2 ? 1.14F : 1;
        ballsLeft = mode == Mode.CLASSIC ? BALLS : mode == Mode.ONE ? 1 : 99;
        t.kickback = true;
        t.serve();
    }

    int coins() {
        return (int) Math.min(999_999_999, score);
    }

    private void add(int v, Ball b) {
        if (tilted || over) return;
        int k = v * multi * (party > 0 ? 2 : 1);
        score += k;
        if (b != null) show.points(k, b.x, b.z);
    }

    // ------------------------------------------------------------------ ход времени
    void step(float dt) {
        if (over) {
            t.step(dt);
            return;
        }
        boolean live = false;
        for (Ball b : t.balls) live |= b.x < Layout.LANE || b.state != Table.PLAY;
        if (live) save = Math.max(0, save - dt);
        if (mode == Mode.TIMED && live && (clock = Math.max(0, clock - dt)) <= 0) {
            finish();
            return;
        }
        if (party > 0 && (party = Math.max(0, party - dt)) <= 0) show.shout("party.end", 0);
        tilt = Math.max(0, tilt - dt * 0.32F);
        comboT = Math.max(0, comboT - dt);
        if (comboT <= 0) combo = 0;
        if (resetFish > 0 && (resetFish -= dt) <= 0) {
            Arrays.fill(t.fish, true);
            show.sound("fish", 0.5F);
        }
        if (spit > 0 && (spitT -= dt) <= 0 && !t.eating()) {
            spit--;
            spitT = 0.75F;
            t.spit();
            save = Math.max(save, 9);
        }
        if (autoT > 0) {                                         // спасённый шарик вылетает сам
            autoT -= dt;
            t.pull = Math.min(1, t.pull + dt * 2);
            if (autoT <= 0) {
                t.pull = 0;
                t.launch(0.35F + (float) (score % 97) / 160);
                if (t.waiting() != null || t.queue > 0) autoT = 0.3F;
            }
        }
        multiball = t.balls.size() + t.queue + spit > 1;
        t.step(dt);
    }

    /** Толчок стола; слишком часто — наклон, и лапы засыпают. */
    void nudge(int dir) {
        if (tilted || over) return;
        tilt += 0.40F;
        t.nudge(dir * 3.2F, dir == 0 ? -4.5F : -1.5F);
        show.sound("nudge", 1);
        if (tilt <= 1) {
            if (tilt > 0.62F) show.shout("tilt.near", 0);
            return;
        }
        tilted = true;
        t.dead = true;
        spit = 0;
        show.shout("tilt", 0);
        show.sound("tilt", 1);
    }

    void launch(float power) {
        t.launch(power);
    }

    private void finish() {
        over = true;
        t.dead = true;
        show.over();
    }

    // ------------------------------------------------------------------ задания
    private void progress(int j) {
        if (tilted || over || party > 0 || j != job) return;
        if (++count[j] >= NEED[j]) complete();
    }

    private void complete() {
        int j = job;
        jobsDone++;
        count[j] = 0;
        if (PRIZE[j] > 0) add(PRIZE[j], null);
        switch (j) {
            case FEED -> burst(2);
            case MOON -> multi = Math.min(9, multi + 1);
            case HILL -> extra();
            case PETS -> t.kickback = true;
            case TANK -> burst(2);
            default -> save = Math.max(save, 15);
        }
        job = (job + 1) % JOBS;
        show.job(j, job);
        if (job == 0) {                                          // все шесть — праздник: три шарика, очки вдвое
            party = PARTY;
            burst(2);
            show.shout("party", 0);
        }
        if (job == MOON) for (boolean b : lamps) if (b) count[MOON]++;
        if (count[job] >= NEED[job]) count[job] = NEED[job] - 1;
        if (job == FEED) {
            Arrays.fill(t.fish, true);
            resetFish = -1;
        }
    }

    private void extra() {
        if (mode == Mode.TIMED) {
            clock += 30;
            show.shout("time", 30);
        } else {
            extra++;
            ballsLeft++;
            show.shout("extra", 0);
        }
    }

    /** Обжора выплёвывает ещё n шариков (всего на столе не больше трёх). */
    private void burst(int n) {
        spit = Math.min(n, 3 - t.balls.size());
        spitT = 1.2F;
        if (spit > 0) show.shout("multi", 0);
    }

    /** Все ли рыбки лежат: обжора голоден. */
    boolean hungry() {
        for (boolean f : t.fish) if (f) return false;
        return job == FEED && party <= 0;
    }

    int fishDown() {
        int n = 0;
        for (boolean f : t.fish) if (!f) n++;
        return n;
    }

    // ------------------------------------------------------------------ что задел шарик
    @Override
    public void bump(int i, Ball b) {
        hits++;
        add(500, b);
        show.bumped(i);
        progress(PETS);
    }

    @Override
    public void sling(int side, Ball b) {
        add(110, null);
        show.slung(side);
    }

    @Override
    public void fish(int i, Ball b) {
        add(1000, b);
        show.fished(i);
        if (fishDown() < 4) return;
        add(10_000, b);
        if (hungry()) show.shout("hungry", 0);
        else resetFish = 1.2F;
    }

    @Override
    public void lamp(int i) {
        if (lamps[i] || tilted) return;
        lamps[i] = true;
        add(750, null);
        show.sound("lamp", i / 10F);
        progress(MOON);
        for (boolean b : lamps) if (!b) return;
        Arrays.fill(lamps, false);
        add(50_000, null);
        show.shout("moon", 0);
    }

    @Override
    public void lane(int i, Ball b) {
        if (tilted) return;
        add(1000, null);
        if (lanes[i]) return;
        lanes[i] = true;
        show.sound("lane", i / 4F);
        for (boolean l : lanes) if (!l) return;
        Arrays.fill(lanes, false);
        t.kickback = true;
        if (multi < 9) multi++;
        show.shout("lanes", multi);
    }

    /** Нажали лапу — огоньки дорожек сдвинулись. */
    void shift(int dir) {
        boolean[] o = lanes.clone();
        for (int i = 0; i < 4; i++) lanes[Math.floorMod(i + dir, 4)] = o[i];
    }

    @Override
    public void bowl(Ball b, float speed) {
        add(2500, b);
        show.sound("bowl", Math.min(1, speed / 20));
        if (multiball) {
            add(25_000, b);
            show.shout("jackpot", 25_000 * multi);
        }
        progress(TANK);
    }

    @Override
    public float eaten(Ball b) {
        if (tilted || over) return 0;
        boolean feast = hungry();
        add(10_000, b);
        show.swallowed();
        if (feast) {
            progress(FEED);
            resetFish = 1.5F;
        } else if (multiball) {
            add(100_000, b);
            show.shout("super", 100_000 * multi);
        } else show.shout("yum", 10_000 * multi);
        return feast ? 1.9F : 1.1F;
    }

    @Override
    public void ramp(Ball b, boolean done) {
        if (!done) {
            show.sound("climb", 1);
            return;
        }
        if (hungry() && !t.eating() && !tilted) {                // голодный обжора ловит шарик прямо с горки
            t.hold(b, Table.IN_CAT, eaten(b));
            return;
        }
        hills++;
        chain();
        add(5000 * combo, b);
        if (multiball) {
            add(50_000, b);
            show.shout("jackpot", 50_000 * multi);
        } else if (combo > 1) show.shout("combo", combo);
        show.sound("ramp", 1);
        progress(HILL);
    }

    @Override
    public void orbit(Ball b) {
        chain();
        add(5000 * combo, b);
        if (combo > 1) show.shout("combo", combo);
        else show.shout("loop", 5000 * multi);
        show.sound("ramp", 0.7F);
        progress(LOOP);
    }

    private void chain() {
        combo = Math.min(9, combo + 1);
        comboT = 6;
        longest = Math.max(longest, combo);
    }

    @Override
    public void wall(float speed, Ball b) {
        show.sound("wall", Math.min(1, speed / 22));
    }

    @Override
    public void paw(float speed, Ball b) {
        show.sound("paw", Math.min(1, speed / 25));
    }

    @Override
    public void spat(Ball b) {
        show.sound("spit", 1);
    }

    @Override
    public void launched(Ball b) {
        show.sound("launch", 1);
        if (save <= 0 && mode != Mode.ONE) save = 11;
        else if (mode == Mode.ONE && ballNo == 1 && score == 0) save = 8;
    }

    @Override
    public void drained(Ball b) {
        if (over) return;
        if (save > 0 && !tilted) {
            t.serve();
            autoT = 0.45F;
            if (!t.balls.isEmpty() && t.balls.size() + spit < 2) show.ballOver(true, 0);
            return;
        }
        if (!t.balls.isEmpty() || spit > 0) return;
        int bonus = tilted ? 0 : (hits * 250 + hills * 2500 + jobsDone * 5000) * multi;
        score += bonus;
        if (tilted) {
            tilted = false;
            t.dead = false;
            tilt = 0;
        }
        hits = hills = combo = 0;
        multi = Math.max(1, multi - (mode == Mode.TIMED ? 0 : multi - 1));
        party = 0;
        spit = 0;
        if (mode != Mode.TIMED) ballsLeft--;
        if (ballsLeft <= 0) {
            show.ballOver(false, bonus);
            finish();
            return;
        }
        ballNo++;
        show.ballOver(false, bonus);
        t.serve();
        if (mode != Mode.ONE) t.kickback = true;
    }
}
