package com.soundgarden.motion;

/** Что трюк прибавляет к обычной позе в один миг. Все нули — поза как была. Оси модели: y вниз, перёд — -z, право — -x, единица — пиксель. */
public final class Act {
    /** Вся фигура: вверх (минус — присел), вперёд и разворот на месте. */
    public float lift, slide, spin;
    /** Наклон корпуса и головы. */
    public float tx, ty, tz, hx, hz;
    /** Гитара: гриф вверх, оборот вокруг корпуса на ремне и насколько она при этом отлетает, путь за голову 0..1. */
    public float neck, orbit, out, flip;
    /** Кисти: 0 — правая, 1 — левая. Насколько отпустила инструмент и куда ушла (оси корпуса). */
    public final float[] free = new float[2];
    public final float[][] hand = new float[2][3];
    /** Палочка или микрофон в кисти: на сколько повернулись и как высоко подброшены. */
    public final float[] twirl = new float[2], fly = new float[2];
    /** Ступни: сдвиг вбок, высота над полом, сдвиг вперёд-назад; и насколько разведены колени. */
    public final float[][] foot = new float[2][3];
    public float knees;

    public void clear() {
        lift = slide = spin = tx = ty = tz = hx = hz = neck = orbit = out = flip = knees = 0;
        for (int i = 0; i < 2; i++) {
            free[i] = twirl[i] = fly[i] = 0;
            for (int k = 0; k < 3; k++) hand[i][k] = foot[i][k] = 0;
        }
    }

    void hand(int i, float w, float x, float y, float z) {
        free[i] = w;
        hand[i][0] = x;
        hand[i][1] = y;
        hand[i][2] = z;
    }

    void foot(int i, float x, float up, float z) {
        foot[i][0] = x;
        foot[i][1] = up;
        foot[i][2] = z;
    }

    /** Все числа подряд — для проверок. */
    public float[] all() {
        return new float[]{lift, slide, spin, tx * 10, ty * 10, tz * 10, hx * 10, hz * 10, neck * 10, orbit, out, flip * 10, knees * 10, free[0] * 10, free[1] * 10, twirl[0], twirl[1], fly[0], fly[1],
            foot[0][0], foot[0][1], foot[0][2], foot[1][0], foot[1][1], foot[1][2]};
    }
}
