package com.retrotech.client.puzzle;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Random;

/** Одна партия судоку: цифры, пометки, отмена, ошибки. Без рисования и классов Minecraft. */
public final class SudokuGame {
    public static final String[] LEVEL_IDS = {"easy", "medium", "hard", "expert", "daily"};
    public static final int DAILY = 4;
    private static final int UNDO = 200;

    public final int level;
    /** Номер дня для «судоку дня», иначе 0. */
    public final long day;
    private final byte[] given, solution, value;
    private final short[] notes = new short[81];
    private final ArrayDeque<Object[]> undo = new ArrayDeque<>();
    public int mistakes, hints;
    public long ms;
    public boolean won;
    /** Меняется при каждом ходе: пора сохранить. */
    public int version;

    public SudokuGame(SudokuLogic.Puzzle p, int level, long day) {
        this(level, day, p.given().clone(), p.solution().clone());
    }

    private SudokuGame(int level, long day, byte[] given, byte[] solution) {
        this.level = level;
        this.day = day;
        this.given = given;
        this.solution = solution;
        value = given.clone();
    }

    /** Новая партия. «Судоку дня» у всех одинаковое: зерно — дата, сложность — день недели (к выходным труднее). */
    public static SudokuGame create(int level, long day, Random rnd) {
        if (level == DAILY) {
            int week = (int) Math.floorMod(day + 3, 7L);          // 0 — понедельник
            int hard = week < 2 ? SudokuLogic.EASY : week < 4 ? SudokuLogic.MEDIUM : week < 6 ? SudokuLogic.HARD : SudokuLogic.EXPERT;
            return new SudokuGame(new SudokuLogic().make(hard, new Random(day * 0x9E3779B97F4A7C15L ^ 0x5D0C), () -> false), level, day);
        }
        long until = System.nanoTime() + 1_500_000_000L;
        return new SudokuGame(new SudokuLogic().make(level, rnd, () -> System.nanoTime() > until), level, 0);
    }

    // ------------------------------------------------------------------ что на поле
    public int value(int c) {
        return value[c];
    }

    public boolean given(int c) {
        return given[c] != 0;
    }

    public int notes(int c) {
        return notes[c];
    }

    public boolean wrong(int c) {
        return value[c] != 0 && value[c] != solution[c];
    }

    /** Такая же цифра уже есть в строке, столбце или квадрате. */
    public boolean clash(int c) {
        if (value[c] == 0) return false;
        for (int p : SudokuLogic.PEER[c]) if (value[p] == value[c]) return true;
        return false;
    }

    /** Сколько цифр d ещё не стоит. */
    public int left(int d) {
        int n = 9;
        for (int c = 0; c < 81; c++) if (value[c] == d) n--;
        return Math.max(0, n);
    }

    public int filled() {
        int n = 0;
        for (byte x : value) if (x != 0) n++;
        return n;
    }

    public boolean canUndo() {
        return !undo.isEmpty() && !won;
    }

    public boolean unitDone(int u) {
        for (int c : SudokuLogic.UNIT[u]) if (value[c] != solution[c]) return false;
        return true;
    }

    /** Дома, которые закрыла клетка c (биты: строка, столбец, квадрат). */
    public int closedBy(int c) {
        return (unitDone(c / 9) ? 1 : 0) | (unitDone(9 + c % 9) ? 2 : 0) | (unitDone(18 + SudokuLogic.box(c)) ? 4 : 0);
    }

    // ------------------------------------------------------------------ ходы
    private void remember() {
        undo.push(new Object[] {value.clone(), notes.clone()});
        while (undo.size() > UNDO) undo.removeLast();
        version++;
    }

    /** Поставить цифру (та же ещё раз — стереть). true — что-то изменилось. */
    public boolean put(int c, int d) {
        if (won || given[c] != 0) return false;
        if (value[c] == d) return erase(c);
        remember();
        set(c, d);
        if (value[c] != solution[c]) mistakes++;
        return true;
    }

    private void set(int c, int d) {
        value[c] = (byte) d;
        notes[c] = 0;
        if (d == solution[c]) for (int p : SudokuLogic.PEER[c]) notes[p] &= (short) ~(1 << d - 1);   // пометки у соседей больше не нужны
        won = Arrays.equals(value, solution);
    }

    public boolean note(int c, int d) {
        if (won || given[c] != 0 || value[c] != 0) return false;
        remember();
        notes[c] ^= (short) (1 << d - 1);
        return true;
    }

    public boolean erase(int c) {
        if (won || given[c] != 0 || value[c] == 0 && notes[c] == 0) return false;
        remember();
        value[c] = 0;
        notes[c] = 0;
        return true;
    }

    public boolean undo() {
        if (!canUndo()) return false;
        Object[] o = undo.pop();
        System.arraycopy((byte[]) o[0], 0, value, 0, 81);
        System.arraycopy((short[]) o[1], 0, notes, 0, 81);
        version++;
        return true;
    }

    /** Расставить во все пустые клетки пометки со всеми возможными цифрами. */
    public boolean fillNotes() {
        if (won) return false;
        remember();
        for (int c = 0; c < 81; c++) {
            int m = 0;
            if (value[c] == 0) {
                m = SudokuLogic.ALL;
                for (int p : SudokuLogic.PEER[c]) if (value[p] != 0) m &= ~(1 << value[p] - 1);
            }
            notes[c] = (short) m;
        }
        return true;
    }

    public SudokuLogic.Hint hint() {
        return won ? null : new SudokuLogic().hint(value, solution);
    }

    /** Поставить цифру из подсказки. */
    public void accept(SudokuLogic.Hint h) {
        if (won || given[h.cell()] != 0) return;
        remember();
        set(h.cell(), h.digit());
        hints++;
    }

    // ------------------------------------------------------------------ сохранение
    public String save() {
        if (won) return "";
        StringBuilder b = new StringBuilder(500);
        b.append("1;").append(level).append(';').append(day).append(';').append(ms).append(';').append(mistakes).append(';').append(hints).append(';');
        for (byte x : given) b.append(x);
        b.append(';');
        for (byte x : solution) b.append(x);
        b.append(';');
        for (byte x : value) b.append(x);
        b.append(';');
        for (short x : notes) b.append((char) ('0' + (x >> 6 & 7))).append((char) ('0' + (x >> 3 & 7))).append((char) ('0' + (x & 7)));
        return b.toString();
    }

    public static SudokuGame load(String s) {
        try {
            String[] p = s.split(";");
            if (p.length != 10 || !p[0].equals("1")) return null;
            int level = Integer.parseInt(p[1]);
            if (level < 0 || level >= LEVEL_IDS.length) return null;
            byte[] given = digits(p[6]), sol = digits(p[7]), val = digits(p[8]);
            for (int u = 0; u < 27; u++) {
                int m = 0;
                for (int c : SudokuLogic.UNIT[u]) m |= 1 << sol[c];
                if (m != 1022) return null;
            }
            for (int c = 0; c < 81; c++) if (given[c] != 0 && (given[c] != sol[c] || val[c] != given[c])) return null;
            SudokuGame g = new SudokuGame(level, Long.parseLong(p[2]), given, sol);
            g.ms = Math.max(0, Long.parseLong(p[3]));
            g.mistakes = Math.max(0, Integer.parseInt(p[4]));
            g.hints = Math.max(0, Integer.parseInt(p[5]));
            System.arraycopy(val, 0, g.value, 0, 81);
            if (p[9].length() != 243) return null;
            for (int c = 0; c < 81; c++) {
                int m = 0;
                for (int k = 0; k < 3; k++) {
                    int x = p[9].charAt(c * 3 + k) - '0';
                    if (x < 0 || x > 7) return null;
                    m = m << 3 | x;
                }
                g.notes[c] = val[c] == 0 ? (short) m : 0;
            }
            return Arrays.equals(g.value, sol) ? null : g;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static byte[] digits(String s) {
        if (s.length() != 81) throw new IllegalArgumentException();
        byte[] b = new byte[81];
        for (int i = 0; i < 81; i++) {
            int x = s.charAt(i) - '0';
            if (x < 0 || x > 9) throw new IllegalArgumentException();
            b[i] = (byte) x;
        }
        return b;
    }
}
