package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.cars.CarLink;
import com.retrotech.client.cars.CarLink.Car;
import com.retrotech.client.cars.CarLink.Near;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Smooth;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.Wrap;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.money.Dollars;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** «Машины» в телефоне: тот же автосалон, что на компьютере. Список, потом страница машины — цвет, цена и кнопка. */
final class PhoneCars implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13, LIST = 45, ROW = 27, SW = 13, STAGE_Y = 26, STAGE_H = 58;

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private final Smooth slide = new Smooth();
    private int tab, color = -1, pressX, pressY, lastX;
    /** Открытая страница: машина из салона или та, что стоит рядом. */
    private Car car;
    private Near mine;
    private float yaw = 215, spin;
    private boolean pressed, moved, turning, sent;
    private long frameAt, pageAt, sentAt, toastAt;
    private String toast = "";

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    private void go(Runnable r) {
        r.run();
        color = -1;
        pageAt = System.nanoTime();
        PhoneOs.click(1.3F);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - frameAt) / 1e9F);
        frameAt = now;
        spin = turning ? 0 : Math.min(1, spin + dt * 0.7F);
        yaw = (yaw + dt * 16 * spin) % 360;
        String s = CarLink.news();
        if (s != null) {
            sent = false;
            toast = s;
            toastAt = now;
        }
        fill(g, 0, 0, W, H, Theme.BG2);
        if (mine != null) {
            Near m = null;
            for (Near n : CarLink.near()) if (n.uuid().equals(mine.uuid())) m = n;
            if (m == null) car = null;                                       // уехала или сломали
            mine = m;
        }
        float in = Anim.easeOut(Math.min(1, (now - pageAt) / 2.2e8F));
        g.pose().pushPose();
        g.pose().translate(Math.round(14 * (1 - in)) * (car == null ? -1 : 1), 0, 0);
        if (car == null) list(g, mx, my);
        else page(g, mx, my);
        g.pose().popPose();
        float age = (now - toastAt) / 1e9F, live = 3;
        if (toast.isEmpty() || age > live) return;
        List<String> l = Wrap.clamp(toast, W - 24, false, 3);
        int h = l.size() * 10 + 8, y = Math.round(TOP + 2 - (1 - Math.min(1, Math.min(age / 0.2F, (live - age) / 0.25F))) * (h + 18));
        rect(g, 6, y, W - 12, h, 3, 0xF0222329);
        for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), W / 2, y + 5 + i * 10, Theme.WHITE, false, W - 20);
    }

    // ------------------------------------------------------------------ список
    private void list(GuiGraphics g, int mx, int my) {
        text(g, tr("os.retrotech.cars.title"), 8, TOP + 3, Theme.TEXT, true, W - 16);
        Ui.segmented(g, 6, TOP + 15, W - 12, 13, new String[] {tr("os.retrotech.cars.buy"), tr("os.retrotech.cars.paint")}, tab, mx, my);
        for (int i = 0; i < 2; i++) {
            int t = i;
            hits.add(new Hit(6 + i * (W - 12) / 2, TOP + 14, (W - 12) / 2, 15, () -> {
                if (tab != t) go(() -> {
                    tab = t;
                    slide.reset();
                });
            }));
        }
        List<Near> near = tab == 1 ? CarLink.near() : List.of();
        int n = tab == 0 ? CarLink.cars().size() : near.size();
        if (n == 0) {
            glyph(g, OsAtlas.G_PIN, W / 2 - 8, 70, Theme.TEXT3, 2);
            List<String> l = Wrap.clamp(tr("os.retrotech.cars.none"), W - 20, true, 2), k = Wrap.clamp(tr("os.retrotech.cars.none2"), W - 20, false, 3);
            for (int i = 0; i < l.size(); i++) textCentered(g, l.get(i), W / 2, 95 + i * 10, Theme.TEXT, true, W - 12);
            for (int i = 0; i < k.size(); i++) textCentered(g, k.get(i), W / 2, 97 + (l.size() + i) * 10, Theme.TEXT2, false, W - 12);
            return;
        }
        int y0 = LIST - slide.step(Math.max(0, n * ROW + 3 - (H - LIST))), hy = my >= LIST ? my : -999;
        clip(g, 0, LIST, W, H - LIST);
        for (int i = 0; i < n; i++) {
            int y = y0 + i * ROW;
            if (y + ROW <= LIST || y >= H) continue;
            Near m = tab == 1 ? near.get(i) : null;
            Car c = m == null ? CarLink.cars().get(i) : CarLink.car(m.id());
            boolean over = in(6, y, W - 12, ROW - 3, mx, hy);
            rect(g, 6, y, W - 12, ROW - 3, 3, over ? Theme.mix(Theme.CARD, CarLink.COLOR, 0.12F) : Theme.CARD);
            rect(g, 9, y + 3, 18, 18, 2, Theme.mix(c.bodies()[c.index(m == null ? c.paint() : m.paint())], Theme.CARD, 0.65F));
            item(g, CarLink.icon(c.id(), m == null ? c.paint() : m.paint()), 10, y + 4, 16);
            text(g, c.name(), 31, y + 3, Theme.TEXT, true, W - 50);
            if (m == null) Ui.price(g, c.price(), CarLink.currency(), 31, y + 13, Theme.TEXT2, false);
            else text(g, tr("os.retrotech.cars.away", m.far()), 31, y + 13, Theme.TEXT2, false, W - 50);
            glyph(g, OsAtlas.G_CHEV_R, W - 15, y + 8, Theme.TEXT3);
            if (y + 3 >= LIST) hits.add(new Hit(6, y, W - 12, ROW - 3, () -> go(() -> {
                car = c;
                mine = m;
            })));
        }
        unclip(g);
    }

    // ------------------------------------------------------------------ страница машины
    private void page(GuiGraphics g, int mx, int my) {
        boolean ob = in(0, TOP, 70, 12, mx, my);
        glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 2, ob ? CarLink.COLOR : Theme.TEXT);
        text(g, tr("os.retrotech.cars.back"), 12, TOP + 2, ob ? CarLink.COLOR : Theme.TEXT, true, 80);
        hits.add(new Hit(0, TOP, 90, 13, this::close));
        if (color < 0) color = car.index(mine == null ? car.paint() : mine.paint());
        int paint = car.paints()[Math.min(color, car.paints().length - 1)], body = car.bodies()[car.index(paint)];
        // подставка
        int wall = Theme.mix(body, Theme.dark ? 0xFF2A2B30 : 0xFFF7F4EE, Theme.dark ? 0.78F : 0.72F), sw = W - 12, floor = STAGE_Y + 38;
        rect(g, 6, STAGE_Y, sw, STAGE_H, 3, wall);
        rect(g, 6, floor, sw, STAGE_Y + STAGE_H - floor, 3, Theme.mix(wall, 0xFF000000, 0.10F), BL | BR);
        for (int k = 0; k < 2; k++) for (int i = 0; i < 14; i++) {
            double t = (i + 0.5) / 14 * 2 - 1;
            int half = (int) Math.round((50 - k * 3) * Math.sqrt(1 - t * t));
            fill(g, W / 2 - half, floor + 1 + i - k * 2, half * 2, 1, k == 0 ? Theme.mix(wall, 0xFF000000, 0.28F) : Theme.mix(wall, 0xFFFFFFFF, 0.45F));
        }
        CarLink.draw(g, car.id(), paint, W / 2F, STAGE_Y + STAGE_H * 0.53F, sw * 0.92F, STAGE_H * 1.2F, yaw, 14);
        // имя и цвета
        int y = STAGE_Y + STAGE_H + 5, nw = text(g, car.name(), 7, y, Theme.TEXT, true, 70);
        String fast = tr("os.retrotech.cars.kmh2", car.kmh());
        int fw = com.retrotech.client.os.OsDraw.width(fast, false);
        if (nw + fw + 18 <= W) text(g, fast, W - 7 - fw, y, Theme.TEXT2, false, fw + 2);
        text(g, car.about(), 7, y + 10, Theme.TEXT2, false, W - 14);
        y += 23;
        int n = car.paints().length, step = Math.min(SW + 4, (W - 14) / n), sq = Math.min(SW, step - 2);
        for (int i = 0; i < n; i++) {
            int x = 8 + i * step, k = i;
            if (i == color) outline(g, x - 2, y - 2, sq + 4, sq + 4, 3, CarLink.COLOR);
            rect(g, x, y, sq, sq, 2, Theme.mix(car.bodies()[i], 0xFF000000, 0.22F));
            rect(g, x + 1, y + 1, sq - 2, sq - 2, 1, car.bodies()[i]);
            hits.add(new Hit(x - 1, y - 2, step, sq + 4, () -> {
                color = k;
                PhoneOs.click(1.5F);
            }));
        }
        // цена и кнопка
        int price = mine == null ? car.price() : CarLink.paintPrice();
        boolean enough = CarLink.enough(price), same = mine != null && mine.paint() == paint, wait = sent && System.nanoTime() - sentAt < 3e9, live = enough && !same && !wait;
        y += sq + 5;
        Ui.price(g, price, CarLink.currency(), 8, y, Theme.TEXT, true);
        String have = CarLink.free() ? tr("os.retrotech.shop.free") : Dollars.on() ? tr("os.retrotech.cars.card2", Dollars.tight(CarLink.have())) : tr("os.retrotech.shop.have", CarLink.have());
        textRight(g, have, W - 8, y + 1, enough ? Theme.TEXT2 : Theme.BAD, false, 70);
        int by = H - 20;
        rect(g, 6, by, sw, 16, 3, !live ? Theme.CONTROL : in(6, by, sw, 16, mx, my) ? Theme.mix(CarLink.COLOR, 0xFF000000, 0.12F) : CarLink.COLOR);
        textCentered(g, !enough ? tr("os.retrotech.shop.poor") : same ? tr("os.retrotech.cars.other2") : tr(mine == null ? "os.retrotech.cars.order" : "os.retrotech.cars.repaint"), W / 2, by + 4, live ? Theme.WHITE : Theme.TEXT3, true, sw - 6);
        if (live) hits.add(new Hit(6, by, sw, 16, () -> {
            PhoneOs.click(1.7F);
            if (mine == null) {
                CarLink.order(car, paint);
                return;
            }
            sent = true;
            sentAt = System.nanoTime();
            CarLink.repaint(mine.uuid(), paint);
        }));
    }

    private void close() {
        go(() -> {
            car = null;
            mine = null;
        });
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public boolean back() {
        if (car == null) return false;
        close();
        return true;
    }

    @Override
    public void press(int x, int y) {
        pressX = lastX = x;
        pressY = y;
        pressed = true;
        moved = false;
        turning = car != null && in(6, STAGE_Y, W - 12, STAGE_H, x, y);
    }

    private int listY;

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (turning) {
            yaw += (x - lastX) * 2.2F;
            lastX = x;
            return;
        }
        if (!moved) {
            if (Math.abs(y - pressY) <= 3) return;
            moved = true;
            listY = Math.round(slide.target()) + pressY;
        }
        if (car == null) slide.to(listY - y);
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved && !turning) for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (!in(h.x, h.y, h.w, h.h, x, y)) continue;
            h.run.run();
            break;
        }
        pressed = turning = false;
    }

    @Override
    public void scroll(double delta) {
        if (car == null) slide.by((float) (-delta * 16));
    }
}
