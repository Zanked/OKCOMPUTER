package com.retrotech.games.bombers;

import java.util.ArrayList;
import java.util.List;

/**
 * Один раунд «Бомберов»: поле 11x9, котики, бомбы, взрывы, бонусы, враги. Считает шагами по 1/60 секунды и только из
 * ввода и начального числа, поэтому у всех, кто играет по сети, получается одно и то же до последнего бита. Рисовать не
 * умеет — о событиях сообщает в {@link Events}.
 */
final class Arena {
    enum Stage { GARDEN, ICE, NEON, ORBIT, BAKERY }

    enum Mode { BATTLE, TEAMS, FISH, PAINT, RAID }

    enum Item { BOMB, FIRE, SPEED, SHIELD, KICK, MEGA, FISH, CATNIP }

    interface Events {
        void placed(Bomb b);

        void boom(int cell, int owner, boolean mega);

        void crate(int cell);

        void took(Cat c, Item i, int cell);

        void hurt(Cat c, int by, boolean dead);

        void kick(Bomb b);

        void grab(Cat c);

        void toss(Cat c);

        void bounce(Bomb b);

        void stun(Cat c);

        void teleport(Cat c, int from);

        void back(Cat c);

        void fall(int cell);

        void oven(int row, boolean fire);

        void bug(Bug b, boolean dead);

        void emote(Cat c, int kind);

        void hurry();

        void over();
    }

    static final int W = 11, H = 9, N = W * H, SEATS = 4, HZ = 60;
    /** Направления: 0 — стоять, дальше вверх, вниз, влево, вправо. */
    static final int[] DX = {0, 0, 0, -1, 1}, DY = {0, -1, 1, 0, 0};
    static final byte FLOOR = 0, PILLAR = 1, CRATE = 2, BLOCK = 3;
    static final int FUSE = 150, FLAME = 30, RESPAWN = 140, SHRINK = 65 * HZ, FALL_GAP = 58, FALL_WARN = 48, OVEN_EVERY = 520, OVEN_WARN = 100, OVEN_BURN = 45;
    static final int SIT = 0, SLIDE = 1, FLY = 2, HELD = 3;
    /** Ввод одного места: младшие три бита — направление, дальше «бомба», «взять или кинуть» и эмоция. */
    static final int IN_BOMB = 8, IN_GRAB = 16, IN_EMOTE = 32;

    static final class Cat {
        int seat, team, dir = 2, bombs = 1, range = 2, skates, fish, lives, kills, streak, deaths, outAt;
        float x, y;
        boolean here, alive, moving, shield, kick, ghost;
        int mega, placed, respawn, safe, stun, dizzy, push, slip, tele, emote, emoteT, cool;
        /** Выбывший едет вдоль забора: место на обходе поля. */
        float rail;
        /** Где был шаг назад (для плавной картинки); в правилах не участвует. */
        float px, py;
        /** Копия для предсказания собственного движения: ничего вокруг не толкает. */
        boolean dry;

        int cell() {
            return at(Math.round(x), Math.round(y));
        }

        float speed() {
            return (3.1F + 0.42F * skates) / HZ;
        }
    }

    static final class Bomb {
        float x, y, fx, fy, tx, ty, px, py;
        int owner, range, fuse, state, dir, t, life, inside, holder = -1, id;
        float speed;
        boolean mega;

        int cell() {
            return at(clampX(Math.round(x)), clampY(Math.round(y)));
        }
    }

    /** Враг в «Нашествии»: 0 — катышек, 1 — охотник, 2 — пылевой призрак, 3 — двойной, 4 — босс. */
    static final class Bug {
        int kind, hp = 1, dir = 2, safe, t, id;
        float x, y, px, py;
        boolean small, dead;

        int cell() {
            return at(clampX(Math.round(x)), clampY(Math.round(y)));
        }

        /** Клеток в секунду. */
        float pace(int wave) {
            return (kind == 0 ? 1.3F : kind == 1 ? small ? 2.3F : 1.8F : kind == 2 ? 1.1F : kind == 3 ? 1.5F : 1.1F) + Math.min(0.7F, wave * 0.035F);
        }

        float radius() {
            return kind == 4 ? 0.95F : 0.55F;
        }
    }

    final Stage stage;
    final Mode mode;
    final byte[] tile = new byte[N], item = new byte[N], hidden = new byte[N], belt = new byte[N], paint = new byte[N], flameBy = new byte[N], flameK = new byte[N];
    final short[] flame = new short[N], itemT = new short[N], fallT = new short[N], burnt = new short[N];
    /** Телепорты: клетка другого конца или −1. */
    final short[] tele = new short[N];
    final Cat[] cats = new Cat[SEATS];
    final List<Bomb> bombs = new ArrayList<>();
    final List<Bug> bugs = new ArrayList<>();
    final Bot[] bots = new Bot[SEATS];
    /** Ряды с печками и сколько шагов до пламени (отрицательное — уже горит). */
    int ovenRow = -1, ovenT = OVEN_EVERY;
    int tick, limit, wave, fallen, winner = -1, ids, crates;
    boolean over, hurry;
    private long rng;
    Events ev;
    /** Через сколько шагов после начала сужения на клетку упадёт блок; −1 — никогда. */
    private static final int[] FALLS = falls();

    // ------------------------------------------------------------------ поле
    static int at(int x, int y) {
        return y * W + x;
    }

    static int clampX(int x) {
        return Math.max(0, Math.min(W - 1, x));
    }

    static int clampY(int y) {
        return Math.max(0, Math.min(H - 1, y));
    }

    static boolean in(int x, int y) {
        return x >= 0 && y >= 0 && x < W && y < H;
    }

    /** Порядок, в котором падают блоки: по четыре сразу, одинаково во всех четырёх углах, кольцо за кольцом. */
    private static int[] falls() {
        int[] o = new int[N];
        java.util.Arrays.fill(o, -1);
        int n = 0;
        for (int r = 0; r < 3; r++) {
            for (int x = r; x <= W / 2; x++) four(o, x, r, n++);
            for (int y = r + 1; y <= H / 2; y++) four(o, r, y, n++);
        }
        return o;
    }

    private static void four(int[] o, int x, int y, int n) {
        o[at(x, y)] = o[at(W - 1 - x, y)] = o[at(x, H - 1 - y)] = o[at(W - 1 - x, H - 1 - y)] = n * FALL_GAP;
    }

    int rnd(int n) {
        rng ^= rng << 13;
        rng ^= rng >>> 7;
        rng ^= rng << 17;
        return (int) ((rng >>> 16 & 0x7FFFFFFF) % n);
    }

    private static final int[] SX = {0, W - 1, W - 1, 0}, SY = {H - 1, 0, H - 1, 0};

    /** kinds: 0 — пусто, 1 — человек, 2 — бот; level — ум ботов 0..2; carry — котики с прошлой волны. */
    Arena(Stage stage, Mode mode, byte[] kinds, int level, long seed, int wave, Cat[] carry, Events ev) {
        this.stage = stage;
        this.mode = mode;
        this.ev = ev;
        this.wave = wave;
        rng = seed * 0x9E3779B97F4A7C15L ^ 0x5DEECE66DL;
        if (rng == 0) rng = 1;
        for (int i = 0; i < 8; i++) rnd(2);
        limit = switch (mode) {
            case FISH -> 120 * HZ;
            case PAINT -> 90 * HZ;
            case RAID -> 240 * HZ;
            default -> 150 * HZ;
        };
        java.util.Arrays.fill(tele, (short) -1);
        for (int y = 1; y < H; y += 2) for (int x = 1; x < W; x += 2) tile[at(x, y)] = PILLAR;
        if (stage == Stage.NEON) {                              // лента вокруг середины, по часовой стрелке
            for (int x = 2; x < 8; x++) belt[at(x, 2)] = 4;
            for (int y = 2; y < 6; y++) belt[at(8, y)] = 2;
            for (int x = 8; x > 2; x--) belt[at(x, 6)] = 3;
            for (int y = 6; y > 2; y--) belt[at(2, y)] = 1;
        }
        if (stage == Stage.ORBIT) {
            link(at(0, 4), at(10, 4));
            link(at(5, 0), at(5, 8));
        }
        for (int i = 0; i < SEATS; i++) {
            Cat c = cats[i] = carry != null ? carry[i] : new Cat();
            c.seat = i;
            c.team = mode == Mode.TEAMS ? i & 1 : i;
            c.here = c.alive = kinds[i] != 0;
            if (carry == null && mode == Mode.RAID) c.lives = 3;
            if (carry != null) {
                if (wave % 5 == 1 && c.here) c.lives = Math.min(5, c.lives + 1);      // за босса — жизнь каждому, и выбывшие возвращаются
                c.alive = c.here && c.lives > 0;
                c.respawn = c.stun = c.dizzy = c.placed = c.tele = 0;
            }
            c.ghost = c.here && !c.alive;
            spot(c);
            c.safe = 60;
            if (kinds[i] == 2) bots[i] = new Bot(this, c, level);
        }
        fill();
        if (mode == Mode.RAID) swarm();
    }

    private void link(int a, int b) {
        tele[a] = (short) b;
        tele[b] = (short) a;
        tile[a] = tile[b] = FLOOR;
    }

    private void spot(Cat c) {
        c.px = c.x = SX[c.seat];
        c.py = c.y = SY[c.seat];
        c.dir = c.y == 0 ? 2 : 1;
    }

    private static boolean corner(int x, int y) {
        int dx = Math.min(x, W - 1 - x), dy = Math.min(y, H - 1 - y);
        return dx + dy <= 1;
    }

    /** Расставить ящики и спрятать в них бонусы. */
    private void fill() {
        int part = mode == Mode.RAID ? 40 : 72;
        List<Integer> box = new ArrayList<>();
        for (int c = 0; c < N; c++) {
            int x = c % W, y = c / W;
            if (tile[c] != FLOOR || corner(x, y) || tele[c] >= 0 || rnd(100) >= part) continue;
            tile[c] = CRATE;
            box.add(c);
        }
        crates = box.size();
        for (int i = box.size() - 1; i > 0; i--) {              // перемешать: бонусы — в первые ящики списка
            int j = rnd(i + 1), t = box.get(i);
            box.set(i, box.get(j));
            box.set(j, t);
        }
        int[] want = switch (mode) {
            case FISH -> new int[] {5, 5, 4, 2, 2, 1, 14, 1};
            case PAINT -> new int[] {6, 8, 5, 2, 2, 3, 0, 1};
            case RAID -> new int[] {4, 4, 3, 2, 1, 2, 3, 0};
            default -> new int[] {6, 6, 5, 3, 3, 2, 0, 2};
        };
        int n = 0;
        for (int k = 0; k < want.length; k++) for (int i = 0; i < want[k] && n < box.size(); i++) hidden[box.get(n++)] = (byte) (k + 1);
    }

    // ------------------------------------------------------------------ враги
    private void swarm() {
        int n = Math.min(9, 2 + wave), here = 0;
        for (Cat c : cats) if (c.here) here++;
        if (wave % 5 == 0) {
            bug(4, 5, 4).hp = 3 + wave / 5 * 2 + here;
            n = Math.min(5, 1 + wave / 5);
        }
        for (int i = 0; i < n; i++) {
            int k = rnd(100), kind = wave < 2 || k < 40 ? 0 : wave < 3 || k < 68 ? 1 : wave < 4 || k < 86 ? 2 : 3;
            for (int t = 0; t < 60; t++) {
                int c = rnd(N);
                if (tile[c] == PILLAR || near(c % W, c / W, 4)) continue;
                tile[c] = FLOOR;
                if (hidden[c] > 0) hidden[c] = 0;
                bug(kind, c % W, c / W);
                break;
            }
        }
    }

    private Bug bug(int kind, int x, int y) {
        Bug b = new Bug();
        b.kind = kind;
        b.px = b.x = x;
        b.py = b.y = y;
        b.id = ids++;
        b.dir = 1 + rnd(4);
        if (tile[at(x, y)] == CRATE) tile[at(x, y)] = FLOOR;
        bugs.add(b);
        return b;
    }

    private boolean near(int x, int y, int d) {
        for (Cat c : cats) if (c.here && !c.ghost && Math.abs(c.x - x) + Math.abs(c.y - y) < d) return true;
        return false;
    }

    // ------------------------------------------------------------------ шаг
    /** in — ввод мест; edge — первый шаг этого ввода: нажатия кнопок срабатывают только на нём. */
    void step(byte[] in, boolean edge) {
        if (over) return;
        tick++;
        for (Cat c : cats) {
            c.px = c.x;
            c.py = c.y;
        }
        for (int i = 0; i < bombs.size(); i++) {
            Bomb b = bombs.get(i);
            b.px = b.x;
            b.py = b.y;
        }
        for (int i = 0; i < bugs.size(); i++) {
            Bug b = bugs.get(i);
            b.px = b.x;
            b.py = b.y;
        }
        for (int c = 0; c < N; c++) {
            if (flame[c] > 0) flame[c]--;
            if (burnt[c] > 0) burnt[c]--;
            if (item[c] > 0 && itemT[c] < 30000) itemT[c]++;
        }
        for (Cat c : cats) {
            if (!c.here) continue;
            boolean bot = bots[c.seat] != null;
            int k = bot ? bots[c.seat].think() : in[c.seat] & 255;
            act(c, k, edge || bot);
        }
        for (int i = 0; i < bombs.size(); i++) move(bombs.get(i));
        for (int i = 0; i < bombs.size(); i++) {                // взрываются по порядку; цепочка — через несколько шагов
            Bomb b = bombs.get(i);
            if (b.state == FLY || b.state == HELD && (tick & 1) == 0) continue;
            if (--b.fuse <= 0) {
                bombs.remove(i--);
                explode(b);
            }
        }
        if (stage == Stage.BAKERY) ovens();
        for (int i = 0; i < bugs.size(); i++) crawl(bugs.get(i));
        for (int i = bugs.size() - 1; i >= 0; i--) if (bugs.get(i).dead) bugs.remove(i);
        for (Cat c : cats) if (c.here && c.alive && c.respawn == 0) check(c);
        if (mode == Mode.BATTLE || mode == Mode.TEAMS) shrink();
        if ((mode == Mode.FISH || mode == Mode.PAINT) && tick % 75 == 0) grow();
        if (mode == Mode.FISH && tick % 110 == 0) drop(Item.FISH, rnd(N));
        judge();
    }

    private void act(Cat c, int k, boolean edge) {
        int d = Math.min(4, k & 7);
        if (c.safe > 0) c.safe--;
        if (c.dizzy > 0) c.dizzy--;
        if (c.tele > 0) c.tele--;
        if (c.cool > 0) c.cool--;
        if (c.emoteT > 0) c.emoteT--;
        if (edge && k >> 5 > 0 && c.emoteT < 40) {
            c.emote = k >> 5 & 7;
            c.emoteT = 110;
            ev.emote(c, c.emote);
        }
        c.moving = false;
        if (c.respawn > 0) {
            if (--c.respawn == 0) revive(c);
            return;
        }
        if (c.ghost) {
            ride(c, d, edge && (k & (IN_BOMB | IN_GRAB)) != 0);
            return;
        }
        if (!c.alive) return;
        if (c.stun > 0) {
            c.stun--;
            return;
        }
        stride(c, d);
        int cell = c.cell();
        if (tele[cell] >= 0 && c.tele == 0 && Math.abs(c.x - Math.round(c.x)) < 0.25F && Math.abs(c.y - Math.round(c.y)) < 0.25F && bombAt(tele[cell]) == null) {
            int to = tele[cell];
            c.px = c.x = to % W;
            c.py = c.y = to / W;
            c.tele = 60;
            ev.teleport(c, cell);
        }
        cell = c.cell();
        if (item[cell] > 0) take(c, cell);
        if (!edge) return;
        Bomb h = holds(c);
        if (h != null) {
            if ((k & (IN_BOMB | IN_GRAB)) != 0) toss(c, h);
        } else if ((k & IN_GRAB) != 0) grab(c);
        else if ((k & IN_BOMB) != 0) place(c);
    }

    // ------------------------------------------------------------------ ходьба
    /** Только само движение за один шаг: ноги, лёд, лента. */
    private void stride(Cat c, int d) {
        if (c.dizzy > 0 && d > 0) d = d == 1 ? 2 : d == 2 ? 1 : d == 3 ? 4 : 3;
        if (d > 0) {
            c.dir = d;
            c.moving = true;
            walk(c, d, c.speed() * (holds(c) == null ? 1 : 0.82F));
            c.slip = stage == Stage.ICE ? 14 : 0;
        } else if (c.slip > 0) {                                // на льду докатывается до середины клетки
            c.slip--;
            float off = DX[c.dir] != 0 ? c.x - Math.round(c.x) : c.y - Math.round(c.y);
            if (Math.abs(off) > 0.05F || c.slip > 8) walk(c, c.dir, c.speed() * 0.9F);
        }
        int cell = c.cell();
        if (belt[cell] > 0 && d == 0) walk(c, belt[cell], 1.25F / HZ);
    }

    /** Где окажется котик, когда до правил дойдёт уже нажатое: копия идёт по нынешнему полю сама по себе, n шагов. */
    void foresee(Cat from, Cat to, byte[] dirs, int n) {
        to.seat = from.seat;
        to.x = from.x;
        to.y = from.y;
        to.dir = from.dir;
        to.skates = from.skates;
        to.slip = from.slip;
        to.dizzy = from.dizzy;
        to.moving = from.moving;
        to.dry = true;
        for (int i = 0; i < n; i++) {
            if (to.dizzy > 0) to.dizzy--;
            to.moving = false;
            stride(to, Math.min(4, dirs[i] & 7));
        }
    }

    boolean solid(int x, int y) {
        return !in(x, y) || tile[at(x, y)] != FLOOR;
    }

    Bomb bombAt(int cell) {
        for (int i = 0; i < bombs.size(); i++) {
            Bomb b = bombs.get(i);
            if (b.state <= SLIDE && b.cell() == cell) return b;
        }
        return null;
    }

    private boolean open(Cat c, int x, int y) {
        if (solid(x, y)) return false;
        Bomb b = bombAt(at(x, y));
        return b == null || (b.inside >> c.seat & 1) == 1;
    }

    private void walk(Cat c, int d, float a) {
        boolean hor = DX[d] != 0;
        int sg = DX[d] + DY[d];
        float p = hor ? c.x : c.y, s = hor ? c.y : c.x;
        int ip = Math.round(p), is = Math.round(s);
        float off = s - is, along = (p - ip) * sg;
        boolean free = hor ? open(c, ip + sg, is) : open(c, is, ip + sg);
        if (!free && along >= -1e-4F) {
            if (Math.abs(off) > 0.08F) {                        // упёрся углом — соскальзывает в свободный проход рядом
                int side = off > 0 ? 1 : -1;
                boolean way = hor ? open(c, ip, is + side) && open(c, ip + sg, is + side) : open(c, is + side, ip) && open(c, is + side, ip + sg);
                s += (way ? side : -side) * Math.min(a, way ? 1 : Math.abs(off));
                set(c, hor, p, s);
                return;
            }
            push(c, d, hor ? ip + sg : is, hor ? is : ip + sg);
            return;
        }
        c.push = 0;
        if (Math.abs(off) > 1e-4F) {
            float m = Math.min(a, Math.abs(off));
            s -= Math.signum(off) * m;
            a -= m;
        }
        float to = p + sg * a;
        if (!free && (to - ip) * sg > 0) to = ip;
        set(c, hor, to, s);
    }

    private static void set(Cat c, boolean hor, float p, float s) {
        c.x = hor ? p : s;
        c.y = hor ? s : p;
    }

    private void push(Cat c, int d, int x, int y) {
        if (c.dry || !c.kick && stage != Stage.ICE || !in(x, y)) return;
        Bomb b = bombAt(at(x, y));
        if (b == null || b.state != SIT || ++c.push < 5 || !roll(b, x + DX[d], y + DY[d])) return;
        c.push = 0;
        b.state = SLIDE;
        b.dir = d;
        b.speed = 7F / HZ;
        ev.kick(b);
    }

    /** Может ли бомба закатиться в клетку. */
    private boolean roll(Bomb b, int x, int y) {
        if (solid(x, y)) return false;
        Bomb o = bombAt(at(x, y));
        if (o != null && o != b) return false;
        for (Cat c : cats) if (c.here && c.alive && c.respawn == 0 && Math.round(c.x) == x && Math.round(c.y) == y) return false;
        for (Bug u : bugs) if (u.cell() == at(x, y)) return false;
        return true;
    }

    // ------------------------------------------------------------------ бомбы
    Bomb holds(Cat c) {
        for (int i = 0; i < bombs.size(); i++) if (bombs.get(i).state == HELD && bombs.get(i).holder == c.seat) return bombs.get(i);
        return null;
    }

    boolean canPlace(Cat c) {
        int cell = c.cell();
        return c.alive && !c.ghost && c.respawn == 0 && c.placed < c.bombs && tile[cell] == FLOOR && tele[cell] < 0 && bombAt(cell) == null && flame[cell] <= 4;
    }

    private void place(Cat c) {
        if (!canPlace(c)) return;
        Bomb b = new Bomb();
        b.px = b.x = Math.round(c.x);
        b.py = b.y = Math.round(c.y);
        b.owner = c.seat;
        b.range = c.range;
        b.fuse = FUSE;
        b.id = ids++;
        if (c.mega > 0) {
            c.mega--;
            b.mega = true;
        }
        for (Cat o : cats) if (o.here && !o.ghost && Math.abs(o.x - b.x) < 0.8F && Math.abs(o.y - b.y) < 0.8F) b.inside |= 1 << o.seat;
        c.placed++;
        bombs.add(b);
        ev.placed(b);
    }

    private void grab(Cat c) {
        int x = Math.round(c.x), y = Math.round(c.y);
        Bomb b = bombAt(at(x, y));
        if (b == null && in(x + DX[c.dir], y + DY[c.dir])) b = bombAt(at(x + DX[c.dir], y + DY[c.dir]));
        if (b == null) for (int i = 0; i < bombs.size(); i++) {      // проскочил мимо — дотянуться назад
            Bomb o = bombs.get(i);
            if (o.state <= SLIDE && Math.abs(o.x - c.x) + Math.abs(o.y - c.y) < 0.95F) b = o;
        }
        if (b == null || b.fuse < 12) return;
        b.state = HELD;
        b.holder = c.seat;
        b.inside = 0;
        ev.grab(c);
    }

    private void toss(Cat c, Bomb b) {
        launch(b, Math.round(c.x), Math.round(c.y), c.dir, 3);
        ev.toss(c);
    }

    private void launch(Bomb b, int x, int y, int d, int far) {
        b.state = FLY;
        b.holder = -1;
        b.dir = d;
        b.t = 0;
        b.life = 8 + far * 5;
        b.fx = x;
        b.fy = y;
        b.tx = x + DX[d] * far;
        b.ty = y + DY[d] * far;
        b.px = b.x = x;
        b.py = b.y = y;
    }

    /** Куда на самом деле попадёт бомба, улетающая за край: поле замкнуто в кольцо. */
    static int wrap(float x, float y) {
        return at(Math.floorMod(Math.round(x), W), Math.floorMod(Math.round(y), H));
    }

    private void move(Bomb b) {
        switch (b.state) {
            case SIT -> {
                for (Cat c : cats) if ((b.inside >> c.seat & 1) == 1 && (!c.alive || c.ghost || Math.abs(c.x - b.x) >= 0.72F || Math.abs(c.y - b.y) >= 0.72F)) b.inside &= ~(1 << c.seat);
                int d = belt[b.cell()];
                if (d > 0 && b.inside == 0 && roll(b, Math.round(b.x) + DX[d], Math.round(b.y) + DY[d])) {
                    b.state = SLIDE;
                    b.dir = d;
                    b.speed = 2.0F / HZ;
                }
            }
            case SLIDE -> {
                int cx = Math.round(b.x), cy = Math.round(b.y);
                float off = (b.x - cx) * DX[b.dir] + (b.y - cy) * DY[b.dir];
                if (off >= -1e-4F && !roll(b, cx + DX[b.dir], cy + DY[b.dir])) {
                    b.x = cx;
                    b.y = cy;
                    b.state = SIT;
                    return;
                }
                float was = off;
                b.x += DX[b.dir] * b.speed;
                b.y += DY[b.dir] * b.speed;
                if (was < 0 && was + b.speed >= 0 && b.speed < 0.05F) {      // на ленте: доехала до середины — ленту спросим снова
                    b.x = cx;
                    b.y = cy;
                    b.state = SIT;
                }
            }
            case FLY -> {
                b.t++;
                float k = Math.min(1, (float) b.t / b.life);
                b.x = b.fx + (b.tx - b.fx) * k;
                b.y = b.fy + (b.ty - b.fy) * k;
                if (b.t >= b.life) landing(b);
            }
            default -> {
                Cat c = cats[b.holder];
                if (!c.alive || c.respawn > 0 || c.ghost) {     // нёс и не донёс
                    b.state = SIT;
                    b.x = Math.round(b.x);
                    b.y = Math.round(b.y);
                    if (solid((int) b.x, (int) b.y) || other(b)) launch(b, Math.round(c.x), Math.round(c.y), 1 + rnd(4), 1);
                } else {
                    b.x = c.x;
                    b.y = c.y;
                }
            }
        }
    }

    private boolean other(Bomb b) {
        for (int i = 0; i < bombs.size(); i++) if (bombs.get(i) != b && bombs.get(i).state <= SLIDE && bombs.get(i).cell() == b.cell()) return true;
        return false;
    }

    private void landing(Bomb b) {
        int cell = wrap(b.tx, b.ty);
        b.x = cell % W;
        b.y = cell / W;
        boolean busy = tile[cell] != FLOOR || tele[cell] >= 0 || other(b);
        for (Cat c : cats) if (c.here && c.alive && !c.ghost && c.respawn == 0 && c.cell() == cell && c.seat != b.owner) {
            busy = true;
            if (c.stun == 0 && c.safe == 0) {
                c.stun = 45;
                ev.stun(c);
            }
        }
        if (busy) {
            launch(b, cell % W, cell / W, b.dir, 1);
            ev.bounce(b);
            return;
        }
        b.state = SIT;
        b.fuse = Math.max(b.fuse, 45);
        b.inside = 0;
        for (Cat o : cats) if (o.here && !o.ghost && Math.abs(o.x - b.x) < 0.8F && Math.abs(o.y - b.y) < 0.8F) b.inside |= 1 << o.seat;
        ev.bounce(b);
    }

    private void explode(Bomb b) {
        int c = b.cell(), x = c % W, y = c / W;
        Cat o = b.owner >= 0 ? cats[b.owner] : null;
        if (o != null && o.placed > 0) o.placed--;
        ev.boom(c, b.owner, b.mega);
        burn(c, b.owner, 0, false);
        int range = b.mega ? b.range + 3 : b.range;
        for (int d = 1; d <= 4; d++) for (int i = 1; i <= range; i++) {
            int nx = x + DX[d] * i, ny = y + DY[d] * i;
            if (!in(nx, ny)) break;
            int n = at(nx, ny), t = tile[n];
            if (t == PILLAR || t == BLOCK) break;
            boolean last = i == range || !in(nx + DX[d], ny + DY[d]) || tile[at(nx + DX[d], ny + DY[d])] == PILLAR || tile[at(nx + DX[d], ny + DY[d])] == BLOCK;
            if (t == CRATE) {
                smash(n);
                burn(n, b.owner, d, true);
                if (!b.mega) break;
            } else {
                burn(n, b.owner, d, last);
                if (item[n] > 0 && itemT[n] > 34 && item[n] != Item.FISH.ordinal() + 1) item[n] = 0;
            }
        }
    }

    private void smash(int n) {
        tile[n] = FLOOR;
        crates--;
        burnt[n] = 40;
        if (hidden[n] > 0) {
            item[n] = hidden[n];
            itemT[n] = 0;
            hidden[n] = 0;
        }
        ev.crate(n);
    }

    /** k: 0 — середина, 1..4 — луч в эту сторону; last — кончик луча (+4). */
    private void burn(int n, int owner, int k, boolean last) {
        flame[n] = FLAME;
        flameBy[n] = (byte) owner;
        flameK[n] = (byte) (k == 0 ? 0 : last ? k + 4 : k);
        if (mode == Mode.PAINT && owner >= 0) paint[n] = (byte) (owner + 1);
        for (int i = 0; i < bombs.size(); i++) {
            Bomb o = bombs.get(i);
            if (o.state <= SLIDE && o.cell() == n && o.fuse > 4) o.fuse = 4;
        }
    }

    // ------------------------------------------------------------------ бонусы
    private void take(Cat c, int cell) {
        Item i = Item.values()[item[cell] - 1];
        item[cell] = 0;
        switch (i) {
            case BOMB -> c.bombs = Math.min(6, c.bombs + 1);
            case FIRE -> c.range = Math.min(7, c.range + 1);
            case SPEED -> c.skates = Math.min(5, c.skates + 1);
            case SHIELD -> c.shield = true;
            case KICK -> c.kick = true;
            case MEGA -> c.mega = Math.min(3, c.mega + 1);
            case FISH -> c.fish++;
            case CATNIP -> {
                for (Cat o : cats) if (o.here && o.alive && !o.ghost && o.team != c.team) o.dizzy = 280;
            }
        }
        ev.took(c, i, cell);
    }

    /** Положить бонус в клетку или в ближайшую свободную. */
    private void drop(Item i, int from) {
        for (int r = 0; r < 24; r++) {
            int c = r == 0 ? from : rnd(N);
            if (r > 0 && r < 12) {
                int x = from % W + rnd(5) - 2, y = from / W + rnd(5) - 2;
                if (!in(x, y)) continue;
                c = at(x, y);
            }
            if (tile[c] != FLOOR || item[c] > 0 || tele[c] >= 0 || bombAt(c) != null || flame[c] > 0) continue;
            item[c] = (byte) (i.ordinal() + 1);
            itemT[c] = 0;
            return;
        }
    }

    /** Ящики подрастают, чтобы было что взрывать до самого конца. */
    private void grow() {
        if (crates >= 16) return;
        int c = rnd(N);
        if (tile[c] != FLOOR || item[c] > 0 || tele[c] >= 0 || belt[c] > 0 || bombAt(c) != null || flame[c] > 0 || corner(c % W, c / W) || near(c % W, c / W, 3)) return;
        tile[c] = CRATE;
        crates++;
        int k = rnd(10);
        hidden[c] = (byte) (k < 6 && mode == Mode.FISH ? Item.FISH.ordinal() + 1 : k < 5 ? 1 + rnd(6) : 0);
        ev.fall(c);
    }

    // ------------------------------------------------------------------ удары
    private void check(Cat c) {
        int n = c.cell();
        if (flame[n] > 5 && Math.abs(c.x - n % W) < 0.44F && Math.abs(c.y - n / W) < 0.44F) hit(c, flameBy[n], false);
        else if (tile[n] == BLOCK) hit(c, -1, true);
        else for (Bug b : bugs) if (!b.dead && Math.abs(b.x - c.x) < b.radius() && Math.abs(b.y - c.y) < b.radius()) {
            hit(c, -1, false);
            break;
        }
    }

    private void hit(Cat c, int by, boolean crush) {
        if (!crush && c.safe > 0) return;
        if (!crush && c.shield) {
            c.shield = false;
            c.safe = 100;
            ev.hurt(c, by, false);
            return;
        }
        if (by >= 0 && by != c.seat && cats[by].team != c.team) {
            cats[by].kills++;
            cats[by].streak++;
        }
        c.streak = 0;
        c.deaths++;
        c.stun = c.dizzy = 0;
        c.outAt = tick;
        boolean out = mode == Mode.BATTLE || mode == Mode.TEAMS || mode == Mode.RAID && --c.lives <= 0;
        if (out) {
            c.alive = false;
            c.ghost = true;
            c.rail = rail(c.x, c.y);
            c.cool = 90;
        } else c.respawn = RESPAWN;
        int n = c.cell();
        if (mode == Mode.FISH) {
            int lost = Math.min(5, (c.fish + 1) / 2);
            c.fish -= lost;
            for (int i = 0; i < lost; i++) drop(Item.FISH, n);
        } else if (mode != Mode.RAID) {                         // часть бонусов рассыпается
            for (int i = 0; i < Math.min(2, c.bombs - 1); i++) drop(Item.BOMB, n);
            for (int i = 0; i < Math.min(2, c.range - 2); i++) drop(Item.FIRE, n);
            if (c.skates > 0) drop(Item.SPEED, n);
        }
        if (!out) {
            c.bombs = Math.max(1, c.bombs - 1);
            c.range = Math.max(2, c.range - 1);
            c.skates = Math.max(0, c.skates - 1);
            c.shield = false;
        }
        ev.hurt(c, by, true);
    }

    private void revive(Cat c) {
        spot(c);
        int best = c.cell(), far = -1;
        for (int s = 0; s < SEATS; s++) {                       // в самый спокойный угол
            int n = at(SX[s], SY[s]), d = 99;
            if (tile[n] != FLOOR || flame[n] > 0 || bombAt(n) != null) continue;
            for (Cat o : cats) if (o != c && o.here && o.alive && o.respawn == 0) d = Math.min(d, (int) (Math.abs(o.x - SX[s]) + Math.abs(o.y - SY[s])));
            for (Bug b : bugs) d = Math.min(d, (int) (Math.abs(b.x - SX[s]) + Math.abs(b.y - SY[s])));
            for (Bomb b : bombs) d = Math.min(d, (int) (Math.abs(b.x - SX[s]) + Math.abs(b.y - SY[s])) + 1);
            if (d > far) {
                far = d;
                best = n;
            }
        }
        c.px = c.x = best % W;
        c.py = c.y = best / W;
        c.safe = 150;
        ev.back(c);
    }

    // ------------------------------------------------------------------ выбывшие за забором
    static final float RAIL = 2 * (W + 1) + 2 * (H + 1);

    private static float rail(float x, float y) {
        float l = x + 1, r = W - x, t = y + 1, b = H - y;
        if (t <= l && t <= r && t <= b) return x + 1;
        if (r <= l && r <= b) return W + 1 + y + 1;
        if (b <= l) return W + 1 + H + 1 + (W - x);
        return 2 * (W + 1) + H + 1 + (H - y);
    }

    /** Точка обхода: по забору сверху вправо, справа вниз, снизу влево, слева вверх. */
    static float railX(float r) {
        r = (r % RAIL + RAIL) % RAIL;
        return r < W + 1 ? r - 1 : r < W + H + 2 ? W : r < 2 * W + H + 3 ? W - (r - (W + H + 2)) : -1;
    }

    static float railY(float r) {
        r = (r % RAIL + RAIL) % RAIL;
        return r < W + 1 ? -1 : r < W + H + 2 ? r - (W + 1) - 1 : r < 2 * W + H + 3 ? H : H - (r - (2 * W + H + 3));
    }

    /** В какую сторону от забора кидать. */
    static int railDir(float r) {
        r = (r % RAIL + RAIL) % RAIL;
        return r < W + 1 ? 2 : r < W + H + 2 ? 3 : r < 2 * W + H + 3 ? 1 : 4;
    }

    private void ride(Cat c, int d, boolean fire) {
        int side = railDir(c.rail);
        float go = switch (d) {
            case 4 -> side == 2 ? 1 : side == 1 ? -1 : 0;
            case 3 -> side == 2 ? -1 : side == 1 ? 1 : 0;
            case 2 -> side == 3 ? 1 : side == 4 ? -1 : 0;
            case 1 -> side == 3 ? -1 : side == 4 ? 1 : 0;
            default -> 0;
        };
        if (d > 0 && go == 0) {                                 // на углу едем, куда нажали
            float x = railX(c.rail), y = railY(c.rail);
            if (side == 2) go = x > W / 2F ? d == 2 ? 1 : 0 : d == 2 ? -1 : 0;
            else if (side == 1) go = x > W / 2F ? d == 1 ? -1 : 0 : d == 1 ? 1 : 0;
            else if (side == 3) go = y > H / 2F ? d == 3 ? 1 : 0 : d == 3 ? -1 : 0;
            else go = y > H / 2F ? d == 4 ? -1 : 0 : d == 4 ? 1 : 0;
        }
        c.rail = (c.rail + go * 5F / HZ + RAIL) % RAIL;
        c.moving = go != 0;
        c.x = railX(c.rail);
        c.y = railY(c.rail);
        c.dir = railDir(c.rail);
        if (!fire || c.cool > 0) return;
        int x = Math.round(c.x), y = Math.round(c.y);
        if (x < 0 && y < 0 || x >= W && y < 0 || x < 0 && y >= H || x >= W && y >= H) return;
        c.cool = mode == Mode.RAID ? 200 : 300;
        Bomb b = new Bomb();
        b.owner = c.seat;
        b.range = 2;
        b.fuse = 110;
        b.id = ids++;
        bombs.add(b);
        c.placed++;
        launch(b, x, y, c.dir, 4);
        ev.toss(c);
    }

    // ------------------------------------------------------------------ сужение поля и печки
    private void shrink() {
        int t = tick - SHRINK;
        if (t == -120) {
            hurry = true;
            ev.hurry();
        }
        for (int n = 0; n < N; n++) {
            int when = FALLS[n];
            if (when < 0 || t < when - FALL_WARN) continue;
            if (t < when) fallT[n] = (short) (when - t);
            else if (tile[n] != BLOCK) {
                fallT[n] = 0;
                if (tile[n] == CRATE) crates--;
                tile[n] = BLOCK;
                hidden[n] = item[n] = 0;
                flame[n] = 0;
                belt[n] = 0;
                if (tele[n] >= 0) {
                    tele[tele[n]] = -1;
                    tele[n] = -1;
                }
                for (int k = bombs.size() - 1; k >= 0; k--) if (bombs.get(k).state <= SLIDE && bombs.get(k).cell() == n) {
                    Bomb b = bombs.remove(k);
                    if (b.owner >= 0) cats[b.owner].placed--;
                }
                fallen++;
                ev.fall(n);
            }
        }
    }

    /** Через сколько шагов на клетку упадёт блок (очень много — не упадёт). */
    int fallsIn(int n) {
        if (mode != Mode.BATTLE && mode != Mode.TEAMS || tick < SHRINK - 300) return 1 << 20;
        return FALLS[n] < 0 ? 1 << 20 : SHRINK + FALLS[n] - tick;
    }

    private void ovens() {
        ovenT--;
        if (ovenT == OVEN_WARN) {
            ovenRow = 2 * rnd(5);
            ev.oven(ovenRow, false);
        }
        if (ovenT == 0) {
            ev.oven(ovenRow, true);
            for (int x = 0; x < W; x++) {                       // с обеих сторон, пока не упрётся
                if (!bake(at(x, ovenRow), 4)) break;
            }
            for (int x = W - 1; x >= 0; x--) if (!bake(at(x, ovenRow), 3)) break;
        }
        if (ovenT <= -OVEN_BURN) {
            ovenT = Math.max(260, OVEN_EVERY - tick / 30);
            ovenRow = -1;
        }
    }

    private boolean bake(int n, int d) {
        if (tile[n] == PILLAR || tile[n] == BLOCK) return false;
        if (tile[n] == CRATE) {
            smash(n);
            burn(n, -1, d, true);
            return false;
        }
        burn(n, -1, d, false);
        return true;
    }

    // ------------------------------------------------------------------ враги
    boolean way(Bug b, int x, int y) {
        if (!in(x, y)) return false;
        int t = tile[at(x, y)];
        if (t == PILLAR || t == BLOCK) return b.kind == 4 && t == PILLAR;
        if (t == CRATE && b.kind != 2 && b.kind != 4) return false;
        return b.kind == 4 || bombAt(at(x, y)) == null;
    }

    private void crawl(Bug b) {
        b.t++;
        if (b.safe > 0) b.safe--;
        int n = b.cell();
        if (flame[n] > 5 && b.safe == 0) {
            b.hp--;
            b.safe = 70;
            int by = flameBy[n];
            if (b.hp <= 0) {
                b.dead = true;
                if (by >= 0) {
                    cats[by].kills++;
                    cats[by].streak++;
                }
                if (b.kind == 3 && !b.small) for (int i = 0; i < 2; i++) {
                    Bug k = bug(1, n % W, n / W);
                    k.small = true;
                    k.safe = 60;
                }
                ev.bug(b, true);
                return;
            }
            ev.bug(b, false);
        }
        float v = b.pace(wave) / HZ;
        int cx = Math.round(b.x), cy = Math.round(b.y);
        float ox = b.x - cx, oy = b.y - cy, off = ox * DX[b.dir] + oy * DY[b.dir];
        if (Math.abs(ox) + Math.abs(oy) < v * 0.6F || off >= 0 && !way(b, cx + DX[b.dir], cy + DY[b.dir])) {
            b.x = cx;
            b.y = cy;
            turn(b, cx, cy);
            if (!way(b, cx + DX[b.dir], cy + DY[b.dir])) return;
        }
        b.x += DX[b.dir] * v;
        b.y += DY[b.dir] * v;
        if (b.kind == 4) {                                      // босс давит ящики и зовёт мелких
            int k = b.cell();
            if (tile[k] == CRATE) smash(k);
            if (b.t % 420 == 0 && bugs.size() < 8) {
                Bug s = bug(rnd(2), k % W, k / W);
                s.small = true;
                s.safe = 60;
                ev.bug(s, false);
            }
        }
    }

    private void turn(Bug b, int x, int y) {
        int back = b.dir == 1 ? 2 : b.dir == 2 ? 1 : b.dir == 3 ? 4 : 3, best = 0, n = 0;
        boolean hunt = b.kind != 0 && rnd(100) < (b.kind == 1 || b.kind == 4 ? 72 : 55);
        float near = 1e9F;
        for (int d = 1; d <= 4; d++) {
            if (!way(b, x + DX[d], y + DY[d])) continue;
            if (hunt) {
                float m = d == back ? 1.5F : 0;
                float c = 1e9F;
                for (Cat o : cats) if (o.here && o.alive && !o.ghost && o.respawn == 0) c = Math.min(c, Math.abs(o.x - x - DX[d]) + Math.abs(o.y - y - DY[d]));
                if (c + m < near) {
                    near = c + m;
                    best = d;
                }
            } else if (d != back && rnd(++n) == 0) best = d;
        }
        if (!hunt && b.kind == 0 && best > 0 && way(b, x + DX[b.dir], y + DY[b.dir]) && rnd(100) < 60) return;
        if (best > 0) b.dir = best;
        else if (way(b, x + DX[back], y + DY[back])) b.dir = back;
    }

    // ------------------------------------------------------------------ чем кончилось
    private void judge() {
        if (mode == Mode.RAID) {
            boolean any = false;
            for (Cat c : cats) if (c.here && c.lives > 0) any = true;
            if (!any) end(-1);
            else if (bugs.isEmpty()) end(4);
            else if (tick >= limit) end(-1);
            return;
        }
        if (mode == Mode.FISH || mode == Mode.PAINT) {
            if (tick < limit) return;
            int best = -1, top = -9999;
            boolean tie = false;
            for (Cat c : cats) if (c.here) {
                int s = score(c) * 10000 + c.kills * 100 - c.deaths;      // поровну — решают подорванные соперники
                if (s > top) {
                    top = s;
                    best = c.seat;
                    tie = false;
                } else if (s == top) tie = true;
            }
            end(tie ? -1 : best);
            return;
        }
        int teams = 0, last = -1;
        for (Cat c : cats) if (c.here && c.alive) {
            teams |= 1 << c.team;
            last = c.seat;
        }
        if (teams == 0) {                                       // последние взлетели разом — решают подорванные соперники
            int top = -1;
            for (Cat c : cats) if (c.here && c.outAt == tick) {
                if (c.kills > top) {
                    top = c.kills;
                    last = c.seat;
                } else if (c.kills == top && (last < 0 || cats[last].team != c.team)) last = -1;
            }
        }
        if (Integer.bitCount(teams) <= 1) end(last);
        else if (tick >= limit) end(-1);
    }

    int score(Cat c) {
        if (mode == Mode.FISH) return c.fish;
        if (mode == Mode.PAINT) {
            int n = 0;
            for (byte p : paint) if (p == c.seat + 1) n++;
            return n;
        }
        return c.kills;
    }

    private void end(int who) {
        over = true;
        winner = who;
        ev.over();
    }

    // ------------------------------------------------------------------ сверка
    /** Счётчик случайных чисел: проверкам, чтобы «подумать за игрока» и ничего не сдвинуть. */
    long dice() {
        return rng;
    }

    void dice(long v) {
        rng = v;
    }

    /** Число, по которому видно, что у всех игроков одна и та же картина. */
    long hash() {
        long h = tick * 31L + rng;
        for (Cat c : cats) {
            h = h * 1000003 + Float.floatToIntBits(c.x);
            h = h * 1000003 + Float.floatToIntBits(c.y);
            h = h * 1000003 + c.bombs + c.range * 8 + c.skates * 64 + c.fish * 512 + c.respawn * 65536L + (c.alive ? 1L << 40 : 0) + c.placed * 3L;
        }
        for (int i = 0; i < bombs.size(); i++) {
            Bomb b = bombs.get(i);
            h = h * 1000003 + Float.floatToIntBits(b.x) + b.fuse + b.state * 7919L + Float.floatToIntBits(b.y) * 31L;
        }
        for (int i = 0; i < N; i++) h = h * 131 + tile[i] + item[i] * 7 + flame[i] * 64 + paint[i] * 5;
        for (int i = 0; i < bugs.size(); i++) h = h * 1000003 + Float.floatToIntBits(bugs.get(i).x) + 17L * Float.floatToIntBits(bugs.get(i).y);
        return h;
    }
}
