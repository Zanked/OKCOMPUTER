package com.retrotech.client.cars;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.cars.CarLink.Car;
import com.retrotech.client.cars.CarLink.Near;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Smooth;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.money.Dollars;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** «Автосалон» на компьютере: слева список, справа машина на подставке — её можно крутить, — цвета, цена и кнопка. */
public final class CarsApp implements OsApp {
    private static final int SIDE = 116, ROW = 30, TOP = 44, SW = 15, GAP = 5;
    private final OsScreen os;
    private int w = 420, h = 262, tab, pick, color = -1;
    private Near mine;
    private final Smooth slide = new Smooth();
    private float yaw = 215, spin, dragX;
    private boolean turning, sent;
    private long frameAt, viewAt, sentAt;
    /** Машина, которая уезжает с подставки, пока въезжает новая; way — в какую сторону. */
    private Car gone;
    private int gonePaint, way = 1;
    private float wallR = -1, wallG, wallB;

    public CarsApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.cars.title"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public int defaultWidth() { return 420; }
    @Override public int defaultHeight() { return 262; }
    @Override public int minWidth() { return 366; }
    @Override public int minHeight() { return 232; }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    private int cx() { return SIDE + 10; }
    private int cw() { return w - SIDE - 20; }
    private int stageH() { return h - 36 - 81; }
    private int swY() { return 36 + stageH() + 25; }
    private int[] button() { return new int[] {w - 10 - 118, h - 27, 118, 17}; }

    /** Что на подставке; null — нечего показать (рядом нет машин). */
    private Car car() {
        List<Car> l = CarLink.cars();
        if (tab == 1) return mine == null ? null : CarLink.car(mine.id());
        return l.isEmpty() ? null : l.get(Math.min(pick, l.size() - 1));
    }

    private int paint(Car c) {
        if (color < 0) color = c.index(tab == 1 ? mine.paint() : c.paint());
        return c.paints()[Math.min(color, c.paints().length - 1)];
    }

    /** Список машин рядом меняется сам: выбранная уехала — берём ближайшую. */
    private void refresh() {
        List<Near> l = CarLink.near();
        Near now = null;
        for (Near n : l) if (mine != null && n.uuid().equals(mine.uuid())) now = n;
        if (now == null) {
            now = l.isEmpty() ? null : l.get(0);
            color = -1;
        }
        mine = now;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - frameAt) / 1e9F);
        frameAt = now;
        spin = turning ? 0 : Math.min(1, spin + dt * 0.7F);
        yaw = (yaw + dt * 16 * spin) % 360;
        if (tab == 1) refresh();
        String s = CarLink.news();
        if (s != null) {
            sent = false;
            os.notify(this, title(), s);
        }
        side(g, mx, my);
        Car c = car();
        if (c == null) {
            glyph(g, OsAtlas.G_PIN, cx() + cw() / 2 - 9, h / 2 - 34, Theme.TEXT3, 2);
            textCentered(g, tr("os.retrotech.cars.none"), cx() + cw() / 2, h / 2 - 4, Theme.TEXT, true, cw() - 10);
            textCentered(g, tr("os.retrotech.cars.none2"), cx() + cw() / 2, h / 2 + 8, Theme.TEXT2, false, cw() - 10);
            return;
        }
        int paint = paint(c), body = c.bodies()[c.index(paint)];
        int nw = textBig(g, c.name(), cx(), 9, Theme.TEXT, 2, true, cw() - 20);
        text(g, c.about(), cx() + nw + 8, 16, Theme.TEXT2, false, cw() - nw - 10);
        stage(g, c, paint, body, dt);
        chips(g, c);
        swatches(g, c, mx, my);
        bottom(g, c, paint, mx, my);
    }

    // ------------------------------------------------------------------ список
    private void side(GuiGraphics g, int mx, int my) {
        rect(g, 0, 0, SIDE, h, OsDraw.winR, Theme.BG2, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.SEP);
        Ui.segmented(g, 8, 24, SIDE - 17, 14, new String[] {tr("os.retrotech.cars.buy"), tr("os.retrotech.cars.paint")}, tab, mx, my);
        int n = tab == 0 ? CarLink.cars().size() : CarLink.near().size(), y0 = TOP - slide.step(Math.max(0, n * ROW - (h - TOP - 4)));
        int hy = my >= TOP ? my : -999;
        clip(g, 0, TOP, SIDE - 1, h - TOP - 1);
        for (int i = 0; i < n; i++) {
            int y = y0 + i * ROW;
            if (y + ROW <= TOP || y >= h) continue;
            Near m = tab == 1 ? CarLink.near().get(i) : null;
            Car c = m == null ? CarLink.cars().get(i) : CarLink.car(m.id());
            boolean sel = m == null ? i == pick : mine != null && m.uuid().equals(mine.uuid()), over = in(5, y, SIDE - 11, ROW - 2, mx, hy);
            float hv = Anim.hover(5, i, 22 + tab, over);
            rect(g, 5, y, SIDE - 11, ROW - 2, 3, sel ? CarLink.COLOR : Theme.mix(Theme.BG2, Theme.CONTROL, hv * 0.7F));
            item(g, CarLink.icon(c.id(), m == null ? c.paint() : m.paint()), 9, y + 6, 16);
            text(g, c.name(), 31, y + 5, sel ? Theme.WHITE : Theme.TEXT, true, SIDE - 40);
            if (m == null) Ui.price(g, c.price(), CarLink.currency(), 31, y + 15, sel ? 0xE6FFFFFF : Theme.TEXT2, false);
            else text(g, tr("os.retrotech.cars.away", m.far()), 31, y + 15, sel ? 0xE6FFFFFF : Theme.TEXT2, false, SIDE - 40);
        }
        unclip(g);
    }

    // ------------------------------------------------------------------ машина
    /** Стена перекрашивается плавно, без вспышки. */
    private int wall(int to, float dt) {
        float k = wallR < 0 ? 1 : 1 - (float) Math.exp(-dt * 9);
        wallR += ((to >> 16 & 255) - wallR) * k;
        wallG += ((to >> 8 & 255) - wallG) * k;
        wallB += ((to & 255) - wallB) * k;
        return 0xFF000000 | Math.round(wallR) << 16 | Math.round(wallG) << 8 | Math.round(wallB);
    }

    private void stage(GuiGraphics g, Car c, int paint, int body, float dt) {
        int x = cx(), y = 36, sw = cw(), sh = stageH(), wall = wall(Theme.mix(body, Theme.dark ? 0xFF2A2B30 : 0xFFF7F4EE, Theme.dark ? 0.78F : 0.72F), dt);
        rect(g, x, y, sw, sh, 3, wall);
        tile(g, OsAtlas.PATTERN, x, y, sw, sh, Theme.dark ? 0x10FFFFFF : 0x40FFFFFF);
        int floor = y + sh * 66 / 100;
        rect(g, x, floor, sw, y + sh - floor, 3, Theme.mix(wall, 0xFF000000, 0.10F), BL | BR);
        fill(g, x, floor, sw, 1, Theme.mix(wall, 0xFFFFFFFF, 0.25F));
        int rw = Math.min(sw - 16, sh * 2), rx = x + (sw - rw) / 2, ry = y + sh * 74 / 100;       // круглая подставка
        for (int k = 0; k < 3; k++) {
            int in = k * 5, hh = rw / 7 - k * 2;
            for (int i = 0; i < hh; i++) {
                double t = (i + 0.5) / hh * 2 - 1;
                int half = (int) Math.round((rw / 2.0 - in) * Math.sqrt(1 - t * t));
                fill(g, rx + rw / 2 - half, ry - hh / 2 + i + (k == 0 ? 3 : 0), half * 2, 1, k == 0 ? Theme.mix(wall, 0xFF000000, 0.28F) : k == 1 ? Theme.mix(wall, 0xFFFFFFFF, 0.5F) : Theme.mix(wall, 0xFFFFFFFF, 0.3F));
            }
        }
        float t = gone == null ? 1 : Math.min(1, (System.nanoTime() - viewAt) / 3.6e8F);
        if (t >= 1) {
            gone = null;
            CarLink.draw(g, c.id(), paint, x + sw / 2F, y + sh * 0.52F, sw * 0.9F, sh * 1.12F, yaw, 14);
        } else {                                                             // старая уезжает, новая сразу едет следом: пустой подставки нет
            float k = t * t * (3 - 2 * t) * sw;
            clip(g, x, y, sw, sh);
            CarLink.draw(g, gone.id(), gonePaint, x + sw / 2F - way * k, y + sh * 0.52F, sw * 0.9F, sh * 1.12F, yaw, 14);
            CarLink.draw(g, c.id(), paint, x + sw / 2F + way * (sw - k), y + sh * 0.52F, sw * 0.9F, sh * 1.12F, yaw, 14);
            unclip(g);
        }
        roundCorners(g, x, y, sw, sh, Theme.BG);
    }

    private void chips(GuiGraphics g, Car c) {
        int x = cx(), y = 36 + stageH() + 6;
        String[] s = {tr(c.seats() == 1 ? "os.retrotech.cars.seat1" : c.seats() == 2 ? "os.retrotech.cars.seat2" : "os.retrotech.cars.seat4"), tr("os.retrotech.cars.kmh", c.kmh()),
                c.trunk() == 0 ? "" : tr(c.bike() ? "os.retrotech.cars.basket" : "os.retrotech.cars.trunk"), c.rough() ? tr("os.retrotech.cars.rough") : ""};
        for (String t : s) {
            if (t.isEmpty()) continue;
            int tw = OsDraw.width(t, false) + 10;
            if (x + tw > w - 10) break;
            rect(g, x, y, tw, 13, 2, Theme.CONTROL);
            text(g, t, x + 5, y + 3, Theme.TEXT2, false, tw);
            x += tw + 4;
        }
    }

    private void swatches(GuiGraphics g, Car c, int mx, int my) {
        int y = swY(), sel = c.index(paint(c)), x = cx();
        for (int i = 0; i < c.paints().length; i++, x += SW + GAP) {
            if (i == sel) outline(g, x - 2, y - 2, SW + 4, SW + 4, 3, CarLink.COLOR);
            rect(g, x, y, SW, SW, 2, Theme.mix(c.bodies()[i], 0xFF000000, 0.22F));
            rect(g, x + 1, y + 1, SW - 2, SW - 2, 1, in(x, y, SW, SW, mx, my) ? Theme.mix(c.bodies()[i], 0xFFFFFFFF, 0.25F) : c.bodies()[i]);
        }
        text(g, CarLink.colorName(c.id(), paint(c)), x + 4, y + 4, Theme.TEXT2, false, w - 14 - x);
    }

    private void bottom(GuiGraphics g, Car c, int paint, int mx, int my) {
        int price = tab == 1 ? CarLink.paintPrice() : c.price(), y = h - 32;
        boolean enough = CarLink.enough(price), same = tab == 1 && mine.paint() == paint, wait = sent && System.nanoTime() - sentAt < 3e9;
        if (Dollars.on()) Ui.sum(g, Dollars.text(price), cx(), y, Theme.TEXT, 2, true, cw() - 126);
        else Ui.price(g, price, CarLink.currency(), cx(), y, Theme.TEXT, true);
        String have = CarLink.free() ? tr("os.retrotech.shop.free") : Dollars.on() ? tr("os.retrotech.cars.card", Dollars.tight(CarLink.have())) : tr("os.retrotech.shop.have", CarLink.have());
        text(g, have, cx(), y + (Dollars.on() ? 17 : 13), enough ? Theme.TEXT2 : Theme.BAD, false, cw() - 126);
        int[] b = button();
        boolean live = enough && !same && !wait;
        int bg = live ? CarLink.COLOR : Theme.CONTROL;
        if (live && in(b[0], b[1], b[2], b[3], mx, my)) bg = Theme.mix(bg, 0xFF000000, 0.12F);
        rect(g, b[0], b[1], b[2], b[3], 3, bg);
        String s = !enough ? tr("os.retrotech.shop.poor") : same ? tr("os.retrotech.cars.other") : tr(tab == 1 ? "os.retrotech.cars.repaint" : "os.retrotech.cars.order");
        textCentered(g, s, b[0] + b[2] / 2, b[1] + 5, live ? Theme.WHITE : Theme.TEXT3, true, b[2] - 8);
    }

    // ------------------------------------------------------------------ ввод
    private void choose(int t, int i) {
        os.click();
        Car was = car();
        int wasPaint = was == null ? 0 : paint(was), from = tab == t && t == 0 ? pick : i - 1;
        if (tab != t) slide.reset();
        tab = t;
        color = -1;
        if (t == 0) pick = i;
        else mine = CarLink.near().isEmpty() ? null : CarLink.near().get(Math.min(i, CarLink.near().size() - 1));
        Car now = car();
        if (was == null || now == null || was.id().equals(now.id())) return;
        gone = was;
        gonePaint = wasPaint;
        way = i < from ? -1 : 1;
        viewAt = System.nanoTime();
    }

    @Override
    public boolean click(int mx, int my) {
        int seg = Ui.segmentAt(8, 24, SIDE - 17, 14, 2, mx, my);
        if (seg >= 0) {
            if (seg != tab) choose(seg, seg == 0 ? pick : 0);
            return true;
        }
        if (mx < SIDE && my >= TOP) {
            int n = tab == 0 ? CarLink.cars().size() : CarLink.near().size(), i = Math.floorDiv(my - TOP + slide.now(), ROW);
            if (i >= 0 && i < n) choose(tab, i);
            return true;
        }
        Car c = car();
        if (c == null) return false;
        for (int i = 0; i < c.paints().length; i++) if (in(cx() + i * (SW + GAP) - 2, swY() - 2, SW + GAP, SW + 4, mx, my)) {
            os.click();
            color = i;
            return true;
        }
        int[] b = button();
        if (in(b[0], b[1], b[2], b[3], mx, my)) {
            int paint = paint(c), price = tab == 1 ? CarLink.paintPrice() : c.price();
            if (!CarLink.enough(price) || tab == 1 && mine.paint() == paint || sent && System.nanoTime() - sentAt < 3e9) return true;
            os.click();
            if (tab == 1) {
                sent = true;
                sentAt = System.nanoTime();
                CarLink.repaint(mine.uuid(), paint);
            } else CarLink.order(c, paint);
            return true;
        }
        if (in(cx(), 36, cw(), stageH(), mx, my)) {
            turning = true;
            dragX = mx;
            return true;
        }
        return false;
    }

    @Override
    public void drag(int mx, int my) {
        if (!turning) return;
        yaw += (mx - dragX) * 1.1F;
        dragX = mx;
    }

    @Override
    public void release() {
        turning = false;
    }

    @Override
    public boolean grabbing() {
        return turning;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (mx >= SIDE) return false;
        slide.by((float) (-delta * ROW));
        return true;
    }
}
