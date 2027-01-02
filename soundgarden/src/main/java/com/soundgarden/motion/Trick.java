package com.soundgarden.motion;

import com.soundgarden.music.Hit;

/**
 * Трюки на сцене. Каждый — кривые от времени: начинается и кончается ровно обычной позой, а посередине есть миг,
 * который должен попасть в долю (приземлился, ударил, поймал). Время внутри трюка своё, его растягивают под темп песни.
 */
public final class Trick {
    public static final int JUMP = 0, MILL = 1, SPIN = 2, KNEES = 3, HERO = 4, BEHIND = 5, TWIRL = 6, TOSS = 7, CROSS = 8, BOTH = 9, MIC = 10, TURN = 11, SLAM = 12, GLISS = 13, FIST = 14,
        /** Прыжок живого игрока: в воздух его поднимает сама игра. */
        LEAP = 15, COUNT = 16;
    public static final String[] NAMES = {"jump", "mill", "spin", "knees", "hero", "behind", "twirl", "toss", "cross", "both", "mic", "turn", "slam", "gliss", "fist", "jump"};
    private static final int[] LEN = {1200, 1500, 1400, 3000, 2400, 3400, 1300, 1400, 1750, 1300, 1350, 1100, 1350, 1400, 1700, 960},
        AT = {860, 1100, 1090, 430, 460, 760, 1060, 1000, 430, 1060, 950, 860, 800, 860, 420, 640};
    /** Кому какой по силам. */
    private static final int[] WHO = {1 | 2 | 8, 1 | 2, 1 | 2, 1 | 2 | 8, 1 | 2, 1 | 2, 4, 4, 4, 4, 8, 8 | 16, 16, 16, 16, 1 | 2 | 8};

    /** Сколько длится и когда в нём главный миг, мс при обычной скорости. */
    public static int length(int kind) { return LEN[kind]; }
    public static int accent(int kind) { return AT[kind]; }

    public static boolean fits(int kind, int inst) { return kind >= 0 && kind < COUNT && inst >= Hit.GUITAR && inst <= Hit.KEYS && (WHO[kind] >> inst & 1) != 0; }

    /** Какой рукой ударник в этот миг занят: 1 — правая, 2 — левая, 3 — обе. */
    public static int busy(int kind, float t) { return t < 0 || t > LEN[kind] - 150 ? 0 : kind == TWIRL || kind == TOSS ? 1 : kind == BOTH || kind == CROSS ? 3 : 0; }

    /** Трюк по стрелке: 0 — вверх, 1 — влево, 2 — вправо, 3 — вниз; shift — второй набор гитариста. -1 — такого нет. */
    public static int key(int inst, int arrow, boolean shift) {
        return switch (inst) {
            case Hit.GUITAR, Hit.BASS -> shift && arrow == 0 ? HERO : shift && arrow == 3 ? BEHIND : new int[]{LEAP, MILL, SPIN, KNEES}[arrow];
            case Hit.DRUMS -> new int[]{CROSS, TWIRL, TOSS, BOTH}[arrow];
            case Hit.VOICE -> new int[]{LEAP, MIC, TURN, KNEES}[arrow];
            case Hit.KEYS -> new int[]{SLAM, GLISS, TURN, FIST}[arrow];
            default -> -1;
        };
    }

    /** Во сколько раз растянуть трюк, чтобы главный миг лёг на половину доли: wait — мс до ближайшей такой половины, half — её длина. */
    public static float fit(int kind, double wait, double half) {
        if (kind == LEAP || half < 90 || half > 900) return 1;
        double a = AT[kind];
        if (half > a * 0.7) half /= 2;                                     // медленная песня, короткий трюк — можно и в четверть доли
        wait %= half;
        while (wait < a * 0.78) wait += half;
        return (float) (wait / a);
    }

    /** То же, когда о доле известно заранее: главный миг на ней, а начало — на целой половине доли до неё. */
    public static float grid(int kind, double half) {
        double a = AT[kind], k = Math.max(1, Math.round(a / half)) * half / a;
        return k < 0.66 || k > 1.5 ? 1 : (float) k;
    }

    // ---------------------------------------------------------------- кривые
    /** Ступенька 0..1 между a и b: скорость и ускорение на краях нулевые. */
    private static float step(float t, float a, float b) {
        float u = Math.max(0, Math.min(1, (t - a) / (b - a)));
        return u * u * u * (u * (u * 6 - 15) + 10);
    }

    /** Поднялось между a и b, опустилось между c и d. */
    private static float hold(float t, float a, float b, float c, float d) { return step(t, a, b) - step(t, c, d); }

    /** Дуга броска 0..1..0. */
    private static float arc(float t, float a, float b) {
        float u = (t - a) / (b - a);
        return u <= 0 || u >= 1 ? 0 : 4 * u * (1 - u);
    }

    private static float sin(double x) { return (float) Math.sin(x); }
    private static float cos(double x) { return (float) Math.cos(x); }
    private static float mix(float a, float b, float k) { return a + (b - a) * k; }
    private static final float TAU = (float) (Math.PI * 2);

    /** Поза трюка kind в миг t (мс своего времени). variant — разновидность, чтобы двое рядом не были одинаковы. */
    public static void at(int kind, int variant, float t, Act o) {
        o.clear();
        if (kind < 0 || kind >= COUNT || t <= 0 || t >= LEN[kind]) return;
        switch (kind) {
            case JUMP -> jump(variant, t, o);
            case LEAP -> leap(variant, t, o);
            case MILL -> mill(t, o);
            case SPIN -> spin(t, o);
            case KNEES -> {
                float d = hold(t, 110, 430, 2400, 2900), back = hold(t, 240, 680, 2250, 2700);
                o.lift = -4.2F * d;
                o.slide = 6 * hold(t, 90, 620, 2350, 2950);
                o.tx = -0.50F * back + 0.14F * hold(t, 60, 220, 260, 480);
                o.hx = -0.12F * back;
                o.neck = 0.55F * back;
                o.knees = 0.30F * d;
                o.foot(0, -1.0F * d, 2.2F * d, 6.5F * d);
                o.foot(1, 1.0F * d, 2.2F * d, 6.5F * d);
                o.hand(1, back, 12, -1.5F, -3);                            // левая нужна только вокалисту: гитарист держит гриф
            }
            case HERO -> {
                float w = hold(t, 120, 460, 1750, 2300), up = hold(t, 540, 880, 1500, 1980);
                o.tx = -0.27F * w;
                o.hx = -0.34F * w;
                o.neck = w;
                o.lift = -0.9F * w;
                o.foot(0, -1.2F * w, 0, -3.6F * w);
                o.foot(1, 1.2F * w, 0, 2.2F * w);
                o.hand(0, up, -9, -9, -3);
            }
            case BEHIND -> {
                float w = hold(t, 120, 620, 2700, 3300);
                o.flip = hold(t, 180, 760, 2520, 3120);
                o.neck = -0.79F * o.flip;
                o.tx = 0.15F * w;
                o.hx = 0.24F * w;
                o.lift = -0.7F * w;
                o.foot(0, -1.5F * w, 0, 0);
                o.foot(1, 1.5F * w, 0, 0);
            }
            case TWIRL, BOTH -> {
                for (int i = 0; i < (kind == BOTH ? 2 : 1); i++) {
                    float d = i == 0 ? -1 : 1;
                    o.hand(i, hold(t, 0, 270, 960, 1240), 11.5F * d, -11, -6);
                    o.twirl[i] = 3 * TAU * step(t, 170, 1010);
                }
                o.hz = (kind == BOTH ? 0 : 0.10F) * hold(t, 60, 300, 900, 1200);
                o.hx = -0.14F * hold(t, 60, 300, 900, 1200);
            }
            case TOSS -> {
                float dip = hold(t, 180, 300, 320, 430);
                o.hand(0, hold(t, 0, 260, 1060, 1350), -10.5F, -10.5F + 3 * dip, -7);
                o.fly[0] = 17 * arc(t, 340, 1000);
                o.twirl[0] = 2 * TAU * Math.max(0, Math.min(1, (t - 340) / 660));
                o.hx = -0.42F * hold(t, 260, 520, 860, 1120);
                o.hz = 0.10F * hold(t, 260, 520, 860, 1120);
            }
            case CROSS -> {
                float w = hold(t, 0, 400, 1300, 1700), click = hold(t, 430, 520, 530, 620) + hold(t, 760, 850, 860, 950);
                o.hand(0, w, 3.6F - 3 * click, -14, -6);
                o.hand(1, w, -3.6F + 3 * click, -14, -6.6F);
                o.tx = -0.10F * w;
                o.hx = -0.22F * w;
            }
            case MIC -> {
                float dip = hold(t, 120, 260, 290, 420), w = hold(t, 0, 240, 1050, 1320);
                o.hand(0, w, -6.5F, 5 + 2.5F * dip, -9);
                o.fly[0] = 19 * arc(t, 300, 950);
                o.twirl[0] = 2 * TAU * Math.max(0, Math.min(1, (t - 300) / 650));
                o.hx = -0.36F * hold(t, 280, 500, 780, 1050);
                o.hand(1, 0.85F * hold(t, 120, 360, 900, 1250), 10, 3, -5);
            }
            case TURN -> {
                float w = hold(t, 40, 240, 820, 1080);
                o.spin = TAU * step(t, 140, 860);
                o.lift = -1.4F * hold(t, 0, 150, 160, 280) + 3.2F * arc(t, 300, 740) - 1.2F * hold(t, 740, 830, 850, 1060);
                for (int i = 0; i < 2; i++) o.foot(i, 0, i == 0 ? 2.5F * arc(t, 320, 720) : 0, 2.5F * (i == 0 ? 1 : -0.4F) * hold(t, 240, 480, 560, 820));
                o.hand(0, w, -10, 5, -5);
                o.hand(1, w, 10, 5, -5);
            }
            case SLAM -> {
                float up = hold(t, 0, 380, 610, 800), down = hold(t, 690, 810, 860, 1250);
                o.hand(0, up, -8, -10, -5);
                o.hand(1, up, 8, -10, -5);
                o.tx = -0.18F * up + 0.20F * down;
                o.hx = -0.30F * up + 0.28F * down;
                o.lift = -1.0F * down;
            }
            case GLISS -> {
                float along = step(t, 120, 800), fling = step(t, 740, 960), w = hold(t, 0, 200, 1050, 1350);
                o.hand(0, w, mix(mix(8, -9.5F, along), -12, fling), mix(KEYS_Y - 1.2F, -7, fling), mix(KEYS_Z + 2.4F, -5, fling));
                float lean = hold(t, 0, 280, 800, 1250);
                o.ty = mix(0.24F, -0.26F, along) * lean;
                o.tz = mix(0.10F, -0.12F, along) * lean;
                o.hz = -0.10F * lean;
            }
            case FIST -> {
                float w = hold(t, 0, 330, 1300, 1650), pump = 0.5F + 0.5F * cos((t - 420) / 420 * Math.PI * 2);
                o.hand(0, w, -6.2F, -6.5F - 3 * pump, -4);
                o.hx = 0.16F * w * pump - 0.10F * w;
                o.tz = 0.07F * w;
            }
            default -> {}
        }
    }

    /** Клавиатура на полу перед музыкантом: её середина и высота клавиш. */
    public static final float KEYS_Z = -11.4F, KEYS_Y = 24 - 14.9F;

    /** Присел, взлетел, приземлился на долю. Поджать обе ноги или развести, как ножницы. */
    private static void jump(int variant, float t, Act o) {
        float fall = Math.max(0, Math.min(1, (t - 190) / 110)), crouch = step(t, 0, 180) * (1 - fall * fall), air = arc(t, 300, 860), land = hold(t, 860, 935, 945, 1180);
        o.lift = -2.6F * crouch + 9.5F * air - 2.4F * land;
        legs(variant, hold(t, 300, 480, 680, 860), o);
        o.tx = 0.24F * crouch - 0.16F * hold(t, 300, 480, 640, 860) + 0.20F * land;
        o.hx = -0.18F * hold(t, 300, 480, 640, 860) + 0.16F * land;
        o.neck = 0.42F * hold(t, 260, 480, 640, 880);
        o.knees = 0.16F * (crouch + land);
        o.hand(1, 0.9F * hold(t, 240, 470, 640, 900), 10, -6, -3);       // вокалист вскидывает руку
    }

    private static void leap(int variant, float t, Act o) {
        float w = hold(t, 0, 230, 400, 620), land = hold(t, 600, 690, 700, 940);
        o.lift = -2.2F * land;
        legs(variant, w, o);
        o.tx = -0.14F * w + 0.18F * land;
        o.hx = 0.14F * land - 0.12F * w;
        o.neck = 0.42F * w;
        o.knees = 0.16F * land;
        o.hand(1, 0.9F * w, 10, -6, -3);
    }

    private static void legs(int variant, float w, Act o) {
        if (variant % 2 == 0) {
            o.foot(0, -0.8F * w, 5.0F * w, 5.5F * w);
            o.foot(1, 0.8F * w, 4.2F * w, 5.0F * w);
        } else {
            o.foot(0, -0.6F * w, 3.4F * w, -7.0F * w);
            o.foot(1, 0.6F * w, 4.0F * w, 6.5F * w);
        }
    }

    /** Правая рука описывает два полных круга и на втором бьёт по струнам. Круг начинается и кончается у самых струн. */
    private static void mill(float t, Act o) {
        float u = Math.max(0, Math.min(1, (t - 110) / 990)), a = 2 * TAU * (float) Math.pow(u, 1.6), phi = 0.46F - a, far = sin(a / 2), x = 0.16F - 0.46F * far * far, r = 10.5F / (float) Math.sqrt(1 + x * x);
        o.hand(0, hold(t, 50, 230, 1015, 1120), -5 + x * r, 2 + cos(phi) * r, -sin(phi) * r);
        float w = hold(t, 40, 260, 1250, 1480), hit = hold(t, 1040, 1130, 1150, 1440);
        o.lift = -1.0F * w - 0.6F * hit;
        o.foot(0, -1.7F * w, 0, 0);
        o.foot(1, 1.7F * w, 0, 0);
        o.knees = 0.12F * w;
        o.tz = 0.09F * hold(t, 60, 300, 900, 1120);
        o.tx = -0.10F * hold(t, 60, 300, 900, 1090) + 0.18F * hit;
        o.hx = 0.20F * hit;
        o.neck = 0.18F * hold(t, 60, 300, 1000, 1300);
    }

    /** Гитара облетает вокруг корпуса на ремне; руки отпускают её, расходятся в стороны и ловят. */
    private static void spin(float t, Act o) {
        o.orbit = TAU * step(t, 170, 1090);
        o.out = step(t, 190, 470) - step(t, 800, 1080);
        float way = step(t, 120, 480);
        o.hand(0, hold(t, 110, 330, 890, 1080), mix(-9, -12, way), mix(9, -2, way), mix(-5, -1.5F, way));
        o.hand(1, hold(t, 90, 320, 900, 1085), 12, -2.5F, -2);
        o.ty = -0.20F * sin(o.orbit) * o.out;
        o.tz = 0.05F * sin(o.orbit) * o.out;
        float w = hold(t, 40, 280, 1100, 1380);
        o.lift = -0.9F * w;
        o.foot(0, -1.2F * w, 0, 0);
        o.foot(1, 1.2F * w, 0, 0);
        o.hz = 0.10F * hold(t, 200, 500, 800, 1080);
    }

    private Trick() {}
}
