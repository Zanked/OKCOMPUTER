package com.garderob.client;

import net.minecraft.client.resources.language.I18n;

final class Ui {
    static String tr(String key, Object... args) { return I18n.get(key, args); }
    private Ui() {}
}
