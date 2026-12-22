package com.retrotech.client.jigsaw;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.EnglishArt;
import com.retrotech.jigsaw.JigBoard;
import com.retrotech.jigsaw.JigCut;
import com.retrotech.jigsaw.JigRooms;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphics;

/**
 * Стол: картинка, лоток с кусочками, россыпь вокруг. Где что лежит, решает {@link JigBoard}; здесь — рука, рисование
 * и Мурр. Кусочки с одного листа ({@link PieceSet}), поэтому сколько бы их ни было — это один вызов отрисовки.
 */
final class Table {
    static final int[] COLORS = {0xFF0A7AFF, 0xFF30B85A, 0xFFFF6FA5, 0xFFFF9F0A, 0xFFAF52DE, 0xFF14B8C4, 0xFFE5484D, 0xFF8E6B4F};
    private static final int W = JigBoard.W, H = JigBoard.H;

    private final Jig k;
    final String pic, title;
    final int size;
    /** Пазл дня: номер дня, иначе −1. */
    final long day;
    JigBoard b;
    private JigCut cut;
    long ms;
    boolean leave, again, broken;
    /** Собирают вместе: ход считает сервер, у нас — то, что он прислал, и свой кусочек в руке. */
    final boolean net;
    /** Просто посмотреть собранное. */
    final boolean view;

    // ---- картинки
    private int[] src;
    private PieceSet main, big, tray;
    private JigArt.Tex mainT, bigT, trayT;
    private boolean closed, asked, askedBig;
    private int trayCell;

    // ---- рука и показ
    private float[] dx, dy, flash;
    private boolean[] baked;
    private int[] top;
    private int stamp;
    private Integer[] order;
    /** Кусочек в руке; точка картинки, за которую его держат, минус сдвиг. */
    int hold = -1;
    private int gx, gy;
    private boolean moved;
    /** Телефон: прикоснулись к лотку — ещё не ясно, листают или берут. */
    private int touch = -1, touchX, touchY, touchAt;
    private boolean pan;
    private boolean eye, edges, zoom, hinted;
    private float panX = W / 2F, panY = H / 2F;
    private float slide, slideTo;
    private int slideMax;
    private float[] cx, cy;
    private int[] list = new int[0];
    private float idle, doneAt = -1, startAt;
    private final Random rnd = new Random();
    private final List<float[]> fx = new ArrayList<>();
    private boolean record;
    private int count;
    private float saved;

    // ---- сеть
    private int seq, room;
    private long stateSeen = -1;
    private float sentAt;
    private int sentX, sentY;
    List<JigRooms.Who> who = List.of();
    private final java.util.Map<UUID, float[]> cursors = new java.util.HashMap<>();
    private String wait;

    // ---- размеры кадра
    private int bx, by, x0, y0, x1, y1, tx, ty, tw, th, cols, rows, cell;
    private float z;
    private PieceSet s;
    private JigArt.Tex sT;

    Table(Jig k, String pic, String title, int size, long seed, long day, boolean net, boolean view) {
        this.k = k;
        this.pic = pic;
        this.title = title;
        this.size = size;
        this.day = day;
        this.net = net;
        this.view = view;
        eye = JigSave.on("eye", true);
        hinted = eye;
        JigSave.Game q = net || view ? null : JigSave.game(key(), size);
        board(q != null ? q.seed() : seed);
        if (q != null) {
            b.load(q.board());
            ms = q.ms();
        }
        if (view) for (int p = 0; p < b.n; p++) b.solve(p);
        if (b.finished()) doneAt = view ? k.t - 9 : k.t;
        settle();
        startAt = k.t;
        nextMurr();
    }

    private void board(long seed) {
        b = new JigBoard(size, seed);
        cut = new JigCut(b);
        int n = b.n;
        dx = new float[n];
        dy = new float[n];
        flash = new float[n];
        baked = new boolean[n];
        top = new int[n];
        order = new Integer[n];
        cx = new float[n];
        cy = new float[n];
        java.util.Arrays.fill(cx, Float.NaN);
        for (int i = 0; i < n; i++) order[i] = i;
    }

    /** Показать всё сразу на местах, без доезжания. */
    private void settle() {
        for (int p = 0; p < b.n; p++) {
            boolean l = b.loose(p);
            dx[p] = l ? b.x(b.group(p)) : 0;
            dy[p] = l ? b.y(b.group(p)) : 0;
            baked[p] = b.done(p);
        }
    }

    // ------------------------------------------------------------------ картинки в фоне
    private void prepare() {
        if (!asked) {
            asked = true;
            JigArt.load(pic, px -> {
                if (closed) return;
                if (px == null) {
                    broken = true;
                    return;
                }
                src = px;
                int w = k.small ? 118 : W, h = k.small ? 79 : H;
                make(w, h, r -> {
                    main = r.set;
                    mainT = r.tex;
                });
            });
        }
        if (src != null && zoom && !askedBig) {
            askedBig = true;
            make(W, H, r -> {
                big = r.set;
                bigT = r.tex;
            });
        }
        if (src != null && main != null && trayCell != cell) {
            trayCell = cell;
            int m = 1;
            for (int p = 0; p < b.n; p++) m = Math.max(m, Math.max(main.pw[p], main.ph[p]));
            float f = Math.min(1, (cell - 2F) / m);
            if (f >= 1) dropTray();
            else {
                int want = cell;
                make(Math.round(main.w * f), Math.round(main.h * f), r -> {
                    if (want != trayCell) {
                        r.tex.close();
                        return;
                    }
                    dropTray();
                    tray = r.set;
                    trayT = r.tex;
                });
            }
        }
    }

    private void dropTray() {
        if (trayT != null) trayT.close();
        trayT = null;
        tray = null;
    }

    private record Made(PieceSet set, JigArt.Tex tex) {}

    private void make(int w, int h, java.util.function.Consumer<Made> then) {
        int[] px = src;
        JigBoard q = b;
        JigCut c = cut;
        boolean[] on = baked.clone();
        JigArt.run(() -> {
            PieceSet r = new PieceSet(px, q, c, w, h);
            for (int p = 0; p < q.n; p++) if (on[p]) r.place(p, true);
            return new Object[] {r, JigArt.image(r.sheet, r.size)};
        }, o -> {
            PieceSet r = (PieceSet) o[0];
            JigArt.Tex t = new JigArt.Tex(o[1], r.size);
            if (closed || q != b) {
                t.close();
                return;
            }
            for (int p = 0; p < b.n; p++) if (baked[p] != on[p]) bakeIn(r, t, p);   // успело измениться, пока резали
            then.accept(new Made(r, t));
        });
    }

    private void bakeIn(PieceSet r, JigArt.Tex t, int p) {
        r.place(p, baked[p]);
        t.region(r.sheet, r.x[p], r.y[p], r.pw[p], r.ph[p]);
    }

    private void bake(int p, boolean on) {
        baked[p] = on;
        if (main != null) bakeIn(main, mainT, p);
        if (big != null) bakeIn(big, bigT, p);
    }

    void close() {
        if (closed) return;
        letGo();
        save();
        if (net && !b.finished() && b.placed() > 0) {                        // ушли из-за общего стола — можно дособрать и одному
            JigSave.Game q = JigSave.game(pic, size);
            if (q == null || q.seed() == b.seed || q.placed() < b.placed()) JigSave.keep(pic, size, b.seed, ms, b.placed(), b.save());
        }
        closed = true;
        if (mainT != null) mainT.close();
        if (bigT != null) bigT.close();
        dropTray();
        if (net) JigNet.leave();
    }

    /** Пазл дня хранится отдельно: та же картинка может быть начата и просто так. */
    private String key() {
        return day >= 0 ? "day:" + day : pic;
    }

    /** Начатое — в файл. */
    void save() {
        if (net || view || b.finished() || closed || ms == 0 && b.inTray() == b.n) return;
        saved = k.t;
        JigSave.keep(key(), size, b.seed, ms, b.placed(), b.save());
    }

    // ------------------------------------------------------------------ сетка
    private void layout() {
        if (k.small) {
            x0 = 3;
            y0 = 27;
            x1 = 121;
            y1 = 106;
            boolean near = zoom && big != null;
            s = near ? big : main;
            sT = near ? bigT : mainT;
            z = near ? 1 : 118F / W;
            float hw = 59 / z, hh = 39.5F / z;
            panX = Math.max(hw, Math.min(W - hw, panX));
            panY = Math.max(hh, Math.min(H - hh, panY));
            bx = x0 - Math.round((panX - hw) * z);
            by = y0 - Math.round((panY - hh) * z);
            tx = 3;
            ty = 109;
            tw = 118;
            th = 30;
            cell = b.n <= 24 ? 28 : b.n <= 54 ? 20 : 14;
            rows = 28 / cell;
            cols = tw / cell;
        } else {
            z = 1;
            s = main;
            sT = mainT;
            bx = 14;
            by = 38;
            x0 = 0;
            y0 = 27;
            x1 = k.w;
            y1 = k.h;
            tx = bx + W + 14;
            ty = 36;
            tw = k.w - 12 - tx;
            int foot = net ? 10 + 12 * Math.max(1, Math.min(8, who.size())) + 20 : 64;
            th = Math.max(92, k.h - ty - foot);
            cols = Math.max(3, (tw - 10) / 34);
            cell = Math.min(38, (tw - 10) / cols);
            rows = 0;
        }
    }

    private float sx(float px) {
        return bx + px * z;
    }

    private float sy(float py) {
        return by + py * z;
    }

    private int px(int x) {
        return (int) Math.floor((x - bx) / z);
    }

    private int py(int y) {
        return (int) Math.floor((y - by) / z);
    }

    /** Видна ли лежащая группа: на другом экране стол может быть меньше — тогда она показывается в лотке. */
    private boolean seen(int g) {
        for (int p = 0; p < b.n; p++) {
            if (b.group(p) != g) continue;
            float mx = mid(p, true) + b.x(g), my = mid(p, false) + b.y(g);
            if (k.small ? mx > 4 && my > 4 && mx < W - 4 && my < H - 4 : mx > 8 - bx && my > y0 + 6 - by && mx < k.w - 8 - bx && my < k.h - 8 - by
                    && !(mx > tx - 2 - bx && my < ty + th + 2 - by) && !(net && mx > tx - 2 - bx)) return true;
        }
        return false;
    }

    private float mid(int p, boolean x) {
        return x ? (b.cx(p % b.nx) + b.cx(p % b.nx + 1)) / 2F : (b.cy(p / b.nx) + b.cy(p / b.nx + 1)) / 2F;
    }

    /** Что показать в лотке: в перемешанном, но постоянном порядке. */
    private void fillTray() {
        int[] l = new int[b.n];
        int n = 0;
        java.util.BitSet far = new java.util.BitSet();
        for (int g = 0; g < b.n; g++) if (b.group(g) == g && (hold < 0 || b.group(hold) != g) && !held(g) && !seen(g)) far.set(g);
        for (int p : shuffled()) if (p != murrPiece && (b.tray(p) ? !edges || b.edge(p) : far.get(p))) l[n++] = p;
        list = java.util.Arrays.copyOf(l, n);
    }

    private int[] mix;
    private JigBoard mixFor;

    private int[] shuffled() {
        if (mixFor == b) return mix;
        mixFor = b;
        mix = new int[b.n];
        for (int i = 0; i < b.n; i++) mix[i] = i;
        Random r = new Random(b.seed ^ 0x5DEECE66DL);
        for (int i = b.n - 1; i > 0; i--) {
            int j = r.nextInt(i + 1), v = mix[i];
            mix[i] = mix[j];
            mix[j] = v;
        }
        return mix;
    }

    /** Держит ли группу кто-то другой. */
    private boolean held(int g) {
        for (JigRooms.Who q : who) if (q.hold() >= 0 && !q.id().equals(JigNet.me()) && b.group(q.hold()) == g) return true;
        return false;
    }

    // ------------------------------------------------------------------ рука
    /** true — нажали на что-то на столе. */
    boolean press(int x, int y) {
        idle = 0;
        if (closed || s == null) return false;
        letGo();                                                             // экран закрыли с кусочком в руке — отпускаем
        if (b.finished()) return false;
        if (murrTap(x, y)) return true;
        if (in(tx, ty, tw, th, x, y)) {
            int p = trayAt(x, y);
            if (k.small) {
                touch = p;
                touchX = x;
                touchY = y;
                touchAt = Math.round(slide);
                pan = false;
                k.down = true;
                return true;
            }
            if (p >= 0) take(p, x, y, true);
            return true;
        }
        int p = pick(x, y);
        if (p >= 0) {
            take(p, x, y, false);
            return true;
        }
        if (k.small && zoom && in(x0, y0, x1 - x0, y1 - y0, x, y)) {
            pan = true;
            touchX = x;
            touchY = y;
            return true;
        }
        return y > 26;
    }

    /** Верхний кусочек под курсором. */
    private int pick(int x, int y) {
        if (!in(x0, y0, x1 - x0, y1 - y0, x, y)) return -1;
        for (int pad = 0; pad <= (k.small ? 2 : 1); pad++)
            for (int i = b.n - 1; i >= 0; i--) {
                int p = order[i];
                if (!b.loose(p) || held(b.group(p))) continue;
                int g = b.group(p);
                if (s.hit(p, x - Math.round(sx(b.x(g))), y - Math.round(sy(b.y(g))), pad)) return p;
            }
        return -1;
    }

    private int trayAt(int x, int y) {
        for (int i = 0; i < list.length; i++) {
            int[] c = slot(i);
            if (in(c[0], c[1], cell, cell, x, y)) return list[i];
        }
        return -1;
    }

    /** Клетка лотка. */
    private int[] slot(int i) {
        if (k.small) return new int[] {tx + 2 + i / rows * cell - Math.round(slide), ty + (th - rows * cell) / 2 + i % rows * cell};
        return new int[] {tx + (tw - 3 - cols * cell) / 2 + i % cols * cell, ty + 20 + i / cols * cell - Math.round(slide)};
    }

    private void take(int p, int x, int y, boolean fromTray) {
        int qx = px(x), qy = py(y);
        if (fromTray) {
            // берём за середину: под курсором окажется сам кусочек
            gx = Math.round(mid(p, true));
            gy = Math.round(mid(p, false)) + (k.small ? Math.round(5 / z) : 0);
        } else {
            gx = qx - b.x(b.group(p));
            gy = qy - b.y(b.group(p));
        }
        b.lift(p, qx - gx, qy - gy);
        hold = p;
        moved = !fromTray;
        cx[p] = Float.NaN;
        raise(b.group(p));
        carry(x, y);
        for (int q : b.members(b.group(p))) {
            dx[q] = b.x(b.group(p));
            dy[q] = b.y(b.group(p));
        }
        Snd.pick();
        if (net) JigNet.lift(++seq, p, b.x(b.group(p)), b.y(b.group(p)));
    }

    private void raise(int g) {
        stamp++;
        for (int p = 0; p < b.n; p++) if (b.group(p) == g) top[p] = stamp;
        java.util.Arrays.sort(order, (a, c) -> top[a] - top[c]);
    }

    private void carry(int x, int y) {
        b.move(b.group(hold), px(x) - gx, py(y) - gy);
    }

    void move(int x, int y) {
        idle = 0;
        if (hold >= 0) {
            if (Math.abs(x - k.downX) + Math.abs(y - k.downY) > 2) moved = true;
            carry(x, y);
        } else if (pan) {
            panX -= (x - touchX) / z;
            panY -= (y - touchY) / z;
            touchX = x;
            touchY = y;
        } else if (touch != -1 || k.small && k.down && in(tx, ty, tw, th, k.downX, k.downY)) {
            int ax = x - touchX, ay = y - touchY;
            if (touch >= 0 && ay < -4 && -ay > Math.abs(ax) * 0.8F) {
                int p = touch;
                touch = -1;
                take(p, x, y, true);
                moved = true;
            } else if (Math.abs(ax) > 3 || touch == -2) {
                touch = -2;
                slideTo = Math.max(0, Math.min(slideMax, touchAt - ax));
                slide = slideTo;
            }
        }
    }

    void release(int x, int y) {
        int was = touch;
        touch = -1;
        pan = false;
        if (hold < 0) {
            // на телефоне можно и просто нажать: кусочек ляжет на середину картинки
            if (was >= 0 && b.tray(was) && !b.finished()) {
                take(was, x0 + (x1 - x0) / 2 + rnd.nextInt(41) - 20, y0 + (y1 - y0) / 2 + rnd.nextInt(21) - 10, true);
                put(false);
            }
            return;
        }
        carry(x, y);
        put(!moved || in(tx, ty, tw, th, x, y) || k.small && !in(x0 - 4, y0 - 6, x1 - x0 + 8, y1 - y0 + 8, x, y) || net && !k.small && x > tx - 2);
    }

    private void put(boolean back) {
        int g = b.group(hold);
        if (back) {
            if (net) JigNet.tray(++seq, hold);
            for (int p : b.members(g)) cx[p] = Float.NaN;
            b.toTray(g);
            Snd.back();
        } else {
            int to = b.partner(g);
            if (net) JigNet.drop(++seq, b.x(g), b.y(g));
            if (!net || b.near(g) || to < 0 || !held(to)) {
                int[] all = b.members(g);
                int r = b.drop(g);
                if (r > 0) {
                    if (r == 1) for (int p : all) flash[p] = 1;
                    Snd.join(r == 2 ? 1 : 0);
                }
            }
        }
        hold = -1;
        save();
        check();
    }

    /** Отпустить, если окно закрывают с кусочком в руке. */
    private void letGo() {
        if (hold < 0) return;
        put(false);
    }

    private void check() {
        if (!b.finished() || doneAt >= 0) return;
        doneAt = k.t;
        murr = 0;
        murrPiece = -1;
        // вместе быстрее, поэтому в личные рекорды такое время не идёт; у пазла дня рекорд свой
        if (day >= 0) {
            long was = JigSave.day(day);
            record = was == 0 || ms < was;
            JigSave.dayDone(day, ms);
            JigSave.forget(key(), size);
            JigSave.together(pic, size);
            if (record) JigNet.daily(day, ms);
        } else if (net) {
            JigSave.together(pic, size);
            JigSave.Game q = JigSave.game(pic, size);
            if (q != null && q.seed() == b.seed) JigSave.forget(pic, size);
        } else record = JigSave.done(pic, size, ms);
        JigSave.flush();
        Snd.win();
        for (int i = 0; i < 70; i++) fx.add(new float[] {rnd.nextFloat(), -rnd.nextFloat() * 0.6F, 0.35F + rnd.nextFloat() * 0.5F, rnd.nextFloat() * 6, rnd.nextInt(COLORS.length)});
    }

    void wheel(int mx, int my, double d) {
        slideTo = Math.max(0, Math.min(slideMax, slideTo - (float) d * (k.small ? cell : cell / 2F * 1.5F)));
    }

    // ------------------------------------------------------------------ с друзьями
    private void sync() {
        if (!net) return;
        JigRooms.State q = JigNet.state;
        if (JigNet.lost) {
            broken = true;
            return;
        }
        if (q == null || q.room() == 0) return;
        if (JigNet.stateAt != stateSeen) {
            stateSeen = JigNet.stateAt;
            who = q.who();
            cursors.keySet().removeIf(u -> who.stream().noneMatch(w -> w.id().equals(u)));
            // свои ходы ещё в пути — этот снимок стола старше нашего
            if (q.ack() >= seq) {
                int g = hold < 0 ? -1 : b.group(hold), ox = g < 0 ? 0 : b.x(g), oy = g < 0 ? 0 : b.y(g);
                boolean had = room != 0;
                int before = b.placed();
                boolean[] was = new boolean[b.n];
                for (int p = 0; p < b.n; p++) was[p] = b.tray(p);
                b.load(q.board());
                for (int p = 0; p < b.n; p++) if (was[p] && !b.tray(p)) {            // друг достал из лотка: появляется сразу на столе
                    int t = b.group(p);
                    dx[p] = t >= 0 ? b.x(t) : 0;
                    dy[p] = t >= 0 ? b.y(t) : 0;
                    cx[p] = Float.NaN;
                }
                if (hold >= 0) {
                    if (!b.loose(hold) || q.who().stream().noneMatch(w -> w.id().equals(JigNet.me()) && w.hold() == hold)) hold = -1;
                    else b.move(b.group(hold), ox, oy);
                }
                if (!had) settle();
                else if (b.placed() > before) Snd.join(1);
                ms = q.ms();
            }
            room = q.room();
            check();
        }
        for (JigRooms.Move m : JigNet.moves()) {
            if (m.id().equals(JigNet.me())) continue;
            float[] c = cursors.computeIfAbsent(m.id(), u -> new float[] {m.x(), m.y(), 0, 0, 0});
            c[2] = m.x();
            c[3] = m.y();
            c[4] = k.t;
            if (m.piece() >= 0 && m.piece() < b.n && b.loose(m.piece()) && (hold < 0 || b.group(m.piece()) != b.group(hold))) b.move(b.group(m.piece()), m.ox(), m.oy());
        }
        if (k.t - sentAt > 0.1F && !b.finished()) {
            int ax = px(k.mx), ay = py(k.my), g = hold < 0 ? -1 : b.group(hold);
            if (ax != sentX || ay != sentY) {
                sentAt = k.t;
                sentX = ax;
                sentY = ay;
                JigNet.move(ax, ay, g < 0 ? 0 : b.x(g), g < 0 ? 0 : b.y(g));
            }
        }
    }

    /** Позвать друзей: пазл переезжает на сервер как есть. */
    private void invite() {
        letGo();
        save();
        wait = k.tr("Зовём…", "Calling…");
        k.friends(this);
    }

    // ------------------------------------------------------------------ кадр
    void render(GuiGraphics g) {
        layout();
        prepare();
        sync();
        boolean fin = b.finished();
        if (!fin && s != null) {
            idle += k.dt;
            if (idle < 90 || net) ms += Math.round(k.dt * 1000);
            if (k.t - saved > 15 && hold < 0) save();
        }
        animate();
        fill(g, 0, 0, k.w, k.h, k.small ? Theme.BG : Theme.BG2);
        if (k.small) pocketHead(g);
        else head(g);
        frame(g);
        if (broken) {
            lost(g);
            return;
        }
        if (s == null) {
            dots(g, k.small ? 62 : bx + W / 2, k.small ? 66 : by + H / 2);
            if (!k.small) rect(g, tx, ty, tw, th, 6, Theme.CARD);
            return;
        }
        if (eye && !fin) {
            region(g, 0, s.h, Theme.dark ? 0x30FFFFFF : 0x38FFFFFF);
        }
        region(g, 0, 0, Kit.WHITE);
        flashes(g);
        if (!fin) {
            if (!k.small) trayCard(g);
            else pocketTray(g);
            loose(g);
            people(g);
            if (!k.small && net) scores(g);
            murr(g);
            inHand(g);
        } else finish(g);
    }

    private void animate() {
        float f = Math.min(1, k.dt * 20);
        for (int p = 0; p < b.n; p++) {
            if (flash[p] > 0) flash[p] = Math.max(0, flash[p] - k.dt * 2.6F);
            if (b.tray(p)) {
                if (baked[p]) bake(p, false);
                continue;
            }
            boolean l = b.loose(p);
            int g = l ? b.group(p) : 0;
            float ax = l ? b.x(g) : 0, ay = l ? b.y(g) : 0;
            if (l && baked[p]) bake(p, false);
            if (hold >= 0 && l && b.group(hold) == g) {
                dx[p] = ax;
                dy[p] = ay;
            } else {
                dx[p] += (ax - dx[p]) * f;
                dy[p] += (ay - dy[p]) * f;
                if (Math.abs(ax - dx[p]) + Math.abs(ay - dy[p]) < 0.6F) {
                    dx[p] = ax;
                    dy[p] = ay;
                }
            }
            if (!l && !baked[p] && dx[p] == 0 && dy[p] == 0) {
                bake(p, true);
                flash[p] = 1;
            }
        }
        slide += (slideTo - slide) * Math.min(1, k.dt * 18);
        if (Math.abs(slideTo - slide) < 0.4F) slide = slideTo;
        if (k.small && zoom && hold >= 0) {                                  // у края поле само подъезжает
            float v = 90 * k.dt;
            if (k.mx < x0 + 8) panX -= v;
            if (k.mx > x1 - 8) panX += v;
            if (k.my < y0 + 6 && k.my > y0 - 10) panY -= v;
            if (k.my > y1 - 8 && k.my < y1) panY += v;
            layout();
            carry(k.mx, k.my);
        }
    }

    /** Кусок листа размером с картинку, обрезанный по видимой части поля. */
    private void region(GuiGraphics g, int u, int v, int color) {
        int ax = Math.max(bx, k.small ? x0 : 0), ay = Math.max(by, k.small ? y0 : 0), ex = Math.min(bx + s.w, k.small ? x1 : 9999), ey = Math.min(by + s.h, k.small ? y1 : 9999);
        stretch(g, sT.at(u + ax - bx, v + ay - by, ex - ax, ey - ay), ax, ay, ex - ax, ey - ay, color);
    }

    /** Кусочек на столе; на телефоне всё, что вылезло за поле, срезается. */
    private void piece(GuiGraphics g, int p, float ox, float oy, int color, boolean free) {
        int x = Math.round(bx + ox * z) + s.x[p], y = Math.round(by + oy * z) + s.y[p], u = s.u[p], v = s.v[p], w = s.pw[p], h = s.ph[p];
        if (!free) {
            int lx = k.small ? x0 : 0, ly = y0, rx = k.small ? x1 : k.w, ry = k.small ? y1 : k.h;
            if (x < lx) {
                u += lx - x;
                w -= lx - x;
                x = lx;
            }
            if (y < ly) {
                v += ly - y;
                h -= ly - y;
                y = ly;
            }
            w = Math.min(w, rx - x);
            h = Math.min(h, ry - y);
            if (w <= 0 || h <= 0) return;
        }
        stretch(g, sT.at(u, v, w, h), x, y, w, h, color);
    }

    private void frame(GuiGraphics g) {
        int fx0 = k.small ? x0 : bx, fy0 = k.small ? y0 : by, fw = k.small ? 118 : W, fh = k.small ? 79 : H;
        rect(g, fx0 - 2, fy0 - 2, fw + 4, fh + 4, 2, Theme.dark ? 0xFF3A3A3D : 0xFFDCDCE2);
        fill(g, fx0, fy0, fw, fh, Theme.dark ? 0xFF2C2C2F : 0xFFFCFCFE);
    }

    private void flashes(GuiGraphics g) {
        for (int p = 0; p < b.n; p++) {
            if (flash[p] <= 0 || !baked[p]) continue;
            glow(g, p, 0, 0, Theme.alpha(Kit.WHITE, Math.round(170 * flash[p] * flash[p])));
        }
    }

    private void glow(GuiGraphics g, int p, float ox, float oy, int c) {
        int[] r = s.runs(p);
        int ax = Math.round(bx + ox * z), ay = Math.round(by + oy * z);
        for (int i = 0; i < r.length; i += 3) {
            int x = ax + r[i], y = ay + r[i + 1], w = r[i + 2];
            if (k.small) {
                if (y < y0 || y >= y1) continue;
                int e = Math.min(x1, x + w);
                x = Math.max(x0, x);
                w = e - x;
                if (w <= 0) continue;
            }
            fill(g, x, y, w, 1, c);
        }
    }

    private void loose(GuiGraphics g) {
        int mine = hold < 0 ? -9 : b.group(hold);
        for (int pass = 0; pass < 2; pass++) for (int i = 0; i < b.n; i++) {
            int p = order[i], q = b.group(p);
            boolean fly = b.done(p) && !baked[p];
            if (!fly && (!b.loose(p) || q == mine)) continue;
            if (pass == 0) piece(g, p, dx[p] + 1 / z, dy[p] + 1.5F / z, 0x48000000, false);
            else piece(g, p, dx[p], dy[p], Kit.WHITE, false);
        }
        for (int p = 0; p < b.n; p++) if (flash[p] > 0 && b.loose(p) && b.group(p) != mine) glow(g, p, dx[p], dy[p], Theme.alpha(Kit.WHITE, Math.round(150 * flash[p] * flash[p])));
    }

    private void inHand(GuiGraphics g) {
        if (hold < 0) return;
        int q = b.group(hold);
        int[] m = b.members(q);
        if (b.near(q)) for (int p : m) glow(g, p, 0, 0, Theme.alpha(Theme.ACCENT, 90));
        for (int p : m) piece(g, p, dx[p] + 2 / z, dy[p] + 3 / z, 0x40000000, true);
        for (int p : m) piece(g, p, dx[p], dy[p], Kit.WHITE, true);
    }

    // ------------------------------------------------------------------ шапка и лоток
    private void head(GuiGraphics g) {
        rect(g, 0, 0, k.w, 26, winR, Theme.CARD, TL | TR);
        fill(g, 0, 26, k.w, 1, Theme.SEP);
        k.tool(g, 40, 6, 15, 14, Kit.BACK, false, Kit.tr("К картинкам", "Back"), () -> leave = true);
        int r = k.w - 8;
        boolean fin = b.finished();
        if (!fin) {
            k.tool(g, r - 22, 5, 22, 16, Kit.TIDY, false, Kit.tr("Убрать всё в лоток", "Tidy into the tray"), this::tidy);
            k.tool(g, r - 47, 5, 22, 16, Kit.EDGE, edges, Kit.tr("Только края", "Edges only"), () -> edges = !edges);
            k.tool(g, r - 72, 5, 22, 16, Kit.EYE, eye, Kit.tr("Бледная картинка", "Pale picture"), this::flipEye);
            r -= 76;
            if (!net && day < 0) {
                k.tool(g, r - 22, 5, 22, 16, Kit.FRIENDS, wait != null, Kit.tr("Собирать с друзьями", "Play with friends"), this::invite);
                r -= 26;
            }
        }
        if (!view) {
            String c = Kit.clock(ms);
            int cw = width(c, false);
            textRight(g, c, r - 2, 9, Theme.TEXT2, false, 60);
            Kit.draw(g, Kit.CLOCK, r - 12 - cw, 10, Theme.TEXT3);
            r -= 22 + cw;
        }
        String n = b.placed() + "/" + b.n;
        textRight(g, n, r, 9, Theme.TEXT2, false, 60);
        r -= width("150/150", false) + 5;
        int bar = Math.min(84, (r - 62) / 2);
        Kit.bar(g, r - bar, 11, bar, 4, b.placed() / (float) b.n, Theme.ACCENT, Theme.CONTROL);
        String q = day >= 0 ? Kit.tr("Пазл дня", "Puzzle of the Day") : title;
        k.label(g, q, 60, 9, r - bar - 66, Theme.TEXT);
    }

    private void flipEye() {
        eye = !eye;
        if (eye) hinted = true;
        JigSave.put("eye", eye ? 1 : 0);
    }

    private void tidy() {
        if (hold >= 0) return;
        for (int g = 0; g < b.n; g++) {
            if (b.group(g) != g || held(g) || b.members(g).length > 1) continue;      // соединённое не рассыпаем
            cx[g] = Float.NaN;
            if (net) JigNet.tray(++seq, g);
            b.toTray(g);
        }
        Snd.back();
        save();
    }

    private void trayCard(GuiGraphics g) {
        fillTray();
        boolean on = hold >= 0 && moved && in(tx, ty, tw, th, k.mx, k.my);
        rect(g, tx - 1, ty - 1, tw + 2, th + 2, 6, on ? Theme.ACCENT : Theme.SEP);
        rect(g, tx, ty, tw, th, 6, on ? Theme.mix(Theme.CARD, Theme.ACCENT, 0.06F) : Theme.CARD);
        int all = (list.length + cols - 1) / cols * cell;
        slideMax = Math.max(0, all - (th - 24));
        slideTo = Math.min(slideMax, slideTo);
        drawTray(g, ty + 17, ty + th - 3);
        text(g, edges ? Kit.tr("Края", "Edges") : Kit.tr("Кусочки", "Pieces"), tx + 9, ty + 6, Theme.TEXT, true, tw - 40);
        textRight(g, String.valueOf(list.length), tx + tw - 9, ty + 6, Theme.TEXT2, false, 30);
        if (slideMax > 0) {
            int area = th - 24, bh = Math.max(14, area * area / all);
            Kit.pill(g, tx + tw - 4, ty + 18 + Math.round((area - bh) * slide / slideMax), 2, bh, Theme.CONTROL2);
        }
        if (list.length == 0) Kit.paraC(g, b.inTray() > 0 ? Kit.tr("Края закончились", "No edges left") : Kit.tr("Все кусочки на столе", "All pieces are on the table"), tx + tw / 2, ty + th / 2 - 8, tw - 24, Theme.TEXT3);
    }

    /** Кусочки в клетках; что не влезло по высоте, срезается ровно по краю карточки. */
    private void drawTray(GuiGraphics g, int top, int end) {
        PieceSet q = tray != null ? tray : s;
        JigArt.Tex t = tray != null ? trayT : sT;
        float f = Math.min(1, k.dt * 14);
        int over = hold < 0 && !k.small && in(tx, ty, tw, th, k.mx, k.my) ? trayAt(k.mx, k.my) : -1;
        for (int i = 0; i < list.length; i++) {
            int p = list[i];
            int[] c = slot(i);
            float hx = c[0] + slide * (k.small ? 1 : 0), hy = c[1] + (k.small ? 0 : slide);
            if (Float.isNaN(cx[p])) {
                cx[p] = hx;
                cy[p] = hy;
            } else {
                cx[p] += (hx - cx[p]) * f;
                cy[p] += (hy - cy[p]) * f;
            }
            float ax = cx[p] - (k.small ? slide : 0), ay = cy[p] - (k.small ? 0 : slide);
            if (ax + cell < tx || ax > tx + tw || ay + cell < top || ay > end) continue;
            int w = q.pw[p], h = q.ph[p];
            float kk = Math.min(1, Math.min((cell - 1F) / w, (cell - 1F) / h));       // пока уменьшенный лист режется
            int dw = Math.round(w * kk), dh = Math.round(h * kk), x = Math.round(ax) + (cell - dw) / 2, y = Math.round(ay) + (cell - dh) / 2 - (p == over ? 1 : 0);
            cutIn(g, t, q, p, x + 1, y + (p == over ? 2 : 1), dw, dh, top, end, 0x40000000);
            cutIn(g, t, q, p, x, y, dw, dh, top, end, Kit.WHITE);
        }
    }

    private void cutIn(GuiGraphics g, JigArt.Tex t, PieceSet q, int p, int x, int y, int w, int h, int top, int end, int color) {
        int a = Math.max(0, top - y), e = Math.max(0, y + h - end), l = k.small ? Math.max(0, tx - x) : 0, r = k.small ? Math.max(0, x + w - tx - tw) : 0;
        int nh = h - a - e, nw = w - l - r;
        if (nh <= 0 || nw <= 0) return;
        if (w == q.pw[p]) stretch(g, t.at(q.u[p] + l, q.v[p] + a, nw, nh), x + l, y + a, nw, nh, color);
        else if (a + e + l + r == 0) stretch(g, t.at(q.u[p], q.v[p], q.pw[p], q.ph[p]), x, y, w, h, color);
    }

    private void pocketHead(GuiGraphics g) {
        Kit.draw(g, Kit.BACK, 6, 17, Theme.ACCENT);
        k.hit(0, 13, 16, 13, () -> leave = true);
        String n = b.placed() + "/" + b.n;
        int nw = width(n, false);
        if (b.finished()) {
            k.label(g, title, 14, 16, 104, Theme.TEXT);
            return;
        }
        boolean f = !net && day < 0;
        int r = f ? 106 : 120;
        if (f) {
            Kit.draw(g, Kit.FRIENDS, 111, 16, wait != null ? Theme.TEXT3 : Theme.ACCENT);
            k.hit(107, 13, 17, 13, this::invite);
        }
        textRight(g, n, r, 16, Theme.TEXT2, false, 44);
        Kit.bar(g, 14, 18, r - 19 - nw, 4, b.placed() / (float) b.n, Theme.ACCENT, Theme.CONTROL);
    }

    private void pocketTray(GuiGraphics g) {
        fillTray();
        boolean on = hold >= 0 && in(tx, ty, tw, th, k.mx, k.my);
        fill(g, 0, 107, 124, 53, Theme.BG);
        rect(g, tx, ty, tw, th, 4, on ? Theme.ACCENT_SOFT : Theme.BG2);
        slideMax = Math.max(0, (list.length + rows - 1) / rows * cell + 4 - tw);
        slideTo = Math.min(slideMax, slideTo);
        drawTray(g, ty, ty + th);
        if (list.length == 0) textCentered(g, b.inTray() > 0 ? Kit.tr("Края закончились", "No edges left") : Kit.tr("Все на столе", "All on the table"), 62, ty + 11, Theme.TEXT3, false, 112);
        String[][] m = {Kit.EYE, Kit.EDGE, Kit.TIDY, Kit.ZOOM};
        boolean[] lit = {eye, edges, false, zoom};
        Runnable[] run = {this::flipEye, () -> {
            edges = !edges;
            slideTo = 0;
        }, this::tidy, () -> zoom = !zoom};
        for (int i = 0; i < 4; i++) k.tool(g, 3 + i * 30, 141, 28, 13, m[i], lit[i], null, run[i]);
    }

    private void scores(GuiGraphics g) {
        List<JigRooms.Who> l = new ArrayList<>(who);
        l.sort((a, c) -> c.put() - a.put());
        int y = ty + th + 8, h = 7 + 12 * l.size();
        if (l.isEmpty()) return;
        rect(g, tx - 1, y - 1, tw + 2, h + 2, 6, Theme.SEP);
        rect(g, tx, y, tw, h, 6, Theme.CARD);
        for (int i = 0; i < l.size(); i++) {
            JigRooms.Who q = l.get(i);
            int yy = y + 5 + i * 12;
            disc(g, tx + 8, yy, 7, color(q.id()));
            text(g, q.id().equals(JigNet.me()) ? Kit.tr("Ты", "You") : q.name(), tx + 20, yy, Theme.TEXT, false, tw - 48);
            textRight(g, String.valueOf(q.put()), tx + tw - 9, yy, Theme.TEXT2, false, 30);
        }
    }

    private int color(UUID id) {
        if (id.equals(JigNet.me())) return Theme.ACCENT;
        int n = 1;
        for (JigRooms.Who q : who) {
            if (q.id().equals(id)) break;
            if (!q.id().equals(JigNet.me())) n++;
        }
        return COLORS[n % COLORS.length];
    }

    private static final String[] ARROW = {"#......", "##.....", "###....", "####...", "#####..", "######.", "####...", "#..##..", "...##.."};

    private void people(GuiGraphics g) {
        for (JigRooms.Who q : who) {
            float[] c = cursors.get(q.id());
            if (c == null || q.id().equals(JigNet.me())) continue;
            c[0] += (c[2] - c[0]) * Math.min(1, k.dt * 16);
            c[1] += (c[3] - c[1]) * Math.min(1, k.dt * 16);
            if (k.t - c[4] > 20) continue;                                  // давно не шевелится — не мешаем
            int x = Math.round(sx(c[0])), y = Math.round(sy(c[1])), col = color(q.id()), w = Math.min(70, width(q.name(), false) + 8);
            if (x < x0 || y < y0 || x > x1 - 8 || y > y1 - 10) continue;
            Kit.draw(g, ARROW, x + 1, y + 1, 0x60000000);
            Kit.draw(g, ARROW, x, y, col);
            int nx = Math.min(x + 9, k.w - w - 2), ny = Math.min(y + 6, k.small ? y1 - 11 : k.h - 13);
            Kit.pill(g, nx, ny, w, 11, col);
            text(g, q.name(), nx + 4, ny + 2, Kit.WHITE, false, w - 7);
        }
    }

    private void dots(GuiGraphics g, int x, int y) {
        for (int i = 0; i < 3; i++) disc(g, x - 14 + i * 11, y - 3 - Math.round(2 * Math.max(0, (float) Math.sin(k.t * 6 - i))), 6, Theme.CONTROL2);
    }

    private void lost(GuiGraphics g) {
        String s = net ? Kit.tr("Этот стол уже закрыт", "This table is closed") : Kit.tr("Картинка пропала", "The picture is gone");
        int x = k.small ? 62 : bx + W / 2, y = k.small ? 50 : by + 60;
        Kit.paraC(g, s, x, y, k.small ? 108 : 200, Theme.TEXT);
        k.button(g, x - 40, y + 26, 80, k.small ? 15 : 18, Kit.tr("Понятно", "OK"), Theme.ACCENT, true, () -> leave = true);
    }

    // ------------------------------------------------------------------ Мурр-воришка
    /** 0 — нет, 1 — выглянул с кусочком, 2 — нырнул, 3 — поймали, 4 — вернул сам. */
    private int murr;
    private float murrAt, murrNext;
    private int murrX, murrHits, murrPiece = -1;
    private String say = "";

    private void nextMurr() {
        murrNext = 55 + rnd.nextInt(60);
    }

    private int murrSize() {
        return k.small ? 2 : 1;
    }

    /** Насколько кот высунулся. */
    private int up() {
        return k.small ? 46 : 74;
    }

    private void murr(GuiGraphics g) {
        if (net) return;
        if (murr == 0) {
            if (hold >= 0 || idle > 20 || !JigSave.on("murr", true) || b.inTray() < 6) return;
            murrNext -= k.dt;
            if (murrNext > 0 || list.length < 4) return;
            steal();
        }
        float a = k.t - murrAt, out = up();
        float lift = murr == 2 ? 1 - Math.min(1, a / 0.16F) : murr >= 3 && a > 2.1F ? 1 - Math.min(1, (a - 2.1F) / 0.2F) : Anim.easeOutBack(Math.min(1, a / 0.3F));
        if (murr == 1 && a > (murrHits == 0 ? 7 : 3.4F)) {
            if (murrHits < 0) giveBack();
            else duck(false);
        }
        if (murr == 2 && a > 0.22F) {
            murrX = spot();
            murr = 1;
            murrAt = k.t;
        }
        if (murr >= 3 && a > 2.3F) {
            murr = 0;
            nextMurr();
            return;
        }
        EnglishArt.Fr[] f = EnglishArt.CATS[murrSize()][murr == 3 ? EnglishArt.YAY : murr == 4 ? EnglishArt.TALK : EnglishArt.WAVE];
        EnglishArt.Fr q = f[(int) (k.t * (murr == 3 ? 7 : 5)) % f.length];
        int base = k.h + q.s().h() - Math.round(out * lift);
        stretch(g, q.s(), murrX + q.dx(), base + q.dy() + (k.small ? 3 : 6), q.s().w(), q.s().h(), Kit.WHITE);
        if (murr <= 2 && murrPiece >= 0) {
            PieceSet e = tray != null ? tray : s;
            JigArt.Tex t = tray != null ? trayT : sT;
            int px = murrX + (k.small ? 20 : 32), py = k.h - Math.round(out * lift) + (k.small ? 8 : 14) + Math.round((float) Math.sin(k.t * 9) * 1.5F);
            stretch(g, t.at(e.u[murrPiece], e.v[murrPiece], e.pw[murrPiece], e.ph[murrPiece]), px, py, e.pw[murrPiece], e.ph[murrPiece], Kit.WHITE);
        }
        if (murr != 2 && a > 0.2F && (murr != 1 || a < 6.5F) && (murr < 3 || a < 2.1F)) bubble(g);
    }

    private void bubble(GuiGraphics g) {
        List<String> l = Kit.wrap(say, k.small ? 58 : 84);
        int bw = 0;
        for (String q : l) bw = Math.max(bw, width(q, false));
        bw += 10;
        int bh = 5 + l.size() * 10, x = murrX - (k.small ? 24 : 42) - bw, y = k.h - up() + (k.small ? 2 : 22);
        if (x < 2) x = Math.min(k.w - bw - 2, murrX + (k.small ? 40 : 76));
        rect(g, x - 1, y - 1, bw + 2, bh + 2, 5, Theme.SEP);
        rect(g, x, y, bw, bh, 5, Theme.CARD);
        for (int i = 0; i < l.size(); i++) text(g, l.get(i), x + 5, y + 4 + i * 10, Theme.TEXT, false, bw);
    }

    private int spot() {
        if (k.small) return 28 + rnd.nextInt(3) * 28;
        int n = Math.max(2, (k.w - 120) / 90), x;
        do x = 60 + rnd.nextInt(n + 1) * ((k.w - 120) / n);
        while (Math.abs(x - murrX) < 40);
        return x;
    }

    void steal() {
        int n = 0, p = -1;
        for (int q : list) if (b.tray(q) && rnd.nextInt(++n) == 0) p = q;
        if (p < 0) {
            nextMurr();
            return;
        }
        murrPiece = p;
        murr = 1;
        murrHits = 0;
        murrAt = k.t;
        murrX = k.small ? 84 : k.w - 74;
        say = Kit.tr("Мяу! Догони кусочек", "Meow! Catch the piece");
        Snd.meow();
    }

    private void duck(boolean hit) {
        murr = 2;
        murrAt = k.t;
        if (hit) murrHits++;
        else murrHits = -1;                                                  // не поймали: выглянет ещё раз и сам отдаст
        say = hit ? Kit.tr("А вот и нет!", "Not so fast!") : Kit.tr("Ну же, лови!", "Come on, catch!");
        Snd.tap();
    }

    private void giveBack() {
        cx[murrPiece] = Float.NaN;
        murrPiece = -1;
        murr = 4;
        murrAt = k.t;
        say = Kit.tr("Ладно, держи", "Fine, take it");
        Snd.meow();
    }

    private boolean murrTap(int x, int y) {
        if (murr == 0 || net) return false;
        int hw = k.small ? 26 : 44;
        if (!in(murrX - hw, k.h - up(), hw * 2 + (k.small ? 14 : 20), up(), x, y)) return false;
        if (murr != 1 || k.t - murrAt < 0.12F) return murr != 4;
        if (murrHits >= 0 && murrHits < 2) duck(true);
        else {
            int p = murrPiece;
            murrPiece = -1;
            murr = 3;
            murrAt = k.t;
            say = Kit.tr("Поймал! Ставлю на место", "Caught! I'll place it");
            if (b.tray(p)) {                                                 // подарок: кусочек сам летит куда надо
                dx[p] = (murrX - bx) / z - mid(p, true);
                dy[p] = (k.h - up() - by) / z - mid(p, false);
                cx[p] = Float.NaN;
                b.solve(p);
            }
            Snd.join(1);
            save();
            check();
        }
        return true;
    }

    // ------------------------------------------------------------------ собрано
    private void finish(GuiGraphics g) {
        for (int p = 0; p < b.n; p++) if (!baked[p]) piece(g, p, dx[p], dy[p], Kit.WHITE, false);
        float a = k.t - doneAt;
        shine(g, a - 0.35F);
        float in = Anim.easeOut(Math.max(0, Math.min(1, (a - 0.5F) / 0.35F)));
        String line = Kit.clock(ms) + (hinted || net ? "" : "  " + Kit.tr("без подсказок", "no hints"));
        boolean can = JigNet.canHang();
        if (k.small) {
            EnglishArt.Fr[] f = EnglishArt.CATS[2][a < 6 && !view ? EnglishArt.YAY : EnglishArt.IDLE];
            EnglishArt.Fr q = f[(int) (k.t * (a < 6 && !view ? 6 : 1.4F)) % f.length];
            int up = Math.round((1 - in) * 50);
            if (!view) {
                stretch(g, q.s(), 96 + q.dx(), 137 + q.dy() + up, q.s().w(), q.s().h(), Kit.WHITE);
                text(g, Kit.tr("Собрано!", "Done!"), 5, 111, Theme.TEXT, true, 62);
                text(g, Kit.clock(ms), 5, 122, record ? Theme.ACCENT : Theme.TEXT2, false, 60);
            } else {
                textCentered(g, Kit.pieces(b.n), 62, 111, Theme.TEXT2, false, 112);
                long best = JigSave.best(pic, size);
                if (best > 0) textCentered(g, Kit.tr("рекорд ", "best ") + Kit.clock(best), 62, 122, Theme.TEXT2, false, 112);
            }
            fill(g, 0, 137, 124, 23, Theme.BG);
            k.button(g, 3, 139, 66, 15, hangLabel(), Theme.ACCENT, can && hung == 0, this::hang);
            k.button(g, 72, 139, 49, 15, view ? Kit.tr("Ещё раз", "Again") : Kit.tr("Дальше", "Next"), Theme.CONTROL, true, () -> {
                leave = true;
                again = view;
            });
            confetti(g, a);
            return;
        }
        rect(g, tx - 1, ty - 1, tw + 2, k.h - ty - 11, 6, Theme.SEP);
        rect(g, tx, ty, tw, k.h - ty - 13, 6, Theme.CARD);
        int mx = tx + tw / 2, bot = k.h - 14;
        int y = bot - 46;
        k.button(g, tx + 10, y, tw - 20, 18, hangLabel(), Theme.ACCENT, can && hung == 0, this::hang);
        k.button(g, tx + 10, y + 22, tw - 20, 18, view ? Kit.tr("Собрать ещё раз", "Play again") : Kit.tr("К картинкам", "More pictures"), Theme.CONTROL, true, () -> {
            leave = true;
            again = view;
        });
        boolean yay = !view && a < 7;
        EnglishArt.Fr[] f = EnglishArt.CATS[1][yay ? EnglishArt.YAY : EnglishArt.IDLE];
        EnglishArt.Fr q = f[(int) (k.t * (yay ? 6 : 1.4F)) % f.length];
        int ly = net && who.size() > 1 ? 24 + 11 * Math.min(4, who.size()) : 0, fy = y - 36 - ly;
        float grow = Anim.easeOut(Math.max(0, Math.min(1, (a - 0.3F) / 0.3F)));
        if (fy - ty > 100) stretch(g, q.s(), mx + q.dx() * grow, fy + q.dy() * grow, q.s().w() * grow, q.s().h() * grow, Kit.WHITE);
        else {
            EnglishArt.Fr m = EnglishArt.CATS[2][yay ? EnglishArt.YAY : EnglishArt.IDLE][0];
            if (fy - ty > 66) stretch(g, m.s(), mx + m.dx(), fy + m.dy(), m.s().w(), m.s().h(), Kit.WHITE);
        }
        long best = JigSave.best(pic, size);
        textCentered(g, view ? Kit.pieces(b.n) : Kit.tr("Собрано!", "Done!"), mx, fy + 8, Theme.TEXT, true, tw - 12);
        textCentered(g, view ? best > 0 ? Kit.tr("рекорд ", "best ") + Kit.clock(best) : Kit.tr("в коллекции", "in your collection") : record && !net ? Kit.clock(ms) + "  " + Kit.tr("рекорд!", "best!") : line, mx, fy + 20, record ? Theme.ACCENT : Theme.TEXT2, false, tw - 10);
        if (ly > 0) {
            List<JigRooms.Who> l = new ArrayList<>(who);
            l.sort((c, d) -> d.put() - c.put());
            for (int i = 0; i < Math.min(4, l.size()); i++) {
                JigRooms.Who w = l.get(i);
                int yy = fy + 36 + i * 11;
                disc(g, tx + 14, yy, 7, color(w.id()));
                text(g, w.id().equals(JigNet.me()) ? Kit.tr("Ты", "You") : w.name(), tx + 26, yy, Theme.TEXT, false, tw - 60);
                textRight(g, String.valueOf(w.put()), tx + tw - 14, yy, Theme.TEXT2, false, 30);
            }
        }
        k.label(g, title, bx, by + H + 10, W - 4, Theme.TEXT);
        text(g, Kit.pieces(b.n), bx, by + H + 23, Theme.TEXT2, false, W);
        if (!can) text(g, Kit.tr("Картину можно повесить в мире с модом", "Hanging needs a world with the mod"), bx, by + H + 36, Theme.TEXT3, false, W);
        confetti(g, a);
    }

    private int hung;

    private String hangLabel() {
        return hung == 0 ? Kit.tr("На стену", "Hang it up") : hung == 1 ? Kit.tr("Печатаем…", "Printing…") : hung == 2 ? Kit.tr("В рюкзаке!", "Got it!") : Kit.tr("Не вышло", "Failed");
    }

    /** Напечатать картину: предмет окажется в рюкзаке. */
    void hang() {
        hung = 1;
        JigNet.hang(pic, title, size, b.seed, ok -> {
            hung = ok ? 2 : 3;
            if (ok) Snd.win();
        });
    }

    private void shine(GuiGraphics g, float a) {
        if (a < 0 || a > 0.8F || view) return;
        int w = k.small ? 118 : W, h = k.small ? 79 : H, ox = k.small ? x0 : bx, oy = k.small ? y0 : by;
        float at = -60 + a / 0.8F * (w + 120);
        for (int y = 0; y < h; y += 2) for (int j = 0; j < 2; j++) {
            int l = Math.round(at - y * 0.4F) + j * 26, e = l + (j == 0 ? 18 : 6);
            l = Math.max(0, l);
            e = Math.min(w, e);
            if (e > l) fill(g, ox + l, oy + y, e - l, Math.min(2, h - y), 0x70FFFFFF);
        }
    }

    private void confetti(GuiGraphics g, float a) {
        if (view || a > 6) return;
        for (float[] c : fx) {
            float y = c[1] + a * c[2] * 0.75F;
            if (y < 0 || y > 1) continue;
            int x = Math.round(c[0] * k.w + (float) Math.sin(a * 3 + c[3]) * 5), w = Math.abs(Math.sin(a * 5 + c[3])) > 0.5 ? 3 : 1;
            fill(g, x, Math.round(y * k.h), w, 3, COLORS[(int) c[4]]);
        }
    }

    // ------------------------------------------------------------------ для проверок
    int hands() {
        return seq;
    }

    boolean ready() {
        return s != null && (tray != null || trayCell == cell);
    }

    /** Взять кусочек и держать над картинкой. */
    void carryOne() {
        for (int p : shuffled()) if (b.tray(p) && !b.edge(p)) {
            take(p, bx + 90 + p * 7 % 90, by + 60 + p * 5 % 50, true);
            moved = true;
            return;
        }
    }

    /** Одним движением — следующий кусочек на место. */
    boolean step() {
        if (b.finished() || s == null) return false;
        letGo();
        for (int p : shuffled()) if (b.tray(p) || b.loose(p) && !held(b.group(p))) {
            take(p, Math.round(sx(mid(p, true))) + 2, Math.round(sy(mid(p, false))) + 2, true);
            put(false);
            return true;
        }
        return false;
    }

    /** Поставить n кусочков, ещё m разбросать под картинкой. */
    void demo(int n, int m, long seed) {
        Random r = new Random(seed);
        for (int p : shuffled()) {
            if (n-- > 0) b.solve(p);
            else if (m-- > 0) b.lift(p, 0, 0);
            else break;
            if (b.loose(p)) b.move(p, 12 + m * 44 % 250 - Math.round(mid(p, true)) + 10, H + 24 + r.nextInt(8) - Math.round(mid(p, false)));
        }
        settle();
        if (s != null) for (int p = 0; p < b.n; p++) bake(p, baked[p]);
        check();
    }
}
