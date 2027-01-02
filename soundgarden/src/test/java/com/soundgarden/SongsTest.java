package com.soundgarden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.soundgarden.music.Bank;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Key;
import com.soundgarden.music.Licks;
import com.soundgarden.music.Song;
import com.soundgarden.music.Songs;
import com.soundgarden.music.Tone;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Песни и звуки без игры: каждая нота допустима, для каждой есть запись. */
class SongsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/soundgarden");

    private static void sound(String sounds, int inst, int hit, int tone) {
        for (int take = 0; take < 2; take++) {
            Bank.Pick p = Bank.pick(inst, hit, tone, take);
            assertNotNull(p);
            assertTrue(sounds.contains("\"" + p.sound() + "\": {"), "нет звука " + p.sound());
            assertTrue(p.pitch() >= 0.5F && p.pitch() <= 2.001F && p.gain() > 0 && p.gain() <= 1);
        }
    }

    @Test
    void everyNoteHasSound() throws Exception {
        String s = Files.readString(ASSETS.resolve("sounds.json"));
        for (int tone = 0; tone < Tone.ALL.length; tone++) {
            for (int v = 40; v <= 51; v++) for (int k = Hit.DOWN; k <= Hit.CHUG; k++) for (int q = 0; q < 2; q++) sound(s, Hit.GUITAR, Hit.of(k, v, q, 0, 14, Hit.AMP), tone);
            for (int v = 40; v <= 96; v++) for (int k : new int[]{Hit.NOTE, Hit.MUTE}) sound(s, Hit.GUITAR, Hit.of(k, v, 0, 0, 14, Hit.AMP), tone);
            for (int v = 28; v <= 70; v++) for (int k : new int[]{Hit.NOTE, Hit.MUTE}) sound(s, Hit.BASS, Hit.of(k, v, 0, 0, 14, Hit.AMP), tone);
        }
        for (int d = 0; d < Hit.DRUM_KINDS; d++) for (int v = 0; v < 16; v++) for (int kit = 0; kit < 2; kit++) for (int t = 0; t < 8; t++) {
            assertEquals(d, Hit.drumKind(Hit.drum(d, v)));
            Bank.Pick p = Bank.drum(Hit.drum(d, v), kit, t);
            assertTrue(s.contains("\"" + p.sound() + "\": {") && p.gain() > 0.2F && p.gain() <= 1, "нет звука " + p.sound());
        }
        for (int v = 40; v <= 96; v++) for (int tone = 1; tone < Tone.ALL.length; tone++) {
            assertTrue(s.contains("\"" + Bank.hold(v, tone, 1).sound() + "\": {"));
            sound(s, Hit.GUITAR, Hit.of(Hit.SQUEAL, v, 0, 0, 14, Hit.AMP), tone);
            sound(s, Hit.GUITAR, Hit.of(Hit.LEGATO, v, 0, 0, 14, Hit.AMP), tone);
        }
        for (int v = 45; v <= 72; v++) for (int q = 0; q < 2; q++) sound(s, Hit.VOICE, Hit.sing(v, q == 1, 14), 0);
        for (int w = 0; w <= Hit.SCREAM; w++) for (int t = 0; t < 4; t++) assertTrue(s.contains("\"" + Bank.pick(Hit.VOICE, Hit.shout(w, 14), 0, t).sound() + "\": {"));
        Matcher m = Pattern.compile("\"name\": \"soundgarden:([^\"]+)\"").matcher(s);
        int n = 0;
        while (m.find()) {
            n++;
            assertTrue(Files.size(ASSETS.resolve("sounds/" + m.group(1) + ".ogg")) > 500);
        }
        assertTrue(n > 200);
    }

    @Test
    void songsAreSound() {
        for (Song s : Songs.ALL) for (int p = 0; p < Song.PARTS; p++) {
            int inst = p < 2 ? Hit.GUITAR : p == Song.BASS ? Hit.BASS : p == Song.VOICE ? Hit.VOICE : p == Song.KEYS ? Hit.KEYS : Hit.DRUMS, last = 0;
            assertTrue(!s.parts.get(p).isEmpty(), s.id + " пустая партия " + p);
            for (Song.Ev e : s.parts.get(p)) {
                assertTrue(Hit.ok(inst, e.hit()), s.id);
                assertTrue(e.ms() >= last && e.ms() < s.lengthMs, s.id);
                last = e.ms();
            }
            assertTrue(s.chordAt(s.countMs + 10) >= 0 && s.powerAt(s.countMs + 10) >= 0);
        }
    }

    /** Каждое соло записано, его ноты по времени совпадают с партией, а разные куски не налезают друг на друга. */
    @Test
    void solosAreRecorded() throws Exception {
        String json = Files.readString(ASSETS.resolve("sounds.json"));
        java.util.Set<String> all = new java.util.HashSet<>();
        for (Song s : Songs.ALL) {
            int end = 0;
            for (Song.Take t : s.takes) {
                all.add("solo." + t.id());
                assertTrue(json.contains("\"solo." + t.id() + "\": {"), "нет записи " + t.id());
                assertTrue(t.ms() >= end - 20, t.id() + " налезает");
                end = t.ms() + t.len();
                for (Song.Note n : t.notes()) assertTrue(s.parts.get(Song.LEAD).stream().anyMatch(e -> e.taken() && Math.abs(e.ms() - t.ms() - n.ms()) <= 6 && Hit.value(e.hit()) == n.pitch()), t.id() + " нота " + n);
            }
            for (Song.Ev e : s.parts.get(Song.LEAD)) if (e.taken()) assertTrue(s.takes.stream().anyMatch(t -> e.ms() >= t.ms() && e.ms() < t.ms() + t.len() - 5), s.id + " " + e);
        }
        Matcher m = Pattern.compile("\"(solo\\.[a-z0-9_]+)\"").matcher(json);
        while (m.find()) assertTrue(all.contains(m.group(1)), "лишняя запись " + m.group(1));
    }

    /** Вокалист не поёт две ноты разом и не заливается без остановки всю песню. */
    @Test
    void singerBreathes() {
        for (Song s : Songs.ALL) {
            int end = 0, sung = 0;
            for (Song.Ev e : s.parts.get(Song.VOICE)) {
                assertTrue(e.ms() >= end - 12, s.id + " налезает на " + e.ms());
                end = e.ms() + e.len();
                sung += e.len() == 0 ? 500 : e.len();
            }
            assertTrue(sung > 1500 && sung < s.lengthMs * 0.8, s.id + " поёт " + sung + " из " + s.lengthMs);
        }
    }

    /** Клавиши: для каждой ноты и аккорда каждого звука есть запись; орган и синтезатор в песнях не тянутся вечно. */
    @Test
    void keysHaveSound() throws Exception {
        String s = Files.readString(ASSETS.resolve("sounds.json"));
        for (int t = 0; t < Bank.KEYS.length; t++) {
            for (int v = 28; v <= 96; v++) key(s, Hit.of(Hit.NOTE, v, 0, 0, 14, t), 1);
            for (int v = 36; v < 48; v++) for (int q = 0; q < 2; q++) {
                key(s, Hit.of(Hit.DOWN, v, q, 0, 14, t), 4);
                key(s, Hit.of(Hit.UP, v, q, 0, 14, t), 3);
            }
        }
        for (Song g : Songs.ALL) {
            assertTrue(g.parts.get(Song.KEYS).size() > 20, g.id);
            for (Song.Ev e : g.parts.get(Song.KEYS)) assertTrue(e.len() > 0 && Hit.tone(e.hit()) == g.keys, g.id);
        }
        for (Key k : Key.KNOB) for (int m = 0; m < Licks.moods(Hit.KEYS).length; m++) for (int w = 0; w < 8; w++) for (int b = 0; b < 3; b++) for (Licks.Note n : Licks.phrase(Hit.KEYS, m, w, b, k, k.chordPitch(0), k.chordQ(0) == 1)) assertTrue(Hit.ok(Hit.KEYS, Hit.keys(n.hit(), 2)), Licks.name(Hit.KEYS, m, w));
    }

    private static void key(String sounds, int hit, int n) {
        assertTrue(Hit.ok(Hit.KEYS, hit));
        Bank.Pick[] p = Bank.keys(hit);
        assertEquals(n, p.length);
        for (Bank.Pick q : p) assertTrue(sounds.contains("\"" + q.sound() + "\": {") && q.pitch() >= 0.5F && q.pitch() <= 2.001F && q.gain() > 0 && q.gain() <= 1, q.sound());
    }

    /** Вау не портит звук: громкость прежняя, без перегруза, круг без щелчка на стыке. */
    @Test
    void wahIsClean() {
        int rate = 32000, n = rate * 2;
        short[] x = new short[n];
        for (int i = 0; i < n; i++) x[i] = (short) (9000 * (2 * (i * 110.0 / rate % 1) - 1));
        for (boolean loop : new boolean[]{false, true}) {
            short[] y = com.soundgarden.music.Wah.apply(x, rate, loop);
            double a = 0, b = 0, step = 0;
            for (int i = 0; i < n; i++) {
                a += x[i] * (double) x[i];
                b += y[i] * (double) y[i];
                if (i > 0) step = Math.max(step, Math.abs(y[i] - y[i - 1]));
            }
            assertTrue(b / a > 0.5 && b / a < 1.6, "громкость " + b / a);
            if (loop) assertTrue(Math.abs(y[0] - y[n - 1]) <= step * 1.05, "щелчок на стыке");
        }
    }

    @Test
    void licksFillTheBar() {
        for (int inst : new int[]{Hit.GUITAR, Hit.BASS}) for (Key k : Key.KNOB) for (int m = 0; m < Licks.moods(inst).length; m++) for (int w = 0; w < 8; w++) for (int r = 0; r < 6; r++) for (int c = 0; c < 8; c++) {
            double end = 0, at = 0;
            String who = Licks.name(inst, m, w);
            for (Licks.Note n : Licks.phrase(inst, m, w, r, k, k.chordPitch(c), k.chordQ(c) == 1)) {
                assertTrue(Hit.ok(inst, n.hit()) && n.at() >= at - 1e-6 && n.at() < Licks.ROUND && n.bend() >= 0 && n.bend() <= 3.8F, who);
                at = n.at();
                end = Math.max(end, n.at() + n.len());
            }
            assertEquals(Licks.ROUND, end, 0.01, who);
        }
    }

    /** Каждая нота каждого соло в каждой тональности звучит своей записью; лады не уезжают далеко от струны. */
    @Test
    void licksHaveSound() throws Exception {
        String s = Files.readString(ASSETS.resolve("sounds.json"));
        for (int inst : new int[]{Hit.GUITAR, Hit.BASS}) for (int m = 0; m < Licks.moods(inst).length; m++) {
            Licks.Mood q = Licks.moods(inst)[m];
            assertTrue(q.lines().length == 8 && q.tempo() >= 60 && q.tempo() <= 180, q.id());
            for (Key k : Key.KNOB) for (int w = 0; w < 8; w++) for (int r = 0; r < q.rounds(w); r++) {
                Key own = q.key(k);
                int c = q.chord(own, r);
                for (Licks.Note n : Licks.phrase(inst, m, w, r, k, own.chordPitch(c), own.chordQ(c) == 1)) {
                    if (Hit.kind(n.hit()) == Hit.CUT) continue;
                    sound(s, inst, n.hit(), inst == Hit.GUITAR && Hit.sound(n.hit()) > 0 ? Hit.sound(n.hit()) - 1 : 2);
                    if (inst == Hit.GUITAR && Hit.sound(n.hit()) == 0) for (Tone t : Tone.ALL) sound(s, inst, n.hit(), t.ordinal());
                }
            }
        }
    }

    /** Фразы одного настроения не повторяют друг друга, а ноты не стоят на месте. */
    @Test
    void licksDiffer() {
        for (int inst : new int[]{Hit.GUITAR, Hit.BASS}) for (int m = 0; m < Licks.moods(inst).length; m++) {
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (int w = 0; w < 8; w++) {
                StringBuilder b = new StringBuilder();
                for (int r = 0; r < Licks.moods(inst)[m].rounds(w); r++) Licks.phrase(inst, m, w, r, Key.KNOB[0], 4, true).forEach(n -> b.append(n.hit()).append(':').append(Math.round(n.at() * 10)).append(' '));
                assertTrue(seen.add(b.toString()), Licks.name(inst, m, w));
            }
        }
    }

    /** Характеры баса: для каждого есть все ноты, глухие и поддетые. */
    @Test
    void bassTonesHaveSound() throws Exception {
        String s = Files.readString(ASSETS.resolve("sounds.json"));
        for (int b = 1; b < com.soundgarden.music.BassTone.IDS.length; b++) for (int v = 28; v <= 84; v++) for (int k : new int[]{Hit.NOTE, Hit.MUTE, Hit.LEGATO, Hit.SQUEAL}) {
            int h = Hit.with(Hit.of(k, v, 0, 0, 14, Hit.AMP), Hit.BASS, b, 0);
            assertTrue(Hit.ok(Hit.BASS, h) && Hit.value(h) == v && Hit.kind(h) == k && Hit.sound(h) == b);
            sound(s, Hit.BASS, h, 0);
        }
        for (Song g : Songs.ALL) for (Song.Ev e : g.parts.get(Song.BASS)) assertTrue(Hit.sound(e.hit()) > 0, g.id);
    }

    @Test
    void textsAreThere() throws Exception {
        for (String l : new String[]{"ru_ru", "en_us"}) {
            String s = Files.readString(ASSETS.resolve("lang/" + l + ".json"));
            for (Tone t : Tone.ALL) assertTrue(s.contains("\"tone.soundgarden." + t.id + "\""));
            for (int i : new int[]{Hit.GUITAR, Hit.BASS}) for (int m = 0; m < Licks.moods(i).length; m++) {
                assertTrue(s.contains("\"" + Licks.moodName(i, m) + "\""), Licks.moodName(i, m));
                for (int w = 0; w < 8; w++) assertTrue(s.contains("\"" + Licks.name(i, m, w) + "\""), Licks.name(i, m, w));
            }
            for (String b : com.soundgarden.music.BassTone.IDS) assertTrue(s.contains("\"bass.soundgarden." + b + "\""));
            for (int i = 0; i < Hit.DRUM_KINDS; i++) assertTrue(s.contains("\"drum.soundgarden." + i + "\""));
        }
    }

    @Test
    void songsHaveNames() throws Exception {
        for (String l : new String[]{"ru_ru", "en_us"}) {
            String s = Files.readString(ASSETS.resolve("lang/" + l + ".json"));
            for (Song g : Songs.ALL) assertTrue(s.contains("\"song.soundgarden." + g.id + "\""), l + " " + g.id);
        }
        assertEquals(Songs.ALL.size(), Songs.ALL.stream().map(g -> g.id).distinct().count());
    }

    @Test
    void keysAreRight() {
        for (Key k : Key.KNOB) for (int i = 0; i < 8; i++) {
            int r = Key.guitarRoot(k.chordPitch(i)), b = Key.bassRoot(k.chordPitch(i));
            assertTrue(r >= 40 && r <= 51 && b >= 28 && b <= 39);
            assertEquals(k.chordPitch(i), r % 12);
            assertEquals(k.chordPitch(i), b % 12);
            for (int o = 0; o < 3; o++) assertTrue(Hit.ok(Hit.GUITAR, Hit.of(Hit.NOTE, k.solo(i, o), 0, 0, 14, 3)));
        }
    }

    @Test
    void soloStaysInScale() {
        for (Key k : Key.KNOB) for (int s = 0; s < Key.SCALES.length; s++) {
            java.util.Set<Integer> pitches = new java.util.HashSet<>();
            int last = 0;
            for (int i = 0; i < 24; i++) {
                int n = k.step(s, i, 40);
                assertTrue(n > last, "гамма идёт вверх");
                last = n;
                pitches.add(n % 12);
            }
            assertTrue(pitches.contains(k.root()) && pitches.size() <= 8);
            assertTrue(k.step(s, 21, 40) <= 96 + 12);
        }
        for (float b = -12; b <= 3.8F; b += 0.1F) assertTrue(Math.abs(Hit.bend(Hit.bend(6, b)) - b) < 0.07F && Hit.ok(Hit.GUITAR, Hit.bend(6, b)));
    }

    @Test
    void foreignNumbersAreRejected() {
        assertTrue(!Hit.ok(5, 0) && !Hit.ok(Hit.DRUMS, Hit.of(4, 0, 1, 0, 9, 3)) && !Hit.ok(Hit.GUITAR, 1 << 27) && !Hit.ok(Hit.KEYS, 1 << 25) && !Hit.ok(Hit.GUITAR, Hit.of(Hit.NOTE, 5, 0, 0, 1, 0)) && !Hit.ok(Hit.BASS, Hit.of(Hit.DOWN, 42, 0, 0, 1, 0)));
    }
}
