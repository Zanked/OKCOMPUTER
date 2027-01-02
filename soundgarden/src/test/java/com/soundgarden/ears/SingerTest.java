package com.soundgarden.ears;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Решение «поёт или нет» на готовых числах: без сети, только правила. */
class SingerTest {
    private static final int N = 2600;                                     // минута музыки

    /** Голос громкостью v с a до b секунд, музыка — 100; like — верит ли второй слух. */
    private static void sing(float[][] loud, float[][] rhythm, double a, double b, float v, float like) {
        for (int i = (int) (a * 1000 / Singer.FRAME); i < b * 1000 / Singer.FRAME; i++) loud[0][i] = v;
        for (int i = (int) (a * 1000 / Ears.FRAME); i < b * 1000 / Ears.FRAME; i++) rhythm[i][Net.VOICE] = like;
    }

    private static boolean decide(float[][] loud, float[][] rhythm, byte[] out) { return Singer.decide(loud, rhythm, N, out); }

    private static float[][] music() {
        float[][] l = new float[2][N];
        java.util.Arrays.fill(l[1], 100);
        return l;
    }

    private static int at(byte[] v, double s) { return v[(int) (s * 1000 / Score.VOICE_MS)]; }

    @Test
    void followsTheVoice() {
        float[][] l = music(), r = new float[N * 2 + 8][Net.OUTS];
        byte[] v = new byte[1210];
        sing(l, r, 10, 16, 80, 0.9F);
        sing(l, r, 16, 20, 16, 0.9F);                                      // голос тонет в гитарах, но фраза продолжается
        sing(l, r, 30, 36, 80, 0.05F);                                     // саксофон: второй слух не верит
        sing(l, r, 48, 48.6, 20, 0.9F);                                    // обрывок вдали от пения
        assertTrue(decide(l, r, v));
        assertTrue(at(v, 12) > 70 && at(v, 18) >= 25 && at(v, 18) < at(v, 12), at(v, 12) + " " + at(v, 18));
        assertEquals(0, at(v, 5));
        assertEquals(0, at(v, 25));
        assertEquals(0, at(v, 33));
        assertEquals(0, at(v, 48.3));
    }

    @Test
    void snatchesAreNotASinger() {
        float[][] l = music(), r = new float[N * 2 + 8][Net.OUTS];
        byte[] v = new byte[1210];
        for (int i = 0; i < 8; i++) sing(l, r, 4 + i * 6, 5.5 + i * 6, 70, 0.9F);
        assertTrue(!decide(l, r, v), "короткие фразы — это инструмент");
        assertTrue(!decide(music(), r, v) && at(v, 5) == 0);
        assertTrue(!Singer.decide(new float[2][4], r, 4, new byte[1]), "совсем короткая запись");
    }
}
