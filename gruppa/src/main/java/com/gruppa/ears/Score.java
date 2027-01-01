package com.gruppa.ears;

import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Песня игрока, разобранная на слух: доли, удары, аккорды и где поют. По ней группа играет так же, как по своим нотам. */
public final class Score {
    private static final int FORMAT = 0x47525031;
    /** Один отсчёт голоса, мс. */
    public static final int VOICE_MS = 50;

    /** Начала долей, мс. */
    public final int[] beats;
    /** Номер первой сильной доли, 0-3. */
    public final int first;
    /** Аккорд каждой доли: высота + 12, если минор; -1 — не понять. */
    public final byte[] chords;
    /** Сила каждой доли, 0-3. */
    public final byte[] power;
    public final Key key;
    /** Удары: барабаны, гитара, бас — как партии песни. */
    public final List<Song.Ev> drums, guitar, bass;
    /** Громкость голоса по 50 мс: 0 — не поют, до 100. */
    public final byte[] voice;

    Score(int[] beats, int first, byte[] chords, byte[] power, Key key, List<Song.Ev> drums, List<Song.Ev> guitar, List<Song.Ev> bass, byte[] voice) {
        this.beats = beats;
        this.first = first;
        this.chords = chords;
        this.power = power;
        this.key = key;
        this.drums = List.copyOf(drums);
        this.guitar = List.copyOf(guitar);
        this.bass = List.copyOf(bass);
        this.voice = voice;
    }

    /** Доля с дробью: 12.5 — посередине тринадцатой. До первой и после последней счёт идёт в том же темпе. */
    public double beat(double ms) {
        int n = beats.length;
        if (n < 2) return ms / 500;
        int i = Arrays.binarySearch(beats, (int) Math.floor(ms));
        i = Math.max(0, Math.min(n - 2, i >= 0 ? i : -i - 2));
        return i + (ms - beats[i]) / Math.max(1, beats[i + 1] - beats[i]);
    }

    /** Длина доли в этом месте, мс. */
    public double beatMs(double ms) {
        if (beats.length < 2) return 500;
        int i = (int) Math.max(0, Math.min(beats.length - 2, Math.floor(beat(ms))));
        return Math.max(150, beats[i + 1] - beats[i]);
    }

    private int at(double ms) { return (int) Math.floor(beat(ms)); }

    /** Номер клавиши аккорда или -1; чуть с опережением, чтобы успеть. */
    public int chord(double ms) {
        int b = at(ms + 60);
        if (b < 0 || b >= chords.length || chords[b] < 0) return -1;
        return key.find(chords[b] % 12, chords[b] / 12);
    }

    /** Нижняя нота аккорда, 0-11. */
    public int root(double ms) {
        int b = at(ms + 60);
        return b < 0 || b >= chords.length || chords[b] < 0 ? key.root() : chords[b] % 12;
    }

    public int power(double ms) {
        int b = at(ms);
        return b < 0 || b >= power.length ? 0 : power[b];
    }

    private int mood = -1;

    /** Как у Song.mood: 0 — обычная, 1 — медленная, 2 — тяжёлая (быстрая или с частой бочкой). */
    public int mood() {
        if (mood >= 0) return mood;
        double beat = beats.length < 2 ? 500 : (beats[beats.length - 1] - beats[0]) / (double) (beats.length - 1);
        int kicks = 0;
        for (Song.Ev e : drums) if (Hit.drumKind(e.hit()) == Hit.KICK || Hit.drumKind(e.hit()) == Hit.KICK2) kicks++;
        double busy = kicks / (double) Math.max(1, beats.length);
        return mood = beat > 640 && busy < 0.9 ? 1 : beat < 405 || busy > 1.05 && beat < 540 ? 2 : 0;
    }

    /** Насколько громко поют сейчас, 0..1. */
    public float voice(double ms) {
        int i = (int) (ms / VOICE_MS);
        return i < 0 || i >= voice.length ? 0 : voice[i] / 100F;
    }

    // ---------------------------------------------------------------- хранение
    public void write(DataOutputStream o) throws IOException {
        o.writeInt(FORMAT);
        o.writeInt(beats.length);
        for (int b : beats) o.writeInt(b);
        o.writeByte(first);
        o.writeInt(chords.length);
        o.write(chords);
        o.writeInt(power.length);
        o.write(power);
        o.writeByte(key.root());
        o.writeBoolean(key.minor());
        o.writeByte(key.set().size());
        for (int c : key.set()) o.writeByte(c);
        for (List<Song.Ev> l : List.of(drums, guitar, bass)) {
            o.writeInt(l.size());
            for (Song.Ev e : l) {
                o.writeInt(e.ms());
                o.writeInt(e.hit());
            }
        }
        o.writeInt(voice.length);
        o.write(voice);
    }

    /** null — записано другой версией. */
    public static Score read(DataInputStream in) throws IOException {
        if (in.readInt() != FORMAT) return null;
        int[] beats = new int[size(in)];
        for (int i = 0; i < beats.length; i++) beats[i] = in.readInt();
        int first = in.readByte();
        byte[] chords = in.readNBytes(size(in)), power = in.readNBytes(size(in));
        int root = in.readByte();
        boolean minor = in.readBoolean();
        List<Integer> set = new ArrayList<>();
        for (int n = in.readByte(); n > 0; n--) set.add((int) in.readByte());
        List<List<Song.Ev>> parts = new ArrayList<>();
        for (int inst : new int[]{Hit.DRUMS, Hit.GUITAR, Hit.BASS}) {
            List<Song.Ev> l = new ArrayList<>();
            for (int n = size(in); n > 0; n--) {
                Song.Ev e = new Song.Ev(in.readInt(), in.readInt(), 0, false);
                if (!Hit.ok(inst, e.hit())) return null;
                l.add(e);
            }
            parts.add(l);
        }
        byte[] voice = in.readNBytes(size(in));
        return new Score(beats, first, chords, power, new Key(Math.floorMod(root, 12), minor, set), parts.get(0), parts.get(1), parts.get(2), voice);
    }

    private static int size(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 2_000_000) throw new IOException("bad score");
        return n;
    }
}
