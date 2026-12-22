package com.retrotech.client.english;

import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Живой английский голос: записи лежат пачками по темам (assets/retrotech/english/voice/тема.bin), общий заголовок Ogg — один
 * на всех (head.bin). Чтение и распаковка — в фоне. «Помедленнее» растягивает запись без изменения высоты голоса.
 */
final class Voice {
    private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_voice"));
    private static final Map<String, Map<String, byte[]>> PACKS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Map<String, byte[]>> e) {
            return size() > 10;
        }
    };
    private static byte[] head;
    private static Clip last;

    /** Произнести фразу темы; отдельное слово само найдёт свою тему. */
    static void play(Course.Unit unit, String text, boolean slow) {
        Course.Word w = Course.get().byName.get(text.toLowerCase(java.util.Locale.ROOT));
        stop();
        last = new Clip(w != null && w.en().equals(text) ? w.unit().id : unit.id, text, slow);
        Minecraft.getInstance().getSoundManager().play(last);
    }

    static void stop() {
        if (last == null) return;
        last.off = true;
        Minecraft.getInstance().getSoundManager().stop(last);
        last = null;
    }

    static String key(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(text.replace('—', '-').trim().getBytes(StandardCharsets.UTF_8)), 0, 5);
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] file(String name) throws IOException {
        try (InputStream in = Voice.class.getResourceAsStream("/assets/" + RetroTech.MODID + "/english/voice/" + name + ".bin")) {
            if (in == null) throw new IOException("no voice " + name);
            return in.readAllBytes();
        }
    }

    private static byte[] clip(String unit, String text) throws IOException {
        Map<String, byte[]> p;
        synchronized (PACKS) {
            if (head == null) head = file("head");
            p = PACKS.get(unit);
            if (p == null) {
                p = new java.util.HashMap<>();
                ByteBuffer b = ByteBuffer.wrap(file(unit));
                int n = b.getShort();
                byte[] k = new byte[5];
                for (int i = 0; i < n; i++) {
                    b.get(k);
                    byte[] d = new byte[b.getInt()];
                    b.get(d);
                    p.put(HexFormat.of().formatHex(k), d);
                }
                PACKS.put(unit, p);
            }
        }
        byte[] d = p.get(key(text));
        if (d == null) throw new IOException("no clip «" + text + "» in " + unit);
        return d;
    }

    /** Звук целиком: 16 бит, моно. */
    private static short[] pcm(byte[] clip, int[] rate) throws IOException {
        try (JOrbisAudioStream s = new JOrbisAudioStream(new SequenceInputStream(new ByteArrayInputStream(head), new ByteArrayInputStream(clip)))) {
            ByteBuffer b = s.readAll().order(ByteOrder.LITTLE_ENDIAN);
            rate[0] = (int) s.getFormat().getSampleRate();
            short[] r = new short[b.remaining() / 2];
            b.asShortBuffer().get(r);
            return r;
        }
    }

    /** Медленнее в k раз с той же высотой: кусочки накладываются там, где волна совпадает лучше всего. */
    static short[] stretch(short[] a, float k, int rate) {
        int win = rate / 40, hop = win / 2, look = rate / 160, n = (int) (a.length * k);
        float[] out = new float[n + win * 2], sum = new float[n + win * 2];
        float[] w = new float[win];
        for (int i = 0; i < win; i++) w[i] = 0.5F - 0.5F * (float) Math.cos(2 * Math.PI * i / win);
        int prev = 0;
        for (int o = 0; o < n; o += hop) {
            int want = (int) (o / k), at = want;
            if (o > 0) {
                float best = -Float.MAX_VALUE;
                int next = prev + hop;                                     // так звук шёл бы дальше сам — ищем самое похожее место
                for (int d = -look; d <= look; d += 2) {
                    int p = want + d;
                    if (p < 0 || p + win >= a.length || next + win >= a.length) continue;
                    float c = 0;
                    for (int i = 0; i < win; i += 4) c += (float) a[p + i] * a[next + i];
                    if (c > best) {
                        best = c;
                        at = p;
                    }
                }
            }
            for (int i = 0; i < win && at + i < a.length; i++) {
                if (at + i < 0) continue;
                out[o + i] += a[at + i] * w[i];
                sum[o + i] += w[i];
            }
            prev = at;
        }
        short[] r = new short[n];
        for (int i = 0; i < n; i++) r[i] = (short) Math.max(-32768, Math.min(32767, sum[i] > 0.05F ? out[i] / sum[i] : out[i]));
        return r;
    }

    private static final class Clip extends AbstractSoundInstance {
        final String unit, text;
        final boolean slow;
        volatile boolean off;

        Clip(String unit, String text, boolean slow) {
            super(EVENT, SoundSource.MASTER, SoundInstance.createUnseededRandom());
            this.unit = unit;
            this.text = text;
            this.slow = slow;
            relative = true;
            attenuation = Attenuation.NONE;
            volume = 1;
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    int[] rate = {24000};
                    short[] s = off ? new short[0] : pcm(clip(unit, text), rate);
                    if (slow) s = stretch(s, 1.45F, rate[0]);
                    return new Pcm(s, rate[0]);
                } catch (IOException e) {
                    LogUtils.getLogger().warn("Kotoglish voice: {}", e.getMessage());
                    throw new CompletionException(e);
                }
            }, Util.backgroundExecutor());
        }
    }

    private static final class Pcm implements AudioStream {
        private final short[] data;
        private final AudioFormat format;
        private int at;

        Pcm(short[] data, int rate) {
            this.data = data;
            format = new AudioFormat(rate, 16, 1, true, false);
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        @Override
        public ByteBuffer read(int size) {
            int n = Math.min(size / 2, data.length - at);
            if (n <= 0) return null;
            ByteBuffer b = org.lwjgl.BufferUtils.createByteBuffer(n * 2);
            b.asShortBuffer().put(data, at, n);
            at += n;
            return b;
        }

        @Override
        public void close() { }
    }

    /** Для проверок: читается ли запись и сколько она длится (мс). */
    static int length(Course.Unit unit, String text) throws IOException {
        int[] rate = {24000};
        return pcm(clip(unit.id, text), rate).length * 1000 / rate[0];
    }

    private Voice() {}
}
