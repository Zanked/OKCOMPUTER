package com.garage.item;

import net.minecraft.world.item.DyeColor;

/** Восемь расцветок. Номер — номер красителя: кузов, второй цвет (у «Шмеля» полосы, у остальных крыша или борт) и отделка салона. */
public final class Paint {
    public static final int WHITE = 0, SKY = 3, YELLOW = 4, MINT = 5, PINK = 6, NIGHT = 10, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, PINK, SKY, MINT, NIGHT, WHITE, BLACK};
    /** Машины прошлых версий: каждый цвет становится ближайшим. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, MINT, PINK, BLACK, WHITE, SKY, NIGHT, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][], PLAIN = new int[16][];

    static {
        SETS[YELLOW] = new int[]{0xFCC454, 0xFCF2D8, 0x86769C};
        SETS[RED] = new int[]{0xE05852, 0xFCF2D8, 0xECC48C};
        SETS[SKY] = new int[]{0x68B0DE, 0xFCF2D8, 0xE6765C};
        SETS[MINT] = new int[]{0x80CCB0, 0xFCF2D8, 0xE6765C};
        SETS[NIGHT] = new int[]{0x6A6294, 0xFABE6E, 0xF4AA60};
        SETS[WHITE] = new int[]{0xF0ECE2, 0x5E98CE, 0x5E98CE};
        SETS[BLACK] = new int[]{0x4A4858, 0xE25C54, 0xE25C54};
        SETS[PINK] = new int[]{0xF29AB2, 0xFCF2DE, 0xE87C96};
        for (int i : ALL) PLAIN[i] = new int[]{SETS[i][0], 0xFCF2DE, SETS[i][2]};
        PLAIN[WHITE][1] = 0x8CC0E0;
        PLAIN[YELLOW][2] = 0xE8825A;
    }

    /** Есть ли такая краска. */
    public static boolean has(int id) { return id >= 0 && id < 16 && NEAR[id] == id; }
    public static int clamp(int id) { return id >= 0 && id < 16 ? NEAR[id] : YELLOW; }
    public static int body(int id) { return SETS[id][0]; }
    /** Кузов, второй цвет, отделка. */
    public static int[] set(boolean plain, int id) { return (plain ? PLAIN : SETS)[id]; }
    public static String name(int id) { return DyeColor.byId(id).getName(); }

    private Paint() {}
}
