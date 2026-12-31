package com.gruppa.client;

import com.gruppa.music.Bank;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Звучащая струна: удар, а за ним, если держат, кольцо ровного звука без конца. */
final class Voice {
    private static final long RING = 1150, LIMIT = 20000;
    final ToneSound hit;
    private ToneSound loop;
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
            loop = new ToneSound(p.sound(), at, gain, p.pitch(), 0).endless(5);
            Minecraft.getInstance().getSoundManager().play(loop);
            hit.yield();
        }
        // долгую ноту соло пальцы раскачивают сами, пока её никуда не тянут
        float want = solo && now - born > 420 && now - still > 200 && bendTo > -0.5F ? 0.24F : 0;
        wobble += (want - wobble) * (1 - (float) Math.exp(-dt / 260));
        float at = wobble < 0.004F ? bend : bend + wobble * (float) Math.sin((now - born) * 0.0345);
        hit.bend(at);
        if (loop != null) loop.bend(at);
        if (now - born > LIMIT) cut();                                     // даже если «отпустил» потерялось
    }

    /** Клавишу отпустили: нота не обрывается, а дозванивает. */
    void release(int ms) {
        held = false;
        hit.release(ms);
        if (loop != null) loop.release(ms);
    }

    void cut() {
        hit.cut();
        if (loop != null) loop.cut();
    }
}
