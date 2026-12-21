package com.retrotech.api;

import net.minecraft.world.item.ItemStack;

/** Предмет-диск: его можно вставить в дисковод компьютера. Реализуют предметы аддонов. */
public interface GameDisc {
    /** Номер программы, записанной на диск (под ним она заявлена в {@link OsAddons#program}). */
    String program(ItemStack stack);

    /** Цвет корпуса 0xRRGGBB: таким край диска виден в щели дисковода. */
    default int shell(ItemStack stack) {
        return 0xF2A0C0;
    }
}
