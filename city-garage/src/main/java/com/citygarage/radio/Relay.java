package com.citygarage.radio;

import com.citygarage.entity.CarEntity;
import com.citygarage.net.Net;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Песня лежит у хозяина музыки, а слышат её все: сервер берёт файл у него и по кусочкам раздаёт тем, кто рядом и у кого его нет.
 * Файл держится в памяти, пока нужен. Когда играешь один, здесь ничего не происходит.
 */
public final class Relay {
    private static final int KEEP = 64 << 20;

    private static final class Song {
        final int size;
        UUID owner;
        byte[] data;
        int have;
        boolean asked;
        long used;
        Song(int size, UUID owner) {
            this.size = size;
            this.owner = owner;
        }
    }

    private static final class Load {
        final String key;
        int off;
        Load(String key) { this.key = key; }
    }

    private static final Map<String, Song> SONGS = new LinkedHashMap<>();
    /** Кому что качаем: по одной песне за раз на игрока. */
    private static final Map<UUID, Load> LOADS = new HashMap<>();
    private static long tick;

    /** Хозяин сказал, что будет играть. */
    static void offer(ServerPlayer p, Net.Item s) {
        Song o = SONGS.get(s.key());
        if (o == null || o.size != s.size()) SONGS.put(s.key(), o = new Song(s.size(), p.getUUID()));
        if (o.have < o.size && !p.getUUID().equals(o.owner)) {
            o.owner = p.getUUID();
            o.have = 0;
            o.asked = false;
        }
        o.used = tick;
        trim();
    }

    /** Слушателю нужен файл. */
    public static void need(ServerPlayer p, String key) {
        Song s = SONGS.get(key);
        if (s == null || s.size > Net.MAX_SONG || p.getUUID().equals(s.owner)) return;
        Load l = LOADS.get(p.getUUID());
        if (l == null || !l.key.equals(key)) LOADS.put(p.getUUID(), new Load(key));
        s.used = tick;
        fetch(p.server, key, s);
    }

    private static void fetch(MinecraftServer server, String key, Song s) {
        if (s.asked || s.have >= s.size) return;
        ServerPlayer owner = server.getPlayerList().getPlayer(s.owner);
        if (owner == null) return;
        s.asked = true;
        s.data = new byte[s.size];
        s.have = 0;
        PacketDistributor.sendToPlayer(owner, new Net.Give(key));
    }

    /** Кусок от хозяина: только то, что просили, и строго по порядку. */
    public static void chunk(ServerPlayer p, Net.Chunk c) {
        Song s = SONGS.get(c.key());
        if (s == null || !s.asked || s.data == null || !p.getUUID().equals(s.owner) || c.off() != s.have || c.data().length > s.size - s.have) return;
        System.arraycopy(c.data(), 0, s.data, s.have, c.data().length);
        s.have += c.data().length;
        s.used = tick;
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        tick++;
        if (LOADS.isEmpty()) return;
        for (Iterator<Map.Entry<UUID, Load>> i = LOADS.entrySet().iterator(); i.hasNext(); ) {
            Map.Entry<UUID, Load> n = i.next();
            Load l = n.getValue();
            Song s = SONGS.get(l.key);
            ServerPlayer p = e.getServer().getPlayerList().getPlayer(n.getKey());
            if (s == null || p == null || s.data == null || l.off >= s.size) {
                i.remove();
                continue;
            }
            s.used = tick;
            int k = Math.min(Net.DOWN, s.have - l.off);
            if (k <= 0) continue;
            PacketDistributor.sendToPlayer(p, new Net.Down(l.key, s.size, l.off, Arrays.copyOfRange(s.data, l.off, l.off + k)));
            l.off += k;
        }
    }

    private static void trim() {
        while (true) {
            long sum = 0;
            String old = null;
            long min = tick - 20 * 60;                                       // минуту не трогали
            for (Map.Entry<String, Song> n : SONGS.entrySet()) {
                Song s = n.getValue();
                if (s.data != null) sum += s.size;
                if (s.used < min) {
                    min = s.used;
                    old = n.getKey();
                }
            }
            if (old == null || sum < KEEP && SONGS.size() < 200) return;
            SONGS.remove(old);
        }
    }

    @SubscribeEvent
    public static void track(PlayerEvent.StartTracking e) {
        if (e.getTarget() instanceof CarEntity c && c.kind().bike == null && e.getEntity() instanceof ServerPlayer p) c.radio().show(p);
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        UUID id = e.getEntity().getUUID();
        LOADS.remove(id);
        for (Song s : SONGS.values()) if (id.equals(s.owner) && s.have < s.size) s.asked = false;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        SONGS.clear();
        LOADS.clear();
    }

    private Relay() {}
}
