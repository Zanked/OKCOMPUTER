package com.retrotech.client.music;

import com.mojang.logging.LogUtils;
import com.retrotech.RetroTech;
import com.retrotech.client.music.Library.Track;
import com.retrotech.client.os.OsScreen;
import com.retrotech.item.PhoneItem;
import com.retrotech.music.SpeakerNet;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.zip.CRC32;
import javax.sound.sampled.AudioFormat;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.BufferUtils;

/**
 * «Колонка»: включена — песню компьютера или телефона слышат те, кто рядом. Здесь обе стороны: наша музыка наружу
 * (что играет и сам файл, если попросят) и чужие колонки вокруг (звук из места, тише с расстоянием).
 */
public final class Loud {
    // ================================================================== наша колонка
    private static boolean on;

    public static boolean on() {
        return on;
    }

    public static void toggle() {
        on = !on;
    }

    /** Песню из сети вслух не пустить: у друга её нет, а передать нечего. */
    public static boolean available() {
        Track t = MusicPlayer.current();
        return t == null || !t.stream() && !(t.path().equals(keyPath) && keySize > SpeakerNet.MAX_SONG);
    }

    private static Path keyPath;
    private static String key;
    private static long keySize;
    private static boolean told;
    private static int toldSerial, toldVolume, seq;
    private static String toldKey;
    private static boolean toldPhone;
    private static int pocket;

    /** Отпечаток файла (размер и начало) считается в фоне, один раз на песню. */
    private static void sign(Path p) {
        if (p.equals(keyPath)) return;
        keyPath = p;
        key = null;
        keySize = 0;
        CompletableFuture.supplyAsync(() -> {
            try (InputStream in = Files.newInputStream(p)) {
                CRC32 crc = new CRC32();
                crc.update(in.readNBytes(1 << 16));
                return new long[] {Files.size(p), crc.getValue()};
            } catch (IOException e) {
                return null;
            }
        }, Util.ioPool()).thenAcceptAsync(r -> {
            if (r == null || !p.equals(keyPath)) return;
            keySize = r[0];
            key = Long.toHexString(r[0]) + "-" + Long.toHexString(r[1]);
            KEYS.put(key, p);
            while (KEYS.size() > 4) KEYS.remove(KEYS.keySet().iterator().next());
        }, Minecraft.getInstance());
    }

    /** Что мы недавно объявляли: только эти файлы можем отдать. */
    private static final LinkedHashMap<String, Path> KEYS = new LinkedHashMap<>();

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.getConnection() == null) return;
        Track t = MusicPlayer.current();
        boolean play = on && t != null && !t.stream() && MusicPlayer.playing();
        if (MusicPlayer.phone && MusicPlayer.playing() && ++pocket % 20 == 0 && !(mc.screen instanceof com.retrotech.client.phone.PhoneScreen)
                && (on || told) && !mc.player.getInventory().hasAnyMatching(s -> s.getItem() instanceof PhoneItem)) MusicPlayer.pause();      // телефон выложили или потеряли
        if (play) sign(t.path());
        BlockPos at = MusicPlayer.phone || !(mc.screen instanceof OsScreen os) ? null : os.pos();
        if (play && !MusicPlayer.phone && at == null) play = false;
        play &= key != null && t != null && t.path().equals(keyPath) && keySize <= SpeakerNet.MAX_SONG;
        if (!play) {
            if (told) PacketDistributor.sendToServer(new SpeakerNet.Stop());
            told = false;
        } else {
            boolean same = told && toldSerial == MusicPlayer.serial() && key.equals(toldKey) && toldPhone == MusicPlayer.phone;
            int v = Math.max(0, Math.min(100, MusicPlayer.volume()));
            if (!same || v != toldVolume && ++wait > 4) {
                wait = 0;
                if (!same) seq++;
                told = true;
                toldSerial = MusicPlayer.serial();
                toldKey = key;
                toldPhone = MusicPlayer.phone;
                toldVolume = v;
                PacketDistributor.sendToServer(new SpeakerNet.Play(new SpeakerNet.Song(seq, key, (int) keySize, cut(t.title()), cut(t.artist()), (int) MusicPlayer.positionMs(0), t.seconds(), v,
                        MusicPlayer.phone, at == null ? mc.player.blockPosition() : at)));
            }
        }
        upload();
        for (Deck d : DECKS.values()) d.tick(mc);
    }

    private static int wait;

    private static String cut(String s) {
        return s == null ? "" : s.length() > 90 ? s.substring(0, 90) : s;
    }

    // ---- отдаём файл, когда просят
    private static final class Out {
        final String key;
        byte[] data;
        int off;

        Out(String key) {
            this.key = key;
        }
    }

    private static final ArrayDeque<Out> OUT = new ArrayDeque<>();

    private static void give(String k) {
        Path f = KEYS.get(k);
        if (f == null) return;
        OUT.removeIf(o -> o.key.equals(k));
        Out o = new Out(k);
        OUT.add(o);
        CompletableFuture.supplyAsync(() -> {
            try {
                return Files.size(f) > SpeakerNet.MAX_SONG ? new byte[0] : Files.readAllBytes(f);
            } catch (IOException e) {
                return new byte[0];
            }
        }, Util.ioPool()).thenAcceptAsync(b -> {
            if (b.length == 0) OUT.remove(o);
            else o.data = b;
        }, Minecraft.getInstance());
    }

    private static void upload() {
        Out o = OUT.peek();
        if (o == null || o.data == null) return;
        if (!told || !o.key.equals(toldKey)) {                             // песня уже другая — докачивать незачем
            OUT.poll();
            return;
        }
        int n = Math.min(SpeakerNet.UP, o.data.length - o.off);
        PacketDistributor.sendToServer(new SpeakerNet.Chunk(o.key, o.off, Arrays.copyOfRange(o.data, o.off, o.off + n)));
        o.off += n;
        if (o.off >= o.data.length) OUT.poll();
    }

    // ================================================================== чужие колонки
    private static final class Blob {
        final byte[] data;
        volatile int have;
        long used = Util.getMillis();

        Blob(int size) {
            data = new byte[size];
        }

        boolean full() {
            return have >= data.length;
        }
    }

    private static final int KEEP = 48 << 20, MAX_DECKS = 6, START = 70_000;
    private static final LinkedHashMap<String, Blob> BLOBS = new LinkedHashMap<>(16, 0.75F, true);
    private static final Map<UUID, Deck> DECKS = new HashMap<>();
    private static String asked = "";
    private static long askedAt;

    public static void on(CustomPacketPayload p) {
        if (p instanceof SpeakerNet.Hear h) {
            Deck d = DECKS.get(h.owner());
            if (d == null) {
                if (DECKS.size() >= MAX_DECKS) return;
                DECKS.put(h.owner(), d = new Deck());
            }
            d.set(h);
        } else if (p instanceof SpeakerNet.Hush h) {
            Deck d = DECKS.remove(h.owner());
            if (d != null) d.stop();
        } else if (p instanceof SpeakerNet.Give g) give(g.key());
        else if (p instanceof SpeakerNet.Down d) down(d);
    }

    private static void down(SpeakerNet.Down c) {
        if (c.size() <= 0 || c.size() > SpeakerNet.MAX_SONG) return;
        Blob b = BLOBS.get(c.key());
        if (c.off() == 0 && (b == null || !b.full())) {
            BLOBS.put(c.key(), b = new Blob(c.size()));
            long sum = 0;
            for (Blob o : BLOBS.values()) sum += o.data.length;
            for (var i = BLOBS.entrySet().iterator(); sum > KEEP && i.hasNext(); ) {
                var o = i.next();
                if (o.getValue() == b) continue;
                sum -= o.getValue().data.length;
                i.remove();
            }
        }
        if (b == null || c.size() != b.data.length || c.off() != b.have || c.data().length > b.data.length - b.have) return;
        System.arraycopy(c.data(), 0, b.data, b.have, c.data().length);
        b.have += c.data().length;
        b.used = Util.getMillis();
    }

    private static void need(String k) {
        Blob b = BLOBS.get(k);
        if (b != null && b.full()) return;
        long now = Util.getMillis();
        if (k.equals(asked) && now - Math.max(askedAt, b == null ? 0 : b.used) < 6000) return;
        if (!k.equals(asked)) {                                           // по одной: сначала докачаем ту, что уже едет
            Blob w = BLOBS.get(asked);
            if (w != null && !w.full() && now - w.used < 3000 && DECKS.values().stream().anyMatch(d -> d.song != null && d.song.key().equals(asked))) return;
        }
        asked = k;
        askedAt = now;
        BLOBS.remove(k);
        PacketDistributor.sendToServer(new SpeakerNet.Need(k));
    }

    /** Одна чужая колонка. */
    private static final class Deck {
        SpeakerNet.Song song;
        int entity;
        long at;
        Path file;
        boolean looked;
        Tune tune;
        int tries;
        Vec3 place;

        void set(SpeakerNet.Hear h) {
            boolean fresh = song == null || song.seq() != h.song().seq() || !song.key().equals(h.song().key());
            entity = h.entity();
            song = h.song();
            if (!fresh) return;
            at = Util.getMillis() - song.ms();
            stop();
            file = null;
            looked = false;
            tries = 0;
            // такая же песня есть у нас — сеть не нужна
            for (Track t : Library.get().tracks) if (cut(t.title()).equals(song.title()) && cut(t.artist()).equals(song.artist())) {
                Path f = t.path();
                int size = song.size();
                SpeakerNet.Song s = song;
                CompletableFuture.supplyAsync(() -> {
                    try {
                        return Files.size(f) == size;
                    } catch (IOException e) {
                        return false;
                    }
                }, Util.ioPool()).thenAcceptAsync(ok -> {
                    if (song == s || song != null && song.seq() == s.seq()) {
                        if (ok) file = f;
                        looked = true;
                    }
                }, Minecraft.getInstance());
                return;
            }
            looked = true;
        }

        long position() {
            return Util.getMillis() - at;
        }

        void stop() {
            if (tune == null) return;
            tune.cancel();
            Minecraft.getInstance().getSoundManager().stop(tune);
            tune = null;
        }

        Vec3 place(Minecraft mc) {
            if (song.phone()) {
                Entity e = mc.level.getEntity(entity);
                if (e != null) place = new Vec3(e.getX(), e.getY() + 1.1, e.getZ());
                else if (place == null) place = song.pos().getCenter();
                return place;
            }
            return song.pos().getCenter();
        }

        void tick(Minecraft mc) {
            if (song == null || !looked || song.seconds() > 0 && position() > song.seconds() * 1000L - 300) return;
            Blob b = file != null ? null : BLOBS.get(song.key());
            if (file == null && (b == null || !b.full())) need(song.key());
            if (tune != null) {
                if (!tune.dead(mc)) return;
                tune = null;                                              // движок потерял звук (сменили устройство, F3+T)
            }
            if (tries >= 8 || file == null && (b == null || !b.full() && b.have < START)) return;
            tries++;
            tune = new Tune(this, file, b);
            mc.getSoundManager().play(tune);
        }
    }

    /** Звук чужой колонки: одна дорожка из места, тише с расстоянием. */
    private static final class Tune extends AbstractTickableSoundInstance {
        private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "os_speaker"));
        private final Deck deck;
        private final Path file;
        private final Blob blob;
        private final long born = Util.getMillis();
        private volatile boolean cancelled, opened;

        Tune(Deck deck, Path file, Blob blob) {
            super(EVENT, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
            this.deck = deck;
            this.file = file;
            this.blob = blob;
            looping = false;
            delay = 0;
            relative = false;
            attenuation = Attenuation.LINEAR;
            follow();
        }

        private void follow() {
            var mc = Minecraft.getInstance();
            if (mc.level == null || deck.song == null) return;
            Vec3 p = deck.place(mc);
            x = p.x;
            y = p.y;
            z = p.z;
            volume = Math.max(0.0001F, deck.song.volume() / 100F);
        }

        @Override public void tick() { follow(); }
        @Override public boolean canStartSilent() { return true; }

        void cancel() {
            cancelled = true;
            stop();
        }

        boolean dead(Minecraft mc) {
            long age = Util.getMillis() - born;
            return age > 1500 && !mc.getSoundManager().isActive(this) && (opened || age > 45_000);
        }

        @Override
        public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.supplyAsync(() -> {
                try {
                    return cancelled ? new Mono(this, null, 44100, 1, null) : open();
                } catch (Exception e) {
                    LogUtils.getLogger().warn("ParanoidOS: cannot play a friend's song: {}", e.toString());
                    throw new CompletionException(e);
                } finally {
                    opened = true;
                }
            }, Util.ioPool());
        }

        private AudioStream open() throws IOException {
            long ms = Math.max(0, deck.position() + 120);
            if (file != null) {
                if (ms > 1500) {
                    OggSeek.Result r = null;
                    try {
                        r = OggSeek.open(file, ms);
                    } catch (Exception ignored) {
                        // не нашли место — пойдём с начала
                    }
                    if (r != null) {
                        Mono m = mono(r.stream(), null);
                        m.drop = r.skipMs() * m.rate / 1000;
                        return m;
                    }
                }
                Mono m = mono(new BufferedInputStream(Files.newInputStream(file), 1 << 16), null);
                m.catchUp();
                return m;
            }
            Feed f = new Feed(blob, this);
            Mono m = mono(f, f);
            f.waits = false;
            m.catchUp();
            return m;
        }

        private Mono mono(InputStream in, Feed feed) throws IOException {
            JOrbisAudioStream j = new JOrbisAudioStream(in);
            AudioFormat f = j.getFormat();
            return new Mono(this, j, (int) f.getSampleRate(), f.getChannels(), feed);
        }
    }

    /** Чтение файла, который ещё не весь приехал. */
    private static final class Feed extends InputStream {
        final Blob part;
        final Tune owner;
        int pos;
        /** Заголовок файла (в нём бывает большая обложка) читаем с ожиданием, саму песню — только то, что уже есть. */
        boolean waits = true;

        Feed(Blob part, Tune owner) {
            this.part = part;
            this.owner = owner;
        }

        private void await() {
            for (int i = 0; waits && pos >= part.have && !part.full() && !owner.cancelled && i < 800; i++) {
                try {
                    Thread.sleep(50);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }

        boolean ready() {
            return part.full() || part.have - pos > START;
        }

        @Override
        public int read() {
            await();
            return pos < part.have ? part.data[pos++] & 255 : -1;
        }

        @Override
        public int read(byte[] b, int off, int len) {
            await();
            int n = Math.min(len, part.have - pos);
            if (n <= 0) return len == 0 ? 0 : -1;
            System.arraycopy(part.data, pos, b, off, n);
            pos += n;
            return n;
        }
    }

    /** Две дорожки в одну (иначе звук не привязать к месту), пропуск до нужного места, плавное начало. */
    private static final class Mono implements AudioStream {
        private final Tune owner;
        private final JOrbisAudioStream in;
        private final int rate, channels;
        private final Feed feed;
        private final AudioFormat format;
        long drop, done;

        Mono(Tune owner, JOrbisAudioStream in, int rate, int channels, Feed feed) {
            this.owner = owner;
            this.in = in;
            this.rate = rate;
            this.channels = channels;
            this.feed = feed;
            format = new AudioFormat(rate, 16, 1, true, false);
        }

        @Override public AudioFormat getFormat() { return format; }

        /** Промотать до места, где песня сейчас (в фоне, не в звуковом потоке), насколько хватает файла. */
        void catchUp() throws IOException {
            long got = 0;
            int want = rate * 2 * channels * 2;
            while (!owner.cancelled && got < owner.deck.position() * rate / 1000 && (feed == null || feed.ready())) {
                ByteBuffer b = in.read(want);
                if (b == null || b.remaining() < 2 * channels) break;
                got += b.remaining() / (2 * channels);
            }
            drop = Math.max(0, (owner.deck.position() + 120) * rate / 1000 - got);
        }

        /** Файл ещё едет: тишина, а песня тем временем идёт дальше — потом эти секунды пропустим и не отстанем. */
        private ByteBuffer silence() {
            int n = rate / 5;
            drop += n;
            done = 0;
            return BufferUtils.createByteBuffer(n * 2);
        }

        @Override
        public ByteBuffer read(int size) throws IOException {
            if (owner.cancelled || in == null) return null;
            int want = rate * 2 / 5 * channels * 2;
            ByteBuffer b;
            for (int k = 0; ; k++) {                                      // за раз — не больше нескольких секунд: звуковой поток общий
                if (feed != null && !feed.ready() || k > 12) return silence();
                if (owner.cancelled) return null;
                b = in.read(want);
                if (b == null || b.remaining() < 2 * channels) return null;
                int n = b.remaining() / (2 * channels);
                if (drop <= 0) break;
                if (n > drop) {
                    b.position(b.position() + (int) drop * 2 * channels);
                    drop = 0;
                    break;
                }
                drop -= n;
            }
            b.order(ByteOrder.LITTLE_ENDIAN);
            int n = b.remaining() / (2 * channels);
            ByteBuffer o = BufferUtils.createByteBuffer(n * 2);
            for (int i = 0; i < n; i++) {
                float v = 0;
                for (int c = 0; c < channels; c++) v += b.getShort();
                v /= channels;
                if (done < 1500) v *= done / 1500F;
                done++;
                o.putShort((short) Math.max(-32768, Math.min(32767, v)));
            }
            o.flip();
            return o;
        }

        @Override
        public void close() throws IOException {
            if (in != null) in.close();
        }
    }

    // ------------------------------------------------------------------
    /** Вышли из мира. */
    public static void reset() {
        for (Deck d : DECKS.values()) d.stop();
        DECKS.clear();
        BLOBS.clear();
        OUT.clear();
        asked = "";
        askedAt = 0;
        told = on = false;
    }

    /** Для проверок. */
    public static String state() {
        StringBuilder b = new StringBuilder("on " + on + " told " + told);
        DECKS.forEach((id, d) -> {
            Blob x = d.song == null ? null : BLOBS.get(d.song.key());
            b.append(String.format(Locale.ROOT, " | hears %s vol %d %s at %.1f s, %s, sound %s", d.song.title(), d.song.volume(), d.song.phone() ? "phone" : "computer", d.position() / 1000.0,
                    d.file != null ? "own file" : x == null ? "no data" : x.have + "/" + x.data.length, d.tune != null && Minecraft.getInstance().getSoundManager().isActive(d.tune)));
        });
        return b.toString();
    }

    private Loud() {}
}
