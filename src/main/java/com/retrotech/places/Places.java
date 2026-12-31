package com.retrotech.places;

import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Музыкальные места на сервере. Хранит их и файлы песен в папке мира retrotech/places. Кто где стоит и что слышит,
 * решает клиент сам, поэтому работы здесь почти нет: раздать файл тому, у кого его ещё нет, и раз в секунду глянуть на часы.
 */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class Places {
    private static final int MAX_PLACES = 100;
    private static final long MAX_TOTAL = 1L << 30;
    private static final int KEEP = 48 << 20;

    private static final Map<Integer, Place> ALL = new LinkedHashMap<>();
    private static final Map<UUID, String> ALLOWED = new LinkedHashMap<>();
    /** Песни, которые целиком лежат на диске: ключ — размер. */
    private static final Map<String, Integer> FILES = new HashMap<>();
    private static final Set<Integer> OPEN = new HashSet<>();
    private static Path root;
    private static boolean dirty;
    private static int tick;

    /** Песня, которую присылает игрок: по одной за раз. */
    private static final class Upload {
        String key;
        byte[] data;
        int have;
        /** Файлов, которых у игрока не нашлось: больше не просим. */
        final Set<String> none = new HashSet<>();
    }

    private static final class Load {
        final String key;
        int off;
        Load(String key) { this.key = key; }
    }

    private static final Map<UUID, Upload> UPS = new HashMap<>();
    private static final Map<UUID, Load> LOADS = new HashMap<>();
    /** Песни, которые сейчас раздаются, — в памяти; null — ещё читается. */
    private static final LinkedHashMap<String, byte[]> CACHE = new LinkedHashMap<>(16, 0.75F, true);

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RetroTech-places");
        t.setDaemon(true);
        return t;
    });

    // ---------------------------------------------------------------- права
    private static boolean boss(ServerPlayer p) { return p.hasPermissions(2) || p.server.isSingleplayerOwner(p.getGameProfile()); }
    private static boolean can(ServerPlayer p) { return boss(p) || ALLOWED.containsKey(p.getUUID()); }
    private static boolean may(ServerPlayer p, Place o) { return boss(p) || can(p) && o.owner.equals(p.getUUID()); }

    private static long clock() { return System.currentTimeMillis(); }

    private static void send(ServerPlayer p, CustomPacketPayload v) { PacketDistributor.sendToPlayer(p, v); }

    private static void all(ServerPlayer p) {
        List<PlaceNet.Friend> f = new ArrayList<>();
        if (boss(p)) ALLOWED.forEach((id, n) -> f.add(new PlaceNet.Friend(id, n)));
        send(p, new PlaceNet.All(clock(), can(p), boss(p), f, ALL.values().stream().map(Place::copy).toList()));
    }

    private static void tell(Place o) { PacketDistributor.sendToAllPlayers(new PlaceNet.One(clock(), o.copy())); }

    // ---------------------------------------------------------------- правки
    static void save(ServerPlayer p, Place v) {
        Place old = ALL.get(v.id);
        if (!can(p) || v.id <= 0 || old != null && !may(p, old) || p.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION, v.dim)) == null) {
            all(p);                                                           // у клиента устарело — вернуть как есть
            return;
        }
        if (old == null && ALL.size() >= MAX_PLACES) {
            send(p, new PlaceNet.Oops("many"));
            all(p);
            return;
        }
        v = v.copy();
        v.clean();
        if (v.name.isEmpty()) v.name = old != null ? old.name : "Музыка";
        v.owner = old != null ? old.owner : p.getUUID();
        v.ownerName = old != null ? old.ownerName : p.getGameProfile().getName();
        long now = clock();
        Place.Now was = old == null ? null : old.now(now);
        v.base = old != null ? old.base : now;
        v.songs = checked(v.songs);
        boolean list = old == null || old.shuffle != v.shuffle || !old.songs.equals(v.songs);
        if (old != null && !old.on && v.on) v.base = now;                      // включили — с начала
        else if (list) {
            if (was != null) v.seat(now, was.song().key(), was.ms());
            else v.base = now;
        }
        ALL.put(v.id, v);
        dirty = true;
        tell(v);
        sweep();
        for (Upload u : UPS.values()) u.none.clear();
        ask(p);
    }

    private static List<Place.Song> checked(List<Place.Song> l) {
        List<Place.Song> o = new ArrayList<>(l.size());
        for (Place.Song s : l) o.add(s.ready(FILES.getOrDefault(s.key(), -1) == s.size()));
        return o;
    }

    static void act(ServerPlayer p, int id, int what) {
        Place o = ALL.get(id);
        if (o == null || !may(p, o)) return;
        if (what == PlaceNet.Act.DELETE) {
            ALL.remove(id);
            OPEN.remove(id);
            dirty = true;
            PacketDistributor.sendToAllPlayers(new PlaceNet.Gone(id));
            sweep();
            return;
        }
        long now = clock();
        Place.Now n = o.now(now);
        if (n == null) return;
        o.base -= what == PlaceNet.Act.NEXT ? n.song().length() - n.ms() : -(n.ms() + (n.ms() < 4000 ? 1 : 0));
        if (what == PlaceNet.Act.PREV && n.ms() < 4000) {                      // только началась — значит, хотят ту, что была до неё
            Place.Now b = o.now(now);
            if (b != null) o.base += b.ms();
        }
        tell(o);
    }

    static void allow(ServerPlayer p, PlaceNet.Friend who, boolean yes) {
        if (!boss(p)) return;
        if (yes && ALLOWED.size() < 200) ALLOWED.put(who.id(), who.name());
        else if (!yes) ALLOWED.remove(who.id());
        dirty = true;
        for (ServerPlayer o : p.server.getPlayerList().getPlayers()) if (boss(o) || o.getUUID().equals(who.id())) all(o);
    }

    // ---------------------------------------------------------------- песни на сервер
    /** Каких файлов не хватает местам этого игрока: просим первый. */
    private static void ask(ServerPlayer p) {
        Upload u = UPS.computeIfAbsent(p.getUUID(), k -> new Upload());
        if (u.key != null && wanted(u.key)) return;
        u.key = null;
        u.data = null;
        long sum = 0;
        for (int s : FILES.values()) sum += s;
        for (Place o : ALL.values()) if (o.owner.equals(p.getUUID()) || boss(p)) for (Place.Song s : o.songs) {
            if (s.ready() || u.none.contains(s.key()) || busy(s.key())) continue;
            if (sum + s.size() > MAX_TOTAL) {
                send(p, new PlaceNet.Oops("full"));
                return;
            }
            u.key = s.key();
            u.data = new byte[s.size()];
            u.have = 0;
            send(p, new PlaceNet.Want(s.key(), s.size(), s.title()));
            return;
        }
        send(p, new PlaceNet.Want("", 0, ""));
    }

    private static boolean busy(String key) { return UPS.values().stream().anyMatch(u -> key.equals(u.key)); }
    private static boolean wanted(String key) { return ALL.values().stream().anyMatch(o -> o.songs.stream().anyMatch(s -> s.key().equals(key) && !s.ready())); }

    static void up(ServerPlayer p, PlaceNet.Up c) {
        Upload u = UPS.get(p.getUUID());
        if (u == null || !c.key().equals(u.key) || u.data == null) return;
        if (c.off() < 0) {
            u.none.add(u.key);
            u.key = null;
            ask(p);
            return;
        }
        if (c.off() != u.have || c.data().length > u.data.length - u.have) return;
        System.arraycopy(c.data(), 0, u.data, u.have, c.data().length);
        u.have += c.data().length;
        if (u.have < u.data.length) return;
        byte[] d = u.data;
        String key = u.key;
        u.data = null;                                                       // ключ ещё занят, пока файл пишется
        Path dir = root;
        MinecraftServer srv = p.server;
        IO.execute(() -> {
            boolean ok = false;
            try {
                CRC32 crc = new CRC32();
                crc.update(d);
                if (key.equals(Integer.toHexString(d.length) + "-" + Long.toHexString(crc.getValue())) && d.length > 4 && d[0] == 'O' && d[1] == 'g' && d[2] == 'g' && d[3] == 'S') {
                    Files.createDirectories(dir.resolve("songs"));
                    Path t = dir.resolve("songs").resolve(key + ".tmp");
                    Files.write(t, d);
                    Files.move(t, dir.resolve("songs").resolve(key + ".ogg"), StandardCopyOption.REPLACE_EXISTING);
                    ok = true;
                }
            } catch (IOException e) {
                LogUtils.getLogger().warn("Music places: cannot store a song: {}", e.toString());
            }
            boolean good = ok;
            srv.execute(() -> stored(p, u, key, d.length, good));
        });
    }

    private static void stored(ServerPlayer p, Upload u, String key, int size, boolean ok) {
        if (root == null) return;
        if (key.equals(u.key)) u.key = null;
        if (ok) {
            FILES.put(key, size);
            long now = clock();
            for (Place o : ALL.values()) if (o.songs.stream().anyMatch(s -> s.key().equals(key))) {
                Place.Now was = o.now(now);
                o.songs = checked(o.songs);
                if (was != null) o.seat(now, was.song().key(), was.ms());
                else o.base = now;
                tell(o);
            }
            sweep();
        } else u.none.add(key);
        if (UPS.get(p.getUUID()) == u) ask(p);
    }

    /** Файлы, которые больше ни в одном месте не нужны, удаляются. */
    private static void sweep() {
        Set<String> live = new HashSet<>();
        for (Place o : ALL.values()) for (Place.Song s : o.songs) live.add(s.key());
        Path dir = root;
        for (Iterator<String> i = FILES.keySet().iterator(); i.hasNext(); ) {
            String k = i.next();
            if (live.contains(k)) continue;
            i.remove();
            CACHE.remove(k);
            IO.execute(() -> {
                try {
                    Files.deleteIfExists(dir.resolve("songs").resolve(k + ".ogg"));
                } catch (IOException ignored) {
                    // останется лишний файл — уберём в другой раз
                }
            });
        }
    }

    // ---------------------------------------------------------------- песни игрокам
    static void need(ServerPlayer p, String key) {
        if (!FILES.containsKey(key)) {
            LOADS.remove(p.getUUID());
            return;
        }
        LOADS.put(p.getUUID(), new Load(key));
        if (CACHE.containsKey(key)) return;
        CACHE.put(key, null);
        Path f = root.resolve("songs").resolve(key + ".ogg");
        MinecraftServer srv = p.server;
        IO.execute(() -> {
            byte[] d;
            try {
                d = Files.readAllBytes(f);
            } catch (IOException e) {
                d = new byte[0];
            }
            byte[] got = d;
            srv.execute(() -> {
                if (!CACHE.containsKey(key)) return;
                if (got.length == 0) CACHE.remove(key);
                else CACHE.put(key, got);
                trim(key);
            });
        });
    }

    private static void trim(String fresh) {
        long sum = 0;
        for (byte[] b : CACHE.values()) if (b != null) sum += b.length;
        for (Iterator<Map.Entry<String, byte[]>> i = CACHE.entrySet().iterator(); i.hasNext() && sum > KEEP; ) {
            var n = i.next();
            if (n.getValue() == null || n.getKey().equals(fresh) || LOADS.values().stream().anyMatch(l -> l.key.equals(n.getKey()))) continue;
            sum -= n.getValue().length;
            i.remove();
        }
    }

    // ---------------------------------------------------------------- такт
    @SubscribeEvent
    public static void tick(ServerTickEvent.Post e) {
        MinecraftServer server = e.getServer();
        if (!LOADS.isEmpty()) for (Iterator<Map.Entry<UUID, Load>> i = LOADS.entrySet().iterator(); i.hasNext(); ) {
            var n = i.next();
            Load l = n.getValue();
            ServerPlayer p = server.getPlayerList().getPlayer(n.getKey());
            if (p == null || !CACHE.containsKey(l.key)) {
                i.remove();
                continue;
            }
            byte[] d = CACHE.get(l.key);
            if (d == null) continue;
            for (int k = server.isSingleplayer() ? 8 : 1; k > 0 && l.off < d.length; k--) {     // в своём мире — быстрее: сети нет
                int len = Math.min(PlaceNet.CHUNK, d.length - l.off);
                send(p, new PlaceNet.Down(l.key, d.length, l.off, Arrays.copyOfRange(d, l.off, l.off + len)));
                l.off += len;
            }
            if (l.off >= d.length) i.remove();
        }
        if (++tick % 20 != 0 || ALL.isEmpty() && !dirty) return;
        long day = server.overworld().getDayTime();
        for (Place o : ALL.values()) {                                       // место открылось по часам — музыка с начала
            if (o.always() || !o.on) continue;
            if (!o.open(day)) OPEN.remove(o.id);
            else if (OPEN.add(o.id)) {
                o.base = clock();
                tell(o);
            }
        }
        if (dirty && tick % 100 == 0) store();
        if (tick % 1200 == 0 && LOADS.isEmpty()) CACHE.values().removeIf(b -> b != null);
    }

    // ---------------------------------------------------------------- диск
    private static void store() {
        if (root == null) return;
        dirty = false;
        CompoundTag t = new CompoundTag();
        ListTag l = new ListTag();
        for (Place o : ALL.values()) l.add(o.save());
        t.put("places", l);
        ListTag a = new ListTag();
        ALLOWED.forEach((id, n) -> {
            CompoundTag q = new CompoundTag();
            q.putUUID("id", id);
            q.putString("name", n);
            a.add(q);
        });
        t.put("allowed", a);
        Path dir = root;
        IO.execute(() -> {
            try {
                Files.createDirectories(dir);
                Path f = dir.resolve("places.dat"), n = dir.resolve("places.tmp");
                NbtIo.writeCompressed(t, n);
                if (Files.exists(f)) Files.move(f, dir.resolve("places.bak"), StandardCopyOption.REPLACE_EXISTING);
                Files.move(n, f, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                LogUtils.getLogger().warn("Music places: cannot save: {}", e.toString());
            }
        });
    }

    private static CompoundTag read(Path f) {
        try {
            return Files.exists(f) ? NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap()) : null;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("Music places: {} is damaged: {}", f.getFileName(), e.toString());
            return null;
        }
    }

    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        reset();
        root = e.getServer().getWorldPath(LevelResource.ROOT).resolve("retrotech/places");
        if (!Files.isDirectory(root)) return;
        try (Stream<Path> s = Files.isDirectory(root.resolve("songs")) ? Files.list(root.resolve("songs")) : Stream.empty()) {
            for (Path f : s.toList()) {
                String n = f.getFileName().toString();
                if (n.endsWith(".ogg")) FILES.put(n.substring(0, n.length() - 4), (int) Files.size(f));
                else if (n.endsWith(".tmp")) Files.deleteIfExists(f);
            }
        } catch (IOException x) {
            LogUtils.getLogger().warn("Music places: cannot list the songs: {}", x.toString());
        }
        CompoundTag t = read(root.resolve("places.dat"));
        if (t == null) t = read(root.resolve("places.bak"));
        if (t == null) return;                                               // мест нет или файл не читается: песни не трогаем
        ListTag l = t.getList("places", Tag.TAG_COMPOUND);
        for (int i = 0; i < l.size(); i++) {
            Place o = Place.load(l.getCompound(i));
            if (o == null) continue;
            o.songs = checked(o.songs);
            o.base = clock();
            ALL.put(o.id, o);
        }
        ListTag a = t.getList("allowed", Tag.TAG_COMPOUND);
        for (int i = 0; i < a.size(); i++) if (a.getCompound(i).hasUUID("id")) ALLOWED.put(a.getCompound(i).getUUID("id"), a.getCompound(i).getString("name"));
        sweep();
    }

    private static void reset() {
        ALL.clear();
        ALLOWED.clear();
        FILES.clear();
        OPEN.clear();
        UPS.clear();
        LOADS.clear();
        CACHE.clear();
        dirty = false;
        root = null;
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        if (dirty) store();
        reset();
        try {
            IO.submit(() -> {}).get(20, TimeUnit.SECONDS);                    // дождаться записи
        } catch (Exception ignored) {
            // не успели — останется прежняя копия
        }
    }

    @SubscribeEvent
    public static void joined(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        all(p);
        if (can(p)) ask(p);
    }

    @SubscribeEvent
    public static void left(PlayerEvent.PlayerLoggedOutEvent e) {
        UPS.remove(e.getEntity().getUUID());
        LOADS.remove(e.getEntity().getUUID());
    }

    private Places() {}
}
