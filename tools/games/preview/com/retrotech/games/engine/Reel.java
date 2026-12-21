package com.retrotech.games.engine;

import java.io.BufferedOutputStream;
import java.io.FileOutputStream;
import java.io.FileDescriptor;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.BooleanSupplier;

/** Запись игры: кадры идут в стандартный вывод (rgb24 480x320, 30 в секунду), звуки — списком в файл; собирает movie.py. */
public final class Reel {
    private final OutputStream out = new BufferedOutputStream(new FileOutputStream(FileDescriptor.out), 1 << 20);
    private final byte[] row = new byte[Cam.W * Cam.H * 3];
    private final Shell g;
    private final SoftStage st;
    private final FakeHost host;
    public double cx = 300, cy = 190, tx = 300, ty = 190;

    public Reel(Shell g, SoftStage st, FakeHost host) {
        this.g = g;
        this.st = st;
        this.host = host;
    }

    public void frame() throws Exception {
        for (int k = 0; k < 2; k++) {                          // 60 шагов в секунду, 30 кадров
            cx += (tx - cx) * 0.17;
            cy += (ty - cy) * 0.17;
            host.now += 1 / 60.0;
            st.off = k == 0;
            g.frame(st, cx, cy, 1 / 60F);
        }
        for (int i = 0; i < st.rgb.length; i++) {
            int c = st.rgb[i];
            row[i * 3] = (byte) (c >> 16);
            row[i * 3 + 1] = (byte) (c >> 8);
            row[i * 3 + 2] = (byte) c;
        }
        out.write(row);
    }

    public void idle(double sec) throws Exception {
        for (int i = 0; i < sec * 30; i++) frame();
    }

    public void aim(double x, double y) {
        tx = x;
        ty = y;
    }

    /** Довести лапу и щёлкнуть. */
    public void tap(double x, double y) throws Exception {
        aim(x, y);
        while (Math.hypot(tx - cx, ty - cy) > 1.5) frame();
        idle(0.1);
        g.click(cx, cy);
        frame();
    }

    public void until(BooleanSupplier done, double max) throws Exception {
        for (int i = 0; i < max * 30 && !done.getAsBoolean(); i++) frame();
    }

    public void close(String log) throws Exception {
        out.flush();
        Files.write(Path.of(log), host.log);
    }
}
