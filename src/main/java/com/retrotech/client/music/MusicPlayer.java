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
    /** Песня из YouTube играет через свой поток (не через звуковой движок игры). */
    private static com.retrotech.client.tube.StreamAudio stream;
    private static String error;
    /** Когда очередь песен из сети кончилась — дальше играют похожие («радио»). */
    private static boolean radio = true;
    /** Кто-то ещё играет звук (видео) — ставим его на паузу, когда стартует музыка. */
    public static Runnable onStart;
    private static int grace, quiet;
    /** Когда и с какой позиции запущен текущий звук (пока поток открывается, время не идёт). */
    private static long startedNanos, startMs;
    /** Музыку включил телефон: у него своя громкость, и выключение компьютера её не останавливает. */
    public static boolean phone;
    /** Громкость телефона, проценты (её ставит телефон из своих настроек). */
    public static int phoneVolume = 80;

    /** Текущая громкость плеера, проценты: телефона или компьютера — смотря кто играет. */
    public static int volume() {
        return phone ? Math.max(0, Math.min(100, phoneVolume)) : com.retrotech.config.OsConfig.VOLUME.get();
    }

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
        if (t != null && t.stream()) {
            long l = stream != null ? stream.positionMs() : (long) posMs;
            return t.seconds() > 0 ? Math.min(l, t.seconds() * 1000L) : l;
        }
        double p = posMs + (playing && !Minecraft.getInstance().isPaused() ? Math.min(250, (System.nanoTime() - lastNanos) / 1e6) : 0);
        long l = (long) p;
        return t != null && t.seconds() > 0 ? Math.min(l, t.seconds() * 1000L) : l;
    }

    /** Играть список, начиная с трека start (с перемешиванием, если оно включено). */
    public static void play(List<Track> list, int start) {
        if (list.isEmpty()) return;
        for (Track t : list) if (t.missing()) {                          // пропавшие песни плейлиста пропускаем
            List<Track> have = new ArrayList<>();
            int at = 0;
            for (int i = 0; i < list.size(); i++) {
                if (i == start) at = have.size();
                if (!list.get(i).missing()) have.add(list.get(i));
            }
            if (!have.isEmpty()) play(have, Math.min(at, have.size() - 1));
            return;
        }
        phone = false;                                   // кто включает — тот и владелец (телефон выставит после)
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
        if (playing) {
            pause();
            return;
        }
        phone = false;                                   // продолжает тот, кто нажал (телефон выставит после)
        if (stream != null && stream.error() == null) {      // песня из сети: просто снимаем с паузы
            playing = true;
            if (onStart != null) onStart.run();
            stream.setPaused(false);
        } else startAt((long) posMs);
    }

    static List<Track> queue() {
        return queue;
    }

    static int index() {
        return index;
    }

    /** Вернуть прошлую песню на паузе. */
    static void restore(List<Track> q, int at, long ms, boolean sh, boolean rep) {
        base = queue = List.copyOf(q);
        index = Math.max(0, Math.min(at, q.size() - 1));
        shuffle = sh;
        repeat = rep;
        playing = false;
        Track t = current();
        posMs = t != null && t.seconds() > 0 && ms > t.seconds() * 1000L - 3000 ? 0 : Math.max(0, ms);
    }

    /** Растёт при каждом запуске звука: новая песня, перемотка, снятие с паузы. */
    private static int serial;

    static int serial() {
        return serial;
    }

    public static void pause() {
        if (!playing) return;
        playing = false;
        if (stream != null) {
            posMs = stream.positionMs();
            stream.setPaused(true);
            return;
        }
        advance();
        stopSound();
    }

    public static void next() {
        if (queue.isEmpty()) return;
        if (!playing) phone = false;
        index = (index + 1) % queue.size();
        startAt(0);
    }

    public static void prev() {
        if (queue.isEmpty()) return;
        if (!playing) phone = false;
        if (positionMs(0) > 3000) {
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
        else {
            posMs = ms;
            stopStream();
        }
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
        if (stream != null) posMs = stream.positionMs();
        stopSound();
        stopStream();
    }

    /** Ждём сеть (песня из YouTube ещё грузится)? */
    public static boolean buffering() {
        return playing && stream != null && stream.buffering();
    }

    /** Почему не играет песня из сети ("net", "bot", "video") или null. */
    public static String error() {
        return error;
    }

    public static boolean radio() {
        return radio;
    }

    public static void setRadio(boolean on) {
        radio = on;
    }

    private static void stopStream() {
        if (stream != null) {
            stream.stop();
            stream = null;
        }
    }

    private static void startAt(long ms) {
        Track t = current();
        if (t == null) return;
        stopSound();
        stopStream();
        error = null;
        serial++;
        posMs = ms;
        lastNanos = System.nanoTime();
        playing = true;
        grace = 10;
        if (onStart != null) onStart.run();
        Minecraft mc = Minecraft.getInstance();
        mc.getMusicManager().stopPlaying();
        if (t.stream()) {
            if (!com.retrotech.tube.VideoLib.ok()) {
                error = "lib";
                playing = false;
                return;
            }
            stream = new com.retrotech.client.tube.StreamAudio(t.url(), ms, t.path(), t.seconds());
            return;
        }
        Meter.track(t.path(), t.seconds());
        startedNanos = System.nanoTime();
        startMs = ms;
        instance = new OggSoundInstance(t.path(), ms);
        mc.getSoundManager().play(instance);
    }

    private static void stopSound() {
        if (instance != null) {
            instance.cancel();                          // и тот, что ещё открывается, не заиграет вторым
            Minecraft.getInstance().getSoundManager().stop(instance);
            instance = null;
        }
    }

    /** Каждый клиентский тик. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (stream != null) {
            streamTick(mc);
            return;
        }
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
        // пока поток открывается (перемотка далеко в трек), звук ещё не начался — это не конец песни
        if (instance != null && !instance.opened() && System.nanoTime() - startedNanos < 15_000_000_000L) {
            posMs = startMs;
            lastNanos = System.nanoTime();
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

    private static void streamTick(Minecraft mc) {
        if (mc.level == null) {
            stop();
            return;
        }
        stream.tick();
        if (playing && ++quiet % 40 == 0) mc.getMusicManager().stopPlaying();
        if (stream.error() != null) {
            error = stream.error();
            stopStream();
            if (playing && index + 1 < queue.size()) {      // эта не играет — следующая
                String e = error;
                next();
                error = e;
            } else playing = false;
            return;
        }
        if (!stream.ended()) return;
        posMs = 0;
        if (index + 1 < queue.size() || repeat) {
            next();
            return;
        }
        Track t = current();
        List<com.retrotech.tube.Tube.Vid> rel = stream.related();
        if (radio && t != null && t.stream() && !rel.isEmpty()) {          // «радио»: похожие песни следом
            List<Track> q = new ArrayList<>(queue);
            java.util.Set<String> have = new java.util.HashSet<>();
            for (Track x : q) if (x.url() != null) have.add(x.path().toString());
            int added = 0;
            for (com.retrotech.tube.Tube.Vid v : rel) {
                Track n = Library.stream(v);
                if (have.add(n.path().toString())) {
                    q.add(n);
                    if (++added >= 10) break;
                }
            }
            if (added > 0) {
                if (q.size() > 300) {                    // очередь не растёт бесконечно
                    int cut = q.size() - 300;
                    q = new ArrayList<>(q.subList(cut, q.size()));
                    index -= cut;
                }
                queue = List.copyOf(q);
                base = queue;
                next();
                return;
            }
        }
        stopStream();
        playing = false;
    }

    /** После пересканирования: трек, которого больше нет, останавливается. */
    static void libraryChanged(Library lib) {
        Track cur = current();
        if (cur == null || cur.stream()) return;
        for (Track t : lib.tracks) if (t.path().equals(cur.path())) return;
        stop();
        base = queue = List.of();
        index = -1;
        posMs = 0;
    }

    private MusicPlayer() {}
}
