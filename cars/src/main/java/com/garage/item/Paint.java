package com.garage.item;

import net.minecraft.world.item.DyeColor;

/** Семь расцветок. Номер — номер красителя: кузов, полосы и отделка салона. */
public final class Paint {
    private static final int WHITE = 0, SKY = 3, YELLOW = 4, MINT = 5, NIGHT = 10, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, SKY, MINT, NIGHT, WHITE, BLACK};
    /** Машины прошлых версий: каждый цвет становится ближайшим. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, MINT, RED, BLACK, WHITE, SKY, NIGHT, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][];

    static {
        SETS[YELLOW] = new int[]{0xFCC454, 0xFCF2D8, 0x86769C};
        SETS[RED] = new int[]{0xE05852, 0xFCF2D8, 0xECC48C};
        SETS[SKY] = new int[]{0x68B0DE, 0xFCF2D8, 0xE6765C};
        SETS[MINT] = new int[]{0x80CCB0, 0xFCF2D8, 0xE6765C};
        SETS[NIGHT] = new int[]{0x6A6294, 0xFABE6E, 0xF4AA60};
        SETS[WHITE] = new int[]{0xF0ECE2, 0x5E98CE, 0x5E98CE};
        SETS[BLACK] = new int[]{0x4A4858, 0xE25C54, 0xE25C54};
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
