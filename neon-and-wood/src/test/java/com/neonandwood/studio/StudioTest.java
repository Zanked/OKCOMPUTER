package com.neonandwood.studio;

import static org.junit.jupiter.api.Assertions.*;

import com.neonandwood.studio.Design.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Ядро мастерской без игры: сетка без дыр и лишних граней, код туда-обратно, мусор на входе не роняет. */
class StudioTest {
    private static Random r = new Random(5);
    private static int i(int a, int b) { return a + r.nextInt(b - a + 1); }
    private static <T> T pick(T[] a) { return a[r.nextInt(a.length)]; }
    private static Layer layer() {
        switch (r.nextInt(4)) {
            case 0: return new Board(pick(Shape.values()), i(-50,300), i(-50,300), i(-5,400), i(-5,400), pick(Sprite.values()), r.nextInt(), pick(Edge.values()), r.nextInt());
            case 1: { StringBuilder b = new StringBuilder(); for (int k = r.nextInt(50); k > 0; k--) b.append((char) (r.nextInt(8) == 0 ? r.nextInt(65536) : i(32,126)));
                return new Text(r.nextBoolean() ? "нет" : pick(SignFonts.names().toArray(new String[0])), b.toString(), i(-50,400), i(-50,400), i(-5,200), pick(Look.values()), r.nextInt(), r.nextInt(), i(-90,90), i(-40,40), i(-5,400), r.nextBoolean(), r.nextBoolean()); }
            case 2: return new Icon(r.nextInt(4) == 0 ? "???" : SignIcons.names().get(r.nextInt(SignIcons.names().size())), i(-60,400), i(-60,400), i(-2,9));
            default: { byte[] d = new byte[r.nextInt(3000)]; r.nextBytes(d); return new Pixels(i(-9,300), i(-9,300), i(-1,60), i(-1,60), new int[r.nextInt(40)], d, i(-3,9), r.nextBoolean()); }
        }
    }
    private static Design design() {
        List<Layer> l = new ArrayList<>();
        for (int j = r.nextInt(7); j > 0; j--) l.add(layer());
        return new Design(i(-1, 12), i(-1, 9), l);
    }

    @Test
    void meshCoversEveryPixelOnce() {
        int n = 1500;
        for (int k = 0; k < n; k++) {
            Canvas c = Painter.paint(design(), k % 2 == 0);
            List<Mesher.Quad> m = Mesher.mesh(c);
            boolean[] seen = new boolean[c.w * c.h]; long side = 0, need = 0;
            for (Mesher.Quad q : m) {
                if (q.x0() < 0 || q.y0() < 0 || q.x1() > 32 || q.y1() > 32 || q.z1() > Canvas.MAX_Z) throw new AssertionError("за краем");
                if (q.side() != Mesher.Side.FRONT) { side += (long) Math.max(q.x1()-q.x0(), q.y1()-q.y0()) * (q.z1()-q.z0()); continue; }
                for (int y = q.y0(); y < q.y1(); y++) for (int x = q.x0(); x < q.x1(); x++) { int o = (q.by()*32+y)*c.w + q.bx()*32+x; if (seen[o] || c.z[o] != q.z1() || !c.surfaces.get(c.surf[o]).equals(q.surface())) throw new AssertionError("двойная/чужая грань"); seen[o] = true; }
            }
            for (int y = 0; y < c.h; y++) for (int x = 0; x < c.w; x++) { if (seen[y*c.w+x] != (c.z(x,y) > 0)) throw new AssertionError("дыра"); for (int[] q : new int[][] {{1,0},{-1,0},{0,1},{0,-1}}) need += Math.max(0, c.z(x,y) - c.z(x+q[0],y+q[1])); }
            if (side != need) throw new AssertionError("боковины");
        }
    }

    @Test
    void codeRoundTrip() {
        for (int k = 0; k < 800; k++) {
            Design d = design();
            byte[] b = SignCode.encode(d);
            if (b.length > SignCode.MAX_BYTES) continue;
            assertEquals(d, SignCode.decode(b));
            assertEquals(d, SignCode.fromText(SignCode.toText(d)));
        }
        Presets.ALL.forEach((n, d) -> assertEquals(d, SignCode.fromText(SignCode.toText(d)), n));
    }

    @Test
    void brokenCodeIsNull() {
        byte[] good = SignCode.encode(Presets.ALL.get("cafe"));
        for (int k = 0; k < 4000; k++) {
            byte[] b = good.clone();
            for (int j = 0; j <= r.nextInt(4); j++) b[r.nextInt(b.length)] = (byte) r.nextInt();
            Design d = SignCode.decode(k % 3 == 0 ? Arrays.copyOf(b, r.nextInt(b.length)) : b);
            if (d != null) Mesher.mesh(Painter.paint(d));                          // если прочиталось — должно и рисоваться
        }
        for (String s : new String[] {null, "", "VS1:", "VS1:!!!", "привет"}) assertNull(SignCode.fromText(s));
    }

    @Test
    void pictures() {
        for (int k = 0; k < 200; k++) {
            int w = i(1, 300), h = i(1, 300);
            int[] a = new int[w * h];
            for (int j = 0; j < a.length; j++) a[j] = r.nextInt();
            Pixels p = Quantizer.toPixels(a, w, h, 128, 64);
            if (p == null) continue;
            assertTrue(p.pw() <= 128 && p.ph() <= 64 && p.palette().length <= 32);
            Painter.paint(new Design(4, 2, List.of(p)));
        }
        assertNull(Quantizer.toPixels(new int[16], 4, 4, 32, 32));
    }

    @Test
    void presetsFit() {
        Presets.ALL.forEach((n, d) -> {
            assertTrue(SignInfo.of(d).filled() != 0, n);
            assertTrue(SignCode.encode(d).length < 400, n);
        });
    }
}
