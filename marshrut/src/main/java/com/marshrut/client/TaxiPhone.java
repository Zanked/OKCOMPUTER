package com.marshrut.client;

import com.marshrut.net.Net;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.network.PacketDistributor;

/** Окошко для приложения «Такси» в телефоне из OK COMPUTER: оно берёт отсюда состояние и присылает сюда просьбы. */
public final class TaxiPhone {
    private static CompoundTag state = new CompoundTag();
    private static long version;

    static void set(CompoundTag t) {
        state = t;
        version++;
    }

    static void clear() {
        state = new CompoundTag();
        version++;
    }

    /** Последнее, что прислал сервер; пусто — ещё ничего. */
    public static CompoundTag state() { return state; }
    public static long version() { return version; }

    public static void send(CompoundTag t) { PacketDistributor.sendToServer(new Net.TaxiUp(t)); }

    /** Игрок сейчас едет: телефон может включить музыку. */
    public static boolean riding() { return RideCam.active() && RideCam.number == 0; }

    private TaxiPhone() {}
}
