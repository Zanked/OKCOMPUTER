package com.retrotech;

import net.neoforged.fml.ModList;

/** Соседние моды, с которыми компьютер и телефон дружат. Они сменили имена; прошлые версии со старым именем тоже узнаём. */
public final class Neighbours {
    /** Деньги: City Coins. */
    public static final int COINS = 0;
    /** Машины: City Garage. */
    public static final int GARAGE = 1;
    /** Автобусы, метро и такси: City Vehicles. */
    public static final int VEHICLES = 2;

    private static final String[][] WHO = {
        {"city_coins", "com.citycoins.", "cash", "com.cash."},
        {"city_garage", "com.citygarage.", "garage", "com.garage."},
        {"city_vehicles", "com.cityvehicles.", "marshrut", "com.marshrut."}};

    private static int at(int who) {
        if (ModList.get() == null) return -1;
        for (int i = 0; i < 4; i += 2) if (ModList.get().isLoaded(WHO[who][i])) return i;
        return -1;
    }

    public static boolean here(int who) { return at(who) >= 0; }
    /** id, под которым мод стоит сейчас. */
    public static String id(int who) { return WHO[who][Math.max(0, at(who))]; }
    public static Class<?> type(int who, String name) throws ClassNotFoundException { return Class.forName(WHO[who][Math.max(0, at(who)) + 1] + name); }

    private Neighbours() {}
}
