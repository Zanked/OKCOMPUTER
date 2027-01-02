package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.ears.Deep;
import com.soundgarden.ears.Down;
import com.soundgarden.ears.Ears;
import com.soundgarden.ears.Score;
import com.soundgarden.ears.Singer;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;

/**
 * Группа разучивает песни игрока. Сперва быстро, за пару секунд, чтобы было под что играть; потом в фоне слушает как следует,
 * с настоящими нотами, — один раз на песню, разбор остаётся на диске. Поправки игрока лежат рядом и ложатся поверх.
 */
final class Learn {
    /** Длиннее — не песня, а сборник: столько в память не кладём. */
    private static final int MAX_SECONDS = 12 * 60, KEEP = 400;

    /** Что поправил игрок: долей вдвое больше или меньше, сдвиг сильной доли, тональность (-1 — как расслышали), вместо нот из песни — ритм; вокал: 0 — как расслышали, 1 — молчит, 2 — поёт; hush — где певец молчит: начало и конец, мс, парами. */
    record Fix(int twice, int shift, int key, boolean beat, int vocal, List<Integer> hush) {
        static final Fix NONE = new Fix(0, 0, -1, false, 0, List.of());
    }

    private static final class Known {
        /** Как расслышали и как поправил игрок; empty — разучить не вышло, null — ещё не готово. */
        volatile Score raw;
        volatile Optional<Score> now;
        volatile Fix fix = Fix.NONE;
        /** Сколько прослушано как следует, 0..1; -1 — не слушаем. */
        volatile float deep = -1;
        volatile Path saved;

        synchronized void take(Score s) {
            raw = s;
            now = Optional.of(s.fix(fix.twice, fix.shift, fix.key, fix.vocal, fix.hush));
        }
    }

    private static final Map<Path, Known> KNOWN = new ConcurrentHashMap<>();
    private static ExecutorService quick, slow;
    /** Кого дослушать: последняя включённая песня — первая. */
    private static final Deque<Path> LATER = new ArrayDeque<>();

    private static ExecutorService thread(String name) {
        return Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, name);
            t.setDaemon(true);
            t.setPriority(Thread.MIN_PRIORITY);                            // игре не мешать
            return t;
        });
    }

    /** Разобранная песня; null — ещё разучивается (или пока не просили: тогда начнёт), empty — не вышло. */
    static Optional<Score> get(Path file) {
        Known k = KNOWN.get(file);
        if (k != null) return k.now;
        if (KNOWN.size() > 60) KNOWN.values().removeIf(q -> q.now != null && q.deep < 0);
        Known mine = new Known();
        KNOWN.put(file, mine);
        if (quick == null) {
            quick = thread("soundgarden-ears");
            slow = thread("soundgarden-ears-deep");
        }
        Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("soundgarden/heard");
        quick.execute(() -> {
            try {
                Score s = first(file, dir, mine);
                if (s == null) mine.now = Optional.empty();
                else {
                    mine.take(s);
                    if (!s.deep) later(file, mine);
                }
            } catch (Throwable t) {
                Soundgarden.LOG.warn("Soundgarden: cannot learn {}", file.getFileName(), t);
                mine.now = Optional.empty();
            }
        });
        return null;
    }

    /** Сколько уже прослушано как следует: 0..1, а если это не идёт — -1. */
    static float progress(Path file) {
        Known k = file == null ? null : KNOWN.get(file);
        return k == null ? -1 : k.deep;
    }

    static Fix fix(Path file) {
        Known k = file == null ? null : KNOWN.get(file);
        return k == null ? Fix.NONE : k.fix;
    }

    /** Игрок поправил слух: действует сразу и запоминается. */
    static void fix(Path file, Fix f) {
        Known k = file == null ? null : KNOWN.get(file);
        if (k == null || k.raw == null) return;
        synchronized (k) {
            k.fix = f;
            k.take(k.raw);
        }
        quick.execute(() -> {
            try {
                Path p = notes(k.saved);
                if (k.fix.equals(Fix.NONE)) Files.deleteIfExists(p);
                else Files.writeString(p, k.fix.twice + " " + k.fix.shift + " " + k.fix.key + " " + (k.fix.beat ? 1 : 0) + " " + k.fix.vocal + k.fix.hush.stream().map(v -> " " + v).collect(java.util.stream.Collectors.joining()));
            } catch (IOException e) {
                Soundgarden.LOG.warn("Soundgarden: cannot save the correction", e);
            }
        });
    }

    private static Path notes(Path saved) { return saved.resolveSibling(saved.getFileName().toString().replace(".bin", ".fix")); }

    private static Path key(Path dir, String id) { return dir.resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)) + ".bin"); }

    private static Score first(Path file, Path dir, Known k) throws IOException {
        String tail = "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis(), id = file.toAbsolutePath() + tail;
        Path saved = k.saved = key(dir, id);
        Files.createDirectories(dir);
        String was = com.soundgarden.Legacy.was(Minecraft.getInstance().gameDirectory.toPath().toAbsolutePath(), file.toAbsolutePath().toString()) + tail;
        if (!was.equals(id)) for (Path[] p : new Path[][]{{key(dir, was), saved}, {notes(key(dir, was)), notes(saved)}}) if (Files.exists(p[0]) && !Files.exists(p[1])) Files.move(p[0], p[1]);
        if (Files.exists(notes(saved))) try {
            String[] a = Files.readString(notes(saved)).strip().split(" ");
            k.fix = new Fix(Math.max(-1, Math.min(1, Integer.parseInt(a[0]))), Math.floorMod(Integer.parseInt(a[1]), 4), Math.max(-1, Math.min(23, Integer.parseInt(a[2]))), a[3].equals("1"), a.length < 5 ? 0 : Math.floorMod(Integer.parseInt(a[4]), 3),
                java.util.Arrays.stream(a).skip(5).limit(200).map(Integer::parseInt).toList());
        } catch (IOException | RuntimeException e) {
            Soundgarden.LOG.debug("Soundgarden: broken correction", e);
        }
        if (Files.exists(saved)) try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(saved)))) {
            Score s = Score.read(in);
            if (s != null) return s;
        } catch (IOException | RuntimeException e) {
            Soundgarden.LOG.debug("Soundgarden: saved song is broken, listening again", e);
        }
        long t = System.nanoTime();
        float[] x = load(file);
        if (x == null) return null;
        Score s = Ears.listen(x);
        Soundgarden.LOG.info("Soundgarden: learned {} in {} ms", file.getFileName(), (System.nanoTime() - t) / 1_000_000);
        save(s, saved);
        return s;
    }

    /** Вся песня в памяти: моно, 22050 Гц; null — слишком длинная или совсем короткая. */
    private static float[] load(Path file) throws IOException {
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16); JOrbisAudioStream a = new JOrbisAudioStream(in)) {
            AudioFormat f = a.getFormat();
            Down d = new Down(f.getSampleRate(), f.getChannels());
            while (a.readChunk(d::add)) if (d.seconds() > MAX_SECONDS) return null;
            float[] x = d.done();
            return x.length < Ears.RATE * 5 ? null : x;
        }
    }

    // ---------------------------------------------------------------- послушать как следует
    private static void later(Path file, Known k) {
        k.deep = 0;
        synchronized (LATER) {
            LATER.addLast(file);
        }
        slow.execute(() -> {
            Path next;
            synchronized (LATER) {
                next = LATER.pollLast();
            }
            Known n = next == null ? null : KNOWN.get(next);
            if (n == null || n.raw == null) return;
            try {
                long t = System.nanoTime();
                float[] x = load(next);
                if (x == null) return;
                DoubleConsumer pace = pace(n);
                Singer.Heard sung = new Singer.Heard(x);                   // сперва голос: он впереди песни в двадцать раз, и певец вступает сразу
                for (int i = 0; sung.next(); i++) {
                    pace.accept(sung.part() * 0.4);
                    if (i != 0 && i % 4 != 3) continue;
                    sung.decide();
                    n.take(n.raw.sung(sung));
                }
                sung.decide();
                n.take(n.raw.sung(sung));
                Score s = Deep.listen(x, sung, d -> pace.accept(0.4 + d * 0.6));
                n.take(s);
                save(s, n.saved);
                Soundgarden.LOG.info("Soundgarden: listened closely to {} in {} ms, {} guitar, {} bass and {} sung notes", next.getFileName(), (System.nanoTime() - t) / 1_000_000, s.guitar.size(), s.bass.size(), s.melody.size());
            } catch (Throwable e) {                                        // быстрый разбор уже есть — с ним и играем
                Soundgarden.LOG.warn("Soundgarden: cannot listen closely to {}", next.getFileName(), e);
            } finally {
                n.deep = -1;
            }
        });
    }

    /** На слабом процессоре слух после каждого куска отдыхает, чтобы кадры шли ровно. */
    private static DoubleConsumer pace(Known k) {
        int cores = Runtime.getRuntime().availableProcessors();
        double rest = cores <= 2 ? 1 : cores <= 4 ? 0.4 : 0;
        long[] last = {System.nanoTime()};
        return d -> {
            k.deep = (float) Math.max(0, Math.min(1, d));
            long work = System.nanoTime() - last[0];
            if (rest > 0) try {
                Thread.sleep(Math.min(400, (long) (work * rest / 1e6)));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            last[0] = System.nanoTime();
        };
    }

    private static void save(Score s, Path saved) {
        try {
            Path part = saved.resolveSibling(saved.getFileName() + (s.deep ? ".deep" : ".part"));
            try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part)))) {
                s.write(o);
            }
            Files.move(part, saved, StandardCopyOption.REPLACE_EXISTING);
            tidy(saved.getParent());
        } catch (IOException e) {
            Soundgarden.LOG.warn("Soundgarden: cannot save what was learned", e);
        }
    }

    /** Старые разборы не копятся без конца. */
    private static void tidy(Path dir) throws IOException {
        List<Path> all;
        try (Stream<Path> l = Files.list(dir)) {
            all = l.filter(p -> p.toString().endsWith(".bin")).sorted(Comparator.comparingLong(p -> p.toFile().lastModified())).toList();
        }
        for (int i = 0; i < all.size() - KEEP; i++) Files.deleteIfExists(all.get(i));
    }

    private Learn() {}
}
