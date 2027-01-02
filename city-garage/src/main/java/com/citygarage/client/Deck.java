package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.entity.CarSolid;
import com.citygarage.net.Net;
import com.citygarage.radio.Air;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Приёмник одной машины на этом компьютере: держит место в песне и включает звук, когда машина рядом. */
final class Deck {
    private static final Map<Integer, Deck> ALL = new HashMap<>();
    private static final double NEAR = 56;

    Net.RadioState state;
    long changed;
    private double at;
    private long stamp, retry;
    private int seq = -1;
    private RadioSound sound;
    private int seen;
    /** Только что настроились на волну: песня всплывает из шипения. */
    private boolean tuned;

    static Deck of(CarEntity c) { return ALL.get(c.getId()); }

    static void state(Net.RadioState s) {
        Deck d = ALL.computeIfAbsent(s.car(), k -> new Deck());
        boolean fresh = d.state == null || d.seq != s.seq();
        if (fresh) d.tuned = Air.is(s.station()) && s.on() && (d.state == null || !d.state.on() || !s.station().equals(d.state.station()));
        d.state = s;
        if (fresh || Math.abs(d.at - s.at()) > 1500) d.at = s.at();
        d.stamp = Util.getMillis();
        if (fresh) {
            d.seq = s.seq();
            d.changed = d.stamp;
            d.retry = 0;
            d.hush();
        }
        if (s.on() && s.dj().equals(Minecraft.getInstance().getUser().getName())) Songs.load();
    }

    static void clear() {
        for (Deck d : ALL.values()) d.hush();
        ALL.clear();
    }

    /** Раз в такт: машины, которых больше нет, замолкают. */
    static void sweep() {
        if (Minecraft.getInstance().isPaused()) return;
        for (Iterator<Deck> i = ALL.values().iterator(); i.hasNext(); ) {
            Deck d = i.next();
            if (++d.seen > 5) d.hush();
            if (d.seen > 600) i.remove();
        }
    }

    private void hush() {
        if (sound != null) sound.cancel();
        sound = null;
    }

    int at() { return (int) at; }
    boolean playing() { return state != null && state.on() && state.now().kind() != 0; }
    boolean loading() { return playing() && sound == null && state.now().kind() >= 2 && Songs.file(state.now().key()) == null; }

    private float left, right;
    private long knobs;

    /** Куда повёрнуты ручки: громкость и станция, 0..1; доезжают плавно. */
    float knob(boolean station) {
        long t = Util.getMillis();
        float k = 1 - (float) Math.exp(-Math.min(200, t - knobs) / 70F);
        if (!station) {
            knobs = t;
            left += ((state == null ? 0 : state.volume() / 100F) - left) * k;
            right += ((state == null ? 0 : Math.max(0, Songs.stations.indexOf(state.station())) % 9 / 8F) - right) * k;
        }
        return station ? right : left;
    }

    void tick(CarEntity c) {
        seen = 0;
        long t = Util.getMillis(), dt = t - stamp;
        stamp = t;
        at += dt > 2000 ? 50 : dt;
        Minecraft mc = Minecraft.getInstance();
        if (!playing() || mc.player == null) {
            hush();
            return;
        }
        Net.Item now = state.now();
        double dist = c.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition());
        if (dist > NEAR * NEAR) {
            hush();
            return;
        }
        if (dist < 20 * 20 && c.tickCount % 20 == 0) mc.getMusicManager().stopPlaying();
        if (sound != null && sound.dead(mc)) {
            sound = null;
            retry = t + 700;
        }
        if (sound == null && t >= retry && at < now.ms() - 400) {
            Source s = source(now);
            if (s != null) {
                sound = new RadioSound(c, this, s, now.kind() >= 2 ? 1F : 1.12F, tuned);
                tuned = false;
                mc.getSoundManager().play(sound);
            }
        }
        if (now.kind() >= 2 && Songs.file(now.key()) == null) Songs.need(now);
        Net.Item n = state.next();
        if (n.kind() >= 2 && Songs.file(n.key()) == null && (now.kind() < 2 || Songs.file(now.key()) != null || Songs.blob(now.key()) != null && Songs.blob(now.key()).full())) Songs.need(n);
    }

    /** Откуда читать звук. partial — файл ещё идёт от друга. */
    record Source(Loader load, Songs.Blob partial) {}
    interface Loader { byte[] get() throws IOException; }

    private Source source(Net.Item i) {
        if (i.kind() == 1) return new Source(() -> {
            try (InputStream in = Deck.class.getResourceAsStream("/assets/" + CityGarage.ID + "/radio/" + i.key().replaceAll("[^a-z0-9_]", "") + ".ogg")) {
                if (in == null) throw new IOException("no clip " + i.key());
                return in.readAllBytes();
            }
        }, null);
        java.nio.file.Path file = Songs.file(i.key());
        if (file != null) return new Source(() -> Files.readAllBytes(file), null);
        Songs.Blob b = Songs.blob(i.key());
        if (b == null) return null;
        if (b.full()) return new Source(() -> b.data, null);
        return at < 20_000 && b.have > 160_000 + (long) i.size() * at / i.ms() ? new Source(() -> b.data, b) : null;      // начало уже есть: играем, пока остальное едет
    }

    /** Где стоит звук относительно слушателя (вправо, вверх, назад). Своя машина звучит ровно, куда бы ни смотрела камера. */
    static Vec3 place(CarEntity c, double y, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() == c) return Vec3.ZERO;
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 d = CarSolid.world(c, 0, y, z).subtract(cam.getPosition());
        Vector3f l = cam.getLeftVector(), u = cam.getUpVector(), f = cam.getLookVector();
        return new Vec3(-(d.x * l.x + d.y * l.y + d.z * l.z), d.x * u.x + d.y * u.y + d.z * u.z, -(d.x * f.x + d.y * f.y + d.z * f.z));
    }

    /** Как плохо ловит волна: 0 — чисто, 1 — одно шипение. Песни с диска не портятся никогда. */
    float noise(CarEntity c) {
        if (state == null || !Air.is(state.station())) return 0;
        Level l = c.level();
        if (!l.dimensionType().hasSkyLight()) return 0.45F;
        BlockPos p = BlockPos.containing(c.getX(), c.getY() + 1, c.getZ());
        float n = Mth.clamp((7 - l.getBrightness(LightLayer.SKY, p)) / 7F, 0, 1) * 0.42F;            // тоннель, подземная стоянка
        return l.isThundering() ? Math.max(n, 0.10F) : n;
    }

    /** Насколько звук глухой: 0 — в салоне, 1 — снаружи при закрытых дверях. */
    static float muffle(CarEntity c) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getVehicle() == c) return 0;
        return 1 - 0.75F * Math.max(c.doorL, c.doorR);
    }
}
