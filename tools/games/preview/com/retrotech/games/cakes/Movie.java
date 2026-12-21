package com.retrotech.games.cakes;

import com.retrotech.games.engine.*;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

/**
 * Запись игры: бот играет мышкой, кадры идут в стандартный вывод (rgb24 480x320, 30 в секунду), звуки — списком в файл.
 * usage: Movie <ресурсы> <файл со списком звуков> [ru|en]; собирает видео movie.py
 */
public final class Movie {
    static OutputStream out;
    static double cx = 300, cy = 190, tx = 300, ty = 190;
    static float cool;
    static final Random R = new Random(4);
    static final byte[] ROW = new byte[Cam.W * Cam.H * 3];

    static void frame() throws Exception {
        for (int k = 0; k < 2; k++) {                          // 60 шагов в секунду, 30 кадров
            cx += (tx - cx) * 0.17;
            cy += (ty - cy) * 0.17;
            cool -= 1 / 60F;
            Shots.host.now += 1 / 60.0;
            Shots.g.frame(Shots.st, cx, cy, 1 / 60F);
        }
        for (int i = 0; i < Shots.st.rgb.length; i++) {
            int c = Shots.st.rgb[i];
            ROW[i * 3] = (byte) (c >> 16);
            ROW[i * 3 + 1] = (byte) (c >> 8);
            ROW[i * 3 + 2] = (byte) c;
        }
        out.write(ROW);
    }

    static void idle(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) frame();
    }

    static void clickAt(double x, double y) throws Exception {
        tx = x;
        ty = y;
        while (Math.hypot(tx - cx, ty - cy) > 1.5) frame();
        idle(0.12);
        Shots.g.click(cx, cy);
        frame();
    }

    /** Играть мышкой, пока идёт смена (но не дольше sec); wrong — на каком по счёту нажатии ошибиться. */
    static void play(double sec, double react, int wrong) throws Exception {
        int n = 0, aim = -1;
        for (int i = 0; i < sec * 30 && Shots.g.screen() == Shell.Screen.RUN; i++) {
            Rules r = Shots.g.rules();
            int need = -1;
            for (int s = 0; s < 3 && need < 0; s++) if (r.waiting(s)) {
                int w = r.at(s).want[s];
                need = s * 3 + r.keyOf(s, n + 1 == wrong ? (w + 1) % r.shift.options() : w);
            }
            if (need != aim) {
                aim = need;
                if (need >= 0) {
                    tx = Hud.keyX(need / 3, need % 3) + 13 + R.nextInt(5);
                    ty = Hud.keyY() + 15 + R.nextInt(6);
                    cool = (float) react;
                }
            }
            if (aim >= 0 && cool <= 0 && Math.hypot(tx - cx, ty - cy) < 4) {
                Shots.g.click(cx, cy);
                n++;
                aim = -1;
            }
            frame();
        }
    }

    static void until(Shell.Screen s, double max) throws Exception {
        for (int i = 0; i < max * 30 && Shots.g.screen() != s; i++) frame();
    }

    public static void main(String[] a) throws Exception {
        out = new BufferedOutputStream(new java.io.FileOutputStream(java.io.FileDescriptor.out), 1 << 20);
        Shots.open(a[0], a.length < 3 || a[2].equals("ru"), 21);
        Shots.host.scores.add(new Host.Score("Zanked", 310, 4));
        idle(3.4);
        clickAt(246, 249);
        until(Shell.Screen.RUN, 10);
        play(60, 0.22, -1);
        until(Shell.Screen.SUMMARY, 12);
        idle(2.6);
        clickAt(244, 241);
        until(Shell.Screen.RUN, 10);
        play(6, 0.12, -1);
        Shots.g.jump(4);
        until(Shell.Screen.RUN, 10);
        play(15, 0.05, 14);
        play(60, 0.03, -1);
        until(Shell.Screen.SUMMARY, 12);
        idle(3);
        out.flush();
        Files.write(Path.of(a[1]), Shots.host.log);
    }
}
