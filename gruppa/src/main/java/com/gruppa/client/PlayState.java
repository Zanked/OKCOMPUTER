package com.gruppa.client;

import com.gruppa.music.Hit;
import net.minecraft.Util;
import org.joml.Vector3f;

/** Что сейчас делают руки одного музыканта (игрока или NPC) — для движений и для голосов его инструмента. */
final class PlayState {
    /** Точки ударов в осях модели ударника (пиксели модели): куда приходит кончик палочки. Вторая таблица — большая установка. */
    private static final float[][][] DRUM_AT = new float[2][Hit.DRUM_KINDS][], POINT = new float[2][Hit.DRUM_KINDS][];

    static {
        float[][] small = {{Hit.SNARE, -4.6F, 11.4F, -2.0F}, {Hit.GHOST, -4.6F, 11.4F, -2.0F}, {Hit.STICK, -2.0F, 19F, -1.0F}, {Hit.HAT, -7.2F, 14.9F, -3.2F}, {Hit.OPEN, -7.2F, 15.3F, -3.2F}, {Hit.HALF, -7.2F, 15.2F, -3.2F}, {Hit.PEDAL, -7.2F, 16.5F, -3.2F},
            {Hit.TOM1, -4.0F, 18.6F, -7.6F}, {Hit.TOM2, 4.0F, 18.4F, -7.4F}, {Hit.TOM3, 7.4F, 10.9F, -2.2F}, {Hit.CRASH, -5.4F, 23.0F, -8.4F}, {Hit.RIDE, 7.0F, 20.4F, -7.6F}, {Hit.BELL, 7.6F, 21.6F, -9.2F}},
            big = {{Hit.HAT, -8.8F, 14.9F, -1.8F}, {Hit.OPEN, -8.8F, 15.3F, -1.8F}, {Hit.HALF, -8.8F, 15.2F, -1.8F}, {Hit.PEDAL, -8.8F, 16.5F, -1.8F}, {Hit.TOM1, -6.2F, 18.4F, -7.6F}, {Hit.TOM2, 0, 18.4F, -7.6F}, {Hit.TOM4, 6.2F, 18.8F, -7.4F}, {Hit.TOM3, 8.6F, 10.8F, -1.2F},
                {Hit.CRASH, -7.4F, 24.4F, -9.4F}, {Hit.CRASH2, 5.6F, 25.0F, -10.0F}, {Hit.SPLASH, -0.4F, 24.9F, -12.4F}, {Hit.RIDE, 9.6F, 20.6F, -6.0F}, {Hit.BELL, 11.0F, 22.2F, -7.6F}, {Hit.CHINA, 12.6F, 23.6F, -6.6F}};
        for (float[] k : small) for (int t = 0; t < 2; t++) put(t, k);
        for (float[] k : big) put(1, k);
        for (int t = 0; t < 2; t++) for (int k = 0; k < Hit.DRUM_KINDS; k++) if (DRUM_AT[t][k] == null) DRUM_AT[t][k] = DRUM_AT[t][com.gruppa.entity.DrumKit.fit(k)] == null ? new float[]{0, 24, 0} : DRUM_AT[t][com.gruppa.entity.DrumKit.fit(k)];
    }

    /** Точка удара в осях установки (пиксели модели) или null. */
    static float[] point(boolean big, int kind) { return POINT[big ? 1 : 0][kind]; }

    private static void put(int t, float[] k) {
        POINT[t][(int) k[0]] = new float[]{k[1], k[2], k[3]}; 
        DRUM_AT[t][(int) k[0]] = new float[]{-k[1] / 0.9375F, 24 - (k[2] + 0.6F) / 0.9375F, (k[3] - 7.2F) / 0.9375F};
    }

    /** -1 — ничего в руках. */
    int inst = -1;
    boolean real, big;
    /** Где левая рука на грифе (единицы модели гитары) и куда едет. */
    float neck = 17, neckTo = 17;
    long strumAt = -10000, lastHit = -10000, kickAt = -10000, kick2At = -10000, hatAt = -10000, smoothedAt = Util.getMillis();
    boolean strumUp, chug;
    /** Палочки: куда бьёт каждая, когда ударила, и сглаженное положение. 0 — правая, 1 — левая. */
    final Vector3f[] aim = {drum(Hit.HAT), drum(Hit.SNARE)}, tip = {drum(Hit.HAT), drum(Hit.SNARE)};
    final long[] handAt = {-10000, -10000};
    private int lastHand, lastKind = -1;
    /** Как бурно играет, 0..1 — от этого качает корпус. */
    float heat;
    int noteFret = -1, noteString = -1;
    /** Подтяжка сейчас, полутона: пальцы её показывают. */
    float bend;
    /** Какая по счёту запись каждого барабана прозвучит следующей. */
    final int[] take = new int[Hit.DRUM_KINDS];

    /** То же для струн: чтобы быстрые ноты не строчили одной записью. */
    int pickTake;

    /** Поёт ли сейчас, 0..1, сглажено, и поднят ли микрофон; крик открывает рот шире. */
    float mouth, mic;
    private float want;
    private long wantTill = -10000;
    boolean shout;
    /** Когда человек последний раз ударил сам: рядом с ним руки не водит музыка с компьютера. */
    long ownAt = -100000;

    /** Клавиши: какой у них сейчас звук, где над клавиатурой руки (0 — правая, 1 — левая; пиксели модели, вправо — минус) и что нажато. */
    int keys;
    final float[] keyX = {-3, 4}, keyTo = {-3, 4};
    final java.util.Map<Integer, Long> pressed = new java.util.HashMap<>();

    /** Педали под ногами; на них смотрят дважды в секунду. */
    private int fx;
    private long fxAt = -10000;

    int fx(net.minecraft.world.phys.Vec3 at, long now) {
        if (now - fxAt > 450) {
            fxAt = now;
            fx = Fx.around(at);
        }
        return fx;
    }

    /** До какого мига музыканта выхватывает луч прожектора и насколько ярко. */
    long glowAt = -10000;
    float glow;

    final Voice[] voice = new Voice[8];
    /** Цельное соло, которое сейчас звучит у этого музыканта. */
    private ToneSound whole;

    private Vector3f at(int kind) { return new Vector3f(DRUM_AT[big ? 1 : 0][kind]); }
    private static Vector3f drum(int kind) { return new Vector3f(DRUM_AT[0][kind]); }

    void strike(int kind, int hit, long now) {
        lastHit = now;
        heat = Math.min(1, heat + 0.12F);
        if (inst == Hit.DRUMS) {
            if (kind == Hit.KICK) {
                kickAt = now;
                return;
            }
            if (kind == Hit.KICK2) {
                kick2At = now;
                return;
            }
            if (kind == Hit.PEDAL) {
                hatAt = now;
                return;
            }
            int hand = switch (kind) {
                case Hit.HAT, Hit.OPEN, Hit.HALF, Hit.RIDE, Hit.BELL, Hit.TOM2, Hit.TOM3, Hit.TOM4, Hit.CHINA, Hit.CRASH2 -> 0;
                case Hit.CRASH -> now - handAt[1] < 90 ? 0 : 1;
                default -> 1;
            };
            // дробь — двумя руками по очереди
            if ((kind == Hit.SNARE || kind == Hit.TOM1 || kind == Hit.TOM2 || kind == Hit.TOM3 || kind == Hit.TOM4) && kind == lastKind && now - handAt[lastHand] < 190) hand = 1 - lastHand;
            if (now - handAt[hand] < 40 && now - handAt[1 - hand] >= 40) hand = 1 - hand;
            aim[hand].set(at(kind));
            handAt[hand] = now;
            lastHand = hand;
            lastKind = kind;
            if (kind == Hit.STICK) {
                aim[0].set(at(Hit.STICK));
                aim[1].set(at(Hit.STICK));
                handAt[0] = handAt[1] = now;
            }
            return;
        }
        if (inst == Hit.VOICE) {
            if (kind == Hit.CUT) wantTill = now;
            else {
                strumAt = now;
                shout = kind == Hit.SQUEAL;
                sing(1, now + (shout ? Hit.value(hit) == Hit.SCREAM ? 1500 : 600 : 2300));
            }
            return;
        }
        if (inst == Hit.KEYS) {
            if (kind == Hit.CUT) {
                if (Hit.voice(hit) == 7) pressed.clear();
                return;
            }
            int v = Hit.value(hit);
            if (kind <= Hit.CHUG) {
                pressed.clear();
                int[] t = com.gruppa.music.Key.triad(v % 12, Hit.q(hit));
                for (int n : t) press(n, now);
                hand(0, keyAt(t[1]), now);
                if (kind != Hit.UP) {
                    press(v + 12, now);
                    hand(1, keyAt(v + 12), now);
                }
            } else {
                press(v, now);
                hand(v < 55 ? 1 : 0, keyAt(v), now);
            }
            return;
        }
        if (kind == Hit.CUT) return;
        if (kind != Hit.LEGATO) strumAt = now;                              // связно играет одна левая рука
        strumUp = kind == Hit.UP;
        chug = kind == Hit.CHUG || kind == Hit.MUTE;
        int low = inst == Hit.BASS ? 28 : 40, v = Hit.value(hit);
        noteString = kind <= Hit.CHUG ? -1 : Math.min(3, (v - low) / 5);
        noteFret = kind <= Hit.CHUG ? v - low : noteString == 3 ? v - low - 15 : (v - low) % 5;
        neckTo = fretY(Math.min(16, noteFret));
    }

    private void press(int note, long now) { pressed.put(shown(note), now); }

    private void hand(int h, float x, long now) {
        keyTo[h] = x;
        handAt[h] = now;
        if (h == 0) keyTo[1] = Math.max(keyTo[1], x + 3.4F);               // руки не проходят друг сквозь друга
        else keyTo[0] = Math.min(keyTo[0], x - 3.4F);
    }

    private static final float[] WHITE = {0, 0.5F, 1, 1.5F, 2, 3, 3.5F, 4, 4.5F, 5, 5.5F, 6};

    /** На клавиатуре три октавы, до — до: чужие октавы показываются ближайшей своей. */
    static int shown(int note) {
        while (note < 48) note += 12;
        while (note > 84) note -= 12;
        return note;
    }

    static boolean black(int note) { return WHITE[Math.floorMod(note, 12)] % 1 != 0; }

    /** Где клавиша по ширине: пиксели от середины, вправо — минус. */
    static float keyAt(int note) {
        int n = shown(note) - 48;
        return 10.5F - n / 12 * 7 - WHITE[n % 12];
    }

    /** Открыть рот на столько и до такого мига. */
    void sing(float open, long till) {
        want = open;
        wantTill = till;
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
        if (inst == Hit.VOICE) {
            boolean on = now < wantTill && want > 0;
            mouth += ((on ? want : 0) - mouth) * (1 - (float) Math.exp(-dt / (on ? 35F : 70F)));
            mic += ((now - wantTill < 1300 ? 1 : 0) - mic) * (1 - (float) Math.exp(-dt / 160F));
        }
        if (inst == Hit.KEYS) {
            for (int h = 0; h < 2; h++) keyX[h] += (keyTo[h] - keyX[h]) * (1 - (float) Math.exp(-dt / 42));
            if (!pressed.isEmpty()) pressed.values().removeIf(t -> now - t > 1800);
            return;
        }
        float k = 1 - (float) Math.exp(-dt / 26);
        for (int h = 0; h < 2; h++) {
            long since = now - handAt[h];
            // после удара палочка отскакивает и зависает над барабаном; давно не били — отдыхает над малым
            if (since > 1400) aim[h].lerp(h == 0 ? at(Hit.HAT) : at(Hit.SNARE), 1 - (float) Math.exp(-dt / 300));
            float up = since < 30 ? 0 : 5.5F * (1 - (float) Math.exp(-(since - 30) / 80F));
            tip[h].lerp(new Vector3f(aim[h].x, aim[h].y - up, aim[h].z + up * 0.25F), k);
        }
    }

    /** Каждый кадр: подтяжки и кольца. */
    void sound(long now) {
        for (Voice v : voice) if (v != null) v.frame(now);
    }

    void bend(int which, float semi) {
        bend = semi;
        for (int i = 0; i < voice.length; i++) if (voice[i] != null && (which == 7 || which == i)) voice[i].bendTo(semi);
    }

    void take(ToneSound t) {
        if (whole != null) whole.cut();
        whole = t;
    }

    /** Совсем замолчать: ушёл, убрал инструмент, выключили группу. */
    void quiet() {
        silence();
        take(null);
    }

    void silence() {
        for (int i = 0; i < voice.length; i++) cut(i);
    }

    /** Отпустить: дозвучит само. */
    void release(int v, int ms) { if (voice[v] != null) voice[v].release(ms); }

    void cut(int v) {
        if (voice[v] != null) voice[v].cut();
        voice[v] = null;
    }
}
