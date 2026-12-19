package com.retrotech.client.phone;

import java.util.concurrent.atomic.AtomicInteger;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javax.sound.sampled.TargetDataLine;

/**
 * Голос Рыжика. Микрофон: слушаем в фоне, ловим фразу (громче шума → тишина 0.7 с) и отдаём игре; игра проигрывает
 * её ускоренной в 1.6 раза — получается милый писклявый голос, как у говорящих котов. Для написанного текста и своих
 * фраз голос синтезируется: на каждый слог короткое «мяу» с плавным подъёмом высоты. Громкость — по ползунку телефона.
 * Всё в своих потоках; микрофон сам закрывается, если игра перестала о нём спрашивать (телефон убрали).
 */
final class CatAudio {
    static final float RATE = 22050;
    private static final AudioFormat FMT = new AudioFormat(RATE, 16, 1, true, false);

    // ------------------------------------------------------------------ проигрывание
    private static volatile float[] env;                 // громкость по кадрам (1/30 с) для губ
    private static volatile long playStart, playEnd;
    private static final AtomicInteger playId = new AtomicInteger();

    /** Сейчас говорит (с запасом на хвост звука). */
    static boolean playing() {
        return System.nanoTime() < playEnd;
    }

    /** Громкость голоса сейчас, 0..1 (для открытого рта). */
    static float level() {
        float[] e = env;
        if (e == null || !playing()) return 0;
        int i = (int) ((System.nanoTime() - playStart) / 1e9 * 30);
        return i >= 0 && i < e.length ? e[i] : 0;
    }

    /** Длительность звука, с. */
    static float seconds(short[] pcm) {
        return pcm.length / RATE;
    }

    /** Проиграть (прежний звук обрывается). volume 0..1. */
    static void play(short[] pcm, float volume) {
        if (pcm == null || pcm.length == 0) return;
        int id = playId.incrementAndGet();
        float[] e = new float[(int) (pcm.length / RATE * 30) + 1];
        int step = (int) (RATE / 30);
        float peak = 1e-6F;
        for (int k = 0; k < e.length; k++) {
            double s = 0;
            int n = 0;
            for (int i = k * step; i < Math.min(pcm.length, (k + 1) * step); i++, n++) s += (pcm[i] / 32768.0) * (pcm[i] / 32768.0);
            e[k] = n == 0 ? 0 : (float) Math.sqrt(s / n);
            peak = Math.max(peak, e[k]);
        }
        for (int k = 0; k < e.length; k++) e[k] /= peak;
        env = e;
        playStart = System.nanoTime() + 60_000_000L;                    // небольшая задержка вывода
        playEnd = playStart + (long) (pcm.length / RATE * 1e9) + 80_000_000L;
        float vol = Math.max(0, Math.min(1, volume));
        Thread t = new Thread(() -> {
            try (SourceDataLine line = (SourceDataLine) AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, FMT))) {
                line.open(FMT, 4096);
                line.start();
                byte[] b = new byte[2048];
                int i = 0;
                while (i < pcm.length && playId.get() == id) {
                    int n = Math.min(b.length / 2, pcm.length - i);
                    for (int k = 0; k < n; k++) {
                        int v = Math.round(pcm[i + k] * vol);
                        b[k * 2] = (byte) v;
                        b[k * 2 + 1] = (byte) (v >> 8);
                    }
                    line.write(b, 0, n * 2);
                    i += n;
                }
                if (playId.get() == id) line.drain();
                else line.flush();
            } catch (Exception | LinkageError ignored) {
                playEnd = 0;                                            // нет звуковой карты — молча
            }
        }, "ryzhik-voice");
        t.setDaemon(true);
        t.start();
    }

    static void stop() {
        playId.incrementAndGet();
        playEnd = 0;
    }

    // ------------------------------------------------------------------ милый пересказ
    /** Ускорить в factor раз (выше и быстрее), убрать постоянную составляющую и выровнять громкость. */
    static short[] chipmunk(short[] in, float factor) {
        int n = (int) (in.length / factor);
        if (n <= 0) return new short[0];
        double mean = 0;
        for (short s : in) mean += s;
        mean /= in.length;
        float[] f = new float[n];
        float peak = 1;
        for (int i = 0; i < n; i++) {
            float pos = i * factor;
            int a = (int) pos;
            int b = Math.min(in.length - 1, a + 1);
            float v = (float) ((in[a] + (in[b] - in[a]) * (pos - a)) - mean);
            f[i] = v;
            peak = Math.max(peak, Math.abs(v));
        }
        float g = Math.min(6, 0.85F * 32767 / peak);
        short[] out = new short[n];
        int fadeN = (int) (RATE * 0.01);
        for (int i = 0; i < n; i++) {
            float k = Math.min(1, Math.min(i, n - 1 - i) / (float) fadeN);
            out[i] = (short) Math.max(-32767, Math.min(32767, f[i] * g * k));
        }
        return out;
    }

    // ------------------------------------------------------------------ синтез голоса
    /** mood: 0 обычный, 1 радостный (выше), 2 сердитый (ниже, отрывисто). */
    static short[] voice(String text, int mood) {
        String lower = text.toLowerCase(java.util.Locale.ROOT);
        String vowels = "аеёиоуыэюяaeiouy";
        java.util.List<float[]> syl = new java.util.ArrayList<>();    // {длительность, высота, пауза после}
        float base = mood == 1 ? 760 : mood == 2 ? 480 : 640;
        boolean ask = text.strip().endsWith("?"), shout = text.contains("!");
        int count = 0;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (vowels.indexOf(c) >= 0) {
                float h = base * (1 + ((c * 37 + count * 11) % 9 - 4) * 0.035F) * (shout ? 1.08F : 1);
                syl.add(new float[] {mood == 2 ? 0.09F : 0.12F + (c % 3) * 0.015F, h, 0.025F});
                count++;
            } else if (c == ' ' || c == ',' || c == '.' || c == '!' || c == '?' || c == '…') {
                if (!syl.isEmpty()) syl.get(syl.size() - 1)[2] = c == ' ' ? 0.06F : 0.14F;
            }
            if (count >= 40) break;
        }
        if (syl.isEmpty()) syl.add(new float[] {0.16F, base, 0.02F});
        if (ask) syl.get(syl.size() - 1)[1] *= 1.25F;
        int total = 0;
        for (float[] s : syl) total += (int) ((s[0] + s[2]) * RATE);
        short[] out = new short[total + (int) (RATE * 0.05)];
        int p = 0;
        double phase = 0;
        for (int k = 0; k < syl.size(); k++) {
            float[] s = syl.get(k);
            int n = (int) (s[0] * RATE);
            boolean last = k == syl.size() - 1;
            for (int i = 0; i < n && p < out.length; i++, p++) {
                float t = i / (float) n;
                // «мя-у»: высота поднимается и чуть опускается, в конце вопроса — вверх
                float glide = last && ask ? 0.9F + 0.45F * t : 0.92F + 0.3F * (float) Math.sin(Math.PI * Math.min(1, t * 1.3F)) - 0.08F * t;
                double f = s[1] * glide * (1 + 0.02 * Math.sin(2 * Math.PI * 6 * i / RATE));
                phase += 2 * Math.PI * f / RATE;
                double w = Math.sin(phase) + 0.42 * Math.sin(2 * phase) + 0.18 * Math.sin(3 * phase) + 0.08 * Math.sin(4 * phase);
                float envA = Math.min(1, t / 0.08F) * Math.min(1, (1 - t) / 0.3F);
                out[p] = (short) (w * envA * 0.55 * 32767 / 1.68);
            }
            p += (int) (s[2] * RATE);
        }
        return out;
    }

    // ------------------------------------------------------------------ микрофон
    private static volatile boolean micOn;
    private static volatile String micError;
    private static volatile float micLevel;
    private static volatile boolean hearing;
    private static volatile short[] heard;
    private static volatile long pingAt;

    static boolean micOn() {
        return micOn;
    }

    /** Ошибка микрофона (null — всё хорошо). */
    static String micError() {
        return micError;
    }

    static float micLevel() {
        return micLevel;
    }

    /** Сейчас кто-то говорит в микрофон. */
    static boolean hearing() {
        return hearing;
    }

    /** Забрать услышанную фразу (или null). */
    static short[] takeHeard() {
        short[] h = heard;
        heard = null;
        return h;
    }

    /** Игра ещё открыта (иначе через 1.5 с микрофон закроется сам). */
    static void ping() {
        pingAt = System.nanoTime();
    }

    static void startMic() {
        if (micOn) return;
        micOn = true;
        micError = null;
        ping();
        Thread t = new Thread(CatAudio::micLoop, "ryzhik-mic");
        t.setDaemon(true);
        t.start();
    }

    static void stopMic() {
        micOn = false;
    }

    private static void micLoop() {
        try (TargetDataLine line = (TargetDataLine) AudioSystem.getLine(new DataLine.Info(TargetDataLine.class, FMT))) {
            line.open(FMT, 4096);
            line.start();
            byte[] b = new byte[882];                                  // 20 мс
            short[] rec = new short[(int) (RATE * 6)];
            int len = 0, loud = 0, quiet = 0;
            float noise = 0.01F;
            boolean inPhrase = false;
            while (micOn) {
                if (System.nanoTime() - pingAt > 1_500_000_000L) break;  // телефон убрали — закрываем микрофон
                int n = line.read(b, 0, b.length);
                if (n <= 0) continue;
                int samples = n / 2;
                double sum = 0;
                for (int i = 0; i < samples; i++) {
                    short v = (short) ((b[i * 2] & 0xFF) | (b[i * 2 + 1] << 8));
                    sum += (v / 32768.0) * (v / 32768.0);
                    if (inPhrase && len < rec.length) rec[len++] = v;
                }
                float rms = (float) Math.sqrt(sum / Math.max(1, samples));
                micLevel = Math.min(1, rms * 8);
                if (playing() || System.nanoTime() < playEnd + 300_000_000L) {   // кот говорит — себя не слушаем
                    inPhrase = false;
                    hearing = false;
                    len = 0;
                    loud = 0;
                    continue;
                }
                float thr = Math.max(0.025F, noise * 3);
                if (!inPhrase) {
                    noise = noise * 0.97F + rms * 0.03F;
                    loud = rms > thr ? loud + 1 : 0;
                    if (loud >= 2) {                                    // началась речь
                        inPhrase = true;
                        hearing = true;
                        len = 0;
                        quiet = 0;
                    }
                } else {
                    quiet = rms < thr * 0.8F ? quiet + 1 : 0;
                    if (quiet >= 35 || len >= rec.length) {             // 0.7 с тишины или 6 с — фраза готова
                        int cut = Math.max(0, len - quiet * samples + samples * 6);
                        if (cut > RATE * 0.25) heard = java.util.Arrays.copyOf(rec, Math.min(len, cut));
                        inPhrase = false;
                        hearing = false;
                        len = 0;
                        loud = 0;
                    }
                }
            }
            line.stop();
        } catch (Exception | LinkageError e) {
            micError = "mic";
        } finally {
            micOn = false;
            hearing = false;
            micLevel = 0;
        }
    }

    private CatAudio() {}
}
