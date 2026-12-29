package com.retrotech.music;

import com.retrotech.RetroTech;
import com.retrotech.music.SpeakerNet.Song;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * «Колонка» на сервере: кто рядом с играющим компьютером или телефоном — тому говорим, что звучит, и если файла у него
 * нет, раздаём песню кусочками, взяв её у хозяина. В мире ничего не хранится. Пока никто не слушает, работы нет.
 */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class Speakers {
    /** Слышно с NEAR блоков, перестаёт — с FAR (чтобы на границе не дёргалось). */
    private static final double NEAR = 34, FAR = 42;
    private static final int KEEP = 64 << 20;

    private static final class Show {
        Song song;
        long since;
        final Set<UUID> hearing = new HashSet<>();
    }

    private static final class File {
        final int size;
        final UUID owner;
        byte[] data;
        int have;
        boolean asked;
        long used;

        File(int size, UUID owner) {
            this.size = size;
            this.owner = owner;
        }
    }

    private static final class Load {
        final String key;
        int off;

        Load(String key) {
            this.key = key;
        }
    }

    private static final Map<UUID, Show> SHOWS = new HashMap<>();
    private static final Map<String, File> FILES = new LinkedHashMap<>();
    private static final Map<UUID, Load> LOADS = new HashMap<>();
    private static long tick;

    static void play(ServerPlayer p, Song s) {
        if (!s.ok()) return;
        Show w = SHOWS.computeIfAbsent(p.getUUID(), k -> new Show());
        boolean fresh = w.song == null || w.song.seq() != s.seq() || !w.song.key().equals(s.key());
        w.song = s;
        w.since = tick;
        if (!fresh) {                                                    // только громкость
            hear(p, w, w.hearing);
            return;
        }
        File f = FILES.get(s.key());
        if (f == null || f.size != s.size() || f.have < f.size && !f.owner.equals(p.getUUID())) FILES.put(s.key(), f = new File(s.size(), p.getUUID()));
        f.used = tick;
        FILES.entrySet().removeIf(e -> e.getValue().owner.equals(p.getUUID()) && e.getValue().have < e.getValue().size && !e.getKey().equals(s.key()));      // прежнюю не докачали — уже не нужна
        trim();
        w.hearing.clear();
        look(p, w);
    }

    static void stop(ServerPlayer p) {
        hush(p.server, p.getUUID());
    }

    private static void hush(MinecraftServer server, UUID owner) {
        Show w = SHOWS.remove(owner);
        if (w == null) return;
        for (UUID id : w.hearing) {
            ServerPlayer l = server.getPlayerList().getPlayer(id);
            if (l != null) PacketDistributor.sendToPlayer(l, new SpeakerNet.Hush(owner));
        }
    }

    private static void hear(ServerPlayer owner, Show w, Iterable<UUID> to) {
        long ms = w.song.ms() + (tick - w.since) * 50;
        SpeakerNet.Hear h = new SpeakerNet.Hear(owner.getUUID(), owner.getId(), w.song.at((int) Math.min(ms, Integer.MAX_VALUE)));
        for (UUID id : to) {
            ServerPlayer l = owner.server.getPlayerList().getPlayer(id);
            if (l != null) PacketDistributor.sendToPlayer(l, h);
        }
    }

    /** Кто подошёл и кто ушёл. */
    private static void look(ServerPlayer owner, Show w) {
        Vec3 at = w.song.phone() ? owner.position() : w.song.pos().getCenter();
        if (!w.song.phone() && owner.position().distanceToSqr(at) > 12 * 12) at = owner.position();
        for (ServerPlayer l : owner.server.getPlayerList().getPlayers()) {
            if (l == owner) continue;
            UUID id = l.getUUID();
            boolean was = w.hearing.contains(id);
            double r = was ? FAR : NEAR;
            boolean now = l.level() == owner.level() && l.position().distanceToSqr(at) < r * r;
            if (now && !was) {
                w.hearing.add(id);
                hear(owner, w, List.of(id));
            } else if (!now && was) {
                w.hearing.remove(id);
                PacketDistributor.sendToPlayer(l, new SpeakerNet.Hush(owner.getUUID()));
            }
        }
    }

    // ------------------------------------------------------------------ файлы
    static void need(ServerPlayer p, String key) {
        File f = FILES.get(key);
        if (f == null || p.getUUID().equals(f.owner)) return;
        boolean hears = false;
        for (Show w : SHOWS.values()) hears |= w.song.key().equals(key) && w.hearing.contains(p.getUUID());
        if (!hears) return;
        LOADS.put(p.getUUID(), new Load(key));
        f.used = tick;
        if (f.asked) return;
        ServerPlayer owner = p.server.getPlayerList().getPlayer(f.owner);
        if (owner == null) return;
        f.asked = true;
        f.data = new byte[f.size];
        f.have = 0;
        PacketDistributor.sendToPlayer(owner, new SpeakerNet.Give(key));
    }

    static void chunk(ServerPlayer p, SpeakerNet.Chunk c) {
        File f = FILES.get(c.key());
        if (f == null || !f.asked || !p.getUUID().equals(f.owner) || c.off() != f.have || c.data().length > f.size - f.have) return;
        System.arraycopy(c.data(), 0, f.data, f.have, c.data().length);
        f.have += c.data().length;
        f.used = tick;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        tick++;
        if (SHOWS.isEmpty() && LOADS.isEmpty()) {
            if (!FILES.isEmpty() && tick % 200 == 0) trim();
            return;
        }
        MinecraftServer server = e.getServer();
        if (tick % 10 == 0) for (var i = SHOWS.entrySet().iterator(); i.hasNext(); ) {
            var n = i.next();
            ServerPlayer owner = server.getPlayerList().getPlayer(n.getKey());
            if (owner == null) i.remove();
            else look(owner, n.getValue());
        }
        for (Iterator<Map.Entry<UUID, Load>> i = LOADS.entrySet().iterator(); i.hasNext(); ) {
            var n = i.next();
            Load l = n.getValue();
            File f = FILES.get(l.key);
            ServerPlayer p = server.getPlayerList().getPlayer(n.getKey());
            if (f == null || p == null || f.data == null || l.off >= f.size) {
                i.remove();
                continue;
            }
            f.used = tick;
            int k = Math.min(SpeakerNet.DOWN, f.have - l.off);
            if (k <= 0) continue;
            PacketDistributor.sendToPlayer(p, new SpeakerNet.Down(l.key, f.size, l.off, Arrays.copyOfRange(f.data, l.off, l.off + k)));
            l.off += k;
        }
    }

    /** Песни, которые минуту никому не нужны, из памяти убираются, когда их набралось много; через десять минут — все. */
    private static void trim() {
        FILES.values().removeIf(f -> f.used < tick - 20 * 600);
        while (true) {
            long sum = 0, min = tick - 20 * 60;
            String old = null;
            for (var n : FILES.entrySet()) {
                File f = n.getValue();
                if (f.data != null) sum += f.size;
                if (f.used < min) {
                    min = f.used;
                    old = n.getKey();
                }
            }
            if (old == null || sum < KEEP && FILES.size() < 100) return;
            FILES.remove(old);
        }
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        if (e.getEntity() instanceof ServerPlayer p) hush(p.server, id);
        LOADS.remove(id);
        for (Show w : SHOWS.values()) w.hearing.remove(id);
        FILES.values().removeIf(f -> f.owner.equals(id) && f.have < f.size);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        SHOWS.clear();
        FILES.clear();
        LOADS.clear();
    }

    private Speakers() {}
}
