package com.gruppa.client;

import com.gruppa.music.Bank;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** Звучащая струна: удар, а за ним, если держат, кольцо ровного звука без конца. */
final class Voice {
    private static final long RING = 1250, LIMIT = 20000;
    final ToneSound hit;
    private ToneSound loop;
    private final int note, tone;
    private final float gain;
    private final Vec3 at;
    private final long born;
    private final boolean held;
    private float bend, bendTo;
    private long frameAt;

    Voice(ToneSound hit, int note, int tone, float gain, Vec3 at, long now, boolean held) {
        this.hit = hit;
        this.note = note;
        this.tone = tone;
        this.gain = gain;
        this.at = at;
        this.held = held;
        born = frameAt = now;
    }

    void bendTo(float semi) { bendTo = semi; }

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
        hit.bend(bend);
        if (loop != null) loop.bend(bend);
        if (now - born > LIMIT) cut();                                     // даже если «отпустил» потерялось
    }

    void cut() {
        hit.cut();
        if (loop != null) loop.cut();
    }
}
