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
 * «Пташка»: жёлтый цыплёнок летит между мятными трубами. Тап или пробел — взмах. Небо с облаками и холмы едут
 * с разной скоростью (параллакс), земля бежит под ногами, за каждую трубу — очко, в конце медаль.
 */
final class GameBird extends PhoneGame {
    private static final int GROUND = H - 16, PIPE_W = 16, GAP = 44, SPACING = 62;
    private static final float GRAVITY = 420, FLAP = -132, SPEED = 46;
    /** Пиксельный цыплёнок 12x9, три кадра крыла. Y — жёлтый, O — оранжевый, W — белый, K — глаз, P — щёчка. */
    private static final String[][] BIRD = {
            {"...YYYYY....", "..YYYYYWW...", ".YYYYYWKW...", "WWWYYYYWWOO.", "WWWWYYPYOOOO", ".WWYYYYYOO..", "..YYYYYYY...", "...YYYYY....", "............"},
            {"...YYYYY....", "..YYYYYWW...", ".YYYYYWKW...", "YYYYYYYWWOO.", "WWWWYYPYOOOO", "WWWWYYYYOO..", ".WWYYYYYY...", "...YYYYY....", "............"},
            {"...YYYYY....", "..YYYYYWW...", ".YYYYYWKW...", "YYYYYYYWWOO.", "YYYYYYPYOOOO", "WWWWYYYYOO..", "WWWWYYYYY...", ".WW.YYYY....", "............"}};

    private final Random rnd = new Random();
    private float by, vy, scroll, flapAt = -10;
    private final float[] pipeX = new float[3], pipeY = new float[3];
    private final boolean[] passed = new boolean[3];
    private float deadAt = -1;
    private float idle;

    GameBird(String color) {
        super(color, "bird");
        reset();
    }

    @Override
    protected Sprite icon() {
        return OsAtlas.APP_BIRD;
    }

    @Override
    protected int accent() {
        return 0xFF6CC7E8;
    }

    @Override
    public boolean lightStatus() {
        return true;
    }

    @Override
    protected void reset() {
        by = H / 2F - 10;
        vy = 0;
        deadAt = -1;
        for (int i = 0; i < 3; i++) {
            pipeX[i] = W + 30 + i * SPACING;
            pipeY[i] = newGap();
            passed[i] = false;
        }
    }

    private float newGap() {
        return TOP + 30 + rnd.nextInt(GROUND - TOP - 60 - GAP + 1) + GAP / 2F;
    }

    private void flap() {
        if (deadAt >= 0) return;
        vy = FLAP;
        flapAt = time;
        note(SoundEvents.NOTE_BLOCK_FLUTE, 1.7F + rnd.nextFloat() * 0.15F, 0.35F);
    }

    @Override
    protected void step() {
        if (deadAt >= 0) {                                               // падает после удара
            vy += GRAVITY * STEP;
            by = Math.min(GROUND - 7, by + vy * STEP);
            if (time - deadAt > 0.7F) gameOver();
            return;
        }
        vy = Math.min(220, vy + GRAVITY * STEP);
        by += vy * STEP;
        scroll += SPEED * STEP;
        float bx = 34;
        for (int i = 0; i < 3; i++) {
            pipeX[i] -= SPEED * STEP;
            if (pipeX[i] < -PIPE_W) {
                float far = Math.max(pipeX[0], Math.max(pipeX[1], pipeX[2]));
                pipeX[i] = far + SPACING;
                pipeY[i] = newGap();
                passed[i] = false;
            }
            if (!passed[i] && pipeX[i] + PIPE_W < bx) {
                passed[i] = true;
                score++;
                note(SoundEvents.NOTE_BLOCK_CHIME, 1.5F, 0.55F);
            }
            // столкновение: рамка птички 10x7 против трубы
            if (bx + 10 > pipeX[i] + 1 && bx + 1 < pipeX[i] + PIPE_W - 1) {
                float top = pipeY[i] - GAP / 2F, bot = pipeY[i] + GAP / 2F;
                if (by + 1 < top || by + 7 > bot) die();
            }
        }
        if (by + 8 >= GROUND) {
            by = GROUND - 8;
            die();
        }
        if (by < TOP - 4) {
            by = TOP - 4;
            vy = 0;
        }
    }

    private void die() {
        if (deadAt >= 0) return;
        deadAt = time;
        vy = Math.min(vy, -40);
        note(SoundEvents.NOTE_BLOCK_BASEDRUM, 0.9F, 0.8F);
        note(SoundEvents.NOTE_BLOCK_BASS, 0.7F, 0.6F);
    }

    @Override
    protected boolean hasMedal() {
        return score >= 10;
    }

    @Override
    protected void medal(GuiGraphics g, int y) {
        int[] tier = score >= 40 ? new int[] {0xFFFFD36B, 0xFFE0A93A} : score >= 20 ? new int[] {0xFFE4E8EF, 0xFFAEB6C4}
                : score >= 10 ? new int[] {0xFFF0B98A, 0xFFC98A55} : null;
        if (tier == null) return;
        disc(g, W / 2 - 6, y, 12, tier[1]);
        disc(g, W / 2 - 5, y + 1, 10, tier[0]);
        glyphCentered(g, OsAtlas.G_STAR_S, W / 2, y + 6, tier[1]);
    }

    // ------------------------------------------------------------------ рисование
    @Override
    protected void draw(GuiGraphics g, int mx, int my) {
        float sc = state == State.PLAY ? scroll : (idle += 0.4F);
        // небо
        for (int y = 0; y < GROUND; y += 3) fill(g, 0, y, W, 3, Theme.mix(0xFFBDE8FF, 0xFFFFF1E6, y / (float) GROUND));
        // облака (медленно)
        for (int i = 0; i < 4; i++) {
            int cx = (int) Math.floorMod((int) (i * 47 - sc * 0.2F), W + 40) - 20, cy = 26 + (i * 23) % 40;
            cloud(g, cx, cy);
        }
        // холмы (средне)
        for (int x = 0; x < W; x++) {
            float wx = x + sc * 0.45F;
            int h = (int) (12 + 7 * Math.sin(wx * 0.05) + 4 * Math.sin(wx * 0.13));
            fill(g, x, GROUND - h, 1, h, 0xFFC7EEDB);
            fill(g, x, GROUND - h, 1, 1, 0xFFDDF6E9);
        }
        // трубы
        for (int i = 0; i < 3; i++) pipe(g, Math.round(pipeX[i]), pipeY[i]);
        // земля (быстро)
        fill(g, 0, GROUND, W, H - GROUND, 0xFFF3D9B1);
        fill(g, 0, GROUND, W, 3, 0xFFA8E0B8);
        fill(g, 0, GROUND + 3, W, 1, 0xFF8BCFA0);
        int off = (int) (sc % 8);
        for (int x = -off; x < W; x += 8) fill(g, x, GROUND + 7, 4, 2, 0xFFE8C698);
        // птичка: кадр крыла и наклон смещением
        float since = time - flapAt;                       // после рестарта time сбрасывается, а flapAt мог остаться большим
        int frame = deadAt >= 0 ? 1 : state != State.PLAY ? Math.floorMod((int) (real() * 8), 3) : since >= 0 && since < 0.18F ? Math.floorMod((int) (since * 16), 3) : 1;
        float bob = state == State.READY ? (float) Math.sin(real() * 4) * 3 : 0;
        bird(g, 34, Math.round(by + bob), frame, deadAt >= 0);
        // счёт сверху
        if (state == State.PLAY || state == State.PAUSE) {
            String s = String.valueOf(score);
            int sw = width(s, true) * 2;
            textBig(g, s, W / 2 - sw / 2 + 1, TOP + 7, 0x405A4E70, 2, true, W);
            textBig(g, s, W / 2 - sw / 2, TOP + 6, 0xFFFFFFFF, 2, true, W);
        }
    }

    private static void cloud(GuiGraphics g, int x, int y) {
        rect(g, x, y + 3, 22, 7, 3, 0xFFFFFFFF);
        disc(g, x + 4, y, 9, 0xFFFFFFFF);
        disc(g, x + 10, y - 3, 11, 0xFFFFFFFF);
    }

    private static void pipe(GuiGraphics g, int x, float gapY) {
        int top = Math.round(gapY - GAP / 2F), bot = Math.round(gapY + GAP / 2F);
        int body = 0xFFA8E6C4, light = 0xFFD2F5E2, dark = 0xFF7FCFA6, edge = 0xFF5FB58A;
        // верхняя
        fill(g, x + 1, 0, PIPE_W - 2, top - 6, body);
        fill(g, x + 3, 0, 2, top - 6, light);
        fill(g, x + PIPE_W - 4, 0, 2, top - 6, dark);
        rect(g, x - 1, top - 7, PIPE_W + 2, 7, 2, edge);
        rect(g, x, top - 7, PIPE_W, 6, 2, body);
        fill(g, x + 2, top - 6, 2, 4, light);
        // нижняя
        fill(g, x + 1, bot + 6, PIPE_W - 2, GROUND - bot - 6, body);
        fill(g, x + 3, bot + 6, 2, GROUND - bot - 6, light);
        fill(g, x + PIPE_W - 4, bot + 6, 2, GROUND - bot - 6, dark);
        rect(g, x - 1, bot, PIPE_W + 2, 7, 2, edge);
        rect(g, x, bot + 1, PIPE_W, 6, 2, body);
        fill(g, x + 2, bot + 2, 2, 4, light);
    }

    private static void bird(GuiGraphics g, int x, int y, int frame, boolean dead) {
        String[] art = BIRD[Math.floorMod(frame, BIRD.length)];
        for (int j = 0; j < art.length; j++) {
            String row = art[j];
            int run = -1, rc = 0;
            for (int i = 0; i <= row.length(); i++) {
                int c = 0;
                if (i < row.length()) c = switch (row.charAt(i)) {
                    case 'Y' -> 0xFFFFE07A;
                    case 'O' -> 0xFFFFA05A;
                    case 'W' -> 0xFFFFFBF0;
                    case 'K' -> dead ? 0xFFFFFBF0 : 0xFF5A4E70;
                    case 'P' -> 0xFFFFB3C1;
                    default -> 0;
                };
                if (c != rc) {
                    if (rc != 0) fill(g, x + run, y + j, i - run, 1, rc);
                    run = i;
                    rc = c;
                }
            }
        }
        if (dead) {                                                      // глаза-крестики
            fill(g, x + 6, y + 1, 1, 1, 0xFF5A4E70);
            fill(g, x + 8, y + 1, 1, 1, 0xFF5A4E70);
            fill(g, x + 7, y + 2, 1, 1, 0xFF5A4E70);
            fill(g, x + 6, y + 3, 1, 1, 0xFF5A4E70);
            fill(g, x + 8, y + 3, 1, 1, 0xFF5A4E70);
        }
        // контур снизу — тень
        fill(g, x + 3, y + 8, 6, 1, 0x335A4E70);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    protected void onPress(int x, int y) {
        flap();
    }

    @Override
    protected boolean onKey(int key) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_W) {
            flap();
            return true;
        }
        return false;
    }
}
