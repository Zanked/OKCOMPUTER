package com.gruppa.music;

/** Одно касание инструмента, упакованное в число: так оно ходит по сети и лежит в песнях. */
public final class Hit {
    public static final int GUITAR = 0, BASS = 1, DRUMS = 2;
    /** Аккорд вниз, вверх, заглушённый; нота, глухая нота; отпустить струну. */
    public static final int DOWN = 0, UP = 1, CHUG = 2, NOTE = 3, MUTE = 4, CUT = 5;
    /** Связно, без медиатора; подтяжка (value — высота, см. bend); визжащий флажолет. */
    public static final int LEGATO = 6, BEND = 7, SQUEAL = 8;
    public static final int KICK = 0, SNARE = 1, HAT = 2, OPEN = 3, PEDAL = 4, TOM1 = 5, TOM2 = 6, TOM3 = 7, CRASH = 8, RIDE = 9, BELL = 10, STICK = 11, GHOST = 12,
        KICK2 = 13, CRASH2 = 14, CHINA = 15, SPLASH = 16, TOM4 = 17, HALF = 18, DRUM_KINDS = 19;
    /** Звук как на усилителе. */
    public static final int AMP = 3;

    /** kind 0-15, value 0-127 (нота; у аккорда — нижняя нота), q 0-1 (мажор, минор), voice 0-7 (струна), vel 0-15, tone 0-3. */
    public static int of(int kind, int value, int q, int voice, int vel, int tone) {
        return kind & 15 | (value & 127) << 4 | (q & 1) << 11 | (voice & 7) << 12 | (vel & 15) << 15 | (tone & 3) << 19;
    }

    public static int drum(int kind, int vel) { return of(kind, 0, kind >> 4, 0, vel, AMP); }
    /** Какой это барабан: видов больше шестнадцати, старший бит лежит в q. */
    public static int drumKind(int h) { return h & 15 | q(h) << 4; }
    /** Подтяжка в полутонах (-12..+4) с шагом в восьмую. */
    public static int bend(int voice, float semi) { return of(BEND, Math.round((Math.max(-12, Math.min(3.8F, semi)) + 12) * 8), 0, voice, 0, AMP); }
    public static float bend(int h) { return value(h) / 8F - 12; }
    public static int kind(int h) { return h & 15; }
    public static int value(int h) { return h >> 4 & 127; }
    public static int q(int h) { return h >> 11 & 1; }
    public static int voice(int h) { return h >> 12 & 7; }
    public static int vel(int h) { return h >> 15 & 15; }
    public static int tone(int h) { return h >> 19 & 3; }

    /** Годится ли число, пришедшее по сети. */
    public static boolean ok(int inst, int h) {
        if (h >>> 21 != 0) return false;
        if (inst == DRUMS) return drumKind(h) < DRUM_KINDS;
        if (inst != GUITAR && inst != BASS || kind(h) > SQUEAL) return false;
        int k = kind(h), v = value(h);
        return k == CUT || k == BEND || (k <= CHUG ? inst == GUITAR && v >= 40 && v <= 51 : v >= (inst == GUITAR ? 40 : 28) && v <= 96);
    }

    private Hit() {}
}
