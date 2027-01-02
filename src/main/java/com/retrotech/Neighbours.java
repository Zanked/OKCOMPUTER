package com.retrotech;

import net.neoforged.fml.ModList;

/** Соседние моды, с которыми компьютер и телефон дружат. */
public final class Neighbours {
    /** Деньги: City Coins. */
    public static final int COINS = 0;
    /** Машины: City Garage. */
    public static final int GARAGE = 1;
    /** Автобусы, метро и такси: City Vehicles. */
    public static final int VEHICLES = 2;

    private static final String[][] WHO = {{"city_coins", "com.citycoins."}, {"city_garage", "com.citygarage."}, {"city_vehicles", "com.cityvehicles."}};

    public static boolean here(int who) { return ModList.get() != null && ModList.get().isLoaded(WHO[who][0]); }
    public static String id(int who) { return WHO[who][0]; }
    public static Class<?> type(int who, String name) throws ClassNotFoundException { return Class.forName(WHO[who][1] + name); }

    private Neighbours() {}
}
