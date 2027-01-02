package com.soundgarden.client;

import com.soundgarden.Soundgarden;
import com.soundgarden.block.DeskBlockEntity;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;
import org.lwjgl.BufferUtils;

/** Запись игрока: .ogg прямо с диска, потоком, с любого места. Звучит от усилителя или пульта. */
final class Disc extends AbstractTickableSoundInstance {
    private static final ResourceLocation NAME = Soundgarden.id("disc");
    private final Path file;
    private final DeskBlockEntity desk;
    private final int from;
    /** Когда пошёл звук и сколько игра простояла на паузе с тех пор. */
    private volatile long begun;
    private volatile boolean broken, over;
    private long paused, seen;

    Disc(Path file, DeskBlockEntity d, int from) {
        super(SoundEvent.createVariableRangeEvent(NAME), SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.file = file;
        this.from = from;
        desk = d;
        move();
        volume = d.volume();
    }

    private void move() {
        var at = Speakers.place(desk.getBlockPos().getCenter().add(0, 0.5, 0), 64.0);
        x = at.x;
        y = at.y;
        z = at.z;
    }

    @Override
    public WeighedSoundEvents resolve(SoundManager m) {
        sound = new Sound(NAME, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 64);
        WeighedSoundEvents w = new WeighedSoundEvents(NAME, "subtitles.soundgarden.disc");
        w.addSound(sound);
        return w;
    }

    @Override public boolean canStartSilent() { return true; }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary l, Sound s, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return new Ogg(file, from);
            } catch (IOException | RuntimeException e) {
                broken = true;
                throw new java.util.concurrent.CompletionException(e);
            }
        }, Util.ioPool());
    }

    /** Место в записи, мс; меньше нуля — звук ещё не пошёл или не идёт. Звать каждый кадр. */
    double position(long now) {
        boolean stop = Minecraft.getInstance().isPaused();
        if (stop && seen > 0 && begun > 0) paused += now - seen;
        seen = now;
        if (begun == 0 || isStopped() || over) return -1;
        return from + now - begun - paused;
    }

    boolean dead() { return broken || isStopped(); }
    void end() { stop(); }

    @Override
    public void tick() {
        volume = desk.volume();
        move();
        if (desk.isRemoved() || !desk.playing()) stop();
    }

    /** Декодер: два канала складываются в один, иначе звук не разложить по месту. */
    private final class Ogg implements AudioStream {
        private final InputStream in;
        private final JOrbisAudioStream ogg;
        private final AudioFormat out;
        private final int channels;
        private short[] buf = new short[1 << 15];
        private int have, part;
        private float sum;
        private long skip;

        Ogg(Path p, int ms) throws IOException {
            in = new BufferedInputStream(Files.newInputStream(p), 1 << 16);
            try {
                ogg = new JOrbisAudioStream(in);
            } catch (IOException | RuntimeException e) {
                in.close();
                throw e;
            }
            AudioFormat f = ogg.getFormat();
            channels = f.getChannels();
            out = new AudioFormat(f.getSampleRate(), 16, 1, true, false);
            skip = (long) (f.getSampleRate() * ms / 1000.0);
            while (skip > 0 && ogg.readChunk(this::put)) { }
        }

        private void put(float v) {
            sum += v;
            if (++part < channels) return;
            float m = sum / channels;
            part = 0;
            sum = 0;
            if (skip > 0) {
                skip--;
                return;
            }
            if (have == buf.length) buf = java.util.Arrays.copyOf(buf, have * 2);
            buf[have++] = (short) Math.max(-32768, Math.min(32767, Math.round(m * 32767)));
        }

        @Override public AudioFormat getFormat() { return out; }

        @Override
        public ByteBuffer read(int size) throws IOException {
            int want = Math.max(1024, size / 2);
            while (have < want && ogg.readChunk(this::put)) { }
            int n = Math.min(have, want);
            ByteBuffer b = BufferUtils.createByteBuffer(n * 2).order(ByteOrder.nativeOrder());
            for (int i = 0; i < n; i++) b.putShort(buf[i]);
            System.arraycopy(buf, n, buf, 0, have - n);
            have -= n;
            if (n == 0) over = true;
            else if (begun == 0) begun = Util.getMillis() + 40;
            return b.flip();
        }

        @Override
        public void close() throws IOException {
            ogg.close();
            in.close();
        }
    }
}
