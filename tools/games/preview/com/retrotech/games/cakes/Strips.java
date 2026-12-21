package com.retrotech.games.cakes;

import com.retrotech.games.engine.*;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Раскадровки движений: много кадров подряд одним листом. usage: Strips <ресурсы> <куда> */
public final class Strips {
    static BufferedImage sheet;
    static Graphics2D g2;
    static int n, cols, cw, ch, sx, sy, k;

    static void open(int frames, int columns, int x, int y, int w, int h, int zoom) {
        cols = columns;
        cw = w;
        ch = h;
        sx = x;
        sy = y;
        k = zoom;
        n = 0;
        sheet = new BufferedImage(cols * (w * k + 4), ((frames + cols - 1) / cols) * (h * k + 4), BufferedImage.TYPE_INT_RGB);
        g2 = sheet.createGraphics();
    }

    static void snap() {
        g2.drawImage(Shots.st.image(1).getSubimage(sx, sy, cw, ch), n % cols * (cw * k + 4), n / cols * (ch * k + 4), cw * k, ch * k, null);
        n++;
    }

    static void frames(int count, int step) {
        for (int i = 0; i < count; i++) {
            for (int j = 0; j < step; j++) {
                Shots.g.frame(Shots.st, Shots.mx, Shots.my, Shots.DT);
                Shots.host.now += Shots.DT;
            }
            snap();
        }
    }

    static void close(String f) throws Exception {
        ImageIO.write(sheet, "png", new File(f));
    }

    static void ready() {
        for (int i = 0; i < 600 && !(Shots.g.rules().waiting(0) || Shots.g.rules().waiting(1) || Shots.g.rules().waiting(2)); i++) Shots.run(Shots.DT / 2);
    }

    public static void main(String[] a) throws Exception {
        Shots.open(a[0], true, 5);
        Game g = Shots.g;
        String o = a[1] + "/";
        Shots.mx = 420;
        Shots.my = 280;
        Shots.run(0.1F);
        g.step(1);
        Shots.run(0.02F);
        g.enter();
        open(12, 4, 0, 0, 480, 320, 1);
        frames(12, 5);
        close(o + "s_wipe.png");
        open(16, 4, 240, 60, 240, 230, 2);
        for (int i = 0; i < 100 && g.screen() != Shell.Screen.INTRO; i++) Shots.run(Shots.DT / 2);
        frames(16, 7);
        close(o + "s_arrive.png");
        ready();
        g.keyDown("QWEASDZXC".charAt(g.rules().keyOf(0, g.rules().at(0).want[0])));
        open(16, 8, 0, 95, 120, 105, 2);
        frames(16, 3);
        close(o + "s_press.png");
        ready();
        g.keyDown("QWEASDZXC".charAt(3 + g.rules().keyOf(1, g.rules().at(1).want[1])));
        open(16, 8, 125, 95, 120, 110, 2);
        frames(16, 3);
        close(o + "s_cream.png");
        ready();
        g.keyDown("QWEASDZXC".charAt(6 + g.rules().keyOf(2, g.rules().at(2).want[2])));
        open(16, 8, 255, 95, 120, 110, 2);
        frames(16, 3);
        close(o + "s_decor.png");
        open(24, 8, 250, 80, 230, 130, 1);
        frames(24, 4);
        close(o + "s_box.png");
        Shots.play(60, 0.3F);
        for (int i = 0; i < 300 && Shots.g.rules().state == Rules.State.RUN; i++) Shots.run(Shots.DT / 2);
        Shots.run(2.0F);
        open(20, 5, 250, 60, 230, 230, 1);
        frames(20, 6);
        close(o + "s_leave.png");
    }
}
