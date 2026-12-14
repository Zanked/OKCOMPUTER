package com.retrotech.client.music;

import com.retrotech.client.music.Library.Track;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;

/** Очередь и состояние плеера. Время считается по клиентским тикам, поэтому пауза игры его не сбивает. */
public final class MusicPlayer {
    private static List<Track> base = List.of();
    private static List<Track> queue = List.of();
    private static int index = -1;
    private static boolean playing, shuffle, repeat;
    /** Позиция в треке; идёт по реальному времени (а не по тикам), поэтому полоса перемотки едет плавно. */
    private static double posMs;
    private static long lastNanos = System.nanoTime();
    private static OggSoundInstance instance;
    private static int grace, quiet;

    private static void advance() {
        long now = System.nanoTime();
        posMs += Math.min(250, (now - lastNanos) / 1e6);
        lastNanos = now;
    }

    public static Track current() {
        return index >= 0 && index < queue.size() ? queue.get(index) : null;
    }

    /** Следующие n треков очереди (с учётом повтора). */
    public static List<Track> upNext(int n) {
        List<Track> out = new ArrayList<>();
        if (queue.isEmpty() || index < 0) return out;
        for (int i = 1; i <= n && i < queue.size(); i++) {
            int k = index + i;
            if (k >= queue.size()) {
                if (!repeat) break;
                k %= queue.size();
            }
            out.add(queue.get(k));
        }
        return out;
    }

    public static boolean playing() {
        return playing;
    }

    public static boolean shuffle() {
        return shuffle;
    }

    public static boolean repeat() {
        return repeat;
    }

    public static long positionMs(float partialTick) {
        Track t = current();
        double p = posMs + (playing && !Minecraft.getInstance().isPaused() ? Math.min(250, (System.nanoTime() - lastNanos) / 1e6) : 0);
        long l = (long) p;
        return t != null && t.seconds() > 0 ? Math.min(l, t.seconds() * 1000L) : l;
    }

    /** Играть список, начиная с трека start (с перемешиванием, если оно включено). */
    public static void play(List<Track> list, int start) {
        if (list.isEmpty()) return;
        base = List.copyOf(list);
        start = Math.max(0, Math.min(start, base.size() - 1));
        Track first = base.get(start);
        if (shuffle) {
            List<Track> q = new ArrayList<>(base);
            q.remove(start);
            Collections.shuffle(q);
            q.add(0, first);
            queue = q;
            index = 0;
        } else {
            queue = base;
            index = start;
        }
        startAt(0);
    }

    public static void toggle() {
        if (current() == null) {
            if (!Library.get().tracks.isEmpty()) play(Library.get().tracks, 0);
            return;
        }
        if (playing) pause();
        else startAt((long) posMs);
    }

    public static void pause() {
        if (!playing) return;
        advance();
        playing = false;
        stopSound();
    }

    public static void next() {
        if (queue.isEmpty()) return;
        index = (index + 1) % queue.size();
        startAt(0);
    }

    public static void prev() {
        if (queue.isEmpty()) return;
        if (posMs > 3000) {
            startAt(0);
            return;
        }
        index = (index - 1 + queue.size()) % queue.size();
        startAt(0);
    }

    public static void seek(double fraction) {
        Track t = current();
        if (t == null || t.seconds() <= 0) return;
        long ms = (long) (Math.max(0, Math.min(0.995, fraction)) * t.seconds() * 1000);
        if (playing) startAt(ms);
        else posMs = ms;
    }

    public static void setShuffle(boolean on) {
        shuffle = on;
        Track cur = current();
        if (cur == null) return;
        if (on) {
            List<Track> q = new ArrayList<>(base);
            q.remove(cur);
            Collections.shuffle(q);
            q.add(0, cur);
            queue = q;
            index = 0;
        } else {
            queue = base;
            index = Math.max(0, base.indexOf(cur));
        }
    }

    public static void setRepeat(boolean on) {
        repeat = on;
    }

    public static void stop() {
        playing = false;
        stopSound();
    }

    private static void startAt(long ms) {
        Track t = current();
        if (t == null) return;
        stopSound();
        posMs = ms;
        lastNanos = System.nanoTime();
        playing = true;
        grace = 10;
        Meter.track(t.path(), t.seconds());
        instance = new OggSoundInstance(t.path(), ms);
        Minecraft mc = Minecraft.getInstance();
        mc.getMusicManager().stopPlaying();
        mc.getSoundManager().play(instance);
    }

    private static void stopSound() {
        if (instance != null) {
            Minecraft.getInstance().getSoundManager().stop(instance);
            instance = null;
        }
    }

    /** Каждый клиентский тик. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!playing) return;
        if (mc.level == null) {           // вышли из мира: звук уже остановлен движком
            playing = false;
            instance = null;
            return;
        }
        if (mc.isPaused()) {
            lastNanos = System.nanoTime();
            return;
        }
        advance();
        if (++quiet % 40 == 0) mc.getMusicManager().stopPlaying();   // фоновая музыка игры не накладывается
        Track t = current();
        if (grace > 0) {
            grace--;
            return;
        }
        boolean ended = instance == null || !mc.getSoundManager().isActive(instance);
        if (t != null && t.seconds() > 0 && posMs > t.seconds() * 1000L + 2000) ended = true;
        if (ended) {
            instance = null;
            if (index + 1 < queue.size() || repeat) next();
            else {
                playing = false;
                posMs = 0;
            }
        }
    }

    /** После пересканирования: трек, которого больше нет, останавливается. */
    static void libraryChanged(Library lib) {
        Track cur = current();
        if (cur == null) return;
        for (Track t : lib.tracks) if (t.path().equals(cur.path())) return;
        stop();
        base = queue = List.of();
        index = -1;
        posMs = 0;
    }

    private MusicPlayer() {}
}
