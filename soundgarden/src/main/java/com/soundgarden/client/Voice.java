package com.soundgarden.client;

import com.soundgarden.music.Bank;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Звучащая струна: удар, а за ним, если держат, кольцо ровного звука без конца. */
final class Voice {
    private static final long RING = 1150, LIMIT = 20000;
    final ToneSound hit;
    private ToneSound loop;
    /** Что звучит вместе с главной нотой: остальные ноты аккорда, октавер. */
    private final List<ToneSound> also = new ArrayList<>();
    /** Повторы эха: у каждого свои звуки; они гаснут позже, на столько же, на сколько позже начались. */
    private final List<List<ToneSound>> echo = new ArrayList<>();
    private int gap;
    private boolean wah, gone;
    private final int note, tone;
    private final float gain;
    private final Vec3 at;
    private final long born;
    private final boolean solo;
    private boolean held;
    private float bend, bendTo, wobble;
    private long still;
    private long frameAt;

    Voice(ToneSound hit, int note, int tone, float gain, Vec3 at, long now, boolean held, boolean solo) {
        this.hit = hit;
        this.note = note;
        this.tone = tone;
        this.gain = gain;
        this.at = at;
        this.held = held;
        this.solo = solo;
        born = frameAt = now;
    }

    Voice with(List<ToneSound> l) {
        also.addAll(l);
        return this;
    }

    Voice wah(boolean on) {
        wah = on;
        return this;
    }

    Voice echo(int ms) {
        gap = ms;
        for (int i = 1; i <= Fx.REPEATS; i++) {
            List<ToneSound> mine = new ArrayList<>();
            echo.add(mine);
            float quiet = 0.56F * (float) Math.pow(0.55, i - 1);
            int after = gap * i;
            Fx.later(born + after, () -> {
                for (int k = -1; k < also.size() && Fx.room(); k++) {
                    ToneSound t = (k < 0 ? hit : also.get(k)).again(quiet, after);
                    mine.add(t);
                    Fx.repeat(t);
                }
            });
        }
        return this;
    }

    /** Сделать это с повторами, когда до них дойдёт очередь. */
    private void echoes(java.util.function.Consumer<ToneSound> what) {
        for (int i = 0; i < echo.size(); i++) {
            List<ToneSound> mine = echo.get(i);
            Fx.later(frameNow() + (long) gap * (i + 1), () -> mine.forEach(what));
        }
    }

    private static long frameNow() { return net.minecraft.Util.getMillis(); }

    void bendTo(float semi) {
        if (Math.abs(semi - bendTo) > 0.02F) still = frameAt;
        bendTo = semi;
    }

    void frame(long now) {
        float dt = Math.min(100, now - frameAt);
        frameAt = now;
        bend += (bendTo - bend) * (1 - (float) Math.exp(-dt / 14));
        if (Math.abs(bendTo - bend) < 0.004F) bend = bendTo;
        if (held && loop == null && now - born > RING) {
            Bank.Pick p = Bank.hold(note, tone, 1);
            loop = new ToneSound(p.sound(), at, gain, p.pitch(), 0).endless(5).wah(wah).pan(hit.pan());
            Minecraft.getInstance().getSoundManager().play(loop);
            hit.yield();
        }
        // долгую ноту соло пальцы раскачивают сами, пока её никуда не тянут
        float want = solo && now - born > 420 && now - still > 200 && bendTo > -0.5F ? 0.24F : 0;
        wobble += (want - wobble) * (1 - (float) Math.exp(-dt / 260));
        float at = wobble < 0.004F ? bend : bend + wobble * (float) Math.sin((now - born) * 0.0345);
        hit.bend(at);
        for (ToneSound t : also) t.bend(at);
        if (loop != null) loop.bend(at);
        if (now - born > LIMIT) cut();                                     // даже если «отпустил» потерялось
    }

    /** Клавишу отпустили: нота не обрывается, а дозванивает. */
    void release(int ms) {
        held = false;
        hit.release(ms);
        also.forEach(t -> t.release(ms));
        echoes(t -> t.release(ms));
        if (loop != null) loop.release(ms);
    }

    void cut() {
        if (gone) return;
        gone = true;
        hit.cut();
        also.forEach(ToneSound::cut);
        echoes(ToneSound::cut);
        if (loop != null) loop.cut();
    }
}
