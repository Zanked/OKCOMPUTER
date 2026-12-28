package com.garage.item;

import net.minecraft.world.item.DyeColor;

/** Пять расцветок: жёлтая, красная, белая, чёрная и голубая. Номер — номер красителя: кузов, полосы и отделка салона. */
public final class Paint {
    private static final int WHITE = 0, SKY = 3, YELLOW = 4, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, WHITE, BLACK, SKY};
    /** Машины прошлых версий: каждый цвет становится ближайшим из пяти. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, YELLOW, RED, BLACK, WHITE, SKY, BLACK, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][];

    static {
        SETS[YELLOW] = new int[]{0xF6B82E, 0x2C2B36, 0xF6B82E};
        SETS[RED] = new int[]{0xC4282A, 0xE6E2D8, 0xCE3030};
        SETS[WHITE] = new int[]{0xE8E6E0, 0x3458A4, 0x3460B4};
        SETS[BLACK] = new int[]{0x2E2E36, 0x545460, 0xCE3030};
        SETS[SKY] = new int[]{0x6CB2DC, 0xECE8DE, 0x6CB2DC};
    }

    public static final int DEFAULT = YELLOW;

    /** Есть ли такая краска. */
    public static boolean has(int id) { return id >= 0 && id < 16 && NEAR[id] == id; }
    public static int clamp(int id) { return id >= 0 && id < 16 ? NEAR[id] : DEFAULT; }
    public static int body(int id) { return SETS[id][0]; }
    public static int stripes(int id) { return SETS[id][1]; }
    public static int accent(int id) { return SETS[id][2]; }
    public static String name(int id) { return DyeColor.byId(id).getName(); }

    private Paint() {}
}
