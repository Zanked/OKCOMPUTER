package com.retrotech.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.retrotech.account.AccountNet;
import com.retrotech.account.Accounts;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Аккаунт игрока в этом мире, клиентская сторона. Приложения по-прежнему читают и пишут файлы из {@link Profile}; здесь
 * эта папка сверяется с миром: при входе приезжают только отличающиеся файлы, потом уезжают только изменённые — через
 * пару секунд после правки. Что с миром уже согласовано, записано рядом (sync.json): так после вылета видно, чьё новее,
 * и ничего не теряется. Любой заменяемый файл сперва откладывается в worlds/old.
 */
public final class Account {
    private enum Phase { OFF, WAIT, PLAN, LOAD, READY }

    private static final class Sync {
        String world = "";
        /** Мир создан уже с аккаунтами: прежние общие файлы в него не берём. */
        boolean fresh;
        Map<String, String> files = new HashMap<>();
    }

    private static final String SYNC = "sync.json";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final int MAX_RAW = 16 << 20;

    private static volatile Phase phase = Phase.OFF;
    private static volatile Path dir;
    private static Sync sync = new Sync();
    /** Номер входа в мир: ответы от прошлого раза отбрасываются. */
    private static int session;
    private static long since;
    private static Path localDir;
    private static UUID me;

    /** Изменённые файлы: имя → когда впервые изменился. Пишет фоновый поток, забирает игра. */
    private static final Map<String, Long> DIRTY = new ConcurrentHashMap<>();
    /** Эти файлы едут из мира: старое из памяти поверх них не писать. */
    private static final Set<String> HELD = ConcurrentHashMap.newKeySet();
    private static long heldUntil;

    // ------------------------------------------------------------------ для остальных
    /** Новый мир без прошлого — берём ли в него прежние общие файлы. */
    static boolean fresh() {
        if (busy()) missed = true;                                        // прочитали раньше времени — потом перечитаем
        return sync.fresh || busy();
    }

    private static boolean busy() {
        Phase p = phase;
        return p == Phase.WAIT || p == Phase.PLAN || p == Phase.LOAD;
    }

    /** Пока папка сверяется с миром, приложения в неё не пишут (записывать им нечего: компьютер и телефон ещё закрыты). */
    static boolean held(Path file) {
        Path d = dir;
        if (d == null || !d.equals(file.getParent())) return false;
        if (busy()) return missed = true;
        return !HELD.isEmpty() && HELD.contains(file.getFileName().toString());
    }

    private static volatile boolean missed;

    /** Файл записан на диск (фоновый поток). */
    static void wrote(Path file) {
        Path d = dir;
        if (d == null || !d.equals(file.getParent())) return;
        String n = file.getFileName().toString();
        if (mine(n)) DIRTY.putIfAbsent(n, System.nanoTime());
    }

    private static boolean mine(String n) {
        return !n.equals(SYNC) && Accounts.goodName(n);
    }

    private static Runnable waiting;
    private static BlockPos waitingAt;

    /** Данные на месте? Если ещё едут — откроем, как только приедут (обычно это доли секунды). */
    public static boolean ready(Runnable open, BlockPos at) {
        if (phase == Phase.READY || phase == Phase.OFF) return true;
        waiting = open;
        waitingAt = at;
        var p = Minecraft.getInstance().player;
        if (p != null && System.nanoTime() - since > 2_000_000_000L) p.displayClientMessage(Component.translatable("msg.retrotech.account.wait"), true);
        return false;
    }

    /** Для проверок. */
    public static String state() {
        return phase + " files " + sync.files.size() + " dirty " + DIRTY.size() + (upload == null ? "" : " sending " + upload.name) + (sync.fresh ? " fresh" : "");
    }

    // ------------------------------------------------------------------ вход
    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.getConnection() == null) {
            if (phase == Phase.OFF || phase == Phase.WAIT) {
                phase = Phase.OFF;
                since = 0;
            }
            return;
        }
        if (phase == Phase.OFF) {
            Path d = Profile.dir();
            if (d == null || dir != null || since != 0) return;
            sync = readSync(d);
            dir = d;
            missed = false;
            since = System.nanoTime();
            phase = Phase.WAIT;
            return;
        }
        if (!HELD.isEmpty() && phase == Phase.READY && System.nanoTime() > heldUntil) HELD.clear();
        if (phase != Phase.READY) {
            if (System.nanoTime() - since > 25_000_000_000L) {            // мир не отвечает — работаем со своей копией, сверимся в другой раз
                LogUtils.getLogger().warn("RetroTech: no answer about the account, working offline ({})", phase);
                session++;
                DOWN.clear();
                HELD.clear();
                phase = Phase.OFF;
                if (missed) Profile.reload();
                missed = false;
                opened();
            }
            return;
        }
        opened();
        send();
    }

    private static void opened() {
        Runnable r = waiting;
        if (r == null) return;
        waiting = null;
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || System.nanoTime() - since > 60_000_000_000L) return;
        if (waitingAt != null && mc.player.distanceToSqr(waitingAt.getCenter()) > 36) return;
        r.run();
    }

    public static void on(CustomPacketPayload p) {
        if (p instanceof AccountNet.Index i) index(i);
        else if (p instanceof AccountNet.Data d) data(d);
        else if (p instanceof AccountNet.Saved s) saved(s);
    }

    private record Plan(Sync sync, List<String> down, List<String> up, boolean aside) {}

    private static void index(AccountNet.Index i) {
        var mc = Minecraft.getInstance();
        Profile.tick();                                                   // папка — уже этого мира
        Path d = Profile.dir();
        if (d == null || mc.player == null) return;
        int s = ++session;
        phase = Phase.PLAN;
        since = System.nanoTime();
        dir = d;
        me = mc.player.getUUID();
        localDir = mc.getSingleplayerServer() != null ? Accounts.localDir(me) : null;
        DIRTY.clear();
        DOWN.clear();
        OUT.clear();
        upload = null;
        SaveIo.run(() -> {
            Plan plan;
            try {
                plan = plan(d, i);
            } catch (Exception e) {
                LogUtils.getLogger().warn("RetroTech: cannot compare the account", e);
                plan = null;
            }
            Plan p = plan;
            if (p != null) HELD.addAll(p.down);
            warm();
            mc.execute(() -> {
                if (s != session) return;
                if (p == null) {
                    phase = Phase.OFF;
                    if (missed) Profile.reload();
                    missed = false;
                    return;
                }
                sync = p.sync;
                for (String n : p.up) DIRTY.putIfAbsent(n, 0L);
                if (p.down.isEmpty()) {
                    done(p.aside);
                    return;
                }
                phase = Phase.LOAD;
                for (String n : p.down) {
                    DOWN.put(n, new Down());
                    PacketDistributor.sendToServer(new AccountNet.Get(n));
                }
            });
        });
    }

    /** Прочитать общие файлы заранее, пока игрок ещё не открыл приложения: потом система отдаст их из памяти, без ожидания диска. */
    private static void warm() {
        for (String n : new String[] {"english.txt", "jigsaw.txt", "tube.json", "photos.json", "music/playlists.json"}) {
            try {
                Path f = Profile.shared(n);
                if (Files.isRegularFile(f) && Files.size(f) < MAX_RAW) Files.readAllBytes(f);
            } catch (IOException ignored) {
                // не вышло — прочитается, когда понадобится
            }
        }
    }

    /** Сверка папки с миром (фоновый поток): что скачать, что отправить. */
    private static Plan plan(Path d, AccountNet.Index i) throws IOException {
        Sync old = readSync(d);
        String world = Long.toHexString(i.world());
        boolean aside = false;
        if (!old.world.equals(world)) {
            if (i.born() && !list(d).isEmpty()) {                         // папка осталась от другого мира с тем же именем
                aside(d, null);
                aside = true;
            }
            old = new Sync();
            old.world = world;
            old.fresh = i.born();
        }
        Map<String, Long> there = new LinkedHashMap<>();
        for (AccountNet.Item f : i.files()) if (mine(f.name())) there.put(f.name(), f.hash());
        List<String> down = new ArrayList<>(), up = new ArrayList<>();
        Map<String, String> known = new HashMap<>();
        for (String n : list(d)) {
            long here = hash(Files.readAllBytes(d.resolve(n)));
            Long srv = there.remove(n);
            String was = old.files.get(n);
            if (srv != null && srv == here) known.put(n, hex(here));
            else if (srv == null || hex(srv).equals(was)) {               // в мире нет или там то, что мы уже знали: новее — у нас
                if (srv != null) known.put(n, was);
                up.add(n);
            } else down.add(n);                                           // менялось в мире (другой компьютер, копия мира)
        }
        down.addAll(there.keySet());
        old.files = known;
        writeSync(d, old);
        return new Plan(old, down, up, aside);
    }

    private static List<String> list(Path d) {
        if (!Files.isDirectory(d)) return List.of();
        try (Stream<Path> s = Files.list(d)) {
            return s.filter(p -> mine(p.getFileName().toString()) && Files.isRegularFile(p)).map(p -> p.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** Отложить в worlds/old: один файл или (name = null) всё содержимое папки. */
    private static void aside(Path d, String name) throws IOException {
        Path to = Profile.worlds().resolve("old").resolve(d.getFileName() + "_" + Long.toString(System.currentTimeMillis() / 1000, 36));
        Files.createDirectories(to);
        for (String n : name != null ? List.of(name) : list(d)) {
            if (name == null) Files.move(d.resolve(n), to.resolve(n), StandardCopyOption.REPLACE_EXISTING);
            else Files.copy(d.resolve(n), to.resolve(n), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Sync readSync(Path d) {
        try {
            Path f = d.resolve(SYNC);
            if (Files.exists(f)) {
                Sync s = GSON.fromJson(Files.readString(f), Sync.class);
                if (s != null) {
                    if (s.world == null) s.world = "";
                    if (s.files == null) s.files = new HashMap<>();
                    return s;
                }
            }
        } catch (Exception ignored) {
            // испорчен — сверимся заново
        }
        return new Sync();
    }

    private static void writeSync(Path d, Sync s) {
        writeSync(d, GSON.toJson(s));
    }

    private static void writeSync(Path d, String text) {
        try {
            Files.createDirectories(d);
            Path tmp = d.resolve(SYNC + ".tmp");
            Files.writeString(tmp, text);
            replace(tmp, d.resolve(SYNC));
        } catch (IOException e) {
            LogUtils.getLogger().warn("RetroTech: cannot write {}: {}", SYNC, e.toString());
        }
    }

    private static void replace(Path tmp, Path f) throws IOException {
        try {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    // ------------------------------------------------------------------ скачивание
    private static final class Down {
        byte[] data;
        int have;
        long hash;
        boolean full;
    }

    private static final Map<String, Down> DOWN = new LinkedHashMap<>();

    private static void data(AccountNet.Data p) {
        Down d = DOWN.get(p.name());
        if (phase != Phase.LOAD || d == null || d.full) return;
        if (p.off() == 0) {
            if (p.size() < 0 || p.size() > Accounts.MAX_FILE) return;
            d.data = new byte[p.size()];
            d.hash = p.hash();
            d.have = 0;
        }
        if (d.data == null || p.off() != d.have || p.data().length > d.data.length - d.have) return;
        System.arraycopy(p.data(), 0, d.data, d.have, p.data().length);
        d.have += p.data().length;
        d.full = d.have >= d.data.length;
        for (Down x : DOWN.values()) if (!x.full) return;
        apply();
    }

    private static void apply() {
        Map<String, Down> got = new LinkedHashMap<>(DOWN);
        DOWN.clear();
        Path d = dir;
        int s = session;
        var mc = Minecraft.getInstance();
        SaveIo.run(() -> {
            Map<String, String> ok = new HashMap<>();
            List<String> bad = new ArrayList<>();
            for (var e : got.entrySet()) {
                String n = e.getKey();
                try {
                    byte[] raw = unzip(e.getValue().data);
                    if (raw == null || hash(raw) != e.getValue().hash) throw new IOException("damaged");
                    Files.createDirectories(d);
                    if (Files.exists(d.resolve(n))) aside(d, n);
                    Path tmp = d.resolve(n + ".tmp");
                    Files.write(tmp, raw);
                    replace(tmp, d.resolve(n));
                    ok.put(n, hex(e.getValue().hash));
                } catch (IOException x) {
                    LogUtils.getLogger().warn("RetroTech: cannot take {} from the world: {}", n, x.toString());
                    bad.add(n);
                }
            }
            mc.execute(() -> {
                if (s != session) return;
                sync.files.putAll(ok);
                keepSync();
                for (String n : bad) if (Files.exists(d.resolve(n))) DIRTY.putIfAbsent(n, 0L);      // в мире файл испорчен — вернём туда свой
                DIRTY.keySet().removeAll(ok.keySet());
                heldUntil = System.nanoTime() + 1_500_000_000L;             // аддоны перечитают свои файлы в ближайшие тики
                done(true);
            });
        });
    }

    private static void done(boolean reload) {
        if (reload || missed) Profile.reload();
        missed = false;
        phase = Phase.READY;
        opened();
    }

    private static void keepSync() {
        Path d = dir;
        if (d == null) return;
        String text = GSON.toJson(sync);
        SaveIo.run(() -> writeSync(d, text));
    }

    // ------------------------------------------------------------------ отправка
    private static final class Up {
        final String name;
        final long hash;
        final byte[] data;
        int off;
        long at;

        Up(String name, long hash, byte[] data) {
            this.name = name;
            this.hash = hash;
            this.data = data;
        }
    }

    private static Up upload;
    private static final ArrayDeque<Up> OUT = new ArrayDeque<>();
    private static boolean reading;
    /** Мир не принял файл (кончилось место): не повторять чаще раза в минуту. */
    private static final Map<String, Long> REFUSED = new HashMap<>();
    private static final long DELAY = 1_500_000_000L;

    private static void send() {
        long now = System.nanoTime();
        if (upload == null) upload = OUT.poll();
        if (upload != null) {
            Up u = upload;
            for (int k = 0; k < 2 && u.off < u.data.length; k++) {
                int n = Math.min(AccountNet.UP, u.data.length - u.off);
                PacketDistributor.sendToServer(new AccountNet.Put(u.name, u.hash, u.data.length, u.off, Arrays.copyOfRange(u.data, u.off, u.off + n)));
                u.off += n;
                u.at = now;
            }
            if (u.off >= u.data.length && now - u.at > 20_000_000_000L) {   // ответ не пришёл — попробуем ещё раз
                upload = null;
                DIRTY.putIfAbsent(u.name, now);
            }
            return;
        }
        if (reading || DIRTY.isEmpty()) return;
        List<String> take = new ArrayList<>();
        for (var e : DIRTY.entrySet()) {
            Long no = REFUSED.get(e.getKey());
            if (no != null && now - no < 60_000_000_000L) continue;
            if ((e.getValue() == 0 || now - e.getValue() > DELAY) && take.size() < 16) take.add(e.getKey());
        }
        if (take.isEmpty()) return;
        reading = true;
        int s = session;
        Path d = dir;
        Map<String, String> known = new HashMap<>(sync.files);
        for (String n : take) DIRTY.remove(n);
        SaveIo.run(() -> {
            List<Up> l = new ArrayList<>();
            for (String n : take) {
                Up u = pack(d, n, known.get(n));
                if (u != null) l.add(u);
            }
            Minecraft.getInstance().execute(() -> {
                reading = false;
                if (s == session) OUT.addAll(l);
            });
        });
    }

    /** Файл, готовый к отправке; null — не изменился или не читается. */
    private static Up pack(Path d, String n, String known) {
        try {
            Path f = d.resolve(n);
            if (!Files.isRegularFile(f) || Files.size(f) > MAX_RAW) return null;
            byte[] raw = Files.readAllBytes(f);
            long h = hash(raw);
            if (hex(h).equals(known)) return null;
            byte[] z = zip(raw);
            if (z.length > Accounts.MAX_FILE) {
                LogUtils.getLogger().warn("RetroTech: {} is too big for the account ({} bytes), it stays on this computer only", n, z.length);
                return null;
            }
            return new Up(n, h, z);
        } catch (IOException e) {
            LogUtils.getLogger().warn("RetroTech: cannot read {}: {}", n, e.toString());
            return null;
        }
    }

    private static void saved(AccountNet.Saved p) {
        if (upload == null || !upload.name.equals(p.name()) || upload.hash != p.hash()) return;
        upload = null;
        if (p.ok()) {
            sync.files.put(p.name(), hex(p.hash()));
            REFUSED.remove(p.name());
            keepSync();
        } else {
            REFUSED.put(p.name(), System.nanoTime());
            DIRTY.putIfAbsent(p.name(), System.nanoTime());
        }
    }

    // ------------------------------------------------------------------ выход
    /** Выходим из мира. В одиночной игре дописываем несохранённое прямо в папку мира; на сервере — при следующем входе. */
    static void leave() {
        if (Profile.guest()) Profile.guest(false);
        com.retrotech.client.music.Songbook.flush();
        Profile.flushAll();
        SaveIo.drain();
        if (phase == Phase.READY && localDir != null && dir != null) {
            Set<String> names = new HashSet<>(DIRTY.keySet());
            if (upload != null) names.add(upload.name);
            for (Up u : OUT) names.add(u.name);
            Accounts.leaving(me);
            boolean any = false;
            for (String n : names) {
                Up u = pack(dir, n, sync.files.get(n));
                if (u != null && Accounts.storeNow(localDir, n, u.hash, u.data)) {
                    sync.files.put(n, hex(u.hash));
                    any = true;
                }
            }
            if (any) writeSync(dir, sync);
        }
        session++;
        phase = Phase.OFF;
        since = 0;
        dir = null;
        localDir = null;
        sync = new Sync();
        waiting = null;
        upload = null;
        reading = false;
        OUT.clear();
        DOWN.clear();
        DIRTY.clear();
        HELD.clear();
        REFUSED.clear();
    }

    // ------------------------------------------------------------------ мелочи
    private static String hex(long h) {
        return Long.toHexString(h);
    }

    private static long hash(byte[] b) {
        try {
            return ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(b)).getLong();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] zip(byte[] b) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream(b.length / 3 + 64);
        try (GZIPOutputStream z = new GZIPOutputStream(o)) {
            z.write(b);
        }
        return o.toByteArray();
    }

    private static byte[] unzip(byte[] b) throws IOException {
        if (b == null || b.length == 0) return null;
        try (GZIPInputStream z = new GZIPInputStream(new ByteArrayInputStream(b))) {
            byte[] out = z.readNBytes(MAX_RAW + 1);
            return out.length > MAX_RAW ? null : out;
        }
    }

    private Account() {}
}
