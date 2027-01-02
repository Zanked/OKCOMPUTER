package com.cinematicspawn;

/** Как именно это выглядит. */
public enum Style {
    LIGHT, TAXI, LIFT, BOOTH;

    private static final Style[] ALL = values();
    public static Style of(int i) { return ALL[Math.floorMod(i, ALL.length)]; }

    /** Сколько длится само появление (или исчезновение), такты. */
    public int length(boolean in) {
        return switch (this) {
            case LIGHT -> in ? 36 : 34;
            case TAXI -> 58;
            case LIFT -> 54;
            case BOOTH -> 48;
        };
    }

    /** Сколько ещё после этого уезжает такси или складывается будка. */
    public int tail() {
        return switch (this) {
            case LIGHT -> 10;
            case TAXI -> 40;
            case LIFT -> 32;
            case BOOTH -> 6;
        };
    }
}
