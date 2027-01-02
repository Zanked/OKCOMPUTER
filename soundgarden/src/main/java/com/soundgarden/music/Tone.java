package com.soundgarden.music;

/** Звуки усилителя под стили. Порядок — порядок на ручке. */
public enum Tone {
    CLEAN("clean", true, false), BLUES("blues", true, false), ALT("alt", false, true), HARD("hard", false, true), PUNK("punk", false, true), POST("post", true, true), METAL("metal", false, true);

    public static final Tone[] ALL = values();

    public final String id;
    /** Полные аккорды (мажор и минор), а не квинты: на сильном перегрузе они сливаются в кашу. */
    public final boolean full;
    /** Бас рядом тоже с перегрузом. */
    public final boolean dirty;

    Tone(String id, boolean full, boolean dirty) {
        this.id = id;
        this.full = full;
        this.dirty = dirty;
    }

    /** Нота тянется, пока держат. На чистом звуке — затихает. */
    public boolean rings() { return this != CLEAN; }

    public static Tone of(int i) { return ALL[Math.floorMod(i, ALL.length)]; }

    public static int find(String id, int other) {
        for (Tone t : ALL) if (t.id.equals(id)) return t.ordinal();
        return other;
    }
}
