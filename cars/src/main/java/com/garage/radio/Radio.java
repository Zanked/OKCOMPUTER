package com.garage.radio;

import com.garage.Garage;
import com.garage.entity.CarEntity;
import com.garage.net.Net;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
    /** Через сколько песен вставка: никогда, иногда, часто. */
    private static final int[] EVERY = {Integer.MAX_VALUE, 3, 1};
    private static final Random RND = new Random();

    private final CarEntity car;
    private boolean on, empty, again;
    private int volume = 70, talk = 1, seq, songs, wait, asked;
    private String station = "", last = "";
    @Nullable private UUID dj;
    private String djName = "";
    private Net.Item now = Net.Item.NONE, next = Net.Item.NONE;
    private long at, stamp;
    private final Deque<String> queue = new ArrayDeque<>();
    private final Map<String, List<String>> bags = new HashMap<>();

    public Radio(CarEntity car) { this.car = car; }

    public boolean on() { return on; }
    public Net.Item now() { return now; }

    // ---------------------------------------------------------------- такт
    public void tick() {
        if (!on) return;
        long t = Util.getMillis(), d = t - stamp;
        stamp = t;
        at += d > 2000 ? 50 : d;                                             // игру ставили на паузу
        if (asked > 0) asked--;
        if (wait > 0) {                                                      // ждём песню от хозяина музыки
            if (--wait == 0) fallback();
            return;
        }
        if (now.kind() == 0 || at >= now.ms() + 250) advance();
        else if (next.kind() == 0 && asked == 0 && (!empty || again) && at > 1500 && now.ms() - at > 1500) ask();
    }

    private void advance() {
        if (queue.isEmpty() && songs >= EVERY[talk]) talkBreak();
        if (!queue.isEmpty()) {
            clip(queue.poll());
            return;
        }
        if (next.kind() == 2) {
            play(next);
            return;
        }
        if (empty) {
            again = true;                                                    // вдруг музыку уже положили — спросим к следующему разу
            fallback();
            return;
        }
        if (now.kind() != 0) {
            now = Net.Item.NONE;
            seq++;
        }
        asked = 0;
        ask();
        wait = 50;
        send();
    }

    /** Вставка: заставка, реклама и ещё что-нибудь — новости, погода, пробки или ведущий. */
    private void talkBreak() {
        songs = 0;
        queue.add(draw("заставка"));
        queue.add(draw("реклама"));
        int r = RND.nextInt(10);
        if (r < 4) queue.add(draw("новости"));
        else if (r < 6) queue.add(weather());
        else if (r < 7) queue.add(draw("дороги"));
        else if (r < 9) queue.add(draw("ведущий"));
        if (RND.nextInt(3) == 0) queue.add(draw("реклама"));
        queue.removeIf(String::isEmpty);
    }

    private String weather() {
        var l = car.level();
        String id = l.isThundering() ? "w_thunder" : l.isRaining() ? "w_rain" : l.isNight() ? "w_night" : "w_clear";
        return Clips.ALL.containsKey(id) ? id : "";
    }

    /** Следующая запись этого вида; пока не прозвучат все, повторов нет. */
    private String draw(String kind) {
        List<String> bag = bags.computeIfAbsent(kind, k -> new ArrayList<>());
        if (bag.isEmpty()) {
            bag.addAll(Clips.of(kind));
            Collections.shuffle(bag, RND);
        }
        return bag.isEmpty() ? "" : bag.remove(bag.size() - 1);
    }

    private void clip(String id) {
        Clips.Clip c = Clips.ALL.get(id);
        if (c != null) start(new Net.Item(1, c.id(), c.title(), "Редстоун ФМ", c.ms(), 0));
    }

    /** Музыки в папке нет — играют мелодии самого мода. */
    private void fallback() {
        wait = 0;
        songs++;
        clip(draw("музыка"));
    }

    private void play(Net.Item song) {
        songs++;
        last = song.key();
        next = Net.Item.NONE;
        asked = 0;
        start(song);
    }

    private void start(Net.Item item) {
        now = item;
        at = 0;
        wait = 0;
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

    private void ask() {
        if (asked > 0) return;
        asked = 100;
        again = false;
        ServerPlayer p = host();
        if (p == null) return;
        PacketDistributor.sendToPlayer(p, new Net.Ask(car.getId(), station, last, car.level().getServer().getPlayerCount() > 1 ? Net.MAX_SONG : Integer.MAX_VALUE));
    }

    /** Пришла песня: ответ на вопрос или выбор прямо в окне радио. */
    public static void song(ServerPlayer p, Net.Song v) {
        CarEntity c = null;
        for (ServerLevel l : p.server.getAllLevels()) if (l.getEntity(v.car()) instanceof CarEntity e) c = e;
        if (c == null) return;
        Radio r = c.radio();
        Net.Item s = v.song();
        boolean ok = !s.key().isEmpty() && s.ms() > 1000 && s.size() > 0;
        if (v.now()) {
            if (p.getVehicle() != c || !ok) return;
            r.host(p);
            r.on = true;
            r.empty = false;
            r.queue.clear();
            Net.Item item = clean(s);
            Relay.offer(p, item);
            r.play(item);
            return;
        }
        if (!p.getUUID().equals(r.dj) || !r.on) return;
        if (!ok) {
            r.empty = true;
            if (r.wait > 0) r.fallback();
            else r.send();
            return;
        }
        r.empty = false;
        r.next = clean(s);
        Relay.offer(p, r.next);
        if (r.wait > 0) r.play(r.next);
        else r.send();
    }

    private static Net.Item clean(Net.Item s) { return new Net.Item(2, s.key(), cut(s.title()), cut(s.artist()), Math.min(s.ms(), 6 * 3600_000), s.size()); }

    private static String cut(String s) {
        s = s.replace("§", "").strip();
        return s.length() > 90 ? s.substring(0, 90) : s;
    }

    // ---------------------------------------------------------------- кнопки
    public void key(ServerPlayer p, Net.Key v) {
        switch (v.what()) {
            case Net.POWER -> {
                on = v.arg() != 0;
                Vec3 at = car.position();
                car.level().playSound(null, at.x, at.y + 0.9, at.z, Garage.RADIO_ON.get(), SoundSource.NEUTRAL, 0.7F, on ? 1F : 0.8F);
                queue.clear();
                now = next = Net.Item.NONE;
                wait = asked = 0;
                seq++;
                stamp = Util.getMillis();
                if (on) {
                    host(p);
                    empty = false;
                    songs = 0;
                    if (talk > 0) queue.add(draw("заставка"));               // пока звучит заставка, песня успевает дойти до друзей
                    queue.removeIf(String::isEmpty);
                }
                send();
            }
            case Net.VOLUME -> {
                volume = Math.max(0, Math.min(100, v.arg()));
                send();
            }
            case Net.TALK -> {
                talk = Math.max(0, Math.min(2, v.arg()));
                if (talk == 0) queue.clear();
                send();
            }
            case Net.STATION -> {
                station = v.s();
                host(p);
                empty = false;
                next = Net.Item.NONE;
                if (on && v.arg() == 0) skip();
                else send();
            }
            case Net.NEXT -> {
                if (on) skip();
            }
            default -> {}
        }
    }

    private void skip() {
        queue.clear();
        if (songs >= EVERY[talk] && now.kind() == 1) songs = 0;
        now = Net.Item.NONE;
        seq++;
        wait = 0;
        int keep = songs;
        songs = 0;                                                           // «дальше» — это сразу песня, а не реклама
        advance();
        songs = Math.max(songs, Math.min(keep + (now.kind() == 2 ? 1 : 0), 3));
    }

    // ---------------------------------------------------------------- рассылка и запись
    private Net.RadioState state() { return new Net.RadioState(car.getId(), on, volume, talk, station, seq, now, (int) at, next, djName, empty); }
    private void send() { if (!car.level().isClientSide) PacketDistributor.sendToPlayersTrackingEntity(car, state()); }
    public void show(ServerPlayer p) { PacketDistributor.sendToPlayer(p, state()); }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putInt("Volume", volume);
        t.putInt("Talk", talk);
        t.putString("Station", station);
        return t;
    }

    public void load(CompoundTag t) {
        volume = Math.max(0, Math.min(100, t.getInt("Volume")));
        talk = Math.max(0, Math.min(2, t.getInt("Talk")));
        station = t.getString("Station");
    }
}
