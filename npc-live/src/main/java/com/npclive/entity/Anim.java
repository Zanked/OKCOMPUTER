package com.npclive.entity;

/** Заготовленные движения. Порядок менять нельзя: по нему движение уходит игрокам. */
public enum Anim {
    STAND, WAVE, TALK, LAUGH, THINK, NOD, NO, SHRUG, POINT, BOW, CLAP, CHEER, CROSS, HIPS, LOOK, STRETCH, YAWN, COLD, HOT, CRY,
    SIT(true), SWING(true), DOZE(true), READ_SIT(true), PHONE_SIT(true), FLOOR(true),
    PHONE, READ, WRITE, HOLD, DRINK, EAT, SWEEP, GUITAR, COOK, TYPE, HAMMER, FISH, PHOTO, PLANT, DANCE, TWIST, JUMP, WARM_UP, SALUTE, SLEEP, LEAN;

    /** Сидит: точка под жителем — это сиденье. */
    public final boolean sit;

    Anim() { this(false); }
    Anim(boolean sit) { this.sit = sit; }

    public final String id = name().toLowerCase(java.util.Locale.ROOT);
    private static final Anim[] ALL = values();

    public static Anim of(int i) { return i >= 0 && i < ALL.length ? ALL[i] : STAND; }

    public static Anim of(String id) {
        for (Anim a : ALL) if (a.id.equals(id)) return a;
        return STAND;
    }
}
