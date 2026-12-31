package com.gruppa;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gruppa.ears.Down;
import com.gruppa.ears.Ears;
import com.gruppa.ears.Score;
import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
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

    @Test
    void remembersWhatItHeard() throws Exception {
        Score s = Ears.listen(rock());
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
    }

    @Test
    void quietAndShortSongsDoNotBreakIt() throws Exception {
        for (float[] x : new float[][]{new float[0], new float[300], new float[Ears.RATE * 3], new float[Ears.RATE * 20]}) {
            Score s = Ears.listen(x);
            assertTrue(s.beats.length >= 2 && s.beatMs(0) > 0 && s.chord(-500) >= -1 && s.power(1e9) == 0 && s.voice(1e9) == 0);
        }
        float[] hiss = new float[Ears.RATE * 20];
        Random r = new Random(1);
        for (int i = 0; i < hiss.length; i++) hiss[i] = (float) r.nextGaussian() * 0.2F;
        Ears.listen(hiss);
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
}
