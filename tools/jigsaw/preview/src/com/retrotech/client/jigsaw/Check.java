package com.retrotech.client.jigsaw;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Theme;
import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigRooms;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;

/** Проверка без игры: случайная сборка мышью до конца в обоих размерах, с друзьями и без, тексты, утечки текстур. */
final class Check {
    static final int[][] Z = {{452, 272}, {436, 262}, {480, 300}, {124, 160}};
    static final UUID F = new UUID(0, 9);

    static void fresh() throws Exception {
        for (String f : new String[] {"data"}) {
            Field q = JigSave.class.getDeclaredField(f);
            q.setAccessible(true);
            q.set(null, null);
        }
        JigSave.version++;
        com.retrotech.client.Profile.dir = Path.of("/tmp/jw/profile" + System.nanoTime());
    }

    static void frame(Jig k, GuiGraphics g, int mx, int my) {
        JigNet.step();
        k.render(g, g.w, g.h, mx, my, g.w < 200);
        if (g.pose().depth() != 0) throw new RuntimeException("стек поз");
    }

    static Object get(Object o, String f) throws Exception {
        Field q = o.getClass().getDeclaredField(f);
        q.setAccessible(true);
        return q.get(o);
    }

    public static void main(String[] a) throws Exception {
        OsDraw.root = a[0];
        OsDraw.off = true;
        Theme.set(false, 0);
        Random r = new Random(a.length > 1 ? Long.parseLong(a[1]) : 3);
        final int REOPEN = a.length > 2 ? Integer.parseInt(a[2]) : 400;
        long maxNs = 0, frames = 0, total = 0;
        int solved = 0;
        for (int round = 0; round < 60; round++) {
            OsDraw.lang = round % 2 == 0 ? "ru" : "en";
            fresh();
            JigNet.reset();
            JigNet.lost = false;
            JigNet.lag = round % 5;
            int[] z = Z[round % 4];
            boolean s = z[0] < 200, net = round % 3 == 2, day = round % 3 == 1;
            GuiGraphics g = new GuiGraphics(z[0], z[1]);
            Jig k = new Jig();
            k.open();
            int size = round / 4 % 5;
            if (day) k.playDay();
            else k.play(Shelf.ALL.get(round % 36).key(), Shelf.ALL.get(round % 36).name(), size);
            for (int i = 0; i < 6; i++) frame(k, g, -9, -9);
            if (!k.table.ready()) throw new RuntimeException("не готово");
            if (net) {
                k.friends(k.table);
                for (int i = 0; i < 20; i++) frame(k, g, -9, -9);
                if (!k.table.net) throw new RuntimeException("не перешли за общий стол");
                JigNet.server.join(F, "Barsik_12345678", JigNet.state.room());
            }
            int steps = 0, fs = 0, stuck = 0;
            while (!k.table.b.finished()) {
                if (++steps > 60000) throw new RuntimeException("не собрать: " + round + " " + k.table.b.placed() + "/" + k.table.b.n + " " + k.table.b.save());
                Table t = k.table;
                JigBoard b = t.b;
                long n0 = System.nanoTime();
                frame(k, g, k.mx, k.my);
                long n1 = System.nanoTime() - n0;
                total += n1;
                frames++;
                if (frames > 500) maxNs = Math.max(maxNs, n1);
                if (k.table.net && r.nextInt(3) == 0) {                              // друг тоже ходит
                    int p = r.nextInt(b.n);
                    if (r.nextInt(3) == 0) {
                        JigNet.server.lift(F, ++fs, p, r.nextInt(100) - 50, r.nextInt(80) - 40);
                        for (int i = 0; i < 4; i++) {
                            JigNet.server.move(F, r.nextInt(264), r.nextInt(176), r.nextInt(300) - 150, r.nextInt(200) - 100);
                            frame(k, g, k.mx, k.my);
                        }
                        boolean ok = r.nextBoolean();
                        JigNet.server.drop(F, ++fs, ok ? 0 : r.nextInt(300) - 150, ok ? 1 : r.nextInt(200) - 60);
                    }
                }
                int[] list = (int[]) get(t, "list");
                int act = r.nextInt(12);
                if (act == 0) {
                    int x = r.nextInt(g.w), y = s ? r.nextInt(g.h - 28) + 28 : r.nextInt(g.h - 28) + 28;   // куда угодно, кроме кнопки «назад»
                    k.press(x, y);
                    for (int i = 0; i < 3; i++) k.move(r.nextInt(g.w), r.nextInt(g.h));
                    frame(k, g, k.mx, k.my);
                    k.release(k.mx, k.my);
                } else if (act == 1) k.scroll(r.nextInt(5) - 2);
                else if (act == 2 && r.nextInt(30) == 0 && !t.net) t.steal();
                else if (list.length == 0 && t.hold < 0) {                   // остались только на столе — прибрать
                    var tidy = Table.class.getDeclaredMethod("tidy");
                    tidy.setAccessible(true);
                    tidy.invoke(t);
                } else if (list.length > 0) {                                  // взять из лотка и поднести (почти) к месту
                    var slot = Table.class.getDeclaredMethod("slot", int.class);
                    slot.setAccessible(true);
                    int i = r.nextInt(list.length);
                    int[] c = (int[]) slot.invoke(t, i);
                    int cell = (int) get(t, "cell"), x = c[0] + cell / 2, y = c[1] + cell / 2;
                    if (x < 0 || y < (int) get(t, "ty") || x >= g.w || y >= (int) get(t, "ty") + (int) get(t, "th")) {
                        k.scroll(r.nextBoolean() ? -2 : 2);
                        continue;
                    }
                    k.press(x, y);
                    k.move(x + 1, y - 6);
                    if (t.hold < 0) {
                        k.release(x, y);
                        continue;
                    }
                    int p = t.hold;
                    float zz = (float) get(t, "z");
                    int gx = (int) get(t, "gx"), gy = (int) get(t, "gy"), off = r.nextInt(3) == 0 ? r.nextInt(60) - 30 : r.nextInt(7) - 3;
                    boolean zoom = (boolean) get(t, "zoom");
                    int hx = Math.round((int) get(t, "bx") + (gx + off) * zz), hy = Math.round((int) get(t, "by") + gy * zz);
                    k.move(hx, hy);
                    if (r.nextInt(3) == 0) frame(k, g, hx, hy);
                    k.release(hx, hy);
                }
                int real = 0;
                for (int p = 0; p < b.n; p++) if (t.b.done(p)) real++;
                if (real != t.b.placed()) throw new RuntimeException("счёт кусочков " + real + " " + t.b.placed());
                if (r.nextInt(REOPEN) == 0) {                           // закрыли и открыли: всё должно остаться
                    int was = t.b.placed();
                    String pic = t.pic, title = t.title;
                    int sz = t.size;
                    k.back();
                    frame(k, g, -9, -9);
                    if (day) k.playDay();
                    else k.play(pic, title, sz);
                    if (net ? k.table.b.placed() < was && !t.b.finished() : k.table.b.placed() != was && !t.b.finished()) throw new RuntimeException("потерялось " + net + was + " " + k.table.b.placed() + " раунд " + round + " " + z[0] + "\n" + t.b.save() + "\n" + k.table.b.save() + "\n" + JigSave.game(pic, sz) + "\nседы " + t.b.seed + " " + k.table.b.seed + " " + t.net + " " + k.table.net + " " + pic + " " + sz + " / " + k.table.pic + " " + k.table.size + " действие " + act);
                    for (int i = 0; i < 5; i++) frame(k, g, -9, -9);
                }
            }
            solved++;
            for (int i = 0; i < 12; i++) {
                frame(k, g, r.nextInt(g.w), r.nextInt(g.h));
                Thread.sleep(8);
            }
            if (day && JigSave.day(JigSave.today()) == 0) throw new RuntimeException("пазл дня не засчитан");
            if (!day && !net && JigSave.best(k.table.pic, k.table.size) == 0) throw new RuntimeException("рекорд не записан");
            if (k.table.net) {
                for (int i = 0; i < 12; i++) frame(k, g, -9, -9);
                int put = 0;
                for (JigRooms.Who w : k.table.who) put += w.put();
                if (put > k.table.b.n) throw new RuntimeException("счёт " + put);
            }
            k.back();
            Shots.demo();
            for (Jig.Page p : Jig.Page.values()) {
                k.go(p);
                for (int i = 0; i < 40; i++) {
                    frame(k, g, r.nextInt(g.w), r.nextInt(g.h));
                    k.scroll(-3);
                }
                if (k.table != null) throw new RuntimeException("стол сам открылся");
            }
            for (int i = 0; i < 400; i++) {                                  // просто тыкаем
                int x = r.nextInt(g.w), y = r.nextInt(g.h);
                k.press(x, y);
                if (r.nextInt(3) == 0) k.move(r.nextInt(g.w), r.nextInt(g.h));
                k.release(k.mx, k.my);
                if (r.nextInt(20) == 0) k.back();
                frame(k, g, x, y);
            }
            k.close();
            JigNet.lost = false;
            for (int i = 0; i < 5; i++) JigArt.pump();
            if (JigArt.open != 0) throw new RuntimeException("текстур осталось " + JigArt.open);
        }
        System.out.println("собрано " + solved + ", кадров " + frames + ", средний кадр " + total / frames / 1000 + " мкс, худший " + maxNs / 1000 + " мкс");
        for (String q : OsDraw.CUT) System.out.println("обрезано: " + q);
        var m = java.util.regex.Pattern.compile(".. «(.*)» (-?\\d+),(-?\\d+) в (\\d+)x\\d+.*", java.util.regex.Pattern.DOTALL);
        for (String q : OsDraw.OUTSIDE) {                                    // вниз и вверх уходит прокрутка — это нормально, вбок — нет
            var e = m.matcher(q);
            if (!e.matches()) throw new RuntimeException(q);
            int x = Integer.parseInt(e.group(2));
            if (x < 0 || x + OsDraw.width(e.group(1), false) - 1 > Integer.parseInt(e.group(4))) System.out.println("за краем: " + q);
        }
    }
}
