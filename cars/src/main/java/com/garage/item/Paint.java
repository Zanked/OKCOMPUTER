package com.garage.item;

import com.garage.Kind;
import net.minecraft.world.item.DyeColor;

/** Восемь расцветок у первых трёх машин и по четыре у остальных. Номер — номер красителя: кузов, второй цвет (у «Шмеля» полосы, у остальных крыша или борт) и отделка салона. */
public final class Paint {
    public static final int WHITE = 0, SKY = 3, YELLOW = 4, MINT = 5, PINK = 6, NIGHT = 10, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, PINK, SKY, MINT, NIGHT, WHITE, BLACK};
    /** Машины прошлых версий: каждый цвет становится ближайшим. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, MINT, PINK, BLACK, WHITE, SKY, NIGHT, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][], PLAIN = new int[16][], VELO = new int[16][], MOTO = new int[16][], BARON = new int[16][], BIZON = new int[16][], PUMP = new int[16][];
    private static final int[] VELOS = {MINT, PINK, SKY, YELLOW}, MOTOS = {RED, BLACK, SKY, WHITE}, BARONS = {WHITE, BLACK, RED, MINT}, BIZONS = {YELLOW, RED, SKY, BLACK};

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
        BARON[WHITE] = new int[]{0xFFF8EE, 0xFFFAF2, 0xF0E4CE};
        BARON[BLACK] = new int[]{0x504E5E, 0xEEDFC0, 0xB0584E};
        BARON[RED] = new int[]{0xB2545A, 0xF2E4C6, 0xC89064};
        BARON[MINT] = new int[]{0x90C2AC, 0xFAEED6, 0xC48058};
        BIZON[YELLOW] = new int[]{0xFABE48, 0xFCF2DE, 0x787084};
        BIZON[RED] = new int[]{0xD85E52, 0xFCF2DE, 0x787084};
        BIZON[SKY] = new int[]{0x6CA4CC, 0xFCF2DE, 0x787084};
        BIZON[BLACK] = new int[]{0x565464, 0xFCF2DE, 0xC07C54};
        PUMP[RED] = new int[]{0xD64A42, 0xD64A42, 0xD64A42};
        PUMP[YELLOW] = new int[]{0xD64A42, 0xF8BE46, 0xF8BE46};
        PUMP[SKY] = new int[]{0x5696B4, 0x5696B4, 0x5696B4};
        PUMP[MINT] = new int[]{0x84BEA4, 0xFAEED6, 0xFAEED6};
        MOTO[WHITE] = new int[]{0xEEE6D4, 0x7CB4A0, 0x96624A};
    }

    /** Наборы по имени модели: кузов, второй цвет, отделка. */
    public static int[][] sets(String mesh) {
        return switch (mesh) {
            case "car" -> SETS;
            case "velo" -> VELO;
            case "moto" -> MOTO;
            case "baron" -> BARON;
            case "bizon" -> BIZON;
            case "azs" -> PUMP;
            default -> PLAIN;
        };
    }

    /** Какие краски бывают у этой машины. */
    public static int[] all(Kind k) { 
        return switch (k) {
            case VELO -> VELOS;
            case MOTO -> MOTOS;
            case BARON -> BARONS;
            case BIZON -> BIZONS;
            default -> ALL;
        };
    }

    /** Есть ли такая краска. */
    public static boolean has(Kind k, int id) { return id >= 0 && id < 16 && sets(k.mesh)[id] != null; }
    public static int clamp(Kind k, int id) { return has(k, id) ? id : all(k) == ALL && id >= 0 && id < 16 ? NEAR[id] : k.paint; }
    public static int body(Kind k, int id) { return sets(k.mesh)[id][0]; }
    public static String name(int id) { return DyeColor.byId(id).getName(); }

    private Paint() {}
}
