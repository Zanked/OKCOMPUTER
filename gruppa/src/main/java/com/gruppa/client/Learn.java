package com.gruppa.client;

import com.gruppa.Gruppa;
import com.gruppa.ears.Down;
import com.gruppa.ears.Ears;
import com.gruppa.ears.Score;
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
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Stream;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;

/** Группа разучивает песни игрока: каждый .ogg один раз прослушивается целиком в фоне, разбор остаётся на диске. */
final class Learn {
    /** Длиннее — не песня, а сборник: столько в память не кладём. */
    private static final int MAX_SECONDS = 15 * 60, KEEP = 400;
    /** Пусто — разучить не вышло. */
    private static final Map<Path, Optional<Score>> KNOWN = new ConcurrentHashMap<>();
    private static final Map<Path, Boolean> BUSY = new ConcurrentHashMap<>();
    private static ExecutorService thread;

    /** Разобранная песня; null — ещё разучивается (или пока не просили: тогда начнёт), empty — не вышло. */
    static Optional<Score> get(Path file) {
        Optional<Score> s = KNOWN.get(file);
        if (s != null) return s;
        if (BUSY.putIfAbsent(file, true) == null) {
            if (thread == null) thread = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "gruppa-ears");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);                        // игре не мешать
                return t;
            });
            Path dir = Minecraft.getInstance().gameDirectory.toPath().resolve("gruppa/heard");
            thread.execute(() -> {
                Score r = null;
                try {
                    r = learn(file, dir);
                } catch (Throwable t) {
                    Gruppa.LOG.warn("Gruppa: cannot learn {}", file.getFileName(), t);
                }
                if (KNOWN.size() > 60) KNOWN.clear();
                KNOWN.put(file, Optional.ofNullable(r));
                BUSY.remove(file);
            });
        }
        return null;
    }

    private static Score learn(Path file, Path dir) throws IOException {
        String id = file.toAbsolutePath() + "|" + Files.size(file) + "|" + Files.getLastModifiedTime(file).toMillis();
        Path saved = dir.resolve(UUID.nameUUIDFromBytes(id.getBytes(StandardCharsets.UTF_8)) + ".bin");
        if (Files.exists(saved)) try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(saved)))) {
            Score s = Score.read(in);
            if (s != null) return s;
        } catch (IOException e) {
            Gruppa.LOG.debug("Gruppa: saved song is broken, listening again", e);
        }
        long t = System.nanoTime();
        float[] x;
        try (InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16); JOrbisAudioStream a = new JOrbisAudioStream(in)) {
            AudioFormat f = a.getFormat();
            Down d = new Down(f.getSampleRate(), f.getChannels());
            while (a.readChunk(d::add)) if (d.seconds() > MAX_SECONDS) return null;
            x = d.done();
        }
        if (x.length < Ears.RATE * 5) return null;
        Score s = Ears.listen(x);
        Gruppa.LOG.info("Gruppa: learned {} in {} ms", file.getFileName(), (System.nanoTime() - t) / 1_000_000);
        try {
            Files.createDirectories(dir);
            Path part = dir.resolve(saved.getFileName() + ".part");
            try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(part)))) {
                s.write(o);
            }
            Files.move(part, saved, StandardCopyOption.REPLACE_EXISTING);
            tidy(dir);
        } catch (IOException e) {
            Gruppa.LOG.warn("Gruppa: cannot save what was learned", e);
        }
        return s;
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
