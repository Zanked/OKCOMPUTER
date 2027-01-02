package com.citygarage.client;

import com.citygarage.CityGarage;
import com.citygarage.entity.CarEntity;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;

/** Звук радио: одна дорожка, слышно на 44 блока вокруг и тише с расстоянием. Поток подменяется на песню с нужного места. */
final class RadioSound extends AbstractTickableSoundInstance {
    private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(CityGarage.id("radio"));
    private final CarEntity car;
    private final Deck deck;
    private final Deck.Source source;
    private final float gain;
    private final long born = Util.getMillis();
    private volatile boolean cancelled, opened;
    private volatile float muffle, noise;
    /** Гроза: щёлкает время от времени. */
    private volatile boolean storm;
    private final boolean tuned;
    private int age;

    RadioSound(CarEntity car, Deck deck, Deck.Source source, float gain, boolean tuned) {
        super(EVENT, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.car = car;
        this.deck = deck;
        this.source = source;
        this.gain = gain;
        this.tuned = tuned;
        looping = false;
        relative = true;
        delay = 0;
        attenuation = Attenuation.LINEAR;
        muffle = Deck.muffle(car);
        noise = deck.noise(car);
        follow();
    }

    private void follow() {
        Vec3 p = Deck.place(car, 1.0, 0.45);
        x = p.x;
        y = p.y;
        z = p.z;
        if (++age % 10 == 0) {                                                // ловит ли здесь — смотрим дважды в секунду
            noise = deck.noise(car);
            storm = noise > 0 && car.level().isThundering();
        }
        float m = Deck.muffle(car);
        muffle += (m - muffle) * 0.4F;
        volume = Math.max(0.0001F, (deck.state == null ? 0 : deck.state.volume() / 100F) * gain * (1 - 0.25F * m));
    }

    @Override public void tick() { follow(); }
    @Override public boolean canStartSilent() { return true; }

    void cancel() {
        cancelled = true;
        stop();
    }

    /** Движок закончил или потерял звук. */
    boolean dead(Minecraft mc) { return Util.getMillis() - born > 1500 && !mc.getSoundManager().isActive(this) && (opened || Util.getMillis() - born > 8000); }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                AudioStream s = cancelled ? new Out(null, 44100, 0) : open();
                opened = true;
                return s;
            } catch (Exception e) {
                opened = true;
                com.mojang.logging.LogUtils.getLogger().warn("City Garage: cannot play this song: {}", e.toString());
                throw new CompletionException(e);
            }
        }, Util.ioPool());
    }

    private AudioStream open() throws IOException {
        byte[] data = source.load().get();
        long ms = deck.at() + 150;                                          // пока звук запускается, песня идёт дальше
        Feed feed = new Feed(data, source.partial());
        long skip = 0;
        InputStream in = feed;
        if (source.partial() != null) skip = ms;
        else if (ms > 1500) {
            OggSeek.Result r = OggSeek.open(data, ms);
            if (r != null) {
                in = r.stream();
                skip = r.skipMs();
                feed = null;
            } else {
                in = new ByteArrayInputStream(data);
                skip = ms;
            }
        }
        JOrbisAudioStream j = new JOrbisAudioStream(in);
        AudioFormat f = j.getFormat();
        Out o = new Out(j, (int) f.getSampleRate(), f.getChannels());
        o.feed = source.partial() == null ? null : feed;
        o.drop = skip * o.rate / 1000;
        return o;
    }

    /** Чтение файла, который ещё не весь пришёл. */
    private static final class Feed extends InputStream {
        final byte[] data;
        final Songs.Blob part;
        int pos;
        Feed(byte[] data, Songs.Blob part) {
            this.data = data;
            this.part = part;
        }
        private int limit() { return part == null ? data.length : part.have; }
        boolean ready() { return part == null || part.full() || part.have - pos > 70_000; }
        @Override public int read() { return pos < limit() ? data[pos++] & 255 : -1; }
        @Override public int read(byte[] b, int off, int len) {
            int n = Math.min(len, limit() - pos);
            if (n <= 0) return -1;
            System.arraycopy(data, pos, b, off, n);
            pos += n;
            return n;
        }
    }

    /** Одна дорожка вместо двух (иначе звук не привязать к месту), глухой тон снаружи машины, плавное начало. */
    private final class Out implements AudioStream {
        final JOrbisAudioStream in;
        final int rate, channels;
        final AudioFormat format;
        Feed feed;
        long drop, done;
        private float low, low2, k = 1 - muffle, hiss = noise, body, top;
        private int seed = 0x2545F491, crackle, calm = 20_000;

        Out(JOrbisAudioStream in, int rate, int channels) {
            this.in = in;
            this.rate = rate;
            this.channels = channels;
            format = new AudioFormat(rate, 16, 1, true, false);
        }

        @Override public AudioFormat getFormat() { return format; }

        @Override
        public ByteBuffer read(int size) throws IOException {
            if (cancelled || in == null) return null;
            int want = rate * 2 / 5 * channels * 2;
            if (feed != null && !feed.ready()) return BufferUtils.createByteBuffer(rate / 5 * 2);      // файл друга ещё едет — тишина, а не обрыв
            ByteBuffer b = in.read(want);
            while (drop > 0 && b != null && b.remaining() > 0 && !cancelled) {
                int n = b.remaining() / (2 * channels);
                if (n > drop) {
                    b.position(b.position() + (int) drop * 2 * channels);
                    drop = 0;
                } else {
                    drop -= n;
                    b = in.read(want);
                }
            }
            if (b == null || b.remaining() < 2 * channels) return null;
            b.order(ByteOrder.LITTLE_ENDIAN);
            int n = b.remaining() / (2 * channels);
            ByteBuffer o = BufferUtils.createByteBuffer(n * 2);
            float to = 1 - muffle, a = (float) (1 - Math.exp(-2 * Math.PI * 1100 / rate));
            for (int i = 0; i < n; i++) {
                float v = 0;
                for (int c = 0; c < channels; c++) v += b.getShort();
                v /= channels;
                low += (v - low) * a;
                low2 += (low - low2) * a;
                k += (to - k) * 0.0004F;
                v = low2 * 1.25F * (1 - k) + v * k;
                hiss += (noise - hiss) * 0.00015F;
                float s = hiss, fade = tuned ? Math.min(1, (float) done / (rate * 0.55F)) : 1;
                if (storm && --calm < 0) {
                    crackle = rate / 9;
                    calm = rate + (seed >>> 1) % (rate * 5);
                }
                if (crackle > 0) s = Math.max(s, 0.75F * --crackle * 9 / rate);
                s = Math.max(s, 1 - fade);
                if (s > 0.002F) {                                            // мягкое шипение: без самых низких и самых резких тонов
                    seed ^= seed << 13;
                    seed ^= seed >>> 17;
                    seed ^= seed << 5;
                    top += (seed * (1F / Integer.MIN_VALUE) - top) * 0.45F;
                    body += (top - body) * 0.05F;
                    v = v * (1 - 0.85F * s) + (top - body) * 5200 * s * (0.25F + 0.75F * k);
                }
                if (done < 1500) v *= done / 1500F;
                done++;
                o.putShort((short) Math.max(-32768, Math.min(32767, v)));
            }
            o.flip();
            return o;
        }

        @Override public void close() throws IOException { if (in != null) in.close(); }
    }
}
