package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.net.Net;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Точки входа с общей стороны на клиент. */
public final class ClientHooks {
    public static boolean drives(CarEntity c) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && c.driver() == p;
    }

    public static void drive(CarEntity c) { Drive.tick(c, Minecraft.getInstance().player); }

    /** Смотрит ли игрок на саму машину, а не на пустой угол её рамки. */
    public static boolean aimed(CarEntity c) {
        Minecraft mc = Minecraft.getInstance();
        Entity e = mc.getCameraEntity();
        if (e == null || mc.player == null) return true;
        return CarSolid.aim(c, e.getEyePosition(1), e.getViewVector(1), mc.player.entityInteractionRange() + 1) != null;
    }

    /** Обороты, звук, дымок, радио — для каждой машины вокруг. */
    public static void around(CarEntity c) {
        float v = Math.abs(c.speed()), want = 0;
        boolean on = (c.driver() != null || c.arrives()) && !c.flag(CarEntity.FUELING) && c.kind() != com.citygarage.Kind.BICYCLE;
        if (on) {
            boolean gas = c.flag(CarEntity.GAS);
            if (c.dry() && c.tickCount % 23 == 0) c.level().playLocalSound(c.getX(), c.getY() + 0.6, c.getZ(), CityGarage.SPUTTER.get(), SoundSource.NEUTRAL, 0.5F, 0.9F + c.getRandom().nextFloat() * 0.2F, false);
            float g = v / 0.36F;
            int gear = Math.min(3, (int) g);
            float f = Math.min(1, g - gear);
            want = v < 0.03F ? gas ? 0.6F : 0.14F : (gear == 0 ? 0.18F + f * 0.72F : 0.45F + f * 0.45F) * (gas ? 1 : 0.8F);
        }
        c.rpm += (want - c.rpm) * 0.28F;
        if (c.kind() == com.citygarage.Kind.BICYCLE) Loop.bike(c);
        else EngineSound.keep(c);
        Arrival.tick(c);
        if (c.kind() == com.citygarage.Kind.BICYCLE) squeak(c, v);
        if (on && c.tickCount % 5 == 0 && v < 0.35F) {
            double[] q = c.kind().pipe;
            Vec3 p = CarSolid.world(c, q[3] == 1 && c.getRandom().nextBoolean() ? -q[0] : q[0], q[1], q[2]);
            c.level().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0.01, 0);
        }
        if (c.flag(CarEntity.HAND) && v > 0.15F && c.tickCount % 18 == 0) {
            Vec3 p = CarSolid.world(c, 0, 0.2, c.kind().wheels.b());
            c.level().playLocalSound(p.x, p.y, p.z, CityGarage.SKID.get(), SoundSource.NEUTRAL, c.kind().bike == null ? 0.55F : 0.35F, 0.92F + c.getRandom().nextFloat() * 0.16F, false);
        }
        Deck d = Deck.of(c);
        if (d != null) d.tick(c);
    }

    /** Тормоз велосипеда поскрипывает, а подножка щёлкает, когда встал и когда поехал. */
    private static void squeak(CarEntity c, float v) {
        if (c.flag(CarEntity.BRAKE) && v > 0.12F && c.tickCount % 14 == 0) c.level().playLocalSound(c.getX(), c.getY() + 0.5, c.getZ(), CityGarage.SQUEAK.get(), SoundSource.NEUTRAL, 0.10F + v * 0.5F, 0.9F + c.getRandom().nextFloat() * 0.2F, false);
        if (c.prop != c.propO && (c.propO == 0 || c.propO == 1) && c.tickCount > 5) c.level().playLocalSound(c.getX(), c.getY() + 0.2, c.getZ(), CityGarage.STAND.get(), SoundSource.NEUTRAL, 0.5F, c.propO == 0 ? 0.95F : 1.1F, false);
    }

    /** Сценка у колонки: насос, шаги заправщика и камера. */
    public static void pump(com.citygarage.block.PumpBlockEntity b) {
        if (b.flowing()) Loop.pump(b);
        Attendant.tick(b);
        Scene.tick(b);
    }

    /** Есть ли мод на деньги: по нему колонка знает, в чём показывать цену. */
    static boolean dollars() { return net.neoforged.fml.ModList.get().isLoaded("city_coins"); }

    public static void radio(Net.RadioState s) { Deck.state(s); }

    /** Сервер спрашивает, что играть дальше. */
    public static void ask(Net.Ask a) {
        if (a.ad()) {
            Ads.next(a.limit(), i -> send(a, i));
            return;
        }
        Songs.load();
        if (Songs.scanning) Songs.rescanThen(() -> answer(a));
        else if (Songs.all.isEmpty()) Songs.rescan(() -> answer(a));         // вдруг песни только что положили
        else answer(a);
    }

    private static void answer(Net.Ask a) {
        Songs.Track t = Songs.next(a.station(), a.last(), a.limit());
        send(a, t == null ? Net.Item.NONE : t.item());
    }

    private static void send(Net.Ask a, Net.Item i) { if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new Net.Song(a.car(), i, a.ad(), false)); }

    /** Чья рука тянется к магнитоле: свою двигаем сразу, не дожидаясь сервера. */
    public static boolean mine(CarEntity c, boolean left) {
        LocalPlayer p = Minecraft.getInstance().player;
        return p != null && p.getVehicle() == c && c.place(p) == (left ? 0 : 1);
    }

    public static void give(Net.Give g) { Songs.give(g.key()); }
    public static void chunk(Net.Down c) { Songs.chunk(c); }

    private ClientHooks() {}
}
