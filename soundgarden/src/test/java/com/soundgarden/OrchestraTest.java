package com.soundgarden;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.soundgarden.music.Bank;
import com.soundgarden.music.Cast;
import com.soundgarden.music.Classics;
import com.soundgarden.music.Hit;
import com.soundgarden.music.Piece;
import com.soundgarden.music.Tune;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class OrchestraTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets/soundgarden"), ADDON = Path.of("src/orchestra/resources/assets/soundgarden");

    private static void heard(int inst, int hit) {
        for (int t = 0; t < 2; t++) for (Bank.Pick p : inst == Hit.KEYS ? Bank.keys(hit, true) : new Bank.Pick[]{Bank.orch(inst, hit, t)}) {
            assertTrue(Files.exists(ADDON.resolve("sounds/" + p.sound().replace('.', '/') + ".ogg")), Hit.KIND_NAMES[inst] + " " + Hit.value(hit) + " " + p.sound());
            assertTrue(p.pitch() > 0.6 && p.pitch() < 2.01, p.sound() + " " + Hit.value(hit) + " " + p.pitch());
        }
    }

    @Test
    void everyPieceIsPlayable() throws Exception {
        String ru = Files.readString(ASSETS.resolve("lang/ru_ru.json")), en = Files.readString(ASSETS.resolve("lang/en_us.json"));
        int[] all = IntStream.concat(IntStream.range(Hit.VIOLIN, Hit.BATON), IntStream.of(Hit.KEYS, Hit.OPERA | Cast.MALE)).toArray();
        for (String id : Classics.ALL) {
            Piece p = Classics.get(id);
            assertTrue(ru.contains("\"song.soundgarden." + id + "\"") && en.contains("\"song.soundgarden." + id + "\""), id);
            assertTrue(p.lengthMs > 20000 && p.lengthMs < 8 * 60000, id + " " + p.lengthMs);
            List<List<Integer>> cast = Cast.assign(p, all);
            for (int i = 0; i < p.parts.size(); i++) {
                assertFalse(cast.get(i).isEmpty(), id + ": партия без музыканта " + Hit.KIND_NAMES[p.parts.get(i).kind()]);
                for (int who : cast.get(i)) for (Piece.Note n : p.parts.get(i).notes()) {
                    int inst = all[who] & 63, h = Piece.hit(p.parts.get(i), n, inst, 0, all[who] > 63);
                    assertTrue(h >= 0 && Hit.ok(inst, h), id + " " + Hit.KIND_NAMES[inst] + " " + n);
                    heard(inst, h);
                }
            }
        }
    }

    @Test
    void smallEnsemblesDoNotFallSilent() {
        for (String id : Classics.ALL) for (int[] who : new int[][]{{Hit.VIOLIN, Hit.VIOLIN, Hit.CELLO, Hit.CONTRABASS}, {Hit.VIOLIN, Hit.CELLO, Hit.FLUTE, Hit.CLARINET, Hit.TRUMPET, Hit.KEYS}}) {
            Piece p = Classics.get(id);
            boolean[] full = new boolean[p.lengthMs / 1000 + 2], heard = full.clone();
            for (Piece.Part q : p.parts) for (Piece.Note n : q.notes()) if (q.kind() != Hit.PERCUSSION && q.kind() != Hit.TIMPANI) full[n.ms() / 1000] = true;
            List<List<Cast.Job>> plan = Cast.plan(p, who);
            for (List<Cast.Job> l : plan) for (Cast.Job j : l) for (Piece.Note n : p.parts.get(j.part()).notes()) if (j.has(n)) heard[n.ms() / 1000] = true;
            int all = 0, good = 0;
            for (int i = 0; i < full.length; i++) if (full[i]) {
                all++;
                if (heard[i]) good++;
            }
            assertTrue(good >= all * 0.93, id + " " + who.length + " музыкантов: звучит " + good + " секунд из " + all);
        }
    }

    @Test
    void oneMusicianIsEnough() {
        for (String id : Classics.ALL) for (int k : new int[]{Hit.KEYS, Hit.VIOLIN, Hit.TUBA, Hit.FLUTE}) {
            List<List<Integer>> cast = Cast.assign(Classics.get(id), new int[]{k});
            assertTrue(cast.stream().anyMatch(l -> !l.isEmpty()), id + " " + Hit.KIND_NAMES[k]);
        }
    }

    @Test
    void everyNoteOfThePlayerHasSound() {
        for (int i = Hit.VIOLIN; i < Hit.BATON; i++) for (boolean male : new boolean[]{false, true}) for (int n = Bank.low(i, male); n <= Bank.high(i, male); n++) for (int k : new int[]{Hit.NOTE, Hit.MUTE, Hit.PLUCK}) {
            int h = i == Hit.OPERA ? Hit.of(Hit.NOTE, n, male ? 1 : 0, 0, 12, n % 3) : Hit.orch(k, n, 0, 12);
            assertTrue(Hit.ok(i, h));
            heard(i, h);
        }
    }

    @Test
    void brokenFilesAreRefused() {
        assertThrows(IOException.class, () -> Piece.read(new byte[64]));
        byte[] half;
        try {
            half = java.util.Arrays.copyOf(Files.readAllBytes(Path.of("src/orchestra/resources/soundgarden_pieces/king.mid")), 500);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        java.util.Random r = new java.util.Random(7);
        for (int i = 0; i < 400; i++) {                                     // испорченный файл — это ошибка чтения, а не падение игры
            byte[] b = half.clone();
            for (int k = 0; k < 6; k++) b[14 + r.nextInt(b.length - 14)] = (byte) r.nextInt();
            try {
                Piece.read(b);
            } catch (IOException | RuntimeException e) {
                assertFalse(e instanceof NegativeArraySizeException, e.toString());
            }
        }
        assertFalse(Tune.hex("../../etc/passwd"));
        assertFalse(new Tune("x", "имя", 5000, true).ok());
        assertFalse(Tune.real(new byte[100], false));
    }

    @Test
    void oggKnowsItsLength() throws Exception {
        byte[] b = Files.readAllBytes(ASSETS.resolve("sounds/crowd/encore1.ogg").toFile().exists() ? ASSETS.resolve("sounds/crowd/encore1.ogg") : Files.list(ASSETS.resolve("sounds/solo")).findFirst().orElseThrow());
        int ms = Tune.oggMs(b);
        assertTrue(ms > 500 && ms < 60000, "длина " + ms);
        assertTrue(Tune.real(b, false));
        assertEquals(40, Tune.print(b).length());
    }
}
