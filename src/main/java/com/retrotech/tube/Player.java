package com.retrotech.tube;

import java.nio.ByteBuffer;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.bytedeco.ffmpeg.global.avutil;
import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegLogCallback;
import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.FrameGrabber;

/**
 * Проигрыватель: два потока декодирования (картинка и звук) через FFmpeg. Картинка сразу переводится в RGBA
 * нужного размера и складывается в маленькую очередь готовых кадров; звук уходит в {@link AudioSink}.
 * Часы — по звуку (сколько реально проиграно), без звука — по реальному времени. Отрисовка берёт кадр,
 * которому «пора» ({@link #frame(long)}), опоздавшие кадры декодер пропускает без перевода в RGBA.
 * Не зависит от Minecraft: вывод звука и текстура — снаружи.
 */
public final class Player {
    public enum State { LOADING, PLAYING, PAUSED, BUFFERING, ENDED, ERROR }

    /** Вывод звука: PCM 16 бит со знаком, чередование каналов. */
    public interface AudioSink {
        void open(int rate, int channels);

        /** Записать сэмплы; может ждать, пока освободится место (держим ~0.4 с впереди). */
        void write(ShortBuffer pcm, int samplesPerChannel) throws InterruptedException;

        /** Сколько микросекунд звука уже проиграно с момента open (или -1, если неизвестно). */
        long playedUs();

        void pause(boolean paused);

        void close();

        /** Дописать в очередь хвост, не набравший целого буфера (конец потока). */
        default void flush() throws InterruptedException {}

        /** Всё записанное уже проиграно. */
        default boolean drained() {
            return true;
        }
    }

    /** Готовый кадр: RGBA без отступов, w*h*4 байт. */
    public static final class VideoFrame {
        public final ByteBuffer rgba;
        public final int w, h;
        public long ptsUs;

        VideoFrame(int w, int h) {
            this.w = w;
            this.h = h;
            this.rgba = ByteBuffer.allocateDirect(w * h * 4);
        }
    }

    private final Tube.Source src;
    private final AudioSink sink;
    private final int outW, outH;
    private volatile State state = State.LOADING;
    private volatile String error;
    private volatile boolean paused, stopped;
    private final long startUs;
    private volatile long durationUs;
    // часы
    private volatile long clockBaseUs;      // позиция в момент старта звука/часов
    private volatile long wallStart = -1;   // System.nanoTime() старта часов (если нет звука)
    private volatile long pausedAt = -1;
    private volatile boolean audioClock;
    private volatile boolean audioStarted;
    // кадры
    private final ArrayBlockingQueue<VideoFrame> ready = new ArrayBlockingQueue<>(4);
    private final ArrayDeque<VideoFrame> free = new ArrayDeque<>();
    private volatile VideoFrame shown;
    private Thread videoThread, audioThread;
    private RangeStream vIn, aIn;
    /** Подсказка для интерфейса: сколько секунд уже скачано вперёд (грубо). */
    public volatile float bufferedFrac;
    private volatile boolean videoEnded, audioEnded;
    /** Только звук (музыка): картинку не качаем и не декодируем. */
    private boolean audioOnly;

    static {
        try {
            FFmpegLogCallback.setLevel(avutil.AV_LOG_ERROR);
            avutil.av_log_set_level(avutil.AV_LOG_ERROR);
        } catch (Throwable ignored) {
            // логирование — не главное
        }
    }

    /**
     * Загрузить нативный FFmpeg заранее (в фоновом потоке): иначе первая загрузка библиотек — десятки мегабайт —
     * случается при первом видео. Безопасно вызывать сколько угодно раз.
     */
    public static void warm() {
        try {
            FFmpegFrameGrabber.tryLoad();
        } catch (Throwable ignored) {
            // не вышло — загрузится при первом видео, там и будет понятная ошибка
        }
    }

    /** Меньше «прощупывания» потока перед первым кадром: формат и кодек YouTube известны сразу из заголовка. */
    private static void fastStart(FFmpegFrameGrabber g) {
        g.setOption("probesize", "262144");
        g.setOption("analyzeduration", "700000");
    }

    /**
     * @param maxW,maxH — в какой размер вписать картинку (кадры масштабирует FFmpeg)
     * @param startMs   — с какого места
     */
    public Player(Tube.Source src, AudioSink sink, int maxW, int maxH, long startMs) {
        this.src = src;
        this.sink = sink;
        int sw = src.width() > 0 ? src.width() : 16, sh = src.height() > 0 ? src.height() : 9;
        float k = Math.min(maxW / (float) sw, maxH / (float) sh);
        k = Math.min(k, 1);                            // не растягиваем больше оригинала
        this.outW = Math.max(16, Math.round(sw * k) & ~1);
        this.outH = Math.max(16, Math.round(sh * k) & ~1);
        this.startUs = Math.max(0, startMs) * 1000;
        this.clockBaseUs = startUs;
        for (int i = 0; i < 5; i++) free.add(new VideoFrame(outW, outH));
    }

    public int width() {
        return outW;
    }

    public int height() {
        return outH;
    }

    public State state() {
        return state;
    }

    public String error() {
        return error;
    }

    public long durationUs() {
        return durationUs;
    }

    public void start() {
        boolean live = src.hlsUrl() != null;
        audioOnly = !live && src.videoUrl() == null && src.audioUrl() != null;
        if (!audioOnly) {
            videoThread = new Thread(() -> runVideo(live), "PearTube-video");
            videoThread.setDaemon(true);
            videoThread.setPriority(Thread.NORM_PRIORITY);          // не вперёд потока игры
            videoThread.start();
        }
        if ((live || src.audioUrl() != null) && sink != null) {
            audioClock = true;
            audioThread = new Thread(this::runAudio, "PearTube-audio");
            audioThread.setDaemon(true);
            audioThread.start();
        }
    }

    // ------------------------------------------------------------------ часы
    /** Текущая позиция воспроизведения, мкс. */
    public long positionUs() {
        if (audioClock) {
            if (!audioStarted) return clockBaseUs;
            long p = sink.playedUs();
            if (p >= 0) return clockBaseUs + p;
        }
        if (wallStart < 0) return clockBaseUs;
        long now = pausedAt >= 0 ? pausedAt : System.nanoTime();
        return clockBaseUs + (now - wallStart) / 1000;
    }

    public void setPaused(boolean p) {
        if (paused == p) return;
        paused = p;
        if (sink != null && audioClock) sink.pause(p);
        if (p) pausedAt = System.nanoTime();
        else if (pausedAt >= 0) {
            if (wallStart >= 0) wallStart += System.nanoTime() - pausedAt;
            pausedAt = -1;
        }
        if (state == State.PLAYING || state == State.PAUSED) state = p ? State.PAUSED : State.PLAYING;
    }

    public boolean paused() {
        return paused;
    }

    // ------------------------------------------------------------------ кадры для отрисовки
    /** Кадр, который пора показать (или прежний, если новый ещё не наступил). null — пока ничего. */
    public VideoFrame frame(long nowUs) {
        VideoFrame next;
        while ((next = ready.peek()) != null && next.ptsUs <= nowUs + 8000) {
            ready.poll();
            VideoFrame old = shown;
            shown = next;
            if (old != null) recycle(old);
        }
        // звука ещё нет, а кадр уже есть — показываем первый кадр сразу
        if (shown == null && (next = ready.peek()) != null && !audioStarted) {
            ready.poll();
            shown = next;
        }
        return shown;
    }

    private void recycle(VideoFrame f) {
        synchronized (free) {
            free.add(f);
            free.notifyAll();
        }
    }

    private VideoFrame takeFree() throws InterruptedException {
        synchronized (free) {
            while (free.isEmpty() && !stopped) free.wait(50);
            return free.poll();
        }
    }

    // ------------------------------------------------------------------ декодирование картинки
    private void runVideo(boolean live) {
        FFmpegFrameGrabber g = null;
        try {
            if (live) {
                g = new FFmpegFrameGrabber(src.hlsUrl());
                g.setOption("user_agent", src.userAgent());
            } else {
                vIn = new RangeStream(src.videoUrl(), src.videoLength(), src.userAgent(), 512 << 10, 6);
                g = new FFmpegFrameGrabber(vIn, Integer.MAX_VALUE);
                fastStart(g);
            }
            g.setImageMode(FrameGrabber.ImageMode.COLOR);
            g.setPixelFormat(avutil.AV_PIX_FMT_RGBA);
            g.setImageWidth(outW);
            g.setImageHeight(outH);
            g.setImageScalingFlags(org.bytedeco.ffmpeg.global.swscale.SWS_BILINEAR);
            // не все ядра сразу: половину оставляем игре, иначе она дёргается на каждом тяжёлом кадре
            g.setVideoOption("threads", String.valueOf(Math.max(1, Math.min(4, Runtime.getRuntime().availableProcessors() / 2))));
            g.start();
            durationUs = Math.max(durationUs, g.getLengthInTime());
            if (startUs > 0 && !live) g.setVideoTimestamp(startUs);
            if (!audioClock) {
                clockBaseUs = startUs;
                wallStart = System.nanoTime();
                if (paused) pausedAt = wallStart;
            }
            if (state == State.LOADING) state = paused ? State.PAUSED : State.PLAYING;
            long lastTs = -1;
            while (!stopped) {
                // отстаём больше чем на 150 мс — следующий кадр декодируем без перевода в RGBA (дёшево) и выбрасываем
                long now = positionUs();
                boolean late = !paused && lastTs >= 0 && shown != null && ready.isEmpty() && lastTs + 150_000 < now;
                Frame f = g.grabFrame(false, true, !late, false, false);
                if (f == null) break;
                if (f.image == null) continue;
                long ts = f.timestamp;
                lastTs = ts;
                if (late) continue;
                VideoFrame out = takeFree();
                if (out == null) break;
                copy(f, out);
                out.ptsUs = ts;
                while (!stopped && !ready.offer(out, 30, TimeUnit.MILLISECONDS)) {
                    // очередь полна — ждём, пока отрисовка заберёт (заодно это пауза)
                }
                if (vIn != null && vIn.length() > 0) bufferedFrac = (float) Math.min(1, vIn.received / (double) vIn.length());
            }
            if (!stopped && !live && cutShort(lastTs, vIn)) {             // поток оборвался посреди видео — не «конец»
                fail(new java.io.IOException("cut at " + lastTs / 1000 + " ms"), vIn, true);
                return;
            }
            videoEnded = true;
            if (!stopped) {
                while (!stopped && (!ready.isEmpty() || (audioClock && !audioEnded))) TimeUnit.MILLISECONDS.sleep(30);
                if (!stopped) state = State.ENDED;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            if (!stopped) fail(t, vIn);
        } finally {
            close(g);
        }
    }

    private static void copy(Frame f, VideoFrame out) {
        ByteBuffer src = (ByteBuffer) f.image[0];
        int rowBytes = out.w * 4;
        int stride = f.imageStride > 0 ? f.imageStride : rowBytes;
        ByteBuffer dst = out.rgba;
        dst.clear();
        if (stride == rowBytes && f.imageWidth == out.w) {
            ByteBuffer s = src.duplicate();
            s.position(0).limit(Math.min(s.capacity(), rowBytes * out.h));
            dst.put(s);
        } else {
            ByteBuffer s = src.duplicate();
            int rows = Math.min(out.h, f.imageHeight);
            int copy = Math.min(rowBytes, f.imageWidth * 4);
            for (int y = 0; y < rows; y++) {
                s.limit(y * stride + copy).position(y * stride);
                dst.position(y * rowBytes);
                dst.put(s);
            }
        }
        dst.position(0).limit(rowBytes * out.h);
    }

    // ------------------------------------------------------------------ декодирование звука
    private void runAudio() {
        FFmpegFrameGrabber g = null;
        try {
            if (src.hlsUrl() != null) {                 // трансляция: звук из того же HLS
                g = new FFmpegFrameGrabber(src.hlsUrl());
                g.setOption("user_agent", src.userAgent());
            } else {
                aIn = src.audioUrl().equals(src.videoUrl()) || audioOnly
                        ? new RangeStream(src.audioUrl(), src.audioLength(), src.userAgent(), 1 << 20, 2)
                        : new RangeStream(src.audioUrl(), src.audioLength(), src.userAgent(), 256 << 10, 2);
                g = new FFmpegFrameGrabber(aIn, Integer.MAX_VALUE);
                fastStart(g);
            }
            g.setSampleMode(FrameGrabber.SampleMode.SHORT);
            g.setAudioChannels(2);
            g.setSampleRate(48000);
            g.start();
            durationUs = Math.max(durationUs, g.getLengthInTime());
            if (startUs > 0 && src.hlsUrl() == null) g.setAudioTimestamp(startUs);
            sink.open(48000, 2);
            if (paused) sink.pause(true);
            boolean first = true;
            long lastTs = -1;
            while (!stopped) {
                Frame f = g.grabSamples();
                if (f == null) break;
                if (f.samples == null || !(f.samples[0] instanceof ShortBuffer sb)) continue;
                lastTs = f.timestamp;
                if (first) {
                    clockBaseUs = Math.max(0, g.getTimestamp());
                    first = false;
                }
                int n = sb.remaining() / 2;
                if (n <= 0) continue;
                sink.write(sb, n);
                audioStarted = true;
                if (state == State.LOADING || state == State.BUFFERING) state = paused ? State.PAUSED : State.PLAYING;
                if (audioOnly && aIn.length() > 0) bufferedFrac = (float) Math.min(1, aIn.received / (double) aIn.length());
            }
            if (!stopped && src.hlsUrl() == null && cutShort(lastTs, aIn)) {   // звук оборвался раньше конца песни
                if (audioOnly) {
                    fail(new java.io.IOException("cut at " + lastTs / 1000 + " ms"), aIn, true);
                    return;
                }
            }
            if (!stopped) sink.flush();
            audioEnded = true;
            if (audioOnly) {                            // дослушиваем то, что уже в очереди, — и конец
                while (!stopped && !sink.drained()) TimeUnit.MILLISECONDS.sleep(30);
                if (!stopped) state = State.ENDED;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Throwable t) {
            // звук не завёлся — смотрим без звука, по реальным часам
            System.err.println("[PearTube] audio failed: " + t);
            t.printStackTrace();
            audioEnded = true;
            if (audioOnly) {                            // картинки нет — без звука играть нечего
                if (!stopped) fail(t, aIn);
                return;
            }
            if (!stopped && !audioStarted) {
                audioClock = false;
                if (wallStart < 0) {
                    wallStart = System.nanoTime();
                    if (paused) pausedAt = wallStart;
                }
            }
        } finally {
            close(g);
        }
    }

    // ------------------------------------------------------------------ состояние
    /** Ждём сеть? (для значка буферизации) */
    public boolean stalled() {
        return state == State.PLAYING && ((vIn != null && vIn.waiting && ready.isEmpty()) || (aIn != null && aIn.waiting));
    }

    /** Поток кончился заметно раньше длительности файла (обрыв сети, просроченная ссылка)? */
    private boolean cutShort(long lastTs, RangeStream in) {
        if (durationUs <= 0 || lastTs < 0) return in != null && in.failure() != null;
        return lastTs < durationUs - 3_000_000L;
    }

    private void fail(Throwable t, RangeStream in) {
        fail(t, in, false);
    }

    /** resumable — обрыв посреди воспроизведения: сессия возьмёт свежую ссылку и продолжит с того же места. */
    private void fail(Throwable t, RangeStream in, boolean resumable) {
        System.err.println("[PearTube] playback failed: " + t);
        if (!resumable) t.printStackTrace();
        String msg = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
        if (resumable || in != null && in.failure() instanceof Http.HttpStatus hs && hs.code == 403) msg = "expired";
        error = msg;
        state = State.ERROR;
    }

    public void stop() {
        stopped = true;
        if (vIn != null) vIn.close();
        if (aIn != null) aIn.close();
        if (videoThread != null) videoThread.interrupt();
        if (audioThread != null) audioThread.interrupt();
        if (sink != null) sink.close();
        synchronized (free) {
            free.notifyAll();
        }
    }

    private static void close(FFmpegFrameGrabber g) {
        if (g == null) return;
        try {
            g.stop();
            g.release();
        } catch (Throwable ignored) {
            // закрываем как получится
        }
    }
}
