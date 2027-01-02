package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.DeskBlockEntity;
import com.soundgarden.music.Piece;
import com.soundgarden.music.Tune;
import com.soundgarden.net.Net;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Своя музыка: файлы .mid и .ogg, которые бросили в окно игры, и те, что прислали другие игроки. */
public final class Library {
    private static final long SHARED = 300L << 20;
    private static final int SPEED = 2;

    private record Seen(long size, long time, Tune tune) {}
    /** Своя музыка на полке и папка, в которой она лежит. */
    record Own(Tune tune, String folder) {}

    /** Полка, собранная в последний раз; version растёт, когда она поменялась. */
    private static volatile List<Own> shelf = List.of();
    private static volatile int version;
    private static volatile boolean busy, known;

    /** Разобранные файлы: путь -> что внутри (null — не музыка). */
    private static final Map<Path, Seen> SEEN = new ConcurrentHashMap<>();
    private static final Map<String, Path> HERE = new ConcurrentHashMap<>();
    private static final Map<String, Optional<Piece>> PIECES = new ConcurrentHashMap<>();
    private static ExecutorService thread;

    /** Что качаем: сколько уже есть, когда просили. */
    private static final class Load {
        byte[] data;
        int got;
        long at;
        boolean lost;
    }

    private static final Map<String, Load> LOADS = new HashMap<>();
    private static byte[] up;
    private static String upId;
    private static int upAt;

    private static Path root() { return Minecraft.getInstance().gameDirectory.toPath(); }
    static Path folder() { return root().resolve("soundgarden/music"); }
    private static Path shared(Tune t) { return root().resolve("soundgarden/shared").resolve(t.id() + (t.notes() ? ".mid" : ".ogg")); }

    private static void work(Runnable r) {
        if (thread == null) thread = Executors.newSingleThreadExecutor(q -> {
            Thread t = new Thread(q, "soundgarden-library");
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);
            return t;
        });
        thread.execute(() -> {
            try {
                r.run();
            } catch (Throwable e) {
                Soundgarden.LOG.warn("Soundgarden: library", e);
            }
        });
    }

    static void clear() {
        LOADS.clear();
        up = null;
    }

    // ---------------------------------------------------------------- полка
    private static boolean notes(String n) { return n.endsWith(".mid") || n.endsWith(".midi") || n.endsWith(".rmi") || n.endsWith(".kar"); }
    private static String ext(Path p) { return p.getFileName().toString().toLowerCase(Locale.ROOT); }

    private static Tune look(Path p) {
        try {
            long size = Files.size(p), time = Files.getLastModifiedTime(p).toMillis();
            Seen s = SEEN.get(p);
            if (s == null || s.size != size || s.time != time) SEEN.put(p, s = new Seen(size, time, read(p, size)));
            if (s.tune != null) HERE.put(s.tune.id(), p);
            return s.tune;
        } catch (IOException e) {
            return null;
        }
    }

    private static Tune read(Path p, long size) {
        boolean n = notes(ext(p));
        if (size > Tune.limit(n)) return null;
        try {
            byte[] b = Files.readAllBytes(p);
            int ms = n ? Piece.read(b).lengthMs : Tune.oggMs(b);
            String name = p.getFileName().toString();
            name = name.substring(0, name.lastIndexOf('.')).replace('_', ' ').strip();
            Tune t = new Tune(Tune.print(b), name.length() > 64 ? name.substring(0, 64) : name.isEmpty() ? "?" : name, Math.min(ms, Tune.MAX_MS), n);
            return t.ok() && Tune.real(b, n) ? t : null;
        } catch (IOException | RuntimeException e) {
            Soundgarden.LOG.info("Soundgarden: cannot read {}: {}", p.getFileName(), e.getMessage());
            return null;
        }
    }

    /** Вся своя музыка по алфавиту. Папка paranoid/music — из мода RetroTech: там песни могли лежать раньше. */
    private static List<Tune> list() {
        List<Path> l = new ArrayList<>();
        for (Path dir : new Path[]{folder(), root().resolve("paranoid/music")}) if (Files.isDirectory(dir)) try (Stream<Path> s = Files.walk(dir, 5)) {
            s.filter(p -> Files.isRegularFile(p) && (notes(ext(p)) || ext(p).endsWith(".ogg"))).limit(5000).forEach(l::add);
        } catch (IOException e) {
            Soundgarden.LOG.warn("Soundgarden: cannot list {}", dir, e);
        }
        l.sort(java.util.Comparator.comparing(Library::ext));
        recall();
        int had = SEEN.size();
        List<Own> out = new ArrayList<>();
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (Path p : l) {
            Tune t = look(p);
            if (t != null && ids.add(t.id())) out.add(new Own(t, p.getParent().equals(folder()) ? "" : p.getParent().getFileName().toString()));
            if (out.size() % 25 == 0 && SEEN.size() > had + 20 && shelf.size() < out.size()) publish(List.copyOf(out));   // большая полка показывается по мере чтения
        }
        if (SEEN.size() != had) remember();
        publish(List.copyOf(out));
        return out.stream().map(Own::tune).toList();
    }

    private static void publish(List<Own> l) {
        if (l.equals(shelf)) return;
        shelf = l;
        version++;
    }

    static List<Own> shelf() { return shelf; }
    static int version() { return version; }
    static boolean busy() { return busy; }

    /** Перечитать полку в стороне от игры. */
    static void refresh() {
        busy = true;
        work(() -> {
            try {
                java.nio.file.Files.createDirectories(folder());
                list();
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: cannot open {}", folder(), e);
            } finally {
                busy = false;
                version++;
            }
        });
    }

    // ---------------------------------------------------------------- что уже прочитано: второй раз большие файлы не трогаем
    private static Path index() { return root().resolve("soundgarden/index.txt"); }

    private static void recall() {
        if (known) return;
        known = true;
        try {
            if (Files.exists(index())) for (String s : Files.readAllLines(index())) {
                String[] a = s.split("\t");
                if (a.length != 7) continue;
                Tune t = a[3].equals("-") ? null : new Tune(a[3], a[6], Integer.parseInt(a[4]), a[5].equals("n"));
                if (t == null || t.ok()) SEEN.putIfAbsent(Path.of(com.soundgarden.Legacy.path(root(), a[0])), new Seen(Long.parseLong(a[1]), Long.parseLong(a[2]), t));
            }
        } catch (IOException | RuntimeException e) {
            Soundgarden.LOG.warn("Soundgarden: bad {}", index(), e);
        }
    }

    private static void remember() {
        List<String> l = new ArrayList<>();
        SEEN.forEach((p, s) -> {
            if (Files.exists(p) && p.toString().indexOf('\t') < 0) l.add(p + "\t" + s.size + "\t" + s.time + "\t" + (s.tune == null ? "-\t0\t-\t-" : s.tune.id() + "\t" + s.tune.ms() + "\t" + (s.tune.notes() ? "n" : "o") + "\t" + s.tune.title().replace('\t', ' ')));
        });
        write(index(), l);
    }

    private static void write(Path p, List<String> l) {
        try {
            Files.createDirectories(p.getParent());
            Files.write(p, l);
        } catch (IOException e) {
            Soundgarden.LOG.warn("Soundgarden: cannot save {}", p, e);
        }
    }

    // ---------------------------------------------------------------- любимое
    private static java.util.Set<String> liked;

    private static java.util.Set<String> likes() {
        if (liked == null) {
            liked = new java.util.LinkedHashSet<>();
            Path p = root().resolve("soundgarden/liked.txt");
            try {
                if (Files.exists(p)) liked.addAll(Files.readAllLines(p));
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: bad {}", p, e);
            }
        }
        return liked;
    }

    static boolean liked(String id) { return likes().contains(id); }

    static void like(String id) {
        if (!likes().remove(id)) likes().add(id);
        List<String> l = List.copyOf(liked);
        work(() -> write(root().resolve("soundgarden/liked.txt"), l));
    }

    /** Сервер листает пюпитр и спрашивает, что дальше на нашей полке. */
    static void answer(Net.Ask m) {
        work(() -> {
            List<Tune> l = list();
            if (m.dir() > 1) {                                             // песня кончилась: 2 — любая другая, 3 — следующая по кругу
                List<Tune> q = l.size() < 2 ? l : l.stream().filter(t -> !t.id().equals(m.now())).toList();
                int at = 0;
                for (int k = 0; k < l.size(); k++) if (l.get(k).id().equals(m.now())) at = k + 1;
                if (!l.isEmpty()) send(m.at(), m.dir() == 2 ? q.get((int) (Math.random() * q.size())) : l.get(at % l.size()), 1);
                return;
            }
            int i = m.dir() > 0 ? 0 : l.size() - 1;
            if (!m.now().isEmpty()) for (int k = 0; k < l.size(); k++) if (l.get(k).id().equals(m.now())) i = k + m.dir();
            Tune t = i >= 0 && i < l.size() ? l.get(i) : null;
            send(m.at(), t, t == null && m.enter() ? 0 : m.dir());
        });
    }

    private static void send(net.minecraft.core.BlockPos at, Tune t, int dir) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> {
            if (mc.getConnection() != null) PacketDistributor.sendToServer(new Net.Pick(at, dir, Optional.ofNullable(t)));
        });
    }

    // ---------------------------------------------------------------- бросили файл в окно
    /** @return true — это наша музыка, игре про неё знать не надо */
    public static boolean drop(List<Path> files) {
        List<Path> ours = files.stream().filter(p -> Files.isRegularFile(p) && (notes(ext(p)) || ext(p).endsWith(".ogg"))).toList();
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof net.minecraft.client.gui.screens.packs.PackSelectionScreen) return false;
        if (ours.isEmpty()) {
            if (mc.player != null && files.stream().anyMatch(p -> ext(p).matches(".*\\.(mp3|wav|flac|m4a|aac|opus|wma)"))) tell(Component.translatable("msg.soundgarden.only_ogg").withStyle(ChatFormatting.GOLD));
            return false;
        }
        DeskBlockEntity desk = mc.screen instanceof Shelf ? null : target(mc);   // на открытую полку просто кладём
        work(() -> {
            Tune first = null;
            int good = 0;
            for (Path p : ours) {
                Tune t = look(p);
                if (t == null) {
                    tell(Component.translatable("msg.soundgarden.bad_file", p.getFileName().toString()).withStyle(ChatFormatting.GOLD));
                    continue;
                }
                try {
                    Files.createDirectories(folder());
                    Path to = folder().resolve(p.getFileName().toString());
                    if (!Files.exists(to) || !Files.isSameFile(p, to)) Files.copy(p, to, StandardCopyOption.REPLACE_EXISTING);
                    look(to);
                    good++;
                    if (first == null) first = t;
                } catch (IOException e) {
                    Soundgarden.LOG.warn("Soundgarden: cannot copy {}", p, e);
                }
            }
            if (good == 0) return;
            list();
            Component dir = Component.translatable("msg.soundgarden.folder").withStyle(s -> s.withColor(ChatFormatting.AQUA).withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.OPEN_FILE, folder().toAbsolutePath().toString())));
            tell(Component.translatable(desk == null ? "msg.soundgarden.dropped" : "msg.soundgarden.dropped_desk", first.title(), good, dir));
            if (desk != null) send(desk.getBlockPos(), first, 1);
        });
        return true;
    }

    /** Пульт или усилитель, на который смотрит игрок, иначе ближайший рядом. */
    private static DeskBlockEntity target(Minecraft mc) {
        if (mc.level == null || mc.player == null) return null;
        if (mc.hitResult instanceof BlockHitResult h && mc.level.getBlockEntity(h.getBlockPos()) instanceof DeskBlockEntity d) return d instanceof com.soundgarden.block.SpeakerBlockEntity s ? s.host() : d;
        DeskBlockEntity best = null;
        double far = 16 * 16;
        for (DeskBlockEntity d : DeskBlockEntity.CLIENT) {
            double q = Vec3.atCenterOf(d.getBlockPos()).distanceToSqr(mc.player.position());
            if (!d.isRemoved() && d.getLevel() == mc.level && q < far) {
                far = q;
                best = d;
            }
        }
        return best instanceof com.soundgarden.block.SpeakerBlockEntity s ? s.host() : best;
    }

    private static void tell(Component c) {
        Minecraft mc = Minecraft.getInstance();
        mc.execute(() -> mc.gui.getChat().addMessage(c));
    }

    // ---------------------------------------------------------------- взять файл, где бы он ни был
    /** Файл этой музыки; null — его ещё нет (уже едет) или не достать. */
    static Path file(Tune t) {
        Path p = HERE.get(t.id());
        if (p != null && Files.exists(p)) return p;
        p = shared(t);
        if (Files.exists(p)) {
            HERE.put(t.id(), p);
            return p;
        }
        Load l = LOADS.computeIfAbsent(t.id(), k -> new Load());
        long now = Util.getMillis();
        if (l.at == 0) {                                                   // сначала посмотреть на своей полке
            l.at = now - 27000;
            work(Library::list);
        } else if (now - l.at > 30000 && Minecraft.getInstance().getConnection() != null) {
            l.at = now;
            l.got = 0;
            l.data = null;
            PacketDistributor.sendToServer(new Net.Want(t.id(), t.notes()));
        }
        return null;
    }

    /** Сколько файла уже приехало, 0..1; -1 — его нет ни у кого. */
    static float progress(Tune t) {
        Load l = LOADS.get(t.id());
        return l == null ? 0 : l.lost ? -1 : l.data == null ? 0 : (float) l.got / l.data.length;
    }

    /** Ноты из файла; null — ещё не готовы, пусто — не читаются. */
    static Optional<Piece> piece(Tune t) {
        Optional<Piece> p = PIECES.get(t.id());
        if (p != null) return p;
        Path f = file(t);
        if (f == null) return null;
        if (PIECES.size() > 40) PIECES.clear();
        try {
            p = Optional.of(Piece.read(Files.readAllBytes(f)));
        } catch (IOException | RuntimeException e) {
            p = Optional.empty();
        }
        PIECES.put(t.id(), p);
        return p;
    }

    /** Кусок чужого файла с сервера. */
    static void take(Net.Chunk c) {
        Load l = LOADS.get(c.id());
        if (l == null) return;
        if (c.total() == 0) {
            l.lost = true;
            return;
        }
        l.lost = false;
        if (c.from() == 0 && c.total() > 0 && c.total() <= Tune.MAX_OGG) {
            l.data = new byte[c.total()];
            l.got = 0;
        }
        if (l.data == null || c.from() != l.got || c.total() != l.data.length || l.got + c.data().length > l.data.length) return;
        System.arraycopy(c.data(), 0, l.data, l.got, c.data().length);
        l.got += c.data().length;
        l.at = Util.getMillis();
        if (l.got < l.data.length) return;
        byte[] b = l.data;
        boolean notes = !Tune.real(b, false);
        Path to = shared(new Tune(c.id(), "?", 1000, notes));
        work(() -> {
            if (!Tune.hex(c.id()) || !Tune.real(b, notes) || !Tune.print(b).equals(c.id())) return;
            try {
                com.soundgarden.net.Files.save(to, b);
                com.soundgarden.net.Files.tidy(to.getParent(), SHARED);
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: cannot save {}", to, e);
            }
        });
    }

    /** Сервер просит файл, который мы поставили: отдаём понемногу. Только из своей папки и только музыку. */
    static void give(Net.Want m) {
        Path p = HERE.get(m.id());
        if (p == null) return;
        work(() -> {
            byte[] b;
            try {
                b = Files.readAllBytes(p);
            } catch (IOException e) {
                return;
            }
            if (!Tune.real(b, m.notes()) || !Tune.print(b).equals(m.id())) return;
            Minecraft.getInstance().execute(() -> {
                up = b;
                upId = m.id();
                upAt = 0;
            });
        });
    }

    static void tick() {
        if (up == null) return;
        if (Minecraft.getInstance().getConnection() == null) {
            up = null;
            return;
        }
        for (int i = 0; i < SPEED && upAt < up.length; i++, upAt += Net.Chunk.SIZE) PacketDistributor.sendToServer(Net.Chunk.of(upId, up, upAt));
        if (upAt >= up.length) up = null;
    }

    private Library() {}
}
