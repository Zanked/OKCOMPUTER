package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;

/**
 * Общая основа игр телефона: шаг 60 раз в секунду (одинаково при любом FPS), экраны «Начать», «Пауза» и «Конец
 * игры» с рекордом, звуки нотных блоков, автопауза, если телефон убрали. Рекорды — в настройках телефона.
 */
abstract class PhoneGame implements PhoneApp {
    protected static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    protected static final float STEP = 1 / 60F;

    protected enum State { READY, PLAY, PAUSE, OVER }

    protected record Hit(int x, int y, int w, int h, Runnable run) {}

    protected final List<Hit> hits = new ArrayList<>();
    protected final String color, id;
    protected State state = State.READY;
    protected int score;
    protected float time;                           // игровое время (идёт только в игре)
    protected float stateAt;                        // когда сменилось состояние (по реальному времени)
    private boolean record;
    private long lastNs;
    private float acc;
    private final long t0 = System.nanoTime();

    PhoneGame(String color, String id) {
        this.color = color;
        this.id = id;
    }

    // ------------------------------------------------------------------ для игр
    /** Начать заново (поле, счёт). */
    protected abstract void reset();

    /** Шаг логики (STEP секунд). */
    protected abstract void step();

    /** Нарисовать игру (поле и счёт). */
    protected abstract void draw(GuiGraphics g, int mx, int my);

    /** Значок для карточек. */
    protected abstract Sprite icon();

    /** Цвет карточек и кнопок игры. */
    protected abstract int accent();

    protected void onPress(int x, int y) {}

    protected void onDrag(int x, int y) {}

    protected void onRelease(int x, int y) {}

    protected boolean onKey(int key) {
        return false;
    }

    protected float real() {
        return (System.nanoTime() - t0) / 1e9F;
    }

    protected int best() {
        Integer b = PhonePrefs.get(color).best.get(id);
        return b == null ? 0 : b;
    }

    protected void start() {
        reset();
        score = 0;
        time = 0;
        acc = 0;
        record = false;
        setState(State.PLAY);
    }

    protected void gameOver() {
        if (state != State.PLAY) return;
        if (score > best()) {
            PhonePrefs.get(color).best.put(id, score);
            PhonePrefs.save();
            record = true;
        }
        setState(State.OVER);
    }

    private void setState(State s) {
        state = s;
        stateAt = real();
    }

    /** Звук нотного блока (Holder из SoundEvents.NOTE_BLOCK_*). */
    protected static void note(Holder<SoundEvent> e, float pitch, float vol) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(e.value(), pitch, vol));
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        long now = System.nanoTime();
        float dt = lastNs == 0 ? 0 : (now - lastNs) / 1e9F;
        lastNs = now;
        if (state == State.PLAY) {
            if (dt > 0.3F) setState(State.PAUSE);                       // телефон убирали — пауза
            else {
                acc += Math.min(dt, 0.1F);
                int n = 0;
                while (acc >= STEP && n++ < 8) {
                    acc -= STEP;
                    time += STEP;
                    step();
                    if (state != State.PLAY) break;
                }
            }
        }
        draw(g, state == State.PLAY ? mx : -999, my);
        switch (state) {
            case READY -> readyCard(g, mx, my);
            case PAUSE -> pauseCard(g, mx, my);
            case OVER -> overCard(g, mx, my);
            default -> {}
        }
    }

    private float cardIn() {
        return Anim.easeOutBack(Math.min(1, (real() - stateAt) / 0.3F));
    }

    private void dim(GuiGraphics g) {
        float a = Math.min(1, (real() - stateAt) / 0.2F);
        fill(g, 0, 0, W, H, (int) (0x66 * a) << 24 | 0x2A1F3D);
    }

    /** Карточка по центру с масштабом «выпрыгивания». */
    private void card(GuiGraphics g, int cw, int ch, Runnable body) {
        float s = cardIn();
        int x = (W - cw) / 2, y = (H - ch) / 2 + 4;
        g.pose().pushPose();
        g.pose().translate(W / 2F, y + ch / 2F, 0);
        g.pose().scale(s, s, 1);
        g.pose().translate(-W / 2F, -(y + ch / 2F), 0);
        try {
            rect(g, x, y + 2, cw, ch, 9, 0x332A1F3D);
            rect(g, x, y, cw, ch, 9, 0xFFFFFBF5);
            body.run();
        } finally {
            g.pose().popPose();
        }
    }

    private void bigButton(GuiGraphics g, String label, int y, int mx, int my, Runnable r) {
        int bw = Math.min(84, width(label, true) + 24), x = (W - bw) / 2;
        boolean over = in(x, y, bw, 15, mx, my) && cardIn() > 0.95F;
        int c = accent();
        rect(g, x, y + 1, bw, 15, 7, mix(c, 0xFF000000, 0.25F));
        rect(g, x, y, bw, 15, 7, over ? mix(c, 0xFFFFFFFF, 0.18F) : c);
        textCentered(g, label, W / 2, y + 4, 0xFFFFFFFF, true, bw - 8);
        hits.add(new Hit(x - 2, y - 2, bw + 4, 19, r));
    }

    private static int mix(int a, int b, float t) {
        return com.retrotech.client.os.Theme.mix(a, b, t);
    }

    private void readyCard(GuiGraphics g, int mx, int my) {
        dim(g);
        int cw = 96, ch = 92, y = (H - ch) / 2 + 4;
        card(g, cw, ch, () -> {
            com.retrotech.client.os.Glass.plainIcon(g, icon(), W / 2 - 14, y + 7, 1);
            textCentered(g, title(), W / 2, y + 39, 0xFF5A4E70, true, cw - 10);
            textCentered(g, tr("os.retrotech.phone.game.best", best()), W / 2, y + 50, 0xFF9A8FAF, false, cw - 10);
            bigButton(g, tr("os.retrotech.phone.game.play"), y + 66, mx, my, () -> {
                PhoneOs.click(1.4F);
                start();
            });
        });
    }

    private void pauseCard(GuiGraphics g, int mx, int my) {
        dim(g);
        int cw = 96, ch = 64, y = (H - ch) / 2 + 4;
        card(g, cw, ch, () -> {
            textCentered(g, tr("os.retrotech.phone.game.pause"), W / 2, y + 9, 0xFF5A4E70, true, cw - 10);
            textCentered(g, tr("os.retrotech.phone.game.score", score), W / 2, y + 21, 0xFF9A8FAF, false, cw - 10);
            bigButton(g, tr("os.retrotech.phone.game.resume"), y + 39, mx, my, () -> {
                PhoneOs.click(1.3F);
                lastNs = 0;
                setState(State.PLAY);
            });
        });
    }

    private void overCard(GuiGraphics g, int mx, int my) {
        dim(g);
        int extra = hasMedal() ? 18 : 0;
        int cw = 100, ch = 82 + extra, y = (H - ch) / 2 + 4;
        card(g, cw, ch, () -> {
            textCentered(g, tr("os.retrotech.phone.game.over"), W / 2, y + 8, 0xFF5A4E70, true, cw - 10);
            String sc = String.valueOf(score);
            int sw = width(sc, true) * 2;
            textBig(g, sc, W / 2 - sw / 2, y + 22, accent(), 2, true, cw - 10);
            if (record) {
                float p = 0.5F + 0.5F * (float) Math.sin(real() * 6);
                String r = tr("os.retrotech.phone.game.record");
                int rw = Math.min(cw - 6, width(r, true) + 10);
                pill(g, W / 2 - rw / 2, y + 41, rw, 11, mix(0xFFFFD36B, 0xFFFFE9A8, p));
                textCentered(g, r, W / 2, y + 43, 0xFF8A5A00, true, rw - 6);
            } else textCentered(g, tr("os.retrotech.phone.game.best", best()), W / 2, y + 43, 0xFF9A8FAF, false, cw - 10);
            if (extra > 0) medal(g, y + 56);
            bigButton(g, tr("os.retrotech.phone.game.again"), y + 59 + extra, mx, my, () -> {
                PhoneOs.click(1.4F);
                start();
            });
        });
    }

    /** Подпись под счётом в карточке «Конец игры» (у Пташки — медаль). */
    protected void medal(GuiGraphics g, int y) {}

    protected boolean hasMedal() {
        return false;
    }

    protected String title() {
        return PhoneHome.name("a:" + id);
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public void press(int x, int y) {
        if (state == State.PLAY) onPress(x, y);
    }

    @Override
    public void drag(int x, int y) {
        if (state == State.PLAY) onDrag(x, y);
    }

    @Override
    public void release(int x, int y) {
        if (state == State.PLAY) {
            onRelease(x, y);
            return;
        }
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (in(h.x, h.y, h.w, h.h, x, y)) {
                h.run.run();
                return;
            }
        }
    }

    @Override
    public boolean key(int key) {
        if (state == State.PLAY) return onKey(key);
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE || key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            if (state == State.PAUSE) {
                lastNs = 0;
                setState(State.PLAY);
            } else start();
            return true;
        }
        return false;
    }

    /** Esc в игре — пауза; на паузе и в меню — выход. */
    @Override
    public boolean back() {
        if (state == State.PLAY) {
            setState(State.PAUSE);
            return true;
        }
        return false;
    }

    @Override
    public void scroll(double delta) {}
}
