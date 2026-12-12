package com.retrotech.block;

import net.minecraft.util.StringRepresentable;

/** Что показывает экран. ПКМ переключает по кругу. */
public enum ScreenMode implements StringRepresentable {
    OFF("off"), DESKTOP("desktop"), GAME("game"), TERMINAL("terminal");

    private final String name;
    ScreenMode(String name) { this.name = name; }

    @Override public String getSerializedName() { return name; }

    public ScreenMode next() { return values()[(ordinal() + 1) % values().length]; }

    public boolean isOn() { return this != OFF; }
}
