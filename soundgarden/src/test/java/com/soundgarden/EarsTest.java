package com.soundgarden;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.soundgarden.ears.Deep;
import com.soundgarden.ears.Down;
import com.soundgarden.ears.Ears;
import com.soundgarden.ears.Score;
import com.soundgarden.ears.Singer;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Key;
import com.soundgarden.music.Song;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.List;
import java.util.Random;
import java.util.function.DoubleUnaryOperator;
import org.junit.jupiter.api.Test;

/** Слух группы на простой музыке, собранной прямо здесь: бочка, малый, хэт и аккорды. */
class EarsTest {
    private static void add(float[] x, double sec, double len, DoubleUnaryOperator f) {
        int a = (int) (sec * Ears.RATE);
        for (int i = 0; i < len * Ears.RATE && a + i < x.length; i++) x[a + i] += (float) f.applyAsDouble((double) i / Ears.RATE);
    }

    /** 30 секунд рока: 120 ударов в минуту, такт — две секунды; аккорды ля, ре, ми, ля. */
    private static float[] rock() {
        float[] x = new float[30 * Ears.RATE];
        Random r = new Random(4);
        for (int beat = 0; beat < 58; beat++) {
            double t = 0.25 + beat * 0.5;
            int note = new int[]{45, 50, 52, 45}[beat / 4 % 4];
            if (beat % 2 == 0) add(x, t, 0.25, s -> 0.9 * Math.sin(2 * Math.PI * (55 * s + 4 * (1 - Math.exp(-s * 40)))) * Math.exp(-s * 14));
            else add(x, t, 0.2, s -> 0.45 * Math.sin(2 * Math.PI * 190 * s) * Math.exp(-s * 25) + 0.35 * r.nextGaussian() * Math.exp(-s * 18));
            for (int h = 0; h < 2; h++) add(x, t + h * 0.25, 0.05, s -> 0.10 * r.nextGaussian() * Math.exp(-s * 70));
            for (int k : new int[]{0, 7, 12, 16}) add(x, t, 0.48, s -> {
                double f = 440 * Math.pow(2, (note + k - 69) / 12.0), v = 0;
                for (int q = 1; q < 6; q++) v += Math.sin(2 * Math.PI * f * q * s) / q;
                return 0.05 * v * Math.exp(-s * 2);
            });
        }
        return x;
    }

    private static double heard(Score s, int kind, int from) {
        int hit = 0, all = 0;
        for (int beat = from; beat < 58; beat += 2, all++) {
            int t = 250 + beat * 500;
            if (s.drums.stream().anyMatch(e -> Hit.drumKind(e.hit()) == kind && Math.abs(e.ms() - t) < 45)) hit++;
        }
        return (double) hit / all;
    }

    @Test
    void hearsSimpleRock() throws Exception {
        long t = System.nanoTime();
        Score s = Ears.listen(rock());
        System.out.println("слух: " + (System.nanoTime() - t) / 1_000_000 + " мс, " + s.key.name() + " " + s.key.set() + ", ударов " + s.drums.size());
        assertEquals(500, s.beatMs(15000), 12, "темп");
        double at = s.beat(250 + 20 * 500);
        assertEquals(Math.rint(at), at, 0.1, "доли на месте");
        assertTrue(heard(s, Hit.KICK, 0) > 0.8, "бочка " + heard(s, Hit.KICK, 0));
        assertTrue(heard(s, Hit.SNARE, 1) > 0.8, "малый " + heard(s, Hit.SNARE, 1));
        int right = 0;
        for (int beat = 1; beat < 56; beat++) if (s.root(250 + beat * 500 + 200) == new int[]{9, 2, 4, 9}[beat / 4 % 4]) right++;
        assertTrue(right > 44, "аккорды " + right + " из 55");
        assertTrue(s.chord(5000) >= 0 && s.chord(5000) < 8);
        for (List<Song.Ev> l : List.of(s.drums, s.guitar, s.bass)) for (int i = 1; i < l.size(); i++) assertTrue(l.get(i).ms() >= l.get(i - 1).ms());
    }

    /** Глубокий слух: те же удары и доли, да ещё настоящие ноты баса и мелодии. */
    @Test
    void listensClosely() throws Exception {
        float[] x = rock();
        int[] tune = {69, 72, 74, 72, 69, 67, 69, 64};
        for (int i = 0; i < 28; i++) {
            int m = tune[i % 8];
            add(x, 1.25 + i, 0.9, s -> {
                double f = 440 * Math.pow(2, (m - 69) / 12.0) * (1 + 0.006 * Math.sin(2 * Math.PI * 5.5 * s)), v = 0;
                for (int q = 1; q < 9; q++) v += Math.sin(2 * Math.PI * f * q * s) / q * (q == 2 || q == 5 ? 1.5 : 1);
                return 0.1 * v * Math.min(1, s * 20);
            });
        }
        double[] last = {0};
        long t = System.nanoTime();
        Score s = Deep.listen(x, hear(x), d -> {
            assertTrue(d >= last[0] - 1e-9 && d <= 1, "ход работы " + d);
            last[0] = d;
        });
        System.out.println("глубокий слух: " + (System.nanoTime() - t) / 1_000_000 + " мс, нот баса " + s.bass.size() + ", гитары " + s.guitar.size() + ", мелодии " + s.melody.size());
        assertTrue(s.deep && last[0] > 0.8);
        assertEquals(500, s.beatMs(15000), 12, "темп");
        assertEquals(0, Math.floorMod(Math.round(s.beat(250 + 20 * 500)) - s.first, 4), "сильная доля");
        assertTrue(heard(s, Hit.KICK, 0) > 0.8, "бочка " + heard(s, Hit.KICK, 0));
        assertTrue(heard(s, Hit.SNARE, 1) > 0.7, "малый " + heard(s, Hit.SNARE, 1));
        int right = 0;
        for (Song.Ev e : s.bass) if ((Hit.value(e.hit()) - new int[]{45, 50, 52, 45}[Math.max(0, (e.ms() + 30 - 250) / 500) / 4 % 4]) % 12 == 0) right++;
        assertTrue(s.bass.size() > 8 && right > s.bass.size() * 0.7, "бас: верно " + right + " из " + s.bass.size());
        for (List<Song.Ev> l : List.of(s.drums, s.guitar, s.bass, s.melody)) for (int i = 0; i < l.size(); i++) {
            Song.Ev e = l.get(i);
            assertTrue(i == 0 || e.ms() >= l.get(i - 1).ms());
            assertTrue(e.len() >= 0 && e.len() <= 4000);
        }
        for (Song.Ev e : s.guitar) assertTrue(Hit.ok(Hit.GUITAR, e.hit()), "гитара такого не сыграет: " + Hit.value(e.hit()));
        for (Song.Ev e : s.bass) assertTrue(Hit.ok(Hit.BASS, e.hit()), "бас такого не сыграет: " + Hit.value(e.hit()));
    }

    /** Поправки игрока: доли вдвое чаще и реже, сдвиг сильной доли, своя тональность — и обратно без потерь. */
    @Test
    void playerCorrectsIt() throws Exception {
        Score s = Ears.listen(rock());
        Score fast = s.fix(1, 0, -1, 0, List.of()), slow = s.fix(-1, 0, -1, 0, List.of()), moved = s.fix(0, 3, 16, 0, List.of()), back = s.fix(1, 0, -1, 0, List.of()).fix(-1, 0, -1, 0, List.of());
        assertEquals(s.beatMs(15000) / 2, fast.beatMs(15000), 3);
        assertEquals(s.beatMs(15000) * 2, slow.beatMs(15000), 5);
        assertEquals(0, Math.floorMod(fast.first - s.first * 2, 4));
        assertEquals(s.beats[s.first], slow.beats[slow.first], "«раз» остаётся на месте");
        assertEquals((s.first + 3) % 4, moved.first);
        assertEquals(4, moved.key.root());
        assertTrue(moved.key.minor() && moved.key.set().size() == 8);
        assertArrayEquals(s.beats, back.beats);
        assertArrayEquals(s.chords, back.chords);
        assertEquals(s.first, back.first);
        Score tiny = Ears.listen(new float[0]);
        for (int a = -1; a < 2; a++) for (int b = 0; b < 4; b++) assertTrue(tiny.fix(a, b, 5, 0, List.of()).beats.length >= 2);
    }

    @Test
    void remembersWhatItHeard() throws Exception {
        remembers(Ears.listen(rock()));
        remembers(Deep.listen(rock()));
    }

    private static void remembers(Score s) throws Exception {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        s.write(new DataOutputStream(o));
        Score r = Score.read(new DataInputStream(new ByteArrayInputStream(o.toByteArray())));
        assertArrayEquals(s.beats, r.beats);
        assertArrayEquals(s.chords, r.chords);
        assertArrayEquals(s.voice, r.voice);
        assertEquals(s.key, r.key);
        assertEquals(s.drums, r.drums);
        assertEquals(s.guitar, r.guitar);
        assertEquals(s.bass, r.bass);
        assertEquals(s.melody, r.melody);
        assertEquals(s.deep, r.deep);
    }

    @Test
    void quietAndShortSongsDoNotBreakIt() throws Exception {
        for (float[] x : new float[][]{new float[0], new float[300], new float[Ears.RATE * 3], new float[Ears.RATE * 20]}) {
            Score d = Deep.listen(x), s = Ears.listen(x);
            assertTrue(d.beats.length >= 2 && d.beatMs(0) > 0);
            assertTrue(s.beats.length >= 2 && s.beatMs(0) > 0 && s.chord(-500) >= -1 && s.power(1e9) == 0 && s.voice(1e9) == 0);
        }
        float[] hiss = new float[Ears.RATE * 20];
        Random r = new Random(1);
        for (int i = 0; i < hiss.length; i++) hiss[i] = (float) r.nextGaussian() * 0.2F;
        Ears.listen(hiss);
        Deep.listen(hiss);
    }

    /** Любая частота и два канала приводятся к одной: нота остаётся нотой, лишний верх не складывается обратно. */
    @Test
    void resamples() {
        for (double rate : new double[]{22050, 32000, 44100, 48000}) {
            Down d = new Down(rate, 2), high = new Down(rate, 2);
            for (int i = 0; i < rate * 2; i++) for (int c = 0; c < 2; c++) {
                d.add((float) Math.sin(2 * Math.PI * 1000 * i / rate));
                high.add(rate > 30000 ? (float) Math.sin(2 * Math.PI * 14000 * i / rate) : 0);
            }
            float[] x = d.done(), y = high.done();
            assertEquals(2 * Ears.RATE, x.length, 40);
            double err = 0, left = 0;
            for (int i = 2000; i < 30000; i++) {
                err = Math.max(err, Math.abs(x[i] - Math.sin(2 * Math.PI * 1000 * i / Ears.RATE)));
                left = Math.max(left, Math.abs(y[i]));
            }
            assertTrue(err < 0.03 && left < 0.05, rate + ": " + err + " " + left);
        }
    }

    @Test
    void ownChordsOfASong() {
        Key k = new Key(9, false, List.of(9, 23, 13, 2, 4, 6, 18, 7));
        assertEquals("Bm", k.chordName(1));
        assertEquals(3, k.find(2, 0));
        assertEquals(6, k.find(6, 1));
        assertEquals(new Key(9, false), new Key(9, false, List.of()));
    }

    /** Рок и поверх него тягучая пила с вибрато и скольжением: так играют синтезатор и гитара с перегрузом, и так легко ошибиться. */
    private static float[] lead() {
        float[] x = rock();
        double ph = 0;
        int[] notes = {57, 60, 62, 64, 62, 60, 59, 57};
        for (int i = 4 * Ears.RATE; i < Math.min(x.length, 26 * Ears.RATE); i++) {
            double t = i / (double) Ears.RATE, in = t % 0.5;
            ph = (ph + 440 * Math.pow(2, (notes[(int) (t / 0.5) % 8] - 69 + (in < 0.08 ? (in / 0.08 - 1) * 1.5 : 0.35 * Math.sin(2 * Math.PI * 5.4 * t) * Math.min(1, in * 4))) / 12) / Ears.RATE) % 1;
            x[i] += (float) ((ph * 2 - 1) * 0.13);
        }
        return x;
    }

    private static Singer.Heard hear(float[] x) throws Exception {
        Singer.Heard h = new Singer.Heard(x);
        while (h.next()) { }
        h.decide();
        return h;
    }

    /** Гитара, синтезатор и барабаны — не певец. */
    @Test
    void leadIsNotASinger() throws Exception {
        long t = System.nanoTime();
        Singer.Heard none = hear(rock()), lead = hear(lead());
        System.out.println("певец: " + (System.nanoTime() - t) / 1_000_000 + " мс на минуту музыки");
        assertTrue(!none.sings && !lead.sings, "гитару принял за певца");
        for (Singer.Heard h : List.of(none, lead)) for (byte v : h.voice) assertEquals(0, v);
    }

    /** «Тут не поют»: молчит только эта фраза; снял — вернулась; выключил вокал совсем — тишина. */
    @Test
    void hushesOnePhrase() throws Exception {
        float[] x = rock();
        Singer.Heard h = hear(x);
        h.sings = true;
        for (int i = 100; i < 220; i++) if (i % 30 > 4) h.voice[i] = 80;    // 5-11 с и 14-20 с
        for (int i = 280; i < 400; i++) h.voice[i] = 70;
        Score s = Ears.listen(x).sung(h);
        int[] p = s.phrase(7000), late = s.phrase(12500), q = s.phrase(15000);
        assertTrue(p[0] >= 5000 && p[0] < 5400 && p[1] > 10500 && p[1] <= 11100, p[0] + " " + p[1]);
        assertTrue(late[0] == p[0] && q[0] == 14000 && q[1] == 20000 && s.phrase(2000) == null && s.phrase(28000) == null && s.phrase(-1e9) == null);
        Score one = s.fix(0, 0, -1, 0, List.of(p[0], p[1]));
        assertTrue(one.voice(8000) == 0 && one.voice(16000) > 0 && s.voice(8000) > 0 && s.fix(0, 0, -1, 0, List.of()) == s);
        assertTrue(one.phrase(8000) == null, "замолчал");
        for (byte v : s.fix(0, 0, -1, 1, List.of()).voice) assertEquals(0, v);
        for (byte v : s.fix(0, 0, -1, 1, List.of(100, 200)).voice) assertEquals(0, v);
        assertTrue(s.fix(1, 2, 5, 2, List.of(p[0], p[1])).voice(16000) > 0);
    }
}
