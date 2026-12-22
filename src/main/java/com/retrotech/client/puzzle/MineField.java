package com.retrotech.client.puzzle;

import java.util.Arrays;
import java.util.Random;

/** Поле сапёра: правила одной игры, без рисования и классов Minecraft. События (что открылось и когда) слушает {@link Events}. */
public final class MineField {
    public static final int CLOSED = 0, OPEN = 1, FLAG = 2;

    public enum Phase { READY, PLAY, WON, LOST }

    /** Уровни: ширина, высота, мины. Последний — «поле дня»: одинаковое у всех, начало уже открыто. */
    public static final int[][] LEVELS = {{9, 9, 10}, {16, 16, 40}, {30, 16, 99}, {16, 12, 30}};
    public static final String[] LEVEL_IDS = {"easy", "medium", "hard", "daily"};
    public static final int DAILY = 3;

    /** step — номер волны от места нажатия: по нему клетки раскрываются не разом, а кругами. */
    public interface Events {
        void opened(int cell, int step);

        void flagged(int cell, boolean on);

        void boom(int cell, int step);

        void won();
    }

    public final int level, w, h, mines, n;
    /** Номер дня для «поля дня», иначе 0. */
    public final long day;
    private final boolean[] mine;
    private byte[] near;
    private final byte[] state;
    public Phase phase = Phase.READY;
    public int flags, opened, hints, hit = -1;
    /** Сколько играем, мс (время идёт, только пока поле на экране). */
    public long ms;
    /** Меняется при каждом ходе: пора сохранить и перерисовать. */
    public int version;
    public Events events = NONE;

    public static final Events NONE = new Events() {
        @Override public void opened(int cell, int step) {}
        @Override public void flagged(int cell, boolean on) {}
        @Override public void boom(int cell, int step) {}
        @Override public void won() {}
    };

    public MineField(int level, long day) {
        this(level, day, LEVELS[level][0], LEVELS[level][1], LEVELS[level][2]);
    }

    private MineField(int level, long day, int w, int h, int mines) {
        this.level = level;
        this.day = day;
        this.w = w;
        this.h = h;
        this.mines = mines;
        n = w * h;
        mine = new boolean[n];
        near = new byte[n];
        state = new byte[n];
    }

    public int state(int c) {
        return state[c];
    }

    public int near(int c) {
        return near[c];
    }

    public boolean mine(int c) {
        return mine[c];
    }

    public int left() {
        return mines - flags;
    }

    public boolean over() {
        return phase == Phase.WON || phase == Phase.LOST;
    }

    // ------------------------------------------------------------------ ходы
    private void lay(int start, boolean fair, Random rnd) {
        long until = System.nanoTime() + 400_000_000L;
        boolean[] m = new MineLogic(w, h, mines).make(start, rnd, fair, day != 0 ? () -> false : () -> System.nanoTime() > until);
        System.arraycopy(m, 0, mine, 0, n);
        near = MineLogic.near(mine, w, h);
        phase = Phase.PLAY;
    }

    /** «Поле дня»: мины от даты, середина открыта сразу — у всех одно и то же начало. */
    public void startDaily() {
        if (phase != Phase.READY || day == 0) return;
        Random r = new Random(day * 0x9E3779B97F4A7C15L ^ 0x5AFE);
        int start = (h / 2 - 1 + r.nextInt(3)) * w + w / 2 - 2 + r.nextInt(5);
        lay(start, true, r);
        reveal(start);
        version++;
    }

    /** Копнуть клетку. fair — раскладывать поле без угадываний (важно только для первого хода). */
    public void dig(int c, boolean fair, Random rnd) {
        if (over() || state[c] != CLOSED) return;
        if (phase == Phase.READY) lay(c, fair, rnd);
        version++;
        if (mine[c]) {
            lose(c);
            return;
        }
        reveal(c);
        check();
    }

    public void flag(int c) {
        if (over() || state[c] == OPEN) return;
        boolean on = state[c] == CLOSED;
        state[c] = (byte) (on ? FLAG : CLOSED);
        flags += on ? 1 : -1;
        version++;
        events.flagged(c, on);
    }

    /** Флажков вокруг цифры столько, сколько нужно — открыть остальных соседей. Возвращает, получилось ли. */
    public boolean chord(int c) {
        if (phase != Phase.PLAY || state[c] != OPEN || near[c] == 0) return false;
        int f = 0, closed = 0;
        for (int k = 0; k < 9; k++) {
            int d = next(c, k);
            if (d < 0) continue;
            if (state[d] == FLAG) f++;
            else if (state[d] == CLOSED) closed++;
        }
        if (f != near[c] || closed == 0) return false;
        version++;
        int bad = -1;
        for (int k = 0; k < 9; k++) {
            int d = next(c, k);
            if (d >= 0 && state[d] == CLOSED && mine[d]) bad = d;
        }
        for (int k = 0; k < 9; k++) {
            int d = next(c, k);
            if (d >= 0 && state[d] == CLOSED && !mine[d]) reveal(d);
        }
        if (bad >= 0) lose(bad);
        else check();
        return true;
    }

    /** Сосед номер k (0..8, 4 — сама клетка) или −1. */
    public int next(int c, int k) {
        if (k == 4) return -1;
        int x = c % w + k % 3 - 1, y = c / w + k / 3 - 1;
        return x < 0 || y < 0 || x >= w || y >= h ? -1 : y * w + x;
    }

    private void reveal(int start) {
        int[] queue = new int[n], step = new int[n];
        int head = 0, tail = 0;
        if (state[start] != CLOSED) return;
        state[start] = OPEN;
        queue[tail++] = start;
        while (head < tail) {
            int c = queue[head++];
            opened++;
            events.opened(c, step[c]);
            if (near[c] != 0) continue;
            for (int k = 0; k < 9; k++) {
                int d = next(c, k);
                if (d < 0 || state[d] == OPEN) continue;
                if (state[d] == FLAG) {                          // флажок стоял на пустом месте — снимаем
                    flags--;
                    events.flagged(d, false);
                }
                state[d] = OPEN;
                step[d] = step[c] + 1;
                queue[tail++] = d;
            }
        }
    }

    private void check() {
        if (opened < n - mines) return;
        for (int c = 0; c < n; c++) if (mine[c] && state[c] == CLOSED) {
            state[c] = FLAG;
            flags++;
        }
        phase = Phase.WON;
        events.won();
    }

    private void lose(int c) {
        phase = Phase.LOST;
        hit = c;
        for (int d = 0; d < n; d++) {
            if (!mine[d] || state[d] == FLAG) continue;
            int dx = d % w - c % w, dy = d / w - c / w;
            events.boom(d, (int) Math.round(Math.sqrt(dx * dx + dy * dy)));
        }
    }

    // ------------------------------------------------------------------ подсказка
    public MineLogic.Hint hint() {
        if (over()) return null;
        if (phase == Phase.READY) {                          // середина поля, а если там уже флажок — ближайшая клетка без него
            int mid = h / 2 * w + w / 2;
            for (int k = 0; k < n; k++) {
                int c = (mid + k) % n;
                if (state[c] == CLOSED) return new MineLogic.Hint(c, MineLogic.START, -1, -1, new int[0], 0);
            }
            return null;
        }
        for (int c = 0; c < n; c++) if (state[c] == FLAG && !mine[c]) return new MineLogic.Hint(c, MineLogic.WRONG_FLAG, -1, -1, new int[0], 0);
        byte[] seen = new byte[n];
        for (int c = 0; c < n; c++) seen[c] = state[c] == OPEN ? near[c] : -1;
        return new MineLogic(w, h, mines).hint(seen, mine);
    }

    // ------------------------------------------------------------------ сохранение
    /** Одна строка: параметры и по букве на клетку (0..5: закрыта/открыта/флажок, +3 — с миной). Кончилась или не началась — пусто. */
    public String save() {
        if (phase != Phase.PLAY) return "";
        StringBuilder b = new StringBuilder(n + 40);
        b.append("1;").append(level).append(';').append(day).append(';').append(ms).append(';').append(hints).append(';');
        for (int c = 0; c < n; c++) b.append((char) ('0' + state[c] + (mine[c] ? 3 : 0)));
        return b.toString();
    }

    /** Прочитать сохранённую игру; null — строка испорчена или игра уже кончилась. */
    public static MineField load(String s) {
        try {
            String[] p = s.split(";");
            if (p.length != 6 || !p[0].equals("1")) return null;
            MineField f = new MineField(Integer.parseInt(p[1]), Long.parseLong(p[2]));
            f.ms = Math.max(0, Long.parseLong(p[3]));
            f.hints = Math.max(0, Integer.parseInt(p[4]));
            if (p[5].length() != f.n) return null;
            int mines = 0;
            for (int c = 0; c < f.n; c++) {
                int v = p[5].charAt(c) - '0';
                if (v < 0 || v > 5 || v == 4) return null;       // открытая мина — уже проигрыш
                f.mine[c] = v >= 3;
                f.state[c] = (byte) (v % 3);
                if (v >= 3) mines++;
                if (f.state[c] == OPEN) f.opened++;
                if (f.state[c] == FLAG) f.flags++;
            }
            if (mines != f.mines || f.opened == 0 || f.opened >= f.n - f.mines) return null;
            f.near = MineLogic.near(f.mine, f.w, f.h);
            f.phase = Phase.PLAY;
            return f;
        } catch (RuntimeException e) {
            return null;
        }
    }

    @Override
    public String toString() {
        return level + " " + phase + " " + opened + " " + flags + " " + Arrays.hashCode(state);
    }
}
