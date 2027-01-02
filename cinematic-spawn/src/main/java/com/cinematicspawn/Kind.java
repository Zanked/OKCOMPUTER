package com.cinematicspawn;

/** Моменты, у каждого свой выключатель. */
public enum Kind {
    JOIN, DEATH, RESPAWN, TELEPORT, PORTAL, WAKE;

    private static final Kind[] ALL = values();
    public static Kind of(int i) { return ALL[Math.floorMod(i, ALL.length)]; }
    public int bit() { return 1 << ordinal(); }
}
