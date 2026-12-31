package com.retrotech.client.music;

import com.retrotech.RetroTech;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/**
 * Потоковое проигрывание .ogg из папки игрока. Звуковое событие retrotech:os_music (stream=true) нужно только
 * чтобы движок пустил звук; сам поток подменяется в {@link #getStream}.
 */
public class OggSoundInstance extends AbstractTickableSoundInstance {
    private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_music"));
    private final Path file;
    private final long skipMs;
    /** Звук отменён (перемотка, следующий трек, пауза). Поток открывается асинхронно: если отмена пришла раньше, чем он
     *  открылся, движок всё равно запустил бы канал — поэтому отменённый поток сразу отдаёт «конец» и звук молча кончается. */
    private volatile boolean cancelled;
    /** Поток открыт (до этого звук ещё не может считаться закончившимся). */
    private volatile boolean opened;

    public OggSoundInstance(Path file, long skipMs) {
        super(EVENT, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
        this.file = file;
        this.skipMs = Math.max(0, skipMs);
        this.looping = false;
        this.delay = 0;
        this.relative = true;
        this.attenuation = Attenuation.NONE;
        this.x = this.y = this.z = 0;
        this.volume = volumeSetting();
    }

    /** Громкость на каждый такт; у музыки мест — своя. */
    protected float level() {
        return volumeSetting();
    }

    /** Полоски и переливы плеера слушают только его собственный звук. */
    protected AudioStream meter(AudioStream s, long ms) {
        return new Meter.Stream(s, ms);
    }

    private static float volumeSetting() {
        return Math.max(0.0001F, MusicPlayer.volume() / 100F);
    }

    @Override
    public void tick() {
        volume = level();
    }

    /** Отменить звук: и уже играющий, и тот, что ещё открывается. */
    public void cancel() {
        cancelled = true;
        stop();
    }

    public boolean cancelled() {
        return cancelled;
    }

    public boolean opened() {
        return opened;
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                AudioStream out = open();
                if (cancelled) {
                    try { out.close(); } catch (IOException ignored) { }
                    out = new Ended(out.getFormat());
                }
                opened = true;
                return new Guard(out);
            } catch (IOException e) {
                opened = true;
                throw new CompletionException(e);
            }
        }, Util.backgroundExecutor());
    }

    private AudioStream open() throws IOException {
        {
            {
                if (skipMs > 1500) {
                    // перемотка: сразу со страницы Ogg рядом с нужным местом, декодируется только остаток
                    try {
                        OggSeek.Result r = OggSeek.open(file, skipMs);
                        if (r != null) {
                            AudioStream stream = new JOrbisAudioStream(r.stream());
                            return meter(r.skipMs() > 0 ? new Skipping(stream, r.skipMs(), this) : stream, skipMs);
                        }
                    } catch (Exception e) {
                        com.mojang.logging.LogUtils.getLogger().debug("ParanoidOS: fast seek failed, decoding from start", e);
                    }
                }
                InputStream in = new BufferedInputStream(Files.newInputStream(file), 1 << 16);
                AudioStream stream = new JOrbisAudioStream(in);
                return meter(skipMs > 0 ? new Skipping(stream, skipMs, this) : stream, skipMs);
            }
        }
    }

    /** Пустой поток: канал сразу кончается. */
    private record Ended(AudioFormat format) implements AudioStream {
        @Override public AudioFormat getFormat() { return format; }
        @Override public ByteBuffer read(int size) { return null; }
        @Override public void close() { }
    }

    /** Обёртка: как только звук отменён, поток отдаёт «конец» — даже если движок не успел остановить канал. */
    private final class Guard implements AudioStream {
        private final AudioStream inner;

        Guard(AudioStream inner) {
            this.inner = inner;
        }

        @Override
        public AudioFormat getFormat() {
            return inner.getFormat();
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            return cancelled ? null : inner.read(size);
        }

        @Override
        public void close() throws IOException {
            inner.close();
        }
    }

    /** Пропускает начало трека (продолжение после паузы и перемотка). */
    private static final class Skipping implements AudioStream {
        private final AudioStream inner;

        Skipping(AudioStream inner, long ms, OggSoundInstance owner) throws IOException {
            this.inner = inner;
            AudioFormat f = inner.getFormat();
            long bytes = (long) (f.getSampleRate() * f.getChannels() * 2 * (ms / 1000.0));
            bytes -= bytes % Math.max(1, f.getChannels() * 2);
            while (bytes > 0 && !owner.cancelled) {                    // отменили во время перемотки — не декодируем зря
                ByteBuffer b = inner.read((int) Math.min(bytes, 1 << 20));
                if (b == null || b.remaining() == 0) break;
                bytes -= b.remaining();
            }
        }

        @Override
        public AudioFormat getFormat() {
            return inner.getFormat();
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            return inner.read(size);
        }

        @Override
        public void close() throws IOException {
            inner.close();
        }
    }
}
