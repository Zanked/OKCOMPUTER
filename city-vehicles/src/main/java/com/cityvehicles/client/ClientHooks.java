package com.cityvehicles.client;

import com.cityvehicles.entity.BusEntity;
import com.cityvehicles.net.Net;
import net.minecraft.client.Minecraft;

/** Точки входа пакетов на клиенте. */
public final class ClientHooks {
    public static void record(Net.Record v) { SheetClient.record(v); }
    public static void roads(Net.Roads v) { SheetClient.roads(v.roads()); }

    public static void stop(Net.StopInfo v) {
        Minecraft mc = Minecraft.getInstance();
        if (v.count() >= 0) {                                                // станция метро
            if (mc.screen instanceof StationScreen s && s.at(v.pos())) s.update(v);
            else mc.setScreen(new StationScreen(v));
        } else if (mc.screen instanceof StopScreen s && s.at(v.pos())) s.update(v);
        else mc.setScreen(new StopScreen(v));
    }

    public static void route(Net.RouteInfo v) { Minecraft.getInstance().setScreen(new RouteScreen(v)); }

    public static void kiosk(Net.KioskState v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof KioskScreen s && s.at(v.pos())) s.update(v);
        else if (v.result() == Net.K_OPEN && mc.level != null && KioskCam.open(mc.level, v.pos())) mc.setScreen(v.metro() ? new MetroKioskScreen(v) : new KioskScreen(v));
    }

    public static void cine(Net.Cine v) { RideCam.command(v); }

    public static void taxi(net.minecraft.nbt.CompoundTag t) {
        if (t == null) return;
        if (t.getBoolean("sign")) Minecraft.getInstance().setScreen(new PlaceScreen(t));
        else TaxiPhone.set(t);
    }

    public static void say(net.minecraft.network.chat.Component c) { RideHud.say(c.getString()); }

    public static void track(Net.BusTrack v) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.getEntity(v.bus()) instanceof BusEntity b) b.clientTrack(v.track());
    }

    public static boolean recording() { return SheetClient.recording; }

    private ClientHooks() {}
}
