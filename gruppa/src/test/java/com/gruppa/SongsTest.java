package com.gruppa;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.gruppa.music.Bank;
import com.gruppa.music.Hit;
import com.gruppa.music.Key;
import com.gruppa.music.Song;
import com.gruppa.music.Songs;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** Песни и звуки без игры: каждая нота допустима, для каждой есть запись. */
class SongsTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/gruppa");

    private static void sound(String sounds, int inst, int hit, int tone) {
        Bank.Pick p = Bank.pick(inst, hit, tone);
        assertNotNull(p);
        assertTrue(sounds.contains("\"" + p.sound() + "\": {"), "нет звука " + p.sound());
        assertTrue(p.pitch() >= 0.5F && p.pitch() <= 2 && p.gain() > 0 && p.gain() <= 1);
    }

    @Test
    void everyNoteHasSound() throws Exception {
        String s = Files.readString(ASSETS.resolve("sounds.json"));
        for (int tone = 0; tone < 3; tone++) {
            for (int v = 40; v <= 51; v++) for (int k = Hit.DOWN; k <= Hit.CHUG; k++) for (int q = 0; q < 2; q++) sound(s, Hit.GUITAR, Hit.of(k, v, q, 0, 14, Hit.AMP), tone);
            for (int v = 40; v <= 96; v++) for (int k : new int[]{Hit.NOTE, Hit.MUTE}) sound(s, Hit.GUITAR, Hit.of(k, v, 0, 0, 14, Hit.AMP), tone);
            for (int v = 28; v <= 70; v++) for (int k : new int[]{Hit.NOTE, Hit.MUTE}) sound(s, Hit.BASS, Hit.of(k, v, 0, 0, 14, Hit.AMP), tone);
        }
        for (int d = 0; d < Hit.DRUM_KINDS; d++) sound(s, Hit.DRUMS, Hit.drum(d, 10), 0);
        Matcher m = Pattern.compile("\"name\": \"gruppa:([^\"]+)\"").matcher(s);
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
            int inst = p < 2 ? Hit.GUITAR : p == Song.BASS ? Hit.BASS : Hit.DRUMS, last = 0;
            assertTrue(!s.parts.get(p).isEmpty(), s.id + " пустая партия " + p);
            for (Song.Ev e : s.parts.get(p)) {
                assertTrue(Hit.ok(inst, e.hit()), s.id);
                assertTrue(e.ms() >= last && e.ms() < s.lengthMs, s.id);
                last = e.ms();
            }
            assertTrue(s.chordAt(s.countMs + 10) >= 0 && s.powerAt(s.countMs + 10) >= 0);
        }
    }

    @Test
    void songsHaveNames() throws Exception {
        for (String l : new String[]{"ru_ru", "en_us"}) {
            String s = Files.readString(ASSETS.resolve("lang/" + l + ".json"));
            for (Song g : Songs.ALL) assertTrue(s.contains("\"song.gruppa." + g.id + "\""), l + " " + g.id);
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
    void foreignNumbersAreRejected() {
        assertTrue(!Hit.ok(5, 0) && !Hit.ok(Hit.DRUMS, 15) && !Hit.ok(Hit.GUITAR, 1 << 25) && !Hit.ok(Hit.GUITAR, Hit.of(Hit.NOTE, 5, 0, 0, 1, 0)) && !Hit.ok(Hit.BASS, Hit.of(Hit.DOWN, 42, 0, 0, 1, 0)));
    }
}
