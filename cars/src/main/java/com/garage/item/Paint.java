package com.garage.item;

import net.minecraft.world.item.DyeColor;

/** Шестнадцать расцветок — по одной на краситель: кузов, полосы и отделка салона. */
public final class Paint {
    private static final int[][] SETS = {
            {0xE8E6E0, 0x3458A4, 0x3460B4}, {0xE87422, 0x282730, 0xE87422}, {0xBA3E8C, 0xEEE8E2, 0xDC60AA}, {0x6CB2DC, 0xECE8DE, 0x6CB2DC},
            {0xF6B82E, 0x2C2B36, 0xF6B82E}, {0x94C838, 0x282730, 0x94C838}, {0xEC98B2, 0xEEE8E2, 0xEC98B2}, {0x5C606A, 0xCE3430, 0xCE3430},
            {0xB0B4BE, 0x30303A, 0xC83C36}, {0x288C92, 0xE4D6B4, 0x46B4B4}, {0x64409C, 0xC4B0E2, 0x966ED2}, {0x2654B0, 0xE6E2D8, 0x4682DC},
            {0x704832, 0xE0C8A0, 0xC48C54}, {0x265E3E, 0xE2CEA0, 0xD6B05C}, {0xC4282A, 0xE6E2D8, 0xCE3030}, {0x2E2E36, 0x545460, 0xCE3030}};

    public static final int DEFAULT = DyeColor.YELLOW.getId();

    public static int clamp(int id) { return id >= 0 && id < SETS.length ? id : DEFAULT; }
    public static int body(int id) { return SETS[id][0]; }
    public static int stripes(int id) { return SETS[id][1]; }
    public static int accent(int id) { return SETS[id][2]; }
    public static String name(int id) { return DyeColor.byId(id).getName(); }

    private Paint() {}
}
