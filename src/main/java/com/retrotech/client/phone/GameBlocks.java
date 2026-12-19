package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/**
 * «Блоки»: падающие фигуры в пастельных тонах. Стакан 10x20, «тень» фигуры, следующая фигура, уровни, мешок из семи
 * фигур, повороты с отскоком от стенок, задержка перед фиксацией и вспышка собранных линий. Управление: тап —
 * поворот, вести пальцем — сдвиг, вниз — ускорить, резкий свайп вниз — сбросить; кнопки снизу и стрелки/пробел.
 */
final class GameBlocks extends PhoneGame {
    private static final int COLS = 10, ROWS = 20, CELL = 6, BX = 5, BY = 17;
    /** Фигуры: 4 поворота × 4 клетки (x, y) в рамке 4x4. Порядок: I O T S Z J L. */
    private static final int[][][] SHAPES = new int[7][4][];
    private static final int[] COLORS = {0xFF8FD8F0, 0xFFFFE08A, 0xFFC9A8FF, 0xFF9BE3B0, 0xFFFF9FB4, 0xFF9DB8FF, 0xFFFFC08A};

    static {
        String[][] base = {
                {"....", "XXXX", "....", "...."}, {".XX.", ".XX.", "....", "...."}, {".X..", "XXX.", "....", "...."},
                {".XX.", "XX..", "....", "...."}, {"XX..", ".XX.", "....", "...."}, {"X...", "XXX.", "....", "...."},
                {"..X.", "XXX.", "....", "...."}};
        for (int s = 0; s < 7; s++) {
            int[] cells = new int[8];
            int k = 0;
            for (int y = 0; y < 4; y++) for (int x = 0; x < 4; x++) if (base[s][y].charAt(x) == 'X') {
                cells[k++] = x;
                cells[k++] = y;
            }
            int size = s == 0 ? 4 : s == 1 ? 4 : 3;                       // I и O крутятся в 4x4, остальные в 3x3
            for (int r = 0; r < 4; r++) {
                SHAPES[s][r] = cells.clone();
                for (int i = 0; i < 8; i += 2) {                           // поворот по часовой: (x, y) → (size−1−y, x)
                    int x = cells[i], y = cells[i + 1];
                    cells[i] = s == 1 ? x : size - 1 - y;
                    cells[i + 1] = s == 1 ? y : x;
                }
            }
        }
    }

    private final int[] board = new int[COLS * ROWS];                    // 0 — пусто, иначе цвет+1
    private final Random rnd = new Random();
    private final int[] bag = new int[7];
    private int bagLeft;
    private int piece, rot, px, py, next;
    private int lines, level;
    private float fall, lockTimer;
    private boolean grounded;
    private float clearAt = -1;
    private final boolean[] clearRows = new boolean[ROWS];
    private int pressX, pressY, dragCols, dragRows;
    private long pressMs;
    private boolean dragged, softDrop;

    GameBlocks(String color) {
        super(color, "blocks");
        reset();
    }

    @Override
    protected Sprite icon() {
        return OsAtlas.APP_BLOCKS;
    }

    @Override
    protected int accent() {
        return 0xFFB18BF2;
    }

    @Override
    public boolean lightStatus() {
        return true;
    }

    // ------------------------------------------------------------------ логика
    private int draw7() {
        if (bagLeft == 0) {
            for (int i = 0; i < 7; i++) bag[i] = i;
            for (int i = 6; i > 0; i--) {
                int j = rnd.nextInt(i + 1), t = bag[i];
                bag[i] = bag[j];
                bag[j] = t;
            }
            bagLeft = 7;
        }
        return bag[--bagLeft];
    }

    @Override
    protected void reset() {
        java.util.Arrays.fill(board, 0);
        bagLeft = 0;
        lines = 0;
        level = 1;
        clearAt = -1;
        next = draw7();
        spawn();
    }

    private void spawn() {
        piece = next;
        next = draw7();
        rot = 0;
        px = 3;
        py = piece == 0 ? -1 : 0;
        fall = 0;
        lockTimer = 0;
        grounded = false;
        if (!fits(piece, rot, px, py)) {
            note(SoundEvents.NOTE_BLOCK_BASS, 0.6F, 0.8F);
            gameOver();
        }
    }

    private boolean fits(int s, int r, int x, int y) {
        int[] c = SHAPES[s][r];
        for (int i = 0; i < 8; i += 2) {
            int cx = x + c[i], cy = y + c[i + 1];
            if (cx < 0 || cx >= COLS || cy >= ROWS) return false;
            if (cy >= 0 && board[cy * COLS + cx] != 0) return false;
        }
        return true;
    }

    private boolean move(int dx, int dy) {
        if (!fits(piece, rot, px + dx, py + dy)) return false;
        px += dx;
        py += dy;
        if (dy == 0) lockTimer = Math.max(0, lockTimer - 0.15F);        // подвинул — чуть больше времени до фиксации
        return true;
    }

    private void rotate(int dir) {
        int nr = (rot + dir + 4) % 4;
        for (int kick : new int[] {0, -1, 1, -2, 2}) {
            if (fits(piece, nr, px + kick, py)) {
                rot = nr;
                px += kick;
                lockTimer = Math.max(0, lockTimer - 0.15F);
                note(SoundEvents.NOTE_BLOCK_BIT, 1.4F, 0.35F);
                return;
            }
        }
        if (fits(piece, nr, px, py - 1)) {                               // подпрыгнуть на клетку (у пола)
            rot = nr;
            py--;
            note(SoundEvents.NOTE_BLOCK_BIT, 1.4F, 0.35F);
        }
    }

    private int ghostY() {
        int y = py;
        while (fits(piece, rot, px, y + 1)) y++;
        return y;
    }

    private void hardDrop() {
        int d = ghostY() - py;
        py += d;
        score += d * 2;
        lock();
    }

    private void lock() {
        int[] c = SHAPES[piece][rot];
        boolean over = false;
        for (int i = 0; i < 8; i += 2) {
            int cx = px + c[i], cy = py + c[i + 1];
            if (cy < 0) over = true;
            else board[cy * COLS + cx] = piece + 1;
        }
        note(SoundEvents.NOTE_BLOCK_BASEDRUM, 1.0F, 0.5F);
        if (over) {
            note(SoundEvents.NOTE_BLOCK_BASS, 0.6F, 0.8F);
            gameOver();
            return;
        }
        int n = 0;
        for (int y = 0; y < ROWS; y++) {
            boolean full = true;
            for (int x = 0; x < COLS && full; x++) full = board[y * COLS + x] != 0;
            clearRows[y] = full;
            if (full) n++;
        }
        if (n > 0) {
            clearAt = time;
            int[] pts = {0, 100, 300, 500, 800};
            score += pts[n] * level;
            lines += n;
            int nl = 1 + lines / 10;
            if (nl > level) note(SoundEvents.NOTE_BLOCK_PLING, 1.5F, 0.6F);
            level = nl;
            note(SoundEvents.NOTE_BLOCK_CHIME, n == 4 ? 1.6F : 1.2F, 0.7F);
        } else spawn();
    }

    private void collapse() {
        int w = ROWS - 1;
        for (int y = ROWS - 1; y >= 0; y--) {
            if (clearRows[y]) continue;
            if (w != y) System.arraycopy(board, y * COLS, board, w * COLS, COLS);
            w--;
        }
        for (int y = w; y >= 0; y--) java.util.Arrays.fill(board, y * COLS, (y + 1) * COLS, 0);
        java.util.Arrays.fill(clearRows, false);
        clearAt = -1;
        spawn();
    }

    @Override
    protected void step() {
        if (clearAt >= 0) {                                              // вспышка линий, потом схлопываем
            if (time - clearAt > 0.28F) collapse();
            return;
        }
        float speed = Math.max(0.05F, 0.8F - (level - 1) * 0.07F);      // секунд на клетку
        fall += STEP * (softDrop ? 12 : 1);
        if (fall >= speed) {
            fall = 0;
            if (move(0, 1)) {
                if (softDrop) score += 1;
            }
        }
        grounded = !fits(piece, rot, px, py + 1);
        if (grounded) {
            lockTimer += STEP;
            if (lockTimer > 0.5F) lock();
        } else lockTimer = 0;
    }

    // ------------------------------------------------------------------ рисование
    /** Пиксельный кубик: светлый верх-лево, тень низ-право. */
    private static void block(GuiGraphics g, int x, int y, int color, int alpha) {
        int c = (alpha << 24) | (color & 0xFFFFFF);
        fill(g, x, y, CELL, CELL, c);
        fill(g, x, y, CELL, 1, (alpha << 24) | (com.retrotech.client.os.Theme.mix(color, 0xFFFFFFFF, 0.55F) & 0xFFFFFF));
        fill(g, x, y, 1, CELL, (alpha << 24) | (com.retrotech.client.os.Theme.mix(color, 0xFFFFFFFF, 0.35F) & 0xFFFFFF));
        fill(g, x, y + CELL - 1, CELL, 1, (alpha << 24) | (com.retrotech.client.os.Theme.mix(color, 0xFF5A4E70, 0.3F) & 0xFFFFFF));
        fill(g, x + CELL - 1, y, 1, CELL, (alpha << 24) | (com.retrotech.client.os.Theme.mix(color, 0xFF5A4E70, 0.2F) & 0xFFFFFF));
    }

    @Override
    protected void draw(GuiGraphics g, int mx, int my) {
        // фон: нежный градиент и клеточки
        for (int y = 0; y < H; y += 4) fill(g, 0, y, W, 4, com.retrotech.client.os.Theme.mix(0xFFF6EEFF, 0xFFFFEEF3, y / (float) H));
        // стакан
        int bw = COLS * CELL, bh = ROWS * CELL;
        rect(g, BX - 2, BY - 2 + 1, bw + 4, bh + 4, 4, 0x1A5A4E70);
        rect(g, BX - 2, BY - 2, bw + 4, bh + 4, 4, 0xFFFFFFFF);
        fill(g, BX, BY, bw, bh, 0xFFF3EDFB);
        for (int x = 1; x < COLS; x++) fill(g, BX + x * CELL, BY, 1, bh, 0x0D5A4E70);
        for (int y = 1; y < ROWS; y++) fill(g, BX, BY + y * CELL, bw, 1, 0x0D5A4E70);
        boolean flash = clearAt >= 0 && ((int) ((time - clearAt) * 20)) % 2 == 0;
        for (int y = 0; y < ROWS; y++)
            for (int x = 0; x < COLS; x++) {
                int v = board[y * COLS + x];
                if (v == 0) continue;
                if (clearRows[y] && clearAt >= 0) {
                    fill(g, BX + x * CELL, BY + y * CELL, CELL, CELL, flash ? 0xFFFFFFFF : 0xFFFFF4C2);
                } else block(g, BX + x * CELL, BY + y * CELL, COLORS[v - 1], 255);
            }
        if (state != State.READY && clearAt < 0 && state != State.OVER) {
            int gy = ghostY();
            int[] c = SHAPES[piece][rot];
            for (int i = 0; i < 8; i += 2) {
                int cx = px + c[i], cy = gy + c[i + 1];
                if (cy >= 0) outline(g, BX + cx * CELL, BY + cy * CELL, CELL, CELL, 0, 0x665A4E70);
            }
            for (int i = 0; i < 8; i += 2) {
                int cx = px + c[i], cy = py + c[i + 1];
                if (cy >= 0) block(g, BX + cx * CELL, BY + cy * CELL, COLORS[piece], 255);
            }
        }
        // правая колонка: следующая, счёт, линии, уровень
        int rx = BX + bw + 6, rw = W - rx - 4;
        panel(g, rx, BY - 2, rw, 30, tr("os.retrotech.phone.game.next"));
        int[] c = SHAPES[next][0];
        int minX = 4, maxX = 0, minY = 4, maxY = 0;
        for (int i = 0; i < 8; i += 2) {
            minX = Math.min(minX, c[i]);
            maxX = Math.max(maxX, c[i]);
            minY = Math.min(minY, c[i + 1]);
            maxY = Math.max(maxY, c[i + 1]);
        }
        int pw = (maxX - minX + 1) * 5, ph = (maxY - minY + 1) * 5, ox = rx + (rw - pw) / 2, oy = BY + 9 + (16 - ph) / 2;
        for (int i = 0; i < 8; i += 2) {
            int bx = ox + (c[i] - minX) * 5, by = oy + (c[i + 1] - minY) * 5;
            fill(g, bx, by, 5, 5, COLORS[next]);
            fill(g, bx, by, 5, 1, com.retrotech.client.os.Theme.mix(COLORS[next], 0xFFFFFFFF, 0.5F));
        }
        stat(g, rx, BY + 32, rw, tr("os.retrotech.phone.game.points"), String.valueOf(score));
        stat(g, rx, BY + 56, rw, tr("os.retrotech.phone.game.lines"), String.valueOf(lines));
        stat(g, rx, BY + 80, rw, tr("os.retrotech.phone.game.level"), String.valueOf(level));
        // кнопки снизу
        int by = BY + bh + 5, gap = 3, n = 4, bwid = (W - 10 - gap * (n - 1)) / n;
        Sprite[] icons = {OsAtlas.G_CHEV_L, OsAtlas.G_CHEV_R, OsAtlas.G_REPEAT, OsAtlas.G_CHEV_D};
        Runnable[] acts = {() -> move(-1, 0), () -> move(1, 0), () -> rotate(1), this::hardDrop};
        for (int i = 0; i < n; i++) {
            int x = 5 + i * (bwid + gap);
            boolean over = in(x, by, bwid, H - by - 3, mx, my);
            rect(g, x, by + 1, bwid, H - by - 4, 5, 0x1A5A4E70);
            rect(g, x, by, bwid, H - by - 4, 5, over ? 0xFFF1E8FF : 0xFFFFFFFF);
            glyphCentered(g, icons[i], x + bwid / 2, by + (H - by - 4) / 2, 0xFFB18BF2);
            Runnable a = acts[i];
            hits.add(new Hit(x, by, bwid, H - by - 3, () -> {
                if (clearAt < 0) a.run();
            }));
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h, String label) {
        rect(g, x, y + 1, w, h, 4, 0x1A5A4E70);
        rect(g, x, y, w, h, 4, 0xFFFFFFFF);
        textCentered(g, label, x + w / 2, y + 2, 0xFF9A8FAF, false, w - 4);
    }

    private static void stat(GuiGraphics g, int x, int y, int w, String label, String value) {
        panel(g, x, y, w, 21, label);
        textCentered(g, value, x + w / 2, y + 11, 0xFF5A4E70, true, w - 4);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected void onPress(int x, int y) {
        pressX = x;
        pressY = y;
        pressMs = System.currentTimeMillis();
        dragCols = dragRows = 0;
        dragged = false;
    }

    @Override
    protected void onDrag(int x, int y) {
        if (y > BY + ROWS * CELL + 3 || clearAt >= 0) return;            // на кнопках не тянем
        int cols = (x - pressX) / 7, rows = (y - pressY) / 7;
        while (cols > dragCols) {
            move(1, 0);
            dragCols++;
            dragged = true;
        }
        while (cols < dragCols) {
            move(-1, 0);
            dragCols--;
            dragged = true;
        }
        while (rows > dragRows) {
            if (move(0, 1)) score++;
            dragRows++;
            dragged = true;
        }
    }

    @Override
    protected void onRelease(int x, int y) {
        if (y > BY + ROWS * CELL + 3) {                                   // кнопки
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x(), h.y(), h.w(), h.h(), x, y)) {
                    h.run().run();
                    return;
                }
            }
            return;
        }
        if (clearAt >= 0) return;
        long ms = System.currentTimeMillis() - pressMs;
        if (y - pressY > 24 && ms < 220) {                                // резкий свайп вниз
            hardDrop();
        } else if (!dragged) rotate(1);
    }

    @Override
    protected boolean onKey(int key) {
        if (clearAt >= 0) return true;
        switch (key) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> move(-1, 0);
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> move(1, 0);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W, GLFW.GLFW_KEY_X -> rotate(1);
            case GLFW.GLFW_KEY_Z -> rotate(-1);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> {
                if (move(0, 1)) score++;
            }
            case GLFW.GLFW_KEY_SPACE -> hardDrop();
            default -> {
                return false;
            }
        }
        return true;
    }
}
