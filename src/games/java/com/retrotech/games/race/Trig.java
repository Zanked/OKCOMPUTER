package com.retrotech.games.race;

/** Углы для правил гонки: одинаковы до последнего бита на любом компьютере (обычный Math этого не обещает). */
final class Trig {
    static final float PI = 3.1415927F, TAU = 6.2831855F;

    static float sin(float a) {
        return (float) StrictMath.sin(a);
    }

    static float cos(float a) {
        return (float) StrictMath.cos(a);
    }

    static float atan2(float y, float x) {
        return (float) StrictMath.atan2(y, x);
    }

    /** Кратчайший поворот от угла a к b, −π..π. */
    static float turn(float a, float b) {
        float d = (b - a) % TAU;
        return d > PI ? d - TAU : d < -PI ? d + TAU : d;
    }

    private Trig() {}
}
