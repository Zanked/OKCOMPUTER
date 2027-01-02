package com.citygarage.item;

import com.citygarage.Kind;
import net.minecraft.world.item.DyeColor;

/** Пять расцветок у «Шмеля» и по четыре у велосипеда и мотоцикла. Номер — номер красителя: кузов, второй цвет (у «Шмеля» полосы) и отделка салона. */
public final class Paint {
    public static final int WHITE = 0, SKY = 3, YELLOW = 4, MINT = 5, PINK = 6, RED = 14, BLACK = 15;
    public static final int[] ALL = {YELLOW, RED, WHITE, BLACK, SKY};
    /** Машины прошлых версий: каждый цвет становится ближайшим. */
    private static final int[] NEAR = {WHITE, YELLOW, RED, SKY, YELLOW, YELLOW, RED, BLACK, WHITE, SKY, BLACK, SKY, RED, BLACK, RED, BLACK};
    private static final int[][] SETS = new int[16][], BICYCLE = new int[16][], MOTORCYCLE = new int[16][], PUMP = new int[16][];
    private static final int[] VELOS = {MINT, PINK, SKY, YELLOW}, MOTOS = {RED, BLACK, SKY, WHITE};

    static {
        SETS[YELLOW] = new int[]{0xF6B82E, 0x2C2B36, 0xF6B82E};
        SETS[RED] = new int[]{0xC4282A, 0xE6E2D8, 0xCE3030};
        SETS[WHITE] = new int[]{0xE8E6E0, 0x3458A4, 0x3460B4};
        SETS[BLACK] = new int[]{0x2E2E36, 0x545460, 0xCE3030};
        SETS[SKY] = new int[]{0x6CB2DC, 0xECE8DE, 0x6CB2DC};
        BICYCLE[MINT] = new int[]{0x86BEA6, 0xFAEED6, 0xC48058};
        BICYCLE[PINK] = new int[]{0xE8A0A8, 0xFAEED6, 0xC48058};
        BICYCLE[SKY] = new int[]{0x72ACCE, 0xFAEED6, 0x9E6448};
        BICYCLE[YELLOW] = new int[]{0xECBE62, 0xFAEED6, 0x9E6448};
        MOTORCYCLE[RED] = new int[]{0xCC5248, 0xFAEED6, 0x805646};
        MOTORCYCLE[BLACK] = new int[]{0x565464, 0xE8965C, 0x965446};
        MOTORCYCLE[SKY] = new int[]{0x6A9EC0, 0xFAEED6, 0x6E4C44};
        PUMP[RED] = new int[]{0xD64A42, 0xD64A42, 0xD64A42};
        PUMP[YELLOW] = new int[]{0xD64A42, 0xF8BE46, 0xF8BE46};
        PUMP[SKY] = new int[]{0x5696B4, 0x5696B4, 0x5696B4};
        PUMP[MINT] = new int[]{0x84BEA4, 0xFAEED6, 0xFAEED6};
        MOTORCYCLE[WHITE] = new int[]{0xEEE6D4, 0x7CB4A0, 0x96624A};
    }

    /** Наборы по имени модели: кузов, второй цвет, отделка. */
    public static int[][] sets(String mesh) {
        return switch (mesh) {
            case "bicycle" -> BICYCLE;
            case "motorcycle" -> MOTORCYCLE;
            case "azs" -> PUMP;
            default -> SETS;
        };
    }

    /** Какие краски бывают у этой машины. */
    public static int[] all(Kind k) { 
        return switch (k) {
            case BICYCLE -> VELOS;
            case MOTORCYCLE -> MOTOS;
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
