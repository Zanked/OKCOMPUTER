package com.retrotech.account;

import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Аккаунты игроков: заметки, календарь, приложения, сохранения игр, телефоны — лежат в папке мира
 * retrotech/accounts/&lt;игрок&gt;/ и ездят вместе с миром. Сервер содержимое не читает: хранит сжатые файлы как есть.
 * Диск — в своём потоке; у каждого файла рядом прежняя копия (.bak) на случай сбоя.
 */
@EventBusSubscriber(modid = RetroTech.MODID)
public final class Accounts {
    /** Сжатый файл не больше 2 МБ, у игрока всего не больше 16 МБ и 400 файлов. */
    public static final int MAX_FILE = 2 << 20, MAX_TOTAL = 16 << 20, MAX_FILES = 400;
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_-][A-Za-z0-9_.-]{0,80}\\.(json|txt)");
    private static final int MAGIC = 0x52544131, HEAD = 16;

    public static boolean goodName(String n) {
        return n != null && NAME.matcher(n).matches();
    }

    /** Файл в мире: отпечаток содержимого и размер. */
    private record Entry(long hash, int size) {}

    private static final class Upload {
        final long hash;
        final byte[] data;
        int have;

        Upload(long hash, int size) {
            this.hash = hash;
            data = new byte[size];
        }
    }

    /** Аккаунт того, кто сейчас на сервере. */
    private static final class Box {
        final Map<String, Entry> files = new HashMap<>();
        final Map<String, Upload> uploads = new HashMap<>();
    }

    private static final Map<UUID, Box> BOXES = new HashMap<>();
    /** Хозяин мира уже вышел и дописал своё прямо в папку: запоздавшие куски из сети старее. */
    private static final java.util.Set<UUID> LEFT = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static volatile Path root;
    private static long world;
    private static boolean born;

    private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "RetroTech-accounts");
        t.setDaemon(true);
        return t;
    });

    static {
        try {
            Runtime.getRuntime().addShutdownHook(new Thread(Accounts::drain, "RetroTech-accounts-exit"));
        } catch (IllegalStateException ignored) {
            // сервер уже закрывается
        }
    }

    // ------------------------------------------------------------------ мир
    @SubscribeEvent
    public static void started(ServerStartedEvent e) {
        BOXES.clear();
        root = e.getServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().resolve("retrotech");
        Path f = root.resolve("world.id");
        world = 0;
        born = false;
        try {
            if (Files.exists(f)) {
                String[] s = Files.readString(f).trim().split(" ");
                world = Long.parseUnsignedLong(s[0], 16);
                born = s.length > 1 && s[1].equals("new");
            }
        } catch (Exception x) {
            LogUtils.getLogger().warn("RetroTech: cannot read {}: {}", f, x.toString());
        }
        if (world != 0) return;
        do world = UUID.randomUUID().getMostSignificantBits(); while (world == 0);
        born = e.getServer().overworld().getGameTime() < 200;                 // мир только что создан: старых данных у него быть не может
        try {
            Files.createDirectories(root);
            Files.writeString(f, Long.toHexString(world) + (born ? " new" : " old"));
        } catch (IOException x) {
            LogUtils.getLogger().warn("RetroTech: cannot write {}: {}", f, x.toString());
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent e) {
        drain();
        BOXES.clear();
    }

    /** Дождаться, пока всё ляжет на диск. */
    public static void drain() {
        try {
            IO.submit(() -> {}).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception ignored) {
            // диск не отвечает — не вешаем игру
        }
    }

    // ------------------------------------------------------------------ вход и выход
    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || root == null) return;
        MinecraftServer server = p.server;
        UUID id = p.getUUID();
        Path dir = dir(root, id);
        long w = world;
        boolean b = born;
        LEFT.remove(id);
        IO.execute(() -> {
            Map<String, Entry> found = index(dir);
            server.execute(() -> {
                ServerPlayer now = server.getPlayerList().getPlayer(id);
                if (now == null) return;
                Box box = new Box();
                box.files.putAll(found);
                BOXES.put(id, box);
                List<AccountNet.Item> l = new ArrayList<>();
                found.forEach((n, x) -> l.add(new AccountNet.Item(n, x.hash)));
                PacketDistributor.sendToPlayer(now, new AccountNet.Index(w, b, l));
            });
        });
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        BOXES.remove(e.getEntity().getUUID());
    }

    private static Path dir(Path root, UUID id) {
        return root.resolve("accounts").resolve(id.toString());
    }

    /** Что лежит в аккаунте. Испорченный файл заменяется прежней копией. */
    private static Map<String, Entry> index(Path dir) {
        Map<String, Entry> out = new LinkedHashMap<>();
        if (!Files.isDirectory(dir)) return out;
        java.util.Set<String> names = new java.util.TreeSet<>();
        try (Stream<Path> s = Files.list(dir)) {
            s.forEach(p -> {
                String n = p.getFileName().toString();
                int i = n.endsWith(".dat") ? n.length() - 4 : n.endsWith(".bak") ? n.length() - 4 : -1;
                if (i > 0 && goodName(n.substring(0, i))) names.add(n.substring(0, i));
            });
        } catch (IOException e) {
            LogUtils.getLogger().warn("RetroTech: cannot list {}: {}", dir, e.toString());
        }
        for (String n : names) {
            byte[] b = read(dir, n);
            if (b != null && out.size() < MAX_FILES) out.put(n, new Entry(ByteBuffer.wrap(b).getLong(4), b.length - HEAD));
        }
        return out;
    }

    /** Файл с заголовком: целый — он сам, битый или пропавший — прежняя копия, нет ничего — null. */
    private static byte[] read(Path dir, String name) {
        for (String ext : new String[] {".dat", ".bak"}) {
            Path f = dir.resolve(name + ext);
            try {
                if (!Files.isRegularFile(f) || Files.size(f) > MAX_FILE + HEAD) continue;
                byte[] b = Files.readAllBytes(f);
                if (b.length < HEAD) continue;
                ByteBuffer h = ByteBuffer.wrap(b);
                CRC32 crc = new CRC32();
                crc.update(b, HEAD, b.length - HEAD);
                if (h.getInt(0) == MAGIC && h.getInt(12) == (int) crc.getValue()) return b;
                LogUtils.getLogger().warn("RetroTech: {} is damaged, taking the previous copy", f);
            } catch (IOException e) {
                LogUtils.getLogger().warn("RetroTech: cannot read {}: {}", f, e.toString());
            }
        }
        return null;
    }

    private static boolean write(Path dir, String name, long hash, byte[] data) {
        try {
            Files.createDirectories(dir);
            CRC32 crc = new CRC32();
            crc.update(data);
            ByteBuffer b = ByteBuffer.allocate(HEAD + data.length);
            b.putInt(MAGIC).putLong(hash).putInt((int) crc.getValue()).put(data);
            Path f = dir.resolve(name + ".dat"), tmp = dir.resolve(name + ".tmp");
            Files.write(tmp, b.array());
            if (Files.exists(f)) move(f, dir.resolve(name + ".bak"));
            move(tmp, f);
            return true;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("RetroTech: cannot save {}: {}", name, e.toString());
            return false;
        }
    }

    private static void move(Path a, Path b) throws IOException {
        try {
            Files.move(a, b, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(a, b, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ------------------------------------------------------------------ обмен с игроком
    static void get(ServerPlayer p, String name) {
        Box box = BOXES.get(p.getUUID());
        if (box == null || !goodName(name) || !box.files.containsKey(name)) return;
        MinecraftServer server = p.server;
        UUID id = p.getUUID();
        Path dir = dir(root, id);
        IO.execute(() -> {
            byte[] b = read(dir, name);
            server.execute(() -> {
                ServerPlayer now = server.getPlayerList().getPlayer(id);
                if (now == null) return;
                int size = b == null ? 0 : b.length - HEAD;
                long hash = b == null ? 0 : ByteBuffer.wrap(b).getLong(4);
                int off = 0;
                do {
                    int n = Math.min(AccountNet.DOWN, size - off);
                    PacketDistributor.sendToPlayer(now, new AccountNet.Data(name, hash, size, off, n <= 0 ? new byte[0] : java.util.Arrays.copyOfRange(b, HEAD + off, HEAD + off + n)));
                    off += Math.max(1, n);
                } while (off < size);
            });
        });
    }

    static void put(ServerPlayer p, AccountNet.Put u) {
        Box box = BOXES.get(p.getUUID());
        if (box == null || !goodName(u.name()) || u.size() <= 0 || u.size() > MAX_FILE) return;
        Upload up = box.uploads.get(u.name());
        if (u.off() == 0) {
            if (box.uploads.size() >= 4 && up == null) return;
            long sum = u.size();
            for (Map.Entry<String, Entry> e : box.files.entrySet()) if (!e.getKey().equals(u.name())) sum += e.getValue().size;
            if (sum > MAX_TOTAL || !box.files.containsKey(u.name()) && box.files.size() >= MAX_FILES) {
                PacketDistributor.sendToPlayer(p, new AccountNet.Saved(u.name(), u.hash(), false));
                return;
            }
            box.uploads.put(u.name(), up = new Upload(u.hash(), u.size()));
        }
        if (up == null || up.hash != u.hash() || up.data.length != u.size() || u.off() != up.have || u.data().length > up.data.length - up.have) return;
        System.arraycopy(u.data(), 0, up.data, up.have, u.data().length);
        up.have += u.data().length;
        if (up.have < up.data.length) return;
        box.uploads.remove(u.name());
        store(p.server, p.getUUID(), u.name(), up.hash, up.data);
    }

    private static void store(MinecraftServer server, UUID id, String name, long hash, byte[] data) {
        Path dir = dir(root, id);
        IO.execute(() -> {
            if (LEFT.contains(id)) return;
            boolean ok = write(dir, name, hash, data);
            server.execute(() -> {
                Box box = BOXES.get(id);
                if (box != null && ok) box.files.put(name, new Entry(hash, data.length));
                ServerPlayer now = server.getPlayerList().getPlayer(id);
                if (now != null) PacketDistributor.sendToPlayer(now, new AccountNet.Saved(name, hash, ok));
            });
        });
    }

    /** Одиночная игра, выход из мира: сеть уже закрыта, хозяин мира дописывает своё прямо в папку. */
    public static Path localDir(UUID id) {
        return root == null ? null : dir(root, id);
    }

    public static void leaving(UUID id) {
        LEFT.add(id);
    }

    public static boolean storeNow(Path dir, String name, long hash, byte[] data) {
        if (dir == null || !goodName(name) || data.length > MAX_FILE) return false;
        try {
            return IO.submit(() -> write(dir, name, hash, data)).get(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private Accounts() {}
}
