package com.soundgarden.ears;

import com.soundgarden.music.Hit;
import com.soundgarden.music.Key;
import com.soundgarden.music.Song;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Песня игрока, разобранная на слух: доли, удары, аккорды и где поют. По ней группа играет так же, как по своим нотам. */
public final class Score {
    private static final int FORMAT = 0x47525035;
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
    /** Мелодия, которую поют: ноты с длинами. Пусто — не расслышали. */
    public final List<Song.Ev> melody;
    /** Всё, что похоже на голос, и есть ли в песне певец на самом деле: соло-гитару и саксофон легко спутать с ним. */
    private final byte[] heard;
    private final List<Song.Ev> tune;
    public final boolean sings;
    /** Прослушано как следует: в guitar и bass лежат настоящие ноты, а не только основной тон аккорда. */
    public final boolean deep;

    Score(int[] beats, int first, byte[] chords, byte[] power, Key key, List<Song.Ev> drums, List<Song.Ev> guitar, List<Song.Ev> bass, byte[] heard, List<Song.Ev> tune, boolean sings, boolean deep) { this(beats, first, chords, power, key, drums, guitar, bass, heard, tune, sings, deep, sings); }

    /** loud — слышен ли певец: как расслышали или как решил игрок. */
    private Score(int[] beats, int first, byte[] chords, byte[] power, Key key, List<Song.Ev> drums, List<Song.Ev> guitar, List<Song.Ev> bass, byte[] heard, List<Song.Ev> tune, boolean sings, boolean deep, boolean loud) {
        this.beats = beats;
        this.first = first;
        this.chords = chords;
        this.power = power;
        this.key = key;
        this.drums = List.copyOf(drums);
        this.guitar = List.copyOf(guitar);
        this.bass = List.copyOf(bass);
        this.heard = heard;
        this.tune = List.copyOf(tune);
        this.sings = sings;
        voice = loud ? heard : new byte[heard.length];
        melody = loud ? this.tune : List.of();
        this.deep = deep;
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

    // ---------------------------------------------------------------- поправить руками
    /** Та же песня, но долей вдвое больше (1) или вдвое меньше (-1), сильная доля сдвинута на shift, а тональность — своя (высота + 12, если минор; -1 — как расслышали). Голос: 0 — как расслышали, 1 — молчит, 2 — поёт всё, что похоже на голос; hush — где он молчит по просьбе игрока: начало и конец, мс, парами. */
    public Score fix(int twice, int shift, int tone, int vocal, List<Integer> hush) {
        if (twice == 0 && shift == 0 && tone < 0 && vocal == 0 && hush.isEmpty()) return this;
        int[] b = beats;
        byte[] c = chords, p = power;
        int f = first;
        for (int i = 0; i < Math.abs(twice); i++) {
            int n = b.length, m = twice > 0 ? n * 2 - 1 : (n + 1 - f % 2) / 2, from = twice > 0 ? 0 : f % 2;
            if (m < 2) break;
            int[] nb = new int[m];
            byte[] nc = new byte[m], np = new byte[m];
            for (int k = 0; k < m; k++) {
                int q = twice > 0 ? k / 2 : from + k * 2;
                nb[k] = twice > 0 && k % 2 == 1 ? (b[q] + b[q + 1]) / 2 : b[q];
                nc[k] = c[q];
                np[k] = p[q];
            }
            b = nb;
            c = nc;
            p = np;
            f = twice > 0 ? f * 2 % 4 : (f - from) / 2 % 4;
        }
        Score s = new Score(b, Math.floorMod(f + shift, 4), c, p, tone < 0 ? key : Harmony.key(tone % 12, tone >= 12, c), drums, guitar, bass, heard, tune, sings, deep, vocal == 0 ? sings : vocal == 2);
        return hush.isEmpty() ? s : s.hush(hush);
    }

    private Score hush(List<Integer> spans) {
        byte[] v = heard.clone();
        List<Song.Ev> t = new ArrayList<>(tune);
        for (int i = 0; i + 1 < spans.size(); i += 2) {
            int a = spans.get(i), z = spans.get(i + 1);
            for (int k = Math.max(0, a / VOICE_MS); k < Math.min(v.length, z / VOICE_MS + 1); k++) v[k] = 0;
            t.removeIf(e -> e.ms() >= a - 60 && e.ms() < z);
        }
        return new Score(beats, first, chords, power, key, drums, guitar, bass, v, t, sings, deep, voice == heard);
    }

    /** Та же песня, но теперь известно, где поют. */
    public Score sung(Singer.Heard h) { return new Score(beats, first, chords, power, key, drums, guitar, bass, h.voice, tune, h.sings, deep); }

    /** Фраза певца в этом месте или только что спетая: {начало, конец}, мс; null — тут и так молчат. */
    public int[] phrase(double ms) {
        int i = (int) (ms / VOICE_MS), back = 0;
        while (i >= 0 && (i >= voice.length || voice[i] == 0) && back < 80) {
            i--;
            back++;
        }
        if (i < 0 || i >= voice.length || voice[i] == 0) return null;
        int a = i, z = i;
        for (int hole = 0, k = i; k >= 0 && hole < 24; k--) if (voice[k] > 0) {
            a = k;
            hole = 0;
        } else hole++;
        for (int hole = 0, k = i; k < voice.length && hole < 24; k++) if (voice[k] > 0) {
            z = k;
            hole = 0;
        } else hole++;
        return new int[]{a * VOICE_MS, (z + 1) * VOICE_MS};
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
        o.writeBoolean(deep);
        o.writeBoolean(sings);
        for (List<Song.Ev> l : List.of(drums, guitar, bass, tune)) {
            o.writeInt(l.size());
            for (Song.Ev e : l) {
                o.writeInt(e.ms());
                o.writeInt(e.hit());
                o.writeShort(e.len());
            }
        }
        o.writeInt(heard.length);
        o.write(heard);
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
        boolean deep = in.readBoolean(), sings = in.readBoolean();
        List<List<Song.Ev>> parts = new ArrayList<>();
        for (int inst : new int[]{Hit.DRUMS, Hit.GUITAR, Hit.BASS, Hit.GUITAR}) {
            List<Song.Ev> l = new ArrayList<>();
            for (int n = size(in); n > 0; n--) {
                Song.Ev e = new Song.Ev(in.readInt(), in.readInt(), in.readUnsignedShort(), false);
                if (!Hit.ok(inst, e.hit())) return null;
                l.add(e);
            }
            parts.add(l);
        }
        byte[] heard = in.readNBytes(size(in));
        return new Score(beats, first, chords, power, new Key(Math.floorMod(root, 12), minor, set), parts.get(0), parts.get(1), parts.get(2), heard, parts.get(3), sings, deep);
    }

    private static int size(DataInputStream in) throws IOException {
        int n = in.readInt();
        if (n < 0 || n > 2_000_000) throw new IOException("bad score");
        return n;
    }
}
