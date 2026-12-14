package com.retrotech.client.music;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.sounds.AudioStream;

/**
 * Громкость трека по времени — для визуализатора и «дышащего» фона. Поток звука проходит через {@link Stream}:
 * пока движок читает данные (с опережением), считаем энергию в трёх полосах (низ, середина, верх) для каждого
 * 1/30 секунды трека. Интерфейс берёт значение по текущей позиции воспроизведения — поэтому картинка не убегает
 * вперёд звука.
 */
public final class Meter {
    private static final int FPS = 30;
    private static volatile Object owner;
    private static volatile float[] levels = new float[0];

    /** Новый трек: таблица заводится заново (при перемотке того же трека — сохраняется). */
    static synchronized void track(Object path, int seconds) {
        if (path.equals(owner) && levels.length > 0) return;
        owner = path;
        levels = new float[Math.max(1, seconds + 2) * FPS * 3];
    }

    /** [низ, середина, верх] в 0..1 для позиции ms (с плавным переходом между кадрами таблицы). */
    public static void at(long ms, float[] out) {
        float[] l = levels;
        double f = ms * FPS / 1000.0;
        int i = (int) f;
        float k = (float) (f - i);
        for (int b = 0; b < 3; b++) {
            float a = get(l, i, b), c = get(l, i + 1, b);
            out[b] = a + (c - a) * k;
        }
    }

    private static float get(float[] l, int i, int band) {
        int j = i * 3 + band;
        return i >= 0 && j < l.length ? l[j] : 0;
    }

    /** Счётчик для потока из сети (PCM 16 бит): та же таблица по времени, что и у .ogg. */
    public static Tap tap(Object key, int seconds, long startMs, int rate, int channels) {
        track(key, seconds);
        return new Tap(startMs, rate, channels);
    }

    public static final class Tap {
        private final float[] table = levels;
        private final int channels;
        private final float rate;
        private final long startFrame;
        private long frames;
        private float lp1, lp2;
        private double accLow, accMid, accHigh;
        private int accN;

        Tap(long startMs, int rate, int channels) {
            this.channels = Math.max(1, channels);
            this.rate = rate;
            this.startFrame = (long) (startMs / 1000.0 * rate);
        }

        public void feed(java.nio.ShortBuffer pcm) {
            java.nio.ShortBuffer b = pcm.duplicate();
            int perWindow = Math.max(1, (int) (rate / FPS));
            float aLow = 1 - (float) Math.exp(-2 * Math.PI * 180 / rate), aMid = 1 - (float) Math.exp(-2 * Math.PI * 2200 / rate);
            while (b.remaining() >= channels) {
                float s = 0;
                for (int c = 0; c < channels; c++) s += b.get() / 32768F;
                s /= channels;
                lp1 += (s - lp1) * aLow;
                lp2 += (s - lp2) * aMid;
                float hp = s - lp2, mid = lp2 - lp1;
                accLow += lp1 * lp1;
                accMid += mid * mid;
                accHigh += hp * hp;
                frames++;
                if (++accN >= perWindow) {
                    int j = (int) ((startFrame + frames) / perWindow) * 3;
                    if (j >= 0 && j + 2 < table.length) {
                        table[j] = Stream.curve(Math.sqrt(accLow / accN) * 3.2);
                        table[j + 1] = Stream.curve(Math.sqrt(accMid / accN) * 4.5);
                        table[j + 2] = Stream.curve(Math.sqrt(accHigh / accN) * 9);
                    }
                    accLow = accMid = accHigh = 0;
                    accN = 0;
                }
            }
        }
    }

    /** Обёртка потока: данные не меняет, только считает. */
    static final class Stream implements AudioStream {
        private final AudioStream inner;
        private final float[] table;
        private final int channels;
        private final float rate;
        private long frames;
        private final long startFrame;
        private float lp1, lp2, hp;                    // фильтры по одному полюсу
        private double accLow, accMid, accHigh;
        private int accN;

        Stream(AudioStream inner, long startMs) {
            this.inner = inner;
            this.table = levels;
            AudioFormat f = inner.getFormat();
            this.channels = Math.max(1, f.getChannels());
            this.rate = f.getSampleRate();
            this.startFrame = (long) (startMs / 1000.0 * rate);
        }

        @Override
        public AudioFormat getFormat() {
            return inner.getFormat();
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            ByteBuffer b = inner.read(size);
            if (b != null && b.remaining() > 0) {
                try {
                    measure(b.duplicate().order(ByteOrder.LITTLE_ENDIAN));
                } catch (RuntimeException ignored) {
                    // измерение — украшение; звук важнее
                }
            }
            return b;
        }

        private void measure(ByteBuffer b) {
            int perWindow = Math.max(1, (int) (rate / FPS));
            float aLow = 1 - (float) Math.exp(-2 * Math.PI * 180 / rate), aMid = 1 - (float) Math.exp(-2 * Math.PI * 2200 / rate);
            while (b.remaining() >= 2 * channels) {
                float s = 0;
                for (int c = 0; c < channels; c++) s += b.getShort() / 32768F;
                s /= channels;
                lp1 += (s - lp1) * aLow;                 // низ: до ~180 Гц
                lp2 += (s - lp2) * aMid;                 // всё до ~2.2 кГц
                hp = s - lp2;                            // верх
                float mid = lp2 - lp1;
                accLow += lp1 * lp1;
                accMid += mid * mid;
                accHigh += hp * hp;
                frames++;
                if (++accN >= perWindow) {
                    int i = (int) ((startFrame + frames) / perWindow);
                    int j = i * 3;
                    if (j >= 0 && j + 2 < table.length) {
                        table[j] = curve(Math.sqrt(accLow / accN) * 3.2);
                        table[j + 1] = curve(Math.sqrt(accMid / accN) * 4.5);
                        table[j + 2] = curve(Math.sqrt(accHigh / accN) * 9);
                    }
                    accLow = accMid = accHigh = 0;
                    accN = 0;
                }
            }
        }

        private static float curve(double v) {
            return (float) Math.min(1, Math.pow(Math.max(0, v), 0.7));
        }

        @Override
        public void close() throws IOException {
            inner.close();
        }
    }

    private Meter() {}
}
