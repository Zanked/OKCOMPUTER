package com.soundgarden.music;

/** Одно касание инструмента, упакованное в число: так оно ходит по сети и лежит в песнях. */
public final class Hit {
    public static final int GUITAR = 0, BASS = 1, DRUMS = 2, VOICE = 3, KEYS = 4,
        VIOLIN = 5, CELLO = 6, CONTRABASS = 7, FLUTE = 8, OBOE = 9, CLARINET = 10, BASSOON = 11, SAX = 12, TRUMPET = 13, HORN = 14, TROMBONE = 15, TUBA = 16, HARP = 17, TIMPANI = 18, PERCUSSION = 19, OPERA = 20,
        /** Дирижёрская палочка: сама не звучит. */
        BATON = 21, KINDS = 22;
    /** Сколько инструментов пишет портастудия: рок-группа. */
    public static final int TRACKS = 5;
    public static final String[] KIND_NAMES = {"guitar", "bass", "drums", "voice", "keys", "violin", "cello", "contrabass", "flute", "oboe", "clarinet", "bassoon", "sax", "trumpet", "horn", "trombone", "tuba", "harp", "timpani", "percussion", "opera", "baton"};
    /** Оркестр: NOTE — протяжно, MUTE — коротко, PLUCK — щипком (струнные). */
    public static final int PLUCK = 8;
    /** Ударные оркестра: value. */
    public static final int BIG_DRUM = 0, SMALL_DRUM = 1, CYMBALS = 2, HUNG_CYMBAL = 3, TRIANGLE = 4, TAMBOURINE = 5, GONG = 6, PERC_KINDS = 7;

    public static boolean orchestra(int inst) { return inst >= VIOLIN && inst < BATON; }
    /** Инструменты, у которых есть пиццикато. */
    public static boolean bowed(int inst) { return inst >= VIOLIN && inst <= CONTRABASS; }
    /** Выкрики вокалиста: value у SQUEAL. */
    public static final int HEY = 0, GO = 1, SCREAM = 2;
    /** Аккорд вниз, вверх, заглушённый; нота, глухая нота; отпустить струну. */
    public static final int DOWN = 0, UP = 1, CHUG = 2, NOTE = 3, MUTE = 4, CUT = 5;
    /** Связно, без медиатора; подтяжка (value — высота, см. bend); визжащий флажолет. */
    public static final int LEGATO = 6, BEND = 7, SQUEAL = 8;
    public static final int KICK = 0, SNARE = 1, HAT = 2, OPEN = 3, PEDAL = 4, TOM1 = 5, TOM2 = 6, TOM3 = 7, CRASH = 8, RIDE = 9, BELL = 10, STICK = 11, GHOST = 12,
        KICK2 = 13, CRASH2 = 14, CHINA = 15, SPLASH = 16, TOM4 = 17, HALF = 18, DRUM_KINDS = 19;
    /** Звук клавиш: лежит в tone. Орган и синтезатор тянутся, пока держат. */
    public static final int PIANO = 0, RHODES = 1, ORGAN = 2, SYNTH = 3;
    /** Нижняя нота аккорда на клавишах. */
    public static final int KEYS_LOW = 36;
    /** Звук как на усилителе. */
    public static final int AMP = 3;

    /** Отпустить струну: резко или пусть дозвучит сама. */
    public static int cut(int voice, boolean ring) { return of(CUT, 0, 0, voice, ring ? 12 : 0, AMP); }
    public static int sing(int note, boolean ah, int vel) { return of(NOTE, note, ah ? 1 : 0, 0, vel, AMP); }
    public static int shout(int what, int vel) { return of(SQUEAL, what, 0, 0, vel, AMP); }

    /** kind 0-15, value 0-127 (нота; у аккорда — нижняя нота), q 0-1 (мажор, минор), voice 0-7 (струна), vel 0-15, tone 0-3. */
    public static int of(int kind, int value, int q, int voice, int vel, int tone) {
        return kind & 15 | (value & 127) << 4 | (q & 1) << 11 | (voice & 7) << 12 | (vel & 15) << 15 | (tone & 3) << 19;
    }

    /**
     * Чем именно сыграть, если не как на усилителе. sound: гитаре — номер звука в Tone + 1, басу — BassTone; fx — эхо (1), вау (2), октава (4).
     * Лежит в старших битах, поэтому доходит и до других игроков, и до плёнки.
     */
    public static int with(int h, int inst, int sound, int fx) { return inst == GUITAR || inst == BASS ? h & 0x1FFFFF | (sound & 7) << 21 | (fx & 7) << 24 : h; }
    public static int sound(int h) { return h >> 21 & 7; }
    public static int fx(int h) { return h >> 24 & 7; }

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

    /** То же касание, но на клавишах: без гитарных приёмов и со своим звуком. */
    public static int keys(int h, int sound) {
        int k = kind(h);
        if (k == CUT || k == BEND) return h;
        return of(k == MUTE || k >= LEGATO ? NOTE : k, value(h), q(h), voice(h), vel(h), sound);
    }

    public static boolean sustained(int keysSound) { return keysSound >= ORGAN; }

    /** Касание оркестрового инструмента. У певца q — мужской голос, tone — гласная. */
    public static int orch(int kind, int note, int voice, int vel) { return of(kind, note, 0, voice, vel, AMP); }

    /** Годится ли число, пришедшее по сети. */
    public static boolean ok(int inst, int h) {
        if (h >>> (inst == GUITAR || inst == BASS ? 27 : 21) != 0) return false;
        if (inst == DRUMS) return drumKind(h) < DRUM_KINDS;
        if (inst == VOICE) return kind(h) == NOTE && value(h) >= 45 && value(h) <= 72 || kind(h) == SQUEAL && value(h) <= SCREAM || kind(h) == CUT;
        if (orchestra(inst)) return kind(h) == CUT || (kind(h) == NOTE || kind(h) == MUTE || kind(h) == PLUCK) && (inst == PERCUSSION ? value(h) < PERC_KINDS : value(h) >= 21 && value(h) <= 108);
        if (inst == KEYS) return kind(h) == CUT || kind(h) == BEND || kind(h) <= CHUG && value(h) >= KEYS_LOW && value(h) < KEYS_LOW + 12 || kind(h) == NOTE && value(h) >= 28 && value(h) <= 96;
        if (inst != GUITAR && inst != BASS || kind(h) > SQUEAL) return false;
        int k = kind(h), v = value(h);
        return k == CUT || k == BEND || (k <= CHUG ? inst == GUITAR && v >= 40 && v <= 51 : v >= (inst == GUITAR ? 40 : 28) && v <= 96);
    }

    private Hit() {}
}
