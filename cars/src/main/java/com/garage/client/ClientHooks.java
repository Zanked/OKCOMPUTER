package com.garage.client;

import com.garage.Garage;
import com.garage.entity.CarEntity;
import com.garage.entity.CarSolid;
import com.garage.net.Net;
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
        boolean on = (c.driver() != null || c.arrives()) && c.kind() != com.garage.Kind.VELO;
        if (on) {
            boolean gas = c.flag(CarEntity.GAS);
            float g = v / 0.36F;
            int gear = Math.min(3, (int) g);
            float f = Math.min(1, g - gear);
            want = v < 0.03F ? gas ? 0.6F : 0.14F : (gear == 0 ? 0.18F + f * 0.72F : 0.45F + f * 0.45F) * (gas ? 1 : 0.8F);
        }
        c.rpm += (want - c.rpm) * 0.28F;
        EngineSound.keep(c);
        if (on && c.tickCount % 5 == 0 && v < 0.35F) {
            double[] q = c.kind().pipe;
            Vec3 p = CarSolid.world(c, q[3] == 1 && c.getRandom().nextBoolean() ? -q[0] : q[0], q[1], q[2]);
            c.level().addParticle(ParticleTypes.SMOKE, p.x, p.y, p.z, 0, 0.01, 0);
        }
        if (c.flag(CarEntity.HAND) && v > 0.15F && c.tickCount % 18 == 0) {
            Vec3 p = CarSolid.world(c, 0, 0.2, c.kind().wheels.b());
            c.level().playLocalSound(p.x, p.y, p.z, Garage.SKID.get(), SoundSource.NEUTRAL, c.kind().bike == null ? 0.55F : 0.35F, 0.92F + c.getRandom().nextFloat() * 0.16F, false);
        }
        Deck d = Deck.of(c);
        if (d != null) d.tick(c);
    }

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
