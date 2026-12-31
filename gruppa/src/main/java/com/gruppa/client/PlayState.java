package com.gruppa.client;

import com.gruppa.music.Hit;
import net.minecraft.Util;
import org.joml.Vector3f;

/** Что сейчас делают руки одного музыканта (игрока или NPC) — для движений и для голосов его инструмента. */
final class PlayState {
    /** Точки ударов в осях модели ударника (пиксели модели): куда приходит кончик палочки. */
    private static final float[][] DRUM_AT = new float[Hit.DRUM_KINDS][];

    static {
        float[][] kit = {{Hit.SNARE, -4.6F, 11.4F, -2.0F}, {Hit.GHOST, -4.6F, 11.4F, -2.0F}, {Hit.STICK, -2.0F, 19F, -1.0F}, {Hit.HAT, -7.2F, 14.9F, -3.2F}, {Hit.OPEN, -7.2F, 15.3F, -3.2F}, {Hit.PEDAL, -7.2F, 16.5F, -3.2F},
            {Hit.TOM1, -4.0F, 18.6F, -7.6F}, {Hit.TOM2, 4.0F, 18.4F, -7.4F}, {Hit.TOM3, 7.4F, 10.9F, -2.2F}, {Hit.CRASH, -5.4F, 23.0F, -8.4F}, {Hit.RIDE, 7.0F, 20.4F, -7.6F}, {Hit.BELL, 7.6F, 21.6F, -9.2F}, {Hit.KICK, 0, 0, 0}};
        for (float[] k : kit) DRUM_AT[(int) k[0]] = new float[]{-k[1] / 0.9375F, 24 - (k[2] + 0.6F) / 0.9375F, (k[3] - 7.2F) / 0.9375F};
    }

    /** -1 — ничего в руках. */
    int inst = -1;
    boolean real;
    /** Где левая рука на грифе (единицы модели гитары) и куда едет. */
    float neck = 17, neckTo = 17;
    long strumAt = -10000, lastHit = -10000, kickAt = -10000, hatAt = -10000, smoothedAt = Util.getMillis();
    boolean strumUp, chug;
    /** Палочки: куда бьёт каждая, когда ударила, и сглаженное положение. 0 — правая, 1 — левая. */
    final Vector3f[] aim = {drum(Hit.HAT), drum(Hit.SNARE)}, tip = {drum(Hit.HAT), drum(Hit.SNARE)};
    final long[] handAt = {-10000, -10000};
    private int lastHand, lastKind = -1;
    /** Как бурно играет, 0..1 — от этого качает корпус. */
    float heat;
    int noteFret = -1, noteString = -1;

    final ToneSound[] voice = new ToneSound[8];

    static Vector3f drum(int kind) { return new Vector3f(DRUM_AT[kind]); }

    void strike(int kind, int hit, long now) {
        lastHit = now;
        heat = Math.min(1, heat + 0.12F);
        if (inst == Hit.DRUMS) {
            if (kind == Hit.KICK) {
                kickAt = now;
                return;
            }
            if (kind == Hit.PEDAL) {
                hatAt = now;
                return;
            }
            int hand = switch (kind) {
                case Hit.HAT, Hit.OPEN, Hit.RIDE, Hit.BELL, Hit.TOM2, Hit.TOM3 -> 0;
                case Hit.CRASH -> now - handAt[1] < 90 ? 0 : 1;
                default -> 1;
            };
            // дробь — двумя руками по очереди
            if ((kind == Hit.SNARE || kind == Hit.TOM1 || kind == Hit.TOM2 || kind == Hit.TOM3) && kind == lastKind && now - handAt[lastHand] < 190) hand = 1 - lastHand;
            if (now - handAt[hand] < 40 && now - handAt[1 - hand] >= 40) hand = 1 - hand;
            aim[hand].set(DRUM_AT[kind][0], DRUM_AT[kind][1], DRUM_AT[kind][2]);
            handAt[hand] = now;
            lastHand = hand;
            lastKind = kind;
            if (kind == Hit.STICK) {
                aim[0].set(drum(Hit.STICK));
                aim[1].set(drum(Hit.STICK));
                handAt[0] = handAt[1] = now;
            }
            return;
        }
        if (kind == Hit.CUT) return;
        strumAt = now;
        strumUp = kind == Hit.UP;
        chug = kind == Hit.CHUG || kind == Hit.MUTE;
        int low = inst == Hit.BASS ? 28 : 40, v = Hit.value(hit);
        noteString = kind <= Hit.CHUG ? -1 : Math.min(3, (v - low) / 5);
        noteFret = kind <= Hit.CHUG ? v - low : noteString == 3 ? v - low - 15 : (v - low) % 5;
        neckTo = fretY(Math.min(16, noteFret));
    }

    /** Высота лада на грифе в единицах модели. */
    static float fretY(int fret) { return 22.2F - fret * 0.78F; }

    /** Плавно довести всё до нужных мест. Можно звать сколько угодно раз за кадр. */
    void smooth() {
        long now = Util.getMillis();
        float dt = Math.min(200, now - smoothedAt);
        if (dt <= 0) return;
        smoothedAt = now;
        neck += (neckTo - neck) * (1 - (float) Math.exp(-dt / 55));
        heat *= (float) Math.exp(-dt / 2600);
        float k = 1 - (float) Math.exp(-dt / 26);
        for (int h = 0; h < 2; h++) {
            long since = now - handAt[h];
            // после удара палочка отскакивает и зависает над барабаном; давно не били — отдыхает над малым
            if (since > 1400) aim[h].lerp(h == 0 ? drum(Hit.HAT) : drum(Hit.SNARE), 1 - (float) Math.exp(-dt / 300));
            float up = since < 30 ? 0 : 5.5F * (1 - (float) Math.exp(-(since - 30) / 80F));
            tip[h].lerp(new Vector3f(aim[h].x, aim[h].y - up, aim[h].z + up * 0.25F), k);
        }
    }

    void silence() {
        for (int i = 0; i < voice.length; i++) cut(i);
    }

    void cut(int v) {
        if (voice[v] != null) voice[v].cut();
        voice[v] = null;
    }
}
