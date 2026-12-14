package com.retrotech.client.tube;

import com.retrotech.RetroTech;
import com.retrotech.client.music.MusicPlayer;
import com.retrotech.config.OsConfig;
import com.retrotech.tube.Player;
import com.retrotech.tube.Tube;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

/**
 * Что сейчас смотрят в «PearTube»: страница видео, проигрыватель, звук, текстура кадра. Одна на всю ОС.
 * Сама переподключается, если YouTube «просрочил» ссылку на поток (403), запоминает место в истории.
 */
public final class TubeSession {
    public enum Phase { IDLE, LOADING, READY, ERROR }

    private static final ResourceLocation TEX_ID = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "tube_video");
    private static VideoTexture texture;

    private Tube.Video video;
    private Tube.Vid pending;
    private CompletableFuture<Tube.Video> loading;
    private Player player;
    private OpenAlSink sink;
    private Phase phase = Phase.IDLE;
    private String error;
    private long startMs;
    private boolean wantPaused;
    private int retries;
    private long savedAt;
    private boolean ended;

    // ------------------------------------------------------------------ запуск
    /** Открыть видео (страница грузится в фоне); startMs &lt; 0 — продолжить с места из истории. */
    public void open(Tube.Vid v, long startMs) {
        stop();
        pending = v;
        video = null;
        error = null;
        ended = false;
        retries = 0;
        wantPaused = false;
        this.startMs = startMs < 0 ? TubeStore.resumeMs(v.id()) : startMs;
        phase = Phase.LOADING;
        loading = Tube.video(v.url(), TubeStore.quality());
    }

    /** Поменять качество: страница видео запрашивается заново, просмотр продолжается с того же места. */
    public void quality(int q) {
        TubeStore.quality(q);
        if (pending == null) return;
        long pos = positionMs();
        boolean p = paused();
        Tube.Vid v = pending;
        open(v, pos);
        wantPaused = p;
    }

    /** Каждый кадр: дождаться страницы, запустить проигрыватель, следить за ошибками. */
    public void tick() {
        if (loading != null && loading.isDone()) {
            CompletableFuture<Tube.Video> f = loading;
            loading = null;
            try {
                video = f.join();
                if (video.source().videoUrl() == null && video.source().hlsUrl() == null) {
                    fail("video");
                } else {
                    startPlayer();
                    phase = Phase.READY;
                }
            } catch (Exception e) {
                fail(reason(e));
            }
        }
        if (player != null) {
            Player.State s = player.state();
            if (s == Player.State.ERROR) {
                if ("expired".equals(player.error()) && retries++ < 2 && pending != null) {   // ссылка устарела — берём новую
                    long pos = positionMs();
                    boolean p = paused();
                    Tube.Vid v = pending;
                    int r = retries;
                    open(v, pos);
                    retries = r;
                    wantPaused = p;
                } else {
                    fail("video");
                }
            } else if (s == Player.State.ENDED && !ended) {
                ended = true;
                save(true);
            }
            if (sink != null) sink.refreshGain();
            if (System.currentTimeMillis() - savedAt > 5000) save(false);
        }
    }

    private void startPlayer() {
        if (MusicPlayer.playing()) MusicPlayer.pause();          // музыка ОС не играет поверх видео
        sink = new OpenAlSink(TubeSession::volume);
        int q = TubeStore.quality();
        player = new Player(video.source(), sink, q * 16 / 9, q, startMs);
        player.setPaused(wantPaused);
        player.start();
        TubeStore.watched(video.vid(), startMs);
        savedAt = System.currentTimeMillis();
    }

    private static double volume() {
        var mc = Minecraft.getInstance();
        return mc.options.getSoundSourceVolume(SoundSource.MASTER) * Math.max(0, Math.min(100, OsConfig.VOLUME.get())) / 100.0;
    }

    private void fail(String why) {
        error = why;
        phase = Phase.ERROR;
        if (player != null) {
            player.stop();
            player = null;
        }
    }

    /** Понятная причина: «бот-проверка», «нет сети», «видео не играет». */
    static String reason(Throwable e) {
        Throwable c = e;
        while (c.getCause() != null && c.getCause() != c) c = c.getCause();
        String n = c.getClass().getSimpleName();
        if (n.contains("NotBot") || n.contains("ReCaptcha")) return "bot";
        if (c instanceof java.io.IOException) return "net";
        return "video";
    }

    // ------------------------------------------------------------------ управление
    public void toggle() {
        if (player == null) {
            wantPaused = !wantPaused;
            return;
        }
        if (ended) {                      // досмотрели — заново
            seek(0);
            return;
        }
        player.setPaused(!player.paused());
    }

    public void setPaused(boolean p) {
        wantPaused = p;
        if (player != null) player.setPaused(p);
    }

    public boolean paused() {
        return player != null ? player.paused() : wantPaused;
    }

    /** Перемотка: проигрыватель пересоздаётся с нужного места (сеть и FFmpeg ищут сразу там). */
    public void seek(long ms) {
        if (video == null) return;
        long dur = durationMs();
        ms = Math.max(0, dur > 0 ? Math.min(ms, dur - 500) : ms);
        boolean p = player != null && player.paused() && !ended;
        if (player != null) player.stop();
        ended = false;
        startMs = ms;
        wantPaused = p;
        startPlayer();
    }

    public void stop() {
        save(true);
        loading = null;
        if (player != null) {
            player.stop();
            player = null;
        }
        sink = null;
        phase = Phase.IDLE;
    }

    private void save(boolean force) {
        if (video == null || player == null) return;
        savedAt = System.currentTimeMillis();
        long pos = ended ? durationMs() : positionMs();
        TubeStore.watched(video.vid(), pos);
        TubeStore.flush(force);
    }

    // ------------------------------------------------------------------ состояние для интерфейса
    public Phase phase() {
        return phase;
    }

    public String error() {
        return error;
    }

    public Tube.Video video() {
        return video;
    }

    public Tube.Vid vid() {
        return video != null ? video.vid() : pending;
    }

    public boolean ended() {
        return ended;
    }

    /** Ждём сеть / ещё не началось. */
    public boolean buffering() {
        if (phase == Phase.LOADING) return true;
        if (player == null) return false;
        Player.State s = player.state();
        return s == Player.State.LOADING || s == Player.State.BUFFERING || player.stalled();
    }

    public long positionMs() {
        if (player == null) return startMs;
        long d = durationMs();
        long p = player.positionUs() / 1000;
        return d > 0 ? Math.min(p, d) : p;
    }

    public long durationMs() {
        if (player != null && player.durationUs() > 0) return player.durationUs() / 1000;
        Tube.Vid v = vid();
        return v != null ? v.seconds() * 1000 : 0;
    }

    public float buffered() {
        return player != null ? player.bufferedFrac : 0;
    }

    public int currentQuality() {
        return video != null && video.source().height() > 0 ? video.source().height() : TubeStore.quality();
    }

    public java.util.List<Integer> qualities() {
        return video != null ? video.source().heights() : java.util.List.of();
    }

    /** Текстура текущего кадра (заливает новый кадр, если пора) или null, если кадра ещё нет. */
    public ResourceLocation frame() {
        if (player == null) return null;
        Player.VideoFrame f = player.frame(player.positionUs());
        if (f == null) return null;
        if (texture == null) {
            texture = new VideoTexture();
            Minecraft.getInstance().getTextureManager().register(TEX_ID, texture);
        }
        texture.upload(f);
        return TEX_ID;
    }

    public int frameW() {
        return player != null ? player.width() : 16;
    }

    public int frameH() {
        return player != null ? player.height() : 9;
    }
}
