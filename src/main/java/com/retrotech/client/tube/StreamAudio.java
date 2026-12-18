package com.retrotech.client.tube;

import com.retrotech.client.music.Meter;
import com.retrotech.config.OsConfig;
import com.retrotech.tube.Player;
import com.retrotech.tube.Tube;
import java.nio.ShortBuffer;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

/**
 * Песня из YouTube для «Музыки»: только звук, без картинки. Ссылка на поток берётся в фоне, звук идёт тем же
 * проигрывателем, что и видео (FFmpeg → OpenAL), и по пути считается громкость полос для визуализатора.
 * Если YouTube «просрочил» ссылку — берёт новую и продолжает с того же места.
 */
public final class StreamAudio {
    private final String url;
    private final Object meterKey;
    private final int seconds;
    private CompletableFuture<Tube.Audio> loading;
    private Tube.Audio audio;
    private Player player;
    private OpenAlSink sink;
    private long startMs;
    private boolean paused;
    private String error;
    private int retries;

    public StreamAudio(String url, long startMs, Object meterKey, int seconds) {
        this.url = url;
        this.startMs = Math.max(0, startMs);
        this.meterKey = meterKey;
        this.seconds = seconds;
        this.loading = Tube.audio(url);
    }

    /** Каждый тик: дождаться ссылки, запустить звук, следить за ошибками. */
    public void tick() {
        if (loading != null && loading.isDone() && VideoWarm.ready()) {
            CompletableFuture<Tube.Audio> f = loading;
            loading = null;
            try {
                audio = f.join();
                start();
            } catch (Exception e) {
                error = TubeSession.reason(e);
            }
        }
        if (player != null) {
            if (player.state() == Player.State.PLAYING && positionMs() - startMs > 30_000) retries = 0;   // играет — счётчик сначала
            if (player.state() == Player.State.ERROR) {
                if ("expired".equals(player.error()) && retries++ < 3) {
                    startMs = positionMs();
                    player.stop();
                    player = null;
                    loading = Tube.audio(url, true);
                } else {
                    error = "video";
                    player.stop();
                    player = null;
                }
            }
            if (sink != null) sink.refreshGain();
        }
    }

    private void start() {
        sink = new OpenAlSink(StreamAudio::volume);
        OpenAlSink out = sink;
        int secs = seconds > 0 ? seconds : (int) audio.seconds();
        Player.AudioSink tapped = new Player.AudioSink() {
            private Meter.Tap tap;

            @Override
            public void open(int rate, int channels) {
                tap = Meter.tap(meterKey, secs, startMs, rate, channels);
                out.open(rate, channels);
            }

            @Override
            public void write(ShortBuffer pcm, int samplesPerChannel) throws InterruptedException {
                try {
                    tap.feed(pcm);
                } catch (RuntimeException ignored) {
                    // визуализатор — украшение
                }
                out.write(pcm, samplesPerChannel);
            }

            @Override
            public long playedUs() {
                return out.playedUs();
            }

            @Override
            public void pause(boolean p) {
                out.pause(p);
            }

            @Override
            public void close() {
                out.close();
            }

            @Override
            public void flush() throws InterruptedException {
                out.flush();
            }

            @Override
            public boolean drained() {
                return out.drained();
            }
        };
        player = new Player(audio.source(), tapped, 16, 16, startMs);
        player.setPaused(paused);
        player.start();
    }

    static double volume() {
        var mc = Minecraft.getInstance();
        return mc.options.getSoundSourceVolume(SoundSource.MASTER) * Math.max(0, Math.min(100, com.retrotech.client.music.MusicPlayer.volume())) / 100.0;
    }

    public void setPaused(boolean p) {
        paused = p;
        if (player != null) player.setPaused(p);
    }

    public long positionMs() {
        if (player == null) return startMs;
        return player.positionUs() / 1000;
    }

    /** Длительность по данным потока (если в списке её не было). */
    public long durationMs() {
        if (player != null && player.durationUs() > 0) return player.durationUs() / 1000;
        return audio != null ? audio.seconds() * 1000 : seconds * 1000L;
    }

    public boolean ended() {
        return player != null && player.state() == Player.State.ENDED;
    }

    public String error() {
        return error;
    }

    public boolean buffering() {
        if (error != null) return false;
        if (loading != null || player == null) return true;
        Player.State s = player.state();
        return s == Player.State.LOADING || s == Player.State.BUFFERING || player.stalled();
    }

    public List<Tube.Vid> related() {
        return audio != null ? audio.related() : List.of();
    }

    public void stop() {
        loading = null;
        if (player != null) {
            player.stop();
            player = null;
        }
        sink = null;
    }
}
