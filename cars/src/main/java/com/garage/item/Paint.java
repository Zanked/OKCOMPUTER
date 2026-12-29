package com.garage.item;

import com.garage.Kind;
import net.minecraft.world.item.DyeColor;

/** Восемь расцветок у машин и по четыре у велосипеда и мотоцикла. Номер — номер красителя: кузов, второй цвет (у «Шмеля» полосы, у остальных крыша или борт) и отделка салона. */
public final class Paint {
    public static final int WHITE = 0, SKY = 3, YELLOW = 4, MINT = 5, PINK = 6, NIGHT = 10, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, PINK, SKY, MINT, NIGHT, WHITE, BLACK};
    /** Машины прошлых версий: каждый цвет становится ближайшим. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, MINT, PINK, BLACK, WHITE, SKY, NIGHT, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][], PLAIN = new int[16][], VELO = new int[16][], MOTO = new int[16][];
    private static final int[] VELOS = {MINT, PINK, SKY, YELLOW}, MOTOS = {RED, BLACK, SKY, WHITE};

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
        VELO[MINT] = new int[]{0x86BEA6, 0xFAEED6, 0xC48058};
        VELO[PINK] = new int[]{0xE8A0A8, 0xFAEED6, 0xC48058};
        VELO[SKY] = new int[]{0x72ACCE, 0xFAEED6, 0x9E6448};
        VELO[YELLOW] = new int[]{0xECBE62, 0xFAEED6, 0x9E6448};
        MOTO[RED] = new int[]{0xCC5248, 0xFAEED6, 0x805646};
        MOTO[BLACK] = new int[]{0x565464, 0xE8965C, 0x965446};
        MOTO[SKY] = new int[]{0x6A9EC0, 0xFAEED6, 0x6E4C44};
        MOTO[WHITE] = new int[]{0xEEE6D4, 0x7CB4A0, 0x96624A};
    }

    /** Наборы по имени модели: кузов, второй цвет, отделка. */
    public static int[][] sets(String mesh) {
        return switch (mesh) {
            case "car" -> SETS;
            case "velo" -> VELO;
            case "moto" -> MOTO;
            default -> PLAIN;
        };
    }

    /** Какие краски бывают у этой машины. */
    public static int[] all(Kind k) { return k == Kind.VELO ? VELOS : k == Kind.MOTO ? MOTOS : ALL; }

    /** Есть ли такая краска. */
    public static boolean has(Kind k, int id) { return id >= 0 && id < 16 && (k.bike == null ? NEAR[id] == id : sets(k.mesh)[id] != null); }
    public static int clamp(Kind k, int id) { return has(k, id) ? id : k.bike == null && id >= 0 && id < 16 ? NEAR[id] : k.paint; }
    public static int body(Kind k, int id) { return sets(k.mesh)[id][0]; }
    public static String name(int id) { return DyeColor.byId(id).getName(); }

    private Paint() {}
}
