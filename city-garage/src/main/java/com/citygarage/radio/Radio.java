package com.citygarage.radio;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Радио одной машины. Что и когда играет, решает сервер, поэтому все вокруг слышат одно и то же место песни. */
public final class Radio {
    /** Как часто вместо следующей песни звучит реклама и вторая подряд. */
    private static final float AD = 0.34F, MORE = 0.2F;
    private static final Random RND = new Random();

    private final CarEntity car;
    private boolean on, empty, forAd;
    private int volume = 70, seq, wait, asked, ads, touched, spot = -1;
    private String station = "", last = "";
    @Nullable private UUID dj;
    private String djName = "";
    private Net.Item now = Net.Item.NONE, next = Net.Item.NONE;
    private long at, stamp;
    private final List<String> bag = new ArrayList<>();
    /** Что играло: последняя — нынешняя. */
    private final Deque<Net.Item> past = new ArrayDeque<>();
    /** Какую запись эфира мы уже показали. */
    private int aired = -1;

    public Radio(CarEntity car) { this.car = car; }

    public boolean on() { return on; }
    public Net.Item now() { return now; }

    // ---------------------------------------------------------------- такт
    public void tick() {
        if (!on) return;
        if (Air.is(station)) {
            live(false);
            return;
        }
        long t = Util.getMillis(), d = t - stamp;
        stamp = t;
        at += d > 2000 ? 50 : d;                                             // игру ставили на паузу
        if (asked > 0) asked--;
        if (wait > 0) {                                                      // ждём ответа от хозяина музыки
            if (--wait == 0) start(melody());
            return;
        }
        if (now.kind() == 0 || at >= now.ms() + 250) advance(false);
        else if (next.kind() == 0 && asked == 0 && at > 1500 && now.ms() - at > 1500) ask(roll());
    }

    /** Встроенная станция: играет то, что в эфире, с того же места. */
    private void live(boolean fresh) {
        Air a = Air.of(station);
        Net.Item i = a.now(car.level().getServer());
        at = a.at();
        if (!fresh && a.number() == aired) return;
        aired = a.number();
        now = i;
        next = Net.Item.NONE;
        wait = asked = ads = 0;
        seq++;
        send();
    }

    private static boolean ad(Net.Item i) {
        Clips.Clip c = i.kind() == 1 ? Clips.ALL.get(i.key()) : null;
        return i.kind() == 3 || c != null && !c.music();
    }

    /** Прозвучит ли сейчас реклама: случайно, но не больше двух подряд. */
    private boolean roll() { return ads < 2 && RND.nextFloat() < (ads == 0 ? AD : MORE); }

    /** Дальше. Если рекламу пропустили кнопкой, следом точно песня. */
    private void advance(boolean skip) {
        boolean was = skip && ad(now);
        if (next.kind() != 0 && !(was && ad(next))) {
            start(next);
            return;
        }
        look(!was && roll());
    }

    /** Замолчать и спросить, что дальше. */
    private void look(boolean ad) {
        if (Air.is(station)) {
            live(true);
            return;
        }
        next = Net.Item.NONE;
        if (now.kind() != 0) {
            now = Net.Item.NONE;
            seq++;
        }
        ask(ad);
        if (wait == 0) wait = 50;
        send();
    }

    /** Мелодия самого мода: когда музыки в папке нет. Пока не прозвучат все, повторов нет. */
    private Net.Item melody() {
        if (bag.isEmpty()) {
            bag.addAll(Clips.melodies());
            Collections.shuffle(bag, RND);
            if (bag.size() > 1 && bag.get(bag.size() - 1).equals(now.key())) bag.add(0, bag.remove(bag.size() - 1));
        }
        return own(bag.isEmpty() ? "" : bag.remove(bag.size() - 1));
    }

    private static Net.Item own(String id) {
        Clips.Clip c = Clips.ALL.get(id);
        return c == null ? Net.Item.NONE : Clips.item(c);
    }

    private void start(Net.Item item) {
        if (ad(item)) ads++;
        else {
            ads = 0;
            if (item.kind() != 0) {
                past.addLast(item);
                if (past.size() > 40) past.removeFirst();
            }
            if (item.kind() == 2) last = item.key();
        }
        now = item;
        if (next.kind() != 0 && next.key().equals(item.key())) next = Net.Item.NONE;
        at = 0;
        wait = asked = 0;
        stamp = Util.getMillis();
        seq++;
        send();
    }

    // ---------------------------------------------------------------- песни игрока
    @Nullable
    private ServerPlayer host() {
        var list = car.level().getServer().getPlayerList();
        ServerPlayer p = dj == null ? null : list.getPlayer(dj);
        if (p != null) return p;
        for (Entity e : car.getPassengers()) if (e instanceof ServerPlayer s) {
            host(s);
            return s;
        }
        return null;
    }

    private void host(ServerPlayer p) {
        dj = p.getUUID();
        djName = p.getGameProfile().getName();
    }

    private void ask(boolean ad) {
        asked = 100;
        forAd = ad;
        ServerPlayer p = host();
        if (p == null) wait = Math.max(wait, 1);                             // спросить некого — сыграет мелодия мода
        else PacketDistributor.sendToPlayer(p, new Net.Ask(car.getId(), ad, station, last, car.level().getServer().getPlayerCount() > 1 ? Net.MAX_SONG : Integer.MAX_VALUE));
    }

    /** Пришла запись: ответ на вопрос или песня, выбранная на экране магнитолы. */
    public static void song(ServerPlayer p, Net.Song v) {
        CarEntity c = null;
        for (ServerLevel l : p.server.getAllLevels()) if (l.getEntity(v.car()) instanceof CarEntity e) c = e;
        if (c == null || c.kind().bike != null) return;
        Radio r = c.radio();
        Net.Item s = clean(v.song());
        if (v.now()) {
            if (p.getVehicle() != c || s.kind() != 2) return;
            r.host(p);
            r.on = true;
            r.empty = false;
            if (Air.is(r.station)) r.station = "";
            r.next = Net.Item.NONE;
            Relay.offer(p, s);
            r.start(s);
            return;
        }
        if (!p.getUUID().equals(r.dj) || !r.on || Air.is(r.station) || r.asked == 0 || r.forAd != v.ad()) return;
        if (v.ad() && !ad(s) || !v.ad() && s.kind() != 2) s = Net.Item.NONE;
        if (s.kind() == 0) {
            if (v.ad()) {                                                    // рекламы нет — тогда песню
                r.ads = 9;
                r.ask(false);
                return;
            }
            r.empty = true;
            r.asked = 0;
            r.station = Air.STATIONS.get(0);                                 // своей музыки нет — включаем городскую волну
            r.live(true);
            return;
        } else if (!v.ad()) r.empty = false;
        r.asked = 0;
        if (s.kind() >= 2) Relay.offer(p, s);
        if (r.wait > 0) r.start(s);
        else {
            r.next = s;
            r.send();
        }
    }

    /** Чужим словам не верим: записи мода берём свои, у файлов проверяем размер и длину. */
    private static Net.Item clean(Net.Item s) {
        if (s.kind() == 1) return own(s.key());
        if (s.kind() != 2 && s.kind() != 3 || s.key().isEmpty() || s.ms() < 1000 || s.size() <= 0) return Net.Item.NONE;
        return new Net.Item(s.kind(), s.key(), cut(s.title()), cut(s.artist()), Math.min(s.ms(), 6 * 3600_000), s.size());
    }

    private static String cut(String s) {
        s = s.replace("§", "").strip();
        return s.length() > 90 ? s.substring(0, 90) : s;
    }

    // ---------------------------------------------------------------- кнопки
    public void key(ServerPlayer p, Net.Key v) {
        switch (v.what()) {
            case Net.POWER -> {
                boolean want = v.arg() != 0;
                touch(p, 0);
                if (on == want) return;
                on = want;
                Vec3 q = car.position();
                car.level().playSound(null, q.x, q.y + 0.9, q.z, CityGarage.RADIO_ON.get(), SoundSource.NEUTRAL, 0.7F, on ? 1F : 0.8F);
                wait = asked = ads = 0;
                stamp = Util.getMillis();
                if (on) {
                    host(p);
                    look(false);
                } else {
                    now = next = Net.Item.NONE;
                    seq++;
                    send();
                }
            }
            case Net.VOLUME -> {
                touch(p, 0);
                volume = Math.max(0, Math.min(100, v.arg()));
                send();
            }
            case Net.TOUCH -> touch(p, Math.max(0, Math.min(8, v.arg())));
            case Net.STATION -> {
                touch(p, 1);
                station = v.s().startsWith(Air.FM) && !Air.is(v.s()) ? "" : v.s();
                host(p);
                next = Net.Item.NONE;
                asked = 0;
                if (on && v.arg() == 0) look(false);
                else send();
            }
            case Net.NEXT -> {
                touch(p, Air.is(station) ? 1 : 7);
                if (on && !wave(1)) advance(true);
            }
            case Net.PREV -> {
                touch(p, Air.is(station) ? 1 : 7);
                if (on && !wave(-1)) back();
            }
            default -> {}
        }
    }

    /** В прямом эфире песню не пропустить: стрелки переключают волну. */
    private boolean wave(int d) {
        if (!Air.is(station)) return false;
        station = Air.beside(station, d);
        live(true);
        return true;
    }

    /** Назад: сначала к началу песни, потом — к прошлой. */
    private void back() {
        if (past.isEmpty()) return;
        if (!ad(now) && at < 4000 && past.size() > 1) past.removeLast();
        Net.Item i = past.removeLast();
        ServerPlayer p = host();
        if (i.kind() == 2 && p != null) Relay.offer(p, i);
        start(i);
    }

    /** Все рядом видят, как рука тянется к кнопке. */
    private void touch(ServerPlayer p, int what) {
        if (spot == what && car.tickCount - touched < 6 && car.tickCount >= touched) return;
        spot = what;
        touched = car.tickCount;
        car.level().broadcastEntityEvent(car, (byte) (CarEntity.TOUCH + (car.left(p) ? 0 : 16) + what));
    }

    // ---------------------------------------------------------------- рассылка и запись
    private Net.RadioState state() { return new Net.RadioState(car.getId(), on, volume, station, seq, now, (int) at, next, djName, empty); }
    private void send() { if (!car.level().isClientSide) PacketDistributor.sendToPlayersTrackingEntity(car, state()); }
    public void show(ServerPlayer p) { PacketDistributor.sendToPlayer(p, state()); }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Volume", volume);
        t.putString("Station", station);
        return t;
    }

    public void load(CompoundTag t) {
        volume = Math.max(0, Math.min(100, t.getInt("Volume")));
        station = t.getString("Station");
    }
}
