package com.retrotech.games.race;

import com.retrotech.games.race.Race.Events;
import com.retrotech.games.race.Race.Mode;

/**
 * Игра целиком: облёт трассы, заезд, таблица, следующая трасса кубка. Считается одинаково у всех: на входе только
 * настройки и ввод мест шаг за шагом.
 */
final class Match {
    /**
     * Настройки: режим; map — трасса или номер кубка; kinds: 0 — пусто, 1 — человек, 2 — бот; looks — кто на чём ({@link Look});
     * level — сила ботов и быстрота; laps — сколько кругов.
     */
    record Setup(Mode mode, int map, byte[] kinds, int[] looks, int level, int laps, long seed) {}

    enum Phase { INTRO, RACE, TABLE, OVER }

    /** Кубки: по три трассы и большой — все шесть. */
    static final int[][] CUPS = {{0, 1, 2}, {3, 4, 5}, {0, 1, 2, 3, 4, 5}};
    static final int INTRO = 330, TABLE = 660;
    final Setup set;
    private Events ev;
    final byte[] kinds, bodies = new byte[Race.SEATS];
    final int[] points = new int[Race.SEATS], gain = new int[Race.SEATS], total = new int[Race.SEATS];
    /** Места после заезда: кто пришёл каким; по очкам кубка; прошлый порядок. */
    final int[] table = new int[Race.SEATS];
    private final boolean[] skip = new boolean[Race.SEATS];
    Race race;
    Phase phase = Phase.INTRO;
    int t = INTRO, round;
    long steps;

    Match(Setup set, Events ev) {
        this.set = set;
        this.ev = ev;
        kinds = set.kinds.clone();
        for (int i = 0; i < Race.SEATS; i++) {
            bodies[i] = (byte) Look.body(set.looks[i]);
            table[i] = i;
        }
        next();
    }

    void listen(Events e) {
        ev = race.ev = e;
    }

    int rounds() {
        return set.mode == Mode.CUP ? CUPS[set.map % CUPS.length].length : 1;
    }

    /** Трасса заезда с этим номером (с нуля). */
    int course(int i) {
        return set.mode == Mode.CUP ? CUPS[set.map % CUPS.length][i] : set.map;
    }

    /** Кругов на этой трассе: на короткой «Орбите» — на один больше. */
    static int laps(int course, int laps) {
        return course == 5 ? laps + 1 : laps;
    }

    private void next() {
        int c = course(round);
        int[] grid = new int[Race.SEATS];
        System.arraycopy(table, 0, grid, 0, Race.SEATS);           // в кубке стартуют, как стоят в таблице
        if (round == 0 && set.mode != Mode.TRIAL) {                // а в первый раз — по жребию
            java.util.Random r = new java.util.Random(set.seed);
            for (int i = Race.SEATS - 1; i > 0; i--) {
                int j = r.nextInt(i + 1), k = grid[i];
                grid[i] = grid[j];
                grid[j] = k;
            }
        }
        race = new Race(Course.get(c), set.mode, kinds, bodies, set.level, laps(c, set.laps), set.seed * 31 + round * 7919L, grid, ev);
        round++;
        phase = Phase.INTRO;
        t = INTRO;
        java.util.Arrays.fill(skip, false);
    }

    /** Один шаг: in — ввод мест, edge — первый ли это шаг данного ввода. */
    void step(byte[] in, boolean edge) {
        steps++;
        switch (phase) {
            case INTRO -> {
                if (hurry(in, edge)) t = Math.min(t, 24);
                if (--t <= 0) phase = Phase.RACE;
            }
            case RACE -> {
                race.step(in, edge);
                if (race.over) score();
            }
            case TABLE -> {
                if (hurry(in, edge)) t = Math.min(t, 12);
                if (--t > 0) return;
                if (round < rounds()) next();
                else phase = Phase.OVER;
            }
            default -> {}
        }
    }

    /** Все ли люди попросили дальше. */
    private boolean hurry(byte[] in, boolean edge) {
        boolean all = true, any = false;
        for (int i = 0; i < Race.SEATS; i++) {
            if (kinds[i] != 1) continue;
            if (edge && (in[i] & (Race.USE | Race.HORN)) != 0) skip[i] = true;
            all &= skip[i];
            any = true;
        }
        return all && any;
    }

    boolean skipped(int seat) {
        return skip[seat];
    }

    private void score() {
        for (int i = 0; i < Race.SEATS; i++) {
            int s = race.order[i];
            gain[s] = kinds[s] == 0 ? 0 : Race.POINTS[i];
            points[s] += gain[s];
            total[s] += race.karts[s].fish;
        }
        System.arraycopy(race.order, 0, table, 0, Race.SEATS);
        if (set.mode == Mode.CUP) for (int i = 1; i < Race.SEATS; i++) {               // по очкам, при равенстве — кто выше в последнем заезде
            int s = table[i], j = i - 1;
            while (j >= 0 && points[s] > points[table[j]]) {
                table[j + 1] = table[j];
                j--;
            }
            table[j + 1] = s;
        }
        phase = Phase.TABLE;
        t = TABLE;
        java.util.Arrays.fill(skip, false);
    }

    /** Место игрока в итоге (0 — первый). */
    int place(int seat) {
        for (int i = 0; i < Race.SEATS; i++) if (table[i] == seat) return i;
        return Race.SEATS - 1;
    }

    /** Человек вышел — его место занимает бот; пришёл — забирает место у бота. */
    void swap(int seat, int kind) {
        if (kinds[seat] == 0 || kind < 1 || kind > 2 || kinds[seat] == kind) return;
        kinds[seat] = (byte) kind;
        race.bots[seat] = kind == 2 ? new Bot(race, race.karts[seat], 1) : null;
    }

    boolean over() {
        return phase == Phase.OVER;
    }

    long hash() {
        return race.hash() * 31 + round * 1000L + t + phase.ordinal();
    }
}
