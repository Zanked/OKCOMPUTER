package com.soundgarden.net;

import com.soundgarden.Soundgarden;
import com.soundgarden.music.Tune;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Своя музыка игроков на сервере: файл приходит от хозяина, один раз, и раздаётся тем, кто рядом слушает. В одиночной игре
 * ничего никуда не копируется — файл и так под рукой.
 */
public final class Files {
    private static final long STORE = 400L << 20;
    /** Кусков за такт: игроку и от игрока. */
    private static final int SPEED = 3;

    private static final class Up {
        final Tune tune;
        byte[] data;
        int got;
        long at = Util.getMillis();

        Up(Tune t) { tune = t; }
    }

    private static final class Down {
        final String id;
        final byte[] data;
        int at;

        Down(String id, byte[] d) {
            this.id = id;
            data = d;
        }
    }

    /** У кого какая музыка, кто что присылает, кому что отдаётся и кто чего ждёт. */
    private static final Map<String, Tune> KNOWN = new HashMap<>();
    private static final Map<String, UUID> OWNER = new HashMap<>();
    private static final Map<UUID, Up> UP = new HashMap<>();
    private static final Map<UUID, Down> DOWN = new HashMap<>();
    private static final Map<String, Set<UUID>> WAIT = new HashMap<>();

    public static void clear() {
        KNOWN.clear();
        OWNER.clear();
        UP.clear();
        DOWN.clear();
        WAIT.clear();
    }

    public static void gone(UUID who) {
        UP.remove(who);
        DOWN.remove(who);
        WAIT.values().forEach(s -> s.remove(who));
    }

    public static void ask(ServerPlayer p, BlockPos at, String now, int dir, boolean enter) { PacketDistributor.sendToPlayer(p, new Net.Ask(at, now, dir, enter)); }

    private static Path file(MinecraftServer s, Tune t) { return s.getWorldPath(LevelResource.ROOT).resolve("soundgarden").resolve(t.id() + (t.notes() ? ".mid" : ".ogg")); }

    /** Игрок поставил свою музыку. На настоящем сервере файл забираем сразу: хозяин может уйти, а музыка останется. */
    static void owns(ServerPlayer p, Tune t) {
        KNOWN.put(t.id(), t);
        OWNER.put(t.id(), p.getUUID());
        if (p.server.isDedicatedServer() && !java.nio.file.Files.exists(file(p.server, t))) request(p, t);
    }

    private static void request(ServerPlayer owner, Tune t) {
        Up u = UP.get(owner.getUUID());
        if (u != null && u.tune.id().equals(t.id()) && Util.getMillis() - u.at < 15000) return;
        UP.put(owner.getUUID(), new Up(t));
        PacketDistributor.sendToPlayer(owner, new Net.Want(t.id(), t.notes()));
    }

    /** Игроку нужен файл. */
    static void want(ServerPlayer p, String id) {
        Tune t = Tune.hex(id) ? KNOWN.get(id) : null;
        if (t == null) for (boolean notes : new boolean[]{true, false}) {   // после перезапуска имена забыты, а файлы лежат
            Tune q = new Tune(id, "?", 1000, notes);
            if (Tune.hex(id) && java.nio.file.Files.exists(file(p.server, q))) t = q;
        }
        if (t == null) {
            PacketDistributor.sendToPlayer(p, new Net.Chunk(id, 0, 0, new byte[0]));
            return;
        }
        Path f = file(p.server, t);
        if (java.nio.file.Files.exists(f)) {
            load(p.server, f, id, List.of(p.getUUID()));
            return;
        }
        ServerPlayer owner = OWNER.get(id) == null ? null : p.server.getPlayerList().getPlayer(OWNER.get(id));
        if (owner == null || owner == p) {
            PacketDistributor.sendToPlayer(p, new Net.Chunk(id, 0, 0, new byte[0]));
            return;
        }
        WAIT.computeIfAbsent(id, k -> new HashSet<>()).add(p.getUUID());
        request(owner, t);
    }

    private static void load(MinecraftServer s, Path f, String id, List<UUID> who) {
        Util.ioPool().execute(() -> {
            try {
                byte[] b = java.nio.file.Files.readAllBytes(f);
                s.execute(() -> who.forEach(u -> DOWN.put(u, new Down(id, b))));
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: cannot read {}", f, e);
            }
        });
    }

    /** Кусок от хозяина: берём только то, что просили, по порядку и не больше обещанного. */
    static void take(ServerPlayer p, Net.Chunk c) {
        Up u = UP.get(p.getUUID());
        if (u == null || !u.tune.id().equals(c.id())) return;
        if (u.data == null && c.from() == 0 && c.total() >= 32 && c.total() <= Tune.limit(u.tune.notes())) u.data = new byte[c.total()];
        if (u.data == null || c.total() != u.data.length || c.from() != u.got || c.data().length == 0 || u.got + c.data().length > u.data.length) {
            UP.remove(p.getUUID());
            return;
        }
        System.arraycopy(c.data(), 0, u.data, u.got, c.data().length);
        u.got += c.data().length;
        u.at = Util.getMillis();
        if (u.got < u.data.length) return;
        UP.remove(p.getUUID());
        MinecraftServer s = p.server;
        Path f = file(s, u.tune);
        Util.ioPool().execute(() -> {
            if (!Tune.real(u.data, u.tune.notes()) || !Tune.print(u.data).equals(u.tune.id())) return;
            try {
                save(f, u.data);
                tidy(f.getParent(), STORE);
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: cannot save {}", f, e);
            }
            s.execute(() -> {
                Set<UUID> l = WAIT.remove(u.tune.id());
                if (l != null) l.forEach(w -> DOWN.put(w, new Down(u.tune.id(), u.data)));
            });
        });
    }

    /** Файл появляется целиком или никак. */
    public static void save(Path f, byte[] b) throws IOException {
        java.nio.file.Files.createDirectories(f.getParent());
        Path part = f.resolveSibling(f.getFileName() + ".part");
        java.nio.file.Files.write(part, b);
        java.nio.file.Files.move(part, f, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Самое давнее уходит, когда набралось больше limit. */
    public static void tidy(Path dir, long limit) throws IOException {
        List<Path> l;
        try (Stream<Path> s = java.nio.file.Files.list(dir)) {
            l = new ArrayList<>(s.filter(java.nio.file.Files::isRegularFile).sorted(Comparator.comparingLong((Path p) -> p.toFile().lastModified()).reversed()).toList());
        }
        long sum = 0;
        for (Path p : l) {
            sum += java.nio.file.Files.size(p);
            if (sum > limit) java.nio.file.Files.deleteIfExists(p);
        }
    }

    public static void tick(MinecraftServer s) {
        if (DOWN.isEmpty()) return;
        DOWN.entrySet().removeIf(e -> {
            ServerPlayer p = s.getPlayerList().getPlayer(e.getKey());
            Down d = e.getValue();
            if (p == null) return true;
            for (int i = 0; i < SPEED && d.at < d.data.length; i++, d.at += Net.Chunk.SIZE) PacketDistributor.sendToPlayer(p, Net.Chunk.of(d.id, d.data, d.at));
            return d.at >= d.data.length;
        });
    }

    private Files() {}
}
