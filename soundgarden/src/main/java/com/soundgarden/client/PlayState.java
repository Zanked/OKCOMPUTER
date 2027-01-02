package com.soundgarden.client;

import com.soundgarden.motion.Neck;
import com.soundgarden.motion.Press;
import com.soundgarden.motion.Spring;
import com.soundgarden.motion.Sticks;
import com.soundgarden.motion.Strum;
import com.soundgarden.music.Hit;
import net.minecraft.Util;
import org.joml.Vector3f;

/** Что сейчас делают руки одного музыканта (игрока или NPC) — для движений и для голосов его инструмента. */
final class PlayState {
    /** Точки ударов в осях модели ударника (пиксели модели): куда приходит кончик палочки. Вторая таблица — большая установка. */
    private static final float[][][] DRUM_AT = new float[2][Hit.DRUM_KINDS][], POINT = new float[2][Hit.DRUM_KINDS][];

    static {
        float[][] small = {{Hit.SNARE, -4.6F, 11.4F, -2.0F}, {Hit.GHOST, -4.6F, 11.4F, -2.0F}, {Hit.STICK, -2.0F, 19F, -1.0F}, {Hit.HAT, -7.6F, 14.9F, -3.0F}, {Hit.OPEN, -7.6F, 15.3F, -3.0F}, {Hit.HALF, -7.6F, 15.2F, -3.0F}, {Hit.PEDAL, -7.6F, 16.5F, -3.0F},
            {Hit.TOM1, -4.0F, 18.6F, -7.6F}, {Hit.TOM2, 4.0F, 18.4F, -7.4F}, {Hit.TOM3, 7.4F, 10.9F, -2.2F}, {Hit.CRASH, -5.4F, 23.0F, -8.4F}, {Hit.RIDE, 7.0F, 20.4F, -7.6F}, {Hit.BELL, 7.6F, 21.6F, -9.2F}},
            big = {{Hit.HAT, -8.8F, 14.9F, -1.8F}, {Hit.OPEN, -8.8F, 15.3F, -1.8F}, {Hit.HALF, -8.8F, 15.2F, -1.8F}, {Hit.PEDAL, -8.8F, 16.5F, -1.8F}, {Hit.TOM1, -6.5F, 18.4F, -7.6F}, {Hit.TOM2, 0, 18.4F, -7.6F}, {Hit.TOM4, 6.8F, 18.8F, -7.4F}, {Hit.TOM3, 8.6F, 10.8F, -1.2F},
                {Hit.CRASH, -7.4F, 24.4F, -9.4F}, {Hit.CRASH2, 5.6F, 25.0F, -10.0F}, {Hit.SPLASH, -0.4F, 24.9F, -12.4F}, {Hit.RIDE, 9.6F, 20.6F, -6.0F}, {Hit.BELL, 11.0F, 22.2F, -7.6F}, {Hit.CHINA, 12.6F, 23.6F, -6.6F}};
        for (float[] k : small) for (int t = 0; t < 2; t++) put(t, k);
        for (float[] k : big) put(1, k);
        for (int t = 0; t < 2; t++) for (int k = 0; k < Hit.DRUM_KINDS; k++) if (DRUM_AT[t][k] == null) DRUM_AT[t][k] = DRUM_AT[t][com.soundgarden.entity.DrumKit.fit(k)] == null ? new float[]{0, 24, 0} : DRUM_AT[t][com.soundgarden.entity.DrumKit.fit(k)];
    }

    /** Точка удара в осях установки (пиксели модели) или null. */
    static float[] point(boolean big, int kind) { return POINT[big ? 1 : 0][kind]; }

    private static void put(int t, float[] k) {
        POINT[t][(int) k[0]] = new float[]{k[1], k[2], k[3]}; 
        DRUM_AT[t][(int) k[0]] = new float[]{-k[1] / 0.9375F, 24 - (k[2] + 0.6F) / 0.9375F, (k[3] - 7.2F) / 0.9375F};
    }

    // ---------------------------------------------------------------- большие инструменты оркестра
    /** Куда бьют литаврист и ударник (пиксели их моделей): литавры — по номеру, ударные — по виду. */
    private static final float[][] KETTLES = {{-9.2F, 12.4F, .6F}, {0, 12.9F, -2.8F}, {8.8F, 13.3F, 0}},
        PERCS = {{-4.2F, 12.5F, -3.0F}, {3.4F, 14.6F, -3.6F}, {7.4F, 18.6F, -1.4F}, {7.6F, 18.8F, -1.0F}, {4.3F, 13.4F, 3.0F}, {2.4F, 14.6F, -2.4F}, {-3.6F, 15.0F, -3.0F}};

    private static Vector3f far(int stand, float[] p) { return new Vector3f(-p[0] / 0.9375F, 24 - (p[1] + 0.6F) / 0.9375F, (p[2] - com.soundgarden.entity.Stand.SEAT[stand]) / 0.9375F); }

    static int kettle(int note) { return note < 45 ? 0 : note < 51 ? 1 : 2; }

    /** Место удара в осях музыканта. */
    private Vector3f place(int value) { return far(Math.max(com.soundgarden.entity.Stand.TIMPANI, stand), inst == Hit.TIMPANI ? KETTLES[kettle(value)] : PERCS[Math.min(value, PERCS.length - 1)]); }

    /** За каким большим инструментом сидит (Stand) или -1. */
    int stand = -1;
    /** Смычок: где он касается струн (0 — у руки, 1 — у конца) и куда ведут; звучит ли нота ещё. */
    float bow = 0.3F, slide, slideTo, blow;
    private final Spring bowing = new Spring(), sliding = new Spring();
    /** Щипок струны. */
    final Press pinch = new Press(40, 0);
    private int way = 1;
    long till = -10000;
    boolean pluck;

    /** Оркестр: рука, смычок и кулиса знают, какая нота звучит. */
    private void orchestra(int kind, int hit, long now) {
        if (kind == Hit.CUT) {
            till = Math.min(till, now);
            wantTill = Math.min(wantTill, now);
            return;
        }
        int v = Hit.value(hit);
        strumAt = now;
        pluck = kind == Hit.PLUCK;
        if (inst == Hit.TIMPANI || inst == Hit.PERCUSSION) {
            Vector3f p = place(v);
            sticks.hit(v, p.x < 0 ? 0 : 1, true, p.x, p.y, p.z, now);
            return;
        }
        if (inst == Hit.HARP) {
            int h = v < 60 ? 1 : 0;
            keyTo[h] = (v - 28) / 73F;
            dip[h].hit(now);
            return;
        }
        if (inst == Hit.OPERA) {
            sing(0.55F + 0.45F * Hit.vel(hit) / 15F, till);
            return;
        }
        if (pluck) pinch.hit(now);
        way = -way;
        int low = inst == Hit.VIOLIN ? 55 : inst == Hit.CELLO ? 36 : inst == Hit.CONTRABASS ? 28 : 0;
        neckTo = low == 0 ? v % 3 * 0.35F : -(Math.floorMod(v - low, 7) + (v - low > 28 ? 6 : 0)) * 0.62F;
        slideTo = inst == Hit.TROMBONE ? Math.floorMod(58 - v, 7) * 1.15F : 0;
    }

    /** Где клавиша рояля: пиксели музыканта от середины, вправо — минус. */
    float keyX(int note) {
        if (stand < 0) return keyAt(note);
        while (note < 36) note += 12;
        while (note > 83) note -= 12;
        float w = stand == com.soundgarden.entity.Stand.GRAND ? 21.6F : 21.8F;
        return (w / 2 - ((note - 36) / 12 * 7 + WHITE[note % 12] + 0.5F) * w / 28) / 0.9375F;
    }

    /** Трюк, который он сейчас делает; null — просто играет. */
    Tricks.Run trick;
    /** Чем он удивлял в последний раз и сколько разного показал подряд: одно и то же залу надоедает. */
    int shown = -1, streak;
    long shownAt = -100000;
    /** Нарисованы ли у него ноги с коленями: в доспехах на колени не падают. */
    boolean knees = true;

    /** -1 — ничего в руках. */
    int inst = -1;
    boolean real, big;
    /** Где его слышно между колонками: -1 — слева, 1 — справа. */
    float pan;
    /** Где левая рука на грифе (единицы модели гитары) и куда едет. */
    float neck = 17, neckTo = 17;
    private final Neck fret = new Neck(17);
    long strumAt = -10000, lastHit = -10000, smoothedAt = Util.getMillis();
    /** Правая рука гитариста: -1 — над струнами, 1 — под ними. */
    float strum;
    private final Strum pick = new Strum();
    /** Палочки: где кончики сейчас. 0 — правая, 1 — левая. Литавристу замах нужен поменьше. */
    Sticks sticks = new Sticks(5.5F);
    final Vector3f[] tip = {drum(Hit.HAT), drum(Hit.SNARE)};
    /** Ноги ударника: бочка, вторая бочка, хэт. И где левая нога: 0 — на хэте, 1 — на второй бочке. */
    final Press kick = new Press(70, 1), kick2 = new Press(70, 1), hat = new Press(110, 0.8F);
    private final Spring lefty = new Spring(), turn = new Spring(), hot = new Spring();
    private long leftAt = -10000;
    float left, side;
    /** Как бурно играет, 0..1 — от этого качает корпус. */
    float heat;
    private float fire;
    int noteFret = -1, noteString = -1;
    /** Подтяжка сейчас, полутона: пальцы её показывают. */
    float bend;
    /** Какая по счёту запись каждого барабана прозвучит следующей. */
    final int[] take = new int[Hit.DRUM_KINDS];

    /** То же для струн: чтобы быстрые ноты не строчили одной записью. */
    int pickTake;

    /** Поёт ли сейчас, 0..1, сглажено, и поднят ли микрофон; крик открывает рот шире. */
    float mouth, mic;
    private final Spring lips = new Spring(), rise = new Spring();
    /** Когда снова петь (по часам экрана): микрофон поднимается заранее. */
    long singAt = Long.MAX_VALUE;
    /** Где стоит гитарист этой группы: на него показывают в проигрыше. */
    net.minecraft.world.phys.Vec3 mate;
    /** Что нарисовано на лице поющего: 0 — рот закрыт, 1 — поёт, 2 — кричит. */
    private int face;
    private long faceAt;
    private float want;
    private long wantTill = -10000;
    boolean shout;
    /** Когда человек последний раз ударил сам: рядом с ним руки не водит музыка с компьютера. */
    long ownAt = -100000;

    /** Клавиши: какой у них сейчас звук, где над клавиатурой руки (0 — правая, 1 — левая; пиксели модели, вправо — минус) и что нажато. */
    int keys;
    final float[] keyX = {-3, 4}, keyTo = {-3, 4};
    private final Spring[] keyAt = {new Spring(-3), new Spring(4)};
    final Press[] dip = {new Press(95, 0.5F), new Press(95, 0.5F)};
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
    float glow;

    final Voice[] voice = new Voice[28];
    /** Цельное соло, которое сейчас звучит у этого музыканта. */
    private ToneSound whole;

    private Vector3f at(int kind) { return new Vector3f(DRUM_AT[big ? 1 : 0][kind]); }
    private static Vector3f drum(int kind) { return new Vector3f(DRUM_AT[0][kind]); }

    /** Какой рукой обычно бьют в этот барабан. */
    private static int usual(int kind) {
        return switch (kind) {
            case Hit.HAT, Hit.OPEN, Hit.HALF, Hit.RIDE, Hit.BELL, Hit.TOM2, Hit.TOM3, Hit.TOM4, Hit.CHINA, Hit.CRASH2 -> 0;
            default -> 1;
        };
    }

    /** Дробь играют двумя руками по очереди. */
    private static boolean swaps(int kind) { return kind == Hit.SNARE || kind == Hit.TOM1 || kind == Hit.TOM2 || kind == Hit.TOM3 || kind == Hit.TOM4; }

    private Press foot(int kind) { return kind == Hit.KICK ? kick : kind == Hit.KICK2 ? kick2 : kind == Hit.PEDAL ? hat : null; }

    /** Взмахнуть: soon — удар ещё впереди, в миг at. */
    private void drum(int kind, boolean soon, long at, long now) {
        Press f = foot(kind);
        if (f != null) {
            if (kind != Hit.KICK && (!soon || at - now < 260)) {
                left = kind == Hit.KICK2 ? 1 : 0;
                leftAt = now;
            }
            if (soon) f.soon(at, now);
            else f.hit(now);
            return;
        }
        Vector3f p = at(kind);
        if (kind == Hit.STICK) {                                           // счёт: палочка о палочку
            for (int h = 0; h < 2; h++) if (soon) sticks.soon(100 + h, h, false, p.x - 0.4F + h * 0.8F, p.y, p.z, at, now);
            else sticks.hit(100 + h, h, false, p.x - 0.4F + h * 0.8F, p.y, p.z, now);
        } else if (soon) sticks.soon(kind, usual(kind), swaps(kind), p.x, p.y, p.z, at, now);
        else sticks.hit(kind, usual(kind), swaps(kind), p.x, p.y, p.z, now);
    }

    /** За сколько мс вперёд музыкант видит свою партию. */
    static final int AHEAD = 380;

    /** Скоро эта нота: рука едет к ней заранее. Звать каждый кадр для всех нот на AHEAD мс вперёд, по порядку. */
    void soon(int hit, long at, long now) {
        if (at <= now || at - now > AHEAD) return;
        if (inst == Hit.DRUMS) {
            int k = Hit.drumKind(hit);
            drum(big ? k : com.soundgarden.entity.DrumKit.fit(k), true, at, now);
            return;
        }
        int k = Hit.kind(hit), v = Hit.value(hit);
        if (k == Hit.CUT || k == Hit.BEND) return;
        if (inst == Hit.TIMPANI || inst == Hit.PERCUSSION) {
            Vector3f p = place(v);
            sticks.soon(v, p.x < 0 ? 0 : 1, true, p.x, p.y, p.z, at, now);
        } else if (inst == Hit.GUITAR || inst == Hit.BASS) {
            if (k != Hit.LEGATO) pick.soon(way(k), wide(k), at, now);
            if (at - now < 95) neckTo = fretY(Math.min(16, fret(k, v)));
        } else if (inst == Hit.KEYS) {
            boolean near = at - now < 150;
            if (k <= Hit.CHUG) {
                if (near) keyTo(0, keyX(com.soundgarden.music.Key.triad(v % 12, Hit.q(hit))[1] + (stand < 0 ? 0 : 12)));
                dip[0].soon(at, now);
                if (k == Hit.UP) return;
                if (near) keyTo(1, keyX(v + (stand < 0 ? 12 : 0)));
                dip[1].soon(at, now);
            } else {
                int h = v < (stand < 0 ? 55 : 59) ? 1 : 0;
                if (near) keyTo(h, keyX(v));
                dip[h].soon(at, now);
            }
        } else if (inst == Hit.HARP) {
            int h = v < 60 ? 1 : 0;
            if (at - now < 150) keyTo[h] = (v - 28) / 73F;
            dip[h].soon(at, now);
        }
    }

    /** Куда идёт медиатор: ритм — как написано, отдельные ноты — по очереди. */
    private int way(int kind) { return kind == Hit.DOWN || kind == Hit.CHUG ? 1 : kind == Hit.UP ? -1 : -pick.way(); }
    private float wide(int kind) { return inst == Hit.BASS || kind == Hit.CHUG || kind == Hit.MUTE ? 0.42F : kind <= Hit.UP ? 1 : 0.55F; }

    private int string(int kind, int v) { return kind <= Hit.CHUG ? -1 : Math.min(3, (v - (inst == Hit.BASS ? 28 : 40)) / 5); }
    private int fret(int kind, int v) {
        int low = inst == Hit.BASS ? 28 : 40, s = string(kind, v);
        return kind <= Hit.CHUG ? v - low : s == 3 ? v - low - 15 : (v - low) % 5;
    }

    void strike(int kind, int hit, long now) {
        lastHit = now;
        fire = Math.min(1, fire + 0.12F);
        if (inst == Hit.DRUMS) {
            drum(kind, false, now, now);
            return;
        }
        if (Hit.orchestra(inst)) {
            orchestra(kind, hit, now);
            return;
        }
        if (inst == Hit.VOICE) {
            if (kind == Hit.CUT) wantTill = now;
            else {
                strumAt = now;
                singAt = Long.MAX_VALUE;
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
                int[] t = com.soundgarden.music.Key.triad(v % 12, Hit.q(hit));
                for (int n : t) press(n, now);
                hand(0, keyX(t[1] + (stand < 0 ? 0 : 12)), now);
                if (kind != Hit.UP) {
                    press(v + 12, now);
                    hand(1, keyX(v + (stand < 0 ? 12 : 0)), now);
                }
            } else {
                press(v, now);
                hand(v < (stand < 0 ? 55 : 59) ? 1 : 0, keyX(v), now);
            }
            return;
        }
        if (kind == Hit.CUT) return;
        if (kind != Hit.LEGATO) strumAt = now;                              // связно играет одна левая рука
        if (kind != Hit.LEGATO) pick.hit(way(kind), wide(kind), now);
        noteString = string(kind, Hit.value(hit));
        noteFret = fret(kind, Hit.value(hit));
        neckTo = fretY(Math.min(16, noteFret));
    }

    private void press(int note, long now) { pressed.put(stand < 0 ? shown(note) : note, now); }

    private void hand(int h, float x, long now) {
        keyTo(h, x);
        dip[h].hit(now);
    }

    private void keyTo(int h, float x) {
        keyTo[h] = x;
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

    /** Сменился инструмент: руки сразу на место. */
    void reset(float neck, float right, float left) {
        this.neck = neckTo = neck;
        fret.set(neck);
        slide = slideTo = sliding.set(0);
        keyX[0] = keyTo[0] = keyAt[0].set(right);
        keyX[1] = keyTo[1] = keyAt[1].set(left);
        sticks = new Sticks(inst == Hit.DRUMS ? 5.5F : 4);
        trick = null;
    }

    /** Лицо поющего: рот меняется не чаще восьми раз в секунду и не дрожит на границе. */
    int face(float open) {
        long now = Util.getMillis();
        int to = open > (face == 2 ? 0.58F : 0.74F) ? 2 : open > (face >= 1 ? 0.14F : 0.26F) ? 1 : 0;
        if (to != face && now - faceAt > 120) {
            face = to;
            faceAt = now;
        }
        return face;
    }

    /** Плавно довести всё до нужных мест. Можно звать сколько угодно раз за кадр. */
    void smooth() {
        long now = Util.getMillis();
        float dt = now - smoothedAt;
        if (dt <= 0) return;
        smoothedAt = now;
        fire *= (float) Math.exp(-dt / 2600);
        heat = hot.to(fire, dt, 420);
        if (inst == Hit.VOICE || inst == Hit.OPERA) {
            boolean on = now < wantTill && want > 0;
            mouth = lips.to(on ? want : 0, dt, on ? 55 : 90);
            mic = rise.to(now - wantTill < 1300 || singAt - now < 900 ? 1 : 0, dt, 300);
            return;
        }
        if (inst == Hit.DRUMS || inst == Hit.TIMPANI || inst == Hit.PERCUSSION) {
            for (int h = 0; h < 2; h++) {
                Vector3f p = inst == Hit.TIMPANI ? place(h == 0 ? 53 : 47) : inst == Hit.PERCUSSION ? place(h == 0 ? Hit.SMALL_DRUM : Hit.TAMBOURINE) : at(h == 0 ? Hit.HAT : Hit.SNARE);
                sticks.rest(h, p.x, p.y, p.z);
            }
            sticks.busy = trick == null ? 0 : trick.busy(now);
            sticks.step(now);
            for (int h = 0; h < 2; h++) tip[h].set(sticks.x(h), sticks.y(h), sticks.z(h));
            side = turn.to(sticks.side(), dt, 260);
            kick.step(now);
            kick2.step(now);
            hat.step(now);
            if (now - leftAt > 1600) left = 0;                             // без работы левая нога стоит на хэте
            lefty.to(big ? left : 0, dt, 150);
            return;
        }
        if (inst == Hit.KEYS || inst == Hit.HARP) {
            for (int h = 0; h < 2; h++) {
                keyX[h] = keyAt[h].to(keyTo[h], dt, 95);
                dip[h].step(now);
            }
            if (!pressed.isEmpty()) pressed.values().removeIf(t -> now - t > 1800);
            return;
        }
        boolean strings = inst == Hit.GUITAR || inst == Hit.BASS;
        neck = fret.step(neckTo, strings && now - ownAt > 4000 ? 1.5F : 0, dt, strings ? 95 : 80);
        if (strings) {
            strum = pick.step(now);
            return;
        }
        blow += ((now < till ? 1 : 0) - blow) * (1 - (float) Math.exp(-dt / 90));
        slide = sliding.to(slideTo, dt, 75);
        pinch.step(now);
        if (bow > 0.96F) way = -1;
        if (bow < 0.04F) way = 1;
        bow = Math.max(0, Math.min(1, bow + bowing.to(now < till && !pluck ? way / 1100F : 0, dt, 70) * Math.min(dt, 100)));   // смычок разворачивается мягко
    }

    /** Мягкие места рук у тех, кто свободно машет: певцы и дирижёр. */
    private final Spring[] soft = new Spring[10];
    private final long[] softAt = new long[4];

    /** Подвести точку к цели; slot 0-2. Меняет саму точку. */
    void soft(int slot, Vector3f to, long now, float tau) {
        float dt = softAt[slot] == 0 ? 1000 : now - softAt[slot];
        softAt[slot] = now;
        to.set(one(slot * 3, to.x, dt, tau), one(slot * 3 + 1, to.y, dt, tau), one(slot * 3 + 2, to.z, dt, tau));
    }

    /** То же для одного числа; slot 3. */
    float soft(int slot, float to, long now, float tau) {
        float dt = softAt[slot] == 0 ? 1000 : now - softAt[slot];
        softAt[slot] = now;
        return one(9, to, dt, tau);
    }

    private float one(int i, float to, float dt, float tau) {
        if (soft[i] == null) soft[i] = new Spring(to);
        return soft[i].to(to, dt, tau);
    }

    /** Где левая нога ударника: 0 — на педали хэта, 1 — на второй бочке. */
    float lefty() { return lefty.x; }

    /** Каждый кадр: подтяжки и кольца. */
    void sound(long now) {
        for (Voice v : voice) if (v != null) v.frame(now);
    }

    void bend(int which, float semi) {
        bend = semi;
        for (int i = 0; i < voice.length; i++) if (voice[i] != null && (which == 7 && i < 8 || which == i)) voice[i].bendTo(semi);
    }

    void take(ToneSound t) {
        if (whole != null) whole.cut();
        whole = t;
    }

    /** Совсем замолчать: ушёл, убрал инструмент, выключили группу. */
    void quiet() {
        for (int i = 0; i < voice.length; i++) cut(i);
        take(null);
    }

    void silence() {
        for (int i = 0; i < 8; i++) cut(i);
    }

    /** Отпустить: дозвучит само. */
    void release(int v, int ms) { if (voice[v] != null) voice[v].release(ms); }

    void cut(int v) {
        if (voice[v] != null) voice[v].cut();
        voice[v] = null;
    }
}
