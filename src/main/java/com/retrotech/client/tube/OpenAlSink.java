package com.retrotech.client.tube;

import com.retrotech.tube.Player;
import java.nio.ShortBuffer;
import java.util.ArrayDeque;
import java.util.function.DoubleSupplier;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.system.MemoryUtil;

/**
 * Звук видео напрямую через OpenAL (тот же контекст, что у звуков игры): свой источник и очередь буферов по
 * ~100 мс. Плюс прямого вывода — точные часы: сколько сэмплов реально проиграно (по ним идёт картинка),
 * и мгновенная пауза. Источник «у головы» слушателя: видео смотрят, сидя за компьютером.
 */
public final class OpenAlSink implements Player.AudioSink {
    private static final int CHUNK_FRAMES = 4800;     // 100 мс при 48 кГц
    private static final int BUFFERS = 6;             // до ~0.6 с в очереди

    private final DoubleSupplier volume;
    private int source;
    private final ArrayDeque<Integer> free = new ArrayDeque<>();
    private final ArrayDeque<Integer> sizes = new ArrayDeque<>();
    private int[] buffers;
    private int rate = 48000, channels = 2;
    private ShortBuffer staging;
    private int stagedFrames;
    private long processedFrames;
    private volatile boolean paused, closed, opened;

    public OpenAlSink(DoubleSupplier volume) {
        this.volume = volume;
    }

    @Override
    public synchronized void open(int rate, int channels) {
        this.rate = rate;
        this.channels = channels;
        source = AL10.alGenSources();
        buffers = new int[BUFFERS];
        AL10.alGenBuffers(buffers);
        for (int b : buffers) free.add(b);
        AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
        AL10.alSource3f(source, AL10.AL_POSITION, 0, 0, 0);
        AL10.alSourcef(source, AL10.AL_ROLLOFF_FACTOR, 0);
        AL10.alSourcef(source, AL10.AL_GAIN, (float) volume.getAsDouble());
        staging = MemoryUtil.memAllocShort(CHUNK_FRAMES * channels);
        opened = true;
    }

    @Override
    public void write(ShortBuffer pcm, int frames) throws InterruptedException {
        ShortBuffer in = pcm.duplicate();
        while (in.hasRemaining()) {
            boolean full;
            synchronized (this) {           // под замком: close() может освободить staging в другом потоке
                if (closed) return;
                int room = (CHUNK_FRAMES - stagedFrames) * channels;
                int n = Math.min(room, in.remaining());
                ShortBuffer part = in.duplicate();
                part.limit(part.position() + n);
                staging.put(part);
                in.position(in.position() + n);
                stagedFrames += n / channels;
                full = stagedFrames >= CHUNK_FRAMES;
            }
            if (full) queueStaged();
        }
    }

    private void queueStaged() throws InterruptedException {
        int buf;
        while (true) {
            if (closed) return;
            synchronized (this) {
                if (closed) return;
                reclaim();
                Integer b = free.poll();
                if (b != null) {
                    buf = b;
                    break;
                }
            }
            Thread.sleep(4);
        }
        synchronized (this) {
            if (closed) return;
            staging.flip();
            AL10.alBufferData(buf, channels == 2 ? AL10.AL_FORMAT_STEREO16 : AL10.AL_FORMAT_MONO16, staging, rate);
            AL10.alSourceQueueBuffers(source, buf);
            sizes.add(stagedFrames);
            staging.clear();
            stagedFrames = 0;
            AL10.alSourcef(source, AL10.AL_GAIN, (float) volume.getAsDouble());
            // запуск (и перезапуск после «голодания», если сеть не успела)
            if (!paused && AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE) != AL10.AL_PLAYING) AL10.alSourcePlay(source);
        }
    }

    /** Забрать проигранные буферы. Вызывать под synchronized. */
    private void reclaim() {
        int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
        while (processed-- > 0) {
            int b = AL10.alSourceUnqueueBuffers(source);
            free.add(b);
            Integer n = sizes.poll();
            if (n != null) processedFrames += n;
        }
    }

    @Override
    public synchronized long playedUs() {
        if (!opened || closed) return -1;
        reclaim();
        int offset = AL10.alGetSourcei(source, AL11.AL_SAMPLE_OFFSET);
        return (processedFrames + offset) * 1_000_000L / rate;
    }

    @Override
    public synchronized void pause(boolean p) {
        paused = p;
        if (!opened || closed) return;
        if (p) AL10.alSourcePause(source);
        else if (!sizes.isEmpty()) AL10.alSourcePlay(source);
    }

    @Override
    public void flush() throws InterruptedException {
        boolean any;
        synchronized (this) {
            if (closed || !opened) return;
            any = stagedFrames > 0;
        }
        if (any) queueStaged();
    }

    @Override
    public synchronized boolean drained() {
        if (!opened || closed) return true;
        reclaim();
        return sizes.isEmpty();
    }

    /** Громкость меняют на ходу (ползунок, громкость игры). */
    public synchronized void refreshGain() {
        if (opened && !closed) AL10.alSourcef(source, AL10.AL_GAIN, (float) volume.getAsDouble());
    }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        if (!opened) return;
        try {
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, 0);
            AL10.alDeleteSources(source);
            AL10.alDeleteBuffers(buffers);
        } catch (Throwable ignored) {
            // звуковой движок могли перезапустить — ресурсы уже освобождены
        }
        MemoryUtil.memFree(staging);
    }
}
