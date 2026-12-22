package com.retrotech.client.jigsaw;

import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Sprite;
import com.retrotech.jigsaw.JigBoard;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.imageio.ImageIO;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/** Картинки без игры: «фон» — очередь, которая выполняется в начале кадра. */
final class JigArt {
    static final ArrayDeque<Runnable> LATER = new ArrayDeque<>();
    static int serial, open;
    static int photos = 9;

    static boolean ru() {
        return OsDraw.lang.equals("ru");
    }

    private static String dir() {
        return OsDraw.root + "/src/main/resources/assets/retrotech/jigsaw/";
    }

    static List<String> text(String n) {
        try {
            return Files.readAllLines(new File(dir() + n).toPath());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    static <T> void run(Supplier<T> w, Consumer<T> t) {
        LATER.add(() -> t.accept(w.get()));
    }

    static void pump() {
        for (int n = LATER.size(); n > 0; n--) LATER.poll().run();
    }

    private static final Map<String, int[]> PX = new HashMap<>();

    static void load(String key, Consumer<int[]> t) {
        LATER.add(() -> t.accept(key.equals("m:none") ? null : PX.computeIfAbsent(key, k -> {
            try {
                BufferedImage b = ImageIO.read(new File(dir() + (k.startsWith("b:") ? k.substring(2) : "desk") + ".png"));
                return b.getRGB(0, 0, JigBoard.W, JigBoard.H, null, 0, JigBoard.W);
            } catch (Exception e) {
                throw new RuntimeException(k, e);
            }
        })));
    }

    static Object image(int[] px, int size) {
        return px.clone();
    }

    static final class Tex {
        final ResourceLocation id;
        final int size;
        final int[] px;
        boolean closed;

        Tex(Object o, int size) {
            this.size = size;
            px = (int[]) o;
            id = OsDraw.tex("dyn/" + serial++);
            OsDraw.put(id, px, size);
            open++;
        }

        Sprite at(int u, int v, int w, int h) {
            if (closed) throw new RuntimeException("закрытая текстура");
            if (u < 0 || v < 0 || w <= 0 || h <= 0 || u + w > size || v + h > size) throw new RuntimeException("за листом " + u + "," + v + " " + w + "x" + h + " из " + size);
            return new Sprite(u, v, w, h, id, size);
        }

        void region(int[] sheet, int x, int y, int w, int h) {
            for (int j = y; j < y + h; j++) System.arraycopy(sheet, j * size + x, px, j * size + x, w);
        }

        void close() {
            if (closed) return;
            closed = true;
            open--;
            OsDraw.drop(id);
        }
    }

    static Sprite thumb(String key, boolean small) {
        Shelf.Pic p = Shelf.get(key);
        if (p == null) p = Shelf.ALL.get(30);
        ResourceLocation t = OsDraw.tex("jigsaw");
        return small ? new Sprite(p.n() % 9 * 53, 300 + p.n() / 9 * 36, 52, 35, t, 512) : new Sprite(p.n() % 6 * 75, p.n() / 6 * 50, 74, 49, t, 512);
    }

    record Photo(int n, String name) {}

    static List<Photo> photos() {
        List<Photo> l = new ArrayList<>();
        for (int i = 0; i < photos; i++) l.add(new Photo(i, "2" + i % 10 + ".12 1" + i % 10 + ":40"));
        return l;
    }

    static boolean drawPhoto(GuiGraphics g, Photo p, int x, int y, int w, int h) {
        OsDraw.stretch(g, thumb(Shelf.ALL.get(p.n * 5 % 36).key(), false), x, y, w, h, -1);
        return true;
    }

    static void own(int[] px, Consumer<String> t) {}

    static void keep(Photo p, Consumer<String> t) {
        LATER.add(() -> t.accept("m:photo" + p.n));
    }
}
