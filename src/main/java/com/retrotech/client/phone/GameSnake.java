package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import java.util.Random;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

/**
 * «Змейка»: мятная змейка на клетчатом пастельном поле ест клубнику (иногда — золотую, за три очка) и становится
 * быстрее. Свайп или стрелки/WASD; повороты запоминаются (до двух вперёд), развернуться в себя нельзя.
 */
final class GameSnake extends PhoneGame {
    private static final int COLS = 18, ROWS = 19, CELL = 6, BX = (W - COLS * CELL) / 2, BY = 28;
    private static final int[] DX = {1, 0, -1, 0}, DY = {0, 1, 0, -1};

    private final Random rnd = new Random();
    private final int[] sx = new int[COLS * ROWS], sy = new int[COLS * ROWS];
    private int len, dir, foodX, foodY, gold = -1, goldX, goldY;
    private final int[] queue = new int[2];
    private int queued;
    private float tick, interval, eatAt = -10;
    private int pressX, pressY;
    private boolean swiped;

    GameSnake(String color) {
        super(color, "snake");
        reset();
    }

    @Override
    protected Sprite icon() {
        return OsAtlas.APP_SNAKE;
    }

    @Override
    protected int accent() {
        return 0xFF7FD3A6;
    }

    @Override
    public boolean lightStatus() {
        return true;
    }

    @Override
    protected void reset() {
        len = 4;
        dir = 0;
        for (int i = 0; i < len; i++) {
            sx[i] = 6 - i;
            sy[i] = ROWS / 2;
        }
        queued = 0;
        tick = 0;
        interval = 0.16F;
        gold = -1;
        placeFood();
    }

    private boolean onSnake(int x, int y) {
        for (int i = 0; i < len; i++) if (sx[i] == x && sy[i] == y) return true;
        return false;
    }

    private void placeFood() {
        int free = COLS * ROWS - len;
        if (free <= 1) {
            gameOver();
            return;
        }
        do {
            foodX = rnd.nextInt(COLS);
            foodY = rnd.nextInt(ROWS);
        } while (onSnake(foodX, foodY) || foodX == goldX && foodY == goldY && gold >= 0);
    }

    private void turn(int d) {
        int last = queued > 0 ? queue[queued - 1] : dir;
        if (d == last || (d + 2) % 4 == last || queued >= 2) return;     // в себя и тот же — нельзя
        queue[queued++] = d;
    }

    @Override
    protected void step() {
        if (gold >= 0 && time > gold) gold = -1;                          // золотая клубника пропала
        tick += STEP;
        if (tick < interval) return;
        tick -= interval;
        if (queued > 0) {
            dir = queue[0];
            queue[0] = queue[1];
            queued--;
        }
        int nx = sx[0] + DX[dir], ny = sy[0] + DY[dir];
        boolean grow = nx == foodX && ny == foodY, goldEat = gold >= 0 && nx == goldX && ny == goldY;
        // стена или хвост (кончик хвоста уйдёт, если не растём)
        if (nx < 0 || ny < 0 || nx >= COLS || ny >= ROWS) {
            crash();
            return;
        }
        for (int i = 0; i < len - (grow || goldEat ? 0 : 1); i++)
            if (sx[i] == nx && sy[i] == ny) {
                crash();
                return;
            }
        if (grow || goldEat) len = Math.min(sx.length, len + 1);
        for (int i = len - 1; i > 0; i--) {
            sx[i] = sx[i - 1];
            sy[i] = sy[i - 1];
        }
        sx[0] = nx;
        sy[0] = ny;
        if (grow) {
            score++;
            eatAt = time;
            interval = Math.max(0.07F, interval - 0.004F);
            note(SoundEvents.NOTE_BLOCK_PLING, 1.2F + Math.min(0.8F, score * 0.02F), 0.55F);
            placeFood();
            if (gold < 0 && rnd.nextInt(6) == 0) {                        // иногда появляется золотая
                do {
                    goldX = rnd.nextInt(COLS);
                    goldY = rnd.nextInt(ROWS);
                } while (onSnake(goldX, goldY) || goldX == foodX && goldY == foodY);
                gold = (int) time + 6;
            }
        }
        if (goldEat) {
            score += 3;
            eatAt = time;
            gold = -1;
            note(SoundEvents.NOTE_BLOCK_CHIME, 1.8F, 0.65F);
        }
    }

    private void crash() {
        note(SoundEvents.NOTE_BLOCK_BASEDRUM, 0.8F, 0.8F);
        note(SoundEvents.NOTE_BLOCK_BASS, 0.6F, 0.6F);
        gameOver();
    }

    // ------------------------------------------------------------------ рисование
    @Override
    protected void draw(GuiGraphics g, int mx, int my) {
        for (int y = 0; y < H; y += 4) fill(g, 0, y, W, 4, Theme.mix(0xFFEFFBF3, 0xFFFFF4EC, y / (float) H));
        // счёт и рекорд
        rect(g, 5, TOP + 2, 54, 11, 5, 0xFFFFFFFF);
        strawberry(g, 8, TOP + 3, false);
        text(g, String.valueOf(score), 18, TOP + 4, 0xFF5A4E70, true, 38);
        rect(g, W - 59, TOP + 2, 54, 11, 5, 0xFFFFFFFF);
        glyph(g, OsAtlas.G_STAR_S, W - 56, TOP + 4, 0xFFFFC94D);
        text(g, String.valueOf(Math.max(best(), score)), W - 48, TOP + 4, 0xFF5A4E70, true, 40);
        // поле в клетку
        int bw = COLS * CELL, bh = ROWS * CELL;
        rect(g, BX - 3, BY - 3 + 1, bw + 6, bh + 6, 5, 0x1A5A4E70);
        rect(g, BX - 3, BY - 3, bw + 6, bh + 6, 5, 0xFFFFFFFF);
        for (int y = 0; y < ROWS; y++)
            for (int x = 0; x < COLS; x++) fill(g, BX + x * CELL, BY + y * CELL, CELL, CELL, (x + y) % 2 == 0 ? 0xFFE6F7EC : 0xFFDDF2E4);
        // еда
        float pulse = (float) Math.sin(real() * 6);
        strawberry(g, BX + foodX * CELL, BY + foodY * CELL - (pulse > 0.6F ? 1 : 0), false);
        if (gold >= 0 && (gold - time > 2 || ((int) (time * 8)) % 2 == 0)) strawberry(g, BX + goldX * CELL, BY + goldY * CELL, true);
        // змейка: от хвоста к голове, хвост светлее
        float since = time - eatAt;
        for (int i = len - 1; i >= 0; i--) {
            int x = BX + sx[i] * CELL, y = BY + sy[i] * CELL;
            float k = len <= 1 ? 0 : i / (float) (len - 1);
            int c = Theme.mix(0xFF5CC48F, 0xFF97DDB7, k);
            if (since < 0.3F && i == (int) (since * 20)) c = Theme.mix(c, 0xFFFFFFFF, 0.5F);   // волна после еды
            int inset = i == 0 ? 0 : 1;
            fill(g, x + inset, y + inset, CELL - inset * 2, CELL - inset * 2, c);
            // перемычка к следующему сегменту — сплошное тело
            if (i > 0) {
                int px = BX + sx[i - 1] * CELL, py = BY + sy[i - 1] * CELL;
                if (px == x) fill(g, x + 1, Math.min(y, py) + CELL - 1, CELL - 2, 2, c);
                else fill(g, Math.min(x, px) + CELL - 1, y + 1, 2, CELL - 2, c);
            }
        }
        head(g, BX + sx[0] * CELL, BY + sy[0] * CELL);
        // подсказка про свайпы до первой еды
        if (state == State.PLAY && score == 0 && time < 3)
            textCentered(g, tr("os.retrotech.phone.game.swipe"), W / 2, BY + bh + 6, 0xFF9A8FAF, false, W - 10);
    }

    private void head(GuiGraphics g, int x, int y) {
        fill(g, x, y, CELL, CELL, 0xFF47B07D);
        fill(g, x, y, CELL, 1, 0xFF7FD3A6);
        // глаза смотрят по направлению
        int ex1, ey1, ex2, ey2;
        switch (dir) {
            case 0 -> { ex1 = 3; ey1 = 1; ex2 = 3; ey2 = 4; }
            case 2 -> { ex1 = 1; ey1 = 1; ex2 = 1; ey2 = 4; }
            case 1 -> { ex1 = 1; ey1 = 3; ex2 = 4; ey2 = 3; }
            default -> { ex1 = 1; ey1 = 1; ex2 = 4; ey2 = 1; }
        }
        fill(g, x + ex1, y + ey1, 2, 1, 0xFFFFFFFF);
        fill(g, x + ex2, y + ey2, 2, 1, 0xFFFFFFFF);
        fill(g, x + ex1 + (dir == 2 ? 0 : 1), y + ey1, 1, 1, 0xFF3E3550);
        fill(g, x + ex2 + (dir == 2 ? 0 : 1), y + ey2, 1, 1, 0xFF3E3550);
    }

    /** Клубничка 6x6 (или золотая). */
    private static void strawberry(GuiGraphics g, int x, int y, boolean gold) {
        int body = gold ? 0xFFFFD36B : 0xFFFF8FA3, dark = gold ? 0xFFE0A93A : 0xFFF06A85, leaf = 0xFF7FD3A6;
        fill(g, x + 1, y + 1, 4, 4, body);
        fill(g, x + 2, y + 5, 2, 1, body);
        fill(g, x, y + 2, 1, 2, body);
        fill(g, x + 5, y + 2, 1, 2, body);
        fill(g, x + 2, y + 2, 1, 1, 0xFFFFF4C2);
        fill(g, x + 4, y + 3, 1, 1, dark);
        fill(g, x + 1, y, 4, 1, leaf);
        fill(g, x + 2, y + 1, 2, 1, leaf);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected void onPress(int x, int y) {
        pressX = x;
        pressY = y;
        swiped = false;
    }

    @Override
    protected void onDrag(int x, int y) {
        int dx = x - pressX, dy = y - pressY;
        if (Math.abs(dx) < 6 && Math.abs(dy) < 6) return;
        turn(Math.abs(dx) > Math.abs(dy) ? (dx > 0 ? 0 : 2) : (dy > 0 ? 1 : 3));
        pressX = x;                                                       // можно вести дальше — следующий поворот
        pressY = y;
        swiped = true;
    }

    @Override
    protected void onRelease(int x, int y) {
        if (swiped) return;
        // тап: поворот к стороне от головы
        int hx = BX + sx[0] * CELL + CELL / 2, hy = BY + sy[0] * CELL + CELL / 2;
        int dx = x - hx, dy = y - hy;
        if (dir == 0 || dir == 2) turn(dy > 0 ? 1 : 3);
        else turn(dx > 0 ? 0 : 2);
    }

    @Override
    protected boolean onKey(int key) {
        switch (key) {
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_D -> turn(0);
            case GLFW.GLFW_KEY_DOWN, GLFW.GLFW_KEY_S -> turn(1);
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_A -> turn(2);
            case GLFW.GLFW_KEY_UP, GLFW.GLFW_KEY_W -> turn(3);
            default -> {
                return false;
            }
        }
        return true;
    }
}
