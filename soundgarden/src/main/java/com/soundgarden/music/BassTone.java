package com.soundgarden.music;

/** Характеры баса: у каждого свои живые записи. Порядок — как на клавишах [ и ]; 0 — сам под усилитель и песню. */
public final class BassTone {
    public static final int AUTO = 0, FINGER = 1, SLAP = 2, MOTOWN = 3, PICK = 4, FRETLESS = 5, DRIVE = 6, SPACE = 7;
    public static final String[] IDS = {"auto", "finger", "slap", "motown", "pick", "fretless", "drive", "space"};
    private static final int[] AMP = {FINGER, MOTOWN, PICK, DRIVE, DRIVE, PICK, DRIVE};

    /** Какой бас подходит к такому звуку гитар. */
    public static int of(int ampTone) { return AMP[Math.floorMod(ampTone, AMP.length)]; }

    private BassTone() {}
}
