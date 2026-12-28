package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.ClientOrders;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.delivery.Order;
import com.retrotech.net.ModNetwork;
import com.retrotech.net.ModNetwork.OrderView;
import com.retrotech.shop.Catalog;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * «Заказы»: отслеживание доставки. Сверху — статус и дорога, по которой едет котик (от магазина к домику), ниже —
 * курьер (чаевые, оценка, отмена) и что лежит в посылке. Всё обновляется пакетами сервера, отсчёт идёт локально.
 */
final class OrdersView {
    private static final int CX = ShopApp.CX;
    /** Ширина содержимого текущего окна (задаётся перед отрисовкой и кликом). */
    private static int CW = 312, HALF = 152;
    private static final int TRACK_Y = 42, TRACK_H = 104, LOW_Y = 152, LOW_H = 96;

    private static void layout(ShopApp app) {
        CW = app.cw();
        HALF = (CW - 8) / 2;
    }
    private static final Sprite[] FACES = {OsAtlas.CAT_FACE_GINGER, OsAtlas.CAT_FACE_GREY, OsAtlas.CAT_FACE_CREAM, OsAtlas.CAT_FACE_TUXEDO};
    private static final Sprite[][] RIDE = {{OsAtlas.CAT_RIDE_GINGER_0, OsAtlas.CAT_RIDE_GINGER_1}, {OsAtlas.CAT_RIDE_GREY_0, OsAtlas.CAT_RIDE_GREY_1},
            {OsAtlas.CAT_RIDE_CREAM_0, OsAtlas.CAT_RIDE_CREAM_1}, {OsAtlas.CAT_RIDE_TUXEDO_0, OsAtlas.CAT_RIDE_TUXEDO_1}};

    /** Пожелание после доставки — по магазину. */
    private static final String[] WISH = {"os.retrotech.order.meal", "os.retrotech.order.work", "os.retrotech.order.play"};

    private static OrderView selected(ShopApp app, List<OrderView> list) {
        for (OrderView v : list) if (v.id() == app.selectedOrder()) return v;
        for (OrderView v : list) if (v.status() < Order.DELIVERED) return v;   // по умолчанию — активный
        return list.isEmpty() ? null : list.get(0);
    }

    private static String cat(OrderView v) {
        return tr("courier.retrotech.name." + v.name());
    }

    private static boolean cancellable(OrderView v) {
        return v.status() <= Order.WAITING;
    }

    // ------------------------------------------------------------------ render
    static void render(ShopApp app, GuiGraphics g, int mx, int my) {
        layout(app);
        List<OrderView> list = ClientOrders.forShop(app.shopIndex());
        OrderView v = selected(app, list);
        if (v == null) {
            empty(app, g, mx, my);
            return;
        }
        chips(app, g, list, v, mx, my);
        track(app, g, v);
        courier(app, g, v, mx, my);
        contents(app, g, v);
    }

    private static void empty(ShopApp app, GuiGraphics g, int mx, int my) {
        int cx = CX + CW / 2;
        sprite(g, OsAtlas.CAT_FACE_GINGER, cx - 16, 66, 2);
        textCentered(g, tr("os.retrotech.order.none"), cx, 104, Theme.TEXT, true, CW);
        textCentered(g, tr("os.retrotech.order.none2"), cx, 115, Theme.TEXT2, false, CW);
        int[] b = emptyButton();
        Ui.button(g, b[0], b[1], tr("os.retrotech.shop.nav.catalog"), OsAtlas.G_GRID, true, app.brand().color(), in(b[0], b[1], b[2], b[3], mx, my));
    }

    private static int[] emptyButton() {
        int w = Ui.buttonWidth(tr("os.retrotech.shop.nav.catalog"), OsAtlas.G_GRID);
        return new int[] {CX + CW / 2 - w / 2, 132, w, Ui.BTN_H};
    }

    /** Переключатель заказов: «№12», «№13»… Точка слева — цвет статуса. */
    private static void chips(ShopApp app, GuiGraphics g, List<OrderView> list, OrderView sel, int mx, int my) {
        int x = CX;
        for (int i = 0; i < list.size() && i < 5; i++) {
            OrderView v = list.get(i);
            String label = tr("os.retrotech.order.num", v.id());
            int w = OsDraw.width(label, v == sel) + 18;
            boolean on = v == sel, over = in(x, 24, w, 13, mx, my);
            pill(g, x, 24, w, 13, on ? app.brand().color() : over ? Theme.CONTROL2 : Theme.CONTROL);
            disc(g, x + 5, 28, 5, on ? Theme.WHITE : statusColor(app, v));
            text(g, label, x + 13, 27, on ? Theme.WHITE : Theme.TEXT, on, 60);
            x += w + 5;
        }
    }

    private static int statusColor(ShopApp app, OrderView v) {
        return switch (v.status()) {
            case Order.DELIVERED -> Theme.OK;
            case Order.LEFT -> 0xFFF5A623;
            default -> app.brand().color();
        };
    }

    private static float roadProgress(OrderView v) {
        return switch (v.status()) {
            case Order.PREPARING, Order.WAITING -> 0;
            case Order.EN_ROUTE -> 0.08F + 0.82F * Math.max(0, Math.min(1, v.progress()));
            case Order.ARRIVED -> 0.92F;
            default -> 1;
        };
    }

    private static void track(ShopApp app, GuiGraphics g, OrderView v) {
        Ui.group(g, CX, TRACK_Y, CW, TRACK_H);
        int st = v.status();
        textBig(g, tr("os.retrotech.order.s" + st, cat(v)), CX + 12, TRACK_Y + 9, Theme.TEXT, 2, true, CW - 90);
        String sub;
        if (st == Order.PREPARING) {
            int left = (int) Math.ceil(ClientOrders.secondsLeft(v));
            sub = tr("os.retrotech.order.d0", String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60));
            String big = String.format(Locale.ROOT, "%d:%02d", left / 60, left % 60);
            int bw = OsDraw.width(big, true) * 2;
            textBig(g, big, CX + CW - 12 - bw, TRACK_Y + 9, app.brand().color(), 2, true, 80);
        } else sub = tr("os.retrotech.order.d" + st, cat(v), tr(WISH[Math.max(0, Math.min(2, app.shopIndex()))]));
        text(g, sub, CX + 12, TRACK_Y + 27, Theme.TEXT2, false, CW - 24);

        // дорога: магазин → домик, котик едет по прогрессу
        int rx = CX + 14, rw = CW - 28, ry = TRACK_Y + 66;
        float p = roadProgress(v);
        if (st == Order.PREPARING) {   // во время сборки «полоса» заполняется временем
            float total = Math.max(1, v.totalSeconds());
            p = 0.08F * (1 - ClientOrders.secondsLeft(v) / total);
        }
        rect(g, rx, ry, rw, 5, 2, Theme.dark ? 0xFF4A4A50 : 0xFFD9DCE3);
        for (int x = rx + 6; x < rx + rw - 6; x += 9) fill(g, x, ry + 2, 4, 1, Theme.dark ? 0x66FFFFFF : 0xCCFFFFFF);
        int fx = rx + Math.round((rw - 4) * p);
        if (fx > rx + 2) rect(g, rx, ry, fx - rx + 2, 5, 2, Theme.alpha(app.brand().color(), 0xCC));
        sprite(g, OsAtlas.SHOP_ICON, rx - 2, ry - 10);
        sprite(g, OsAtlas.HOUSE, rx + rw - 15, ry - 12);
        if (st < Order.DELIVERED) {
            int frame = st == Order.EN_ROUTE && (System.currentTimeMillis() / 180) % 2 == 0 ? 1 : 0;
            Sprite cat = RIDE[Math.floorMod(v.fur(), 4)][frame];
            int bob = st == Order.EN_ROUTE && (System.currentTimeMillis() / 180) % 4 == 0 ? -1 : 0;
            int cx = rx + 14 + Math.round((rw - 50) * p);
            sprite(g, cat, cx, ry - cat.h() + 4 + bob);
            if (st <= Order.WAITING) {      // «готовлю» — пульсирующие точки над головой
                int n = (int) (System.currentTimeMillis() / 350 % 4);
                for (int k = 0; k < n; k++) fill(g, cx + 9 + 3 * k, ry - cat.h() - 1, 2, 2, Theme.TEXT2);
            }
        } else {
            glyph(g, st == Order.DELIVERED ? OsAtlas.G_HEART : OsAtlas.G_BOX, rx + rw - 30, ry - 11, st == Order.DELIVERED ? 0xFFFF5A6E : 0xFFF5A623);
        }

        // шаги
        String[] steps = {"os.retrotech.order.step0", "os.retrotech.order.step1", "os.retrotech.order.step2", "os.retrotech.order.step3"};
        int stage = switch (st) {
            case Order.PREPARING, Order.WAITING -> 1;
            case Order.EN_ROUTE, Order.ARRIVED -> 2;
            default -> 3;
        };
        int sy = TRACK_Y + 80;
        for (int k = 0; k < 4; k++) {
            int x = CX + 30 + k * (CW - 60) / 3;
            if (k < 3) fill(g, x + 4, sy + 3, (CW - 60) / 3 - 4, 1, k < stage ? app.brand().color() : Theme.CONTROL2);
            disc(g, x - 3, sy, 7, k <= stage ? app.brand().color() : Theme.CONTROL2);
            if (k < stage) disc(g, x - 1, sy + 2, 3, Theme.WHITE);
            textCentered(g, tr(steps[k]), x, sy + 11, k == stage ? Theme.TEXT : Theme.TEXT2, k == stage, (CW - 60) / 3);
        }
    }

    // ---- courier card: tips, rating, cancel
    private static int[] tipRect(int k) {
        return new int[] {CX + 10 + k * 45, LOW_Y + 56, 40, 14};
    }

    private static int[] starRect(int k) {
        return new int[] {CX + 10 + k * 13, LOW_Y + 56, 11, 11};
    }

    private static int[] cancelRect() {
        String s = tr("os.retrotech.order.cancel");
        return new int[] {CX + 8, LOW_Y + LOW_H - 18, OsDraw.width(s, false) + 16, 13};
    }

    private static void courier(ShopApp app, GuiGraphics g, OrderView v, int mx, int my) {
        Ui.group(g, CX, LOW_Y, HALF, LOW_H);
        sprite(g, FACES[Math.floorMod(v.fur(), 4)], CX + 8, LOW_Y + 8, 2);
        text(g, cat(v), CX + 44, LOW_Y + 11, Theme.TEXT, true, HALF - 50);
        String rating = String.format(Locale.ROOT, "%.1f", 4.7 + (v.name() % 4) * 0.1);
        int rw = text(g, tr("os.retrotech.order.courier"), CX + 44, LOW_Y + 22, Theme.TEXT2, false, 70);
        glyph(g, OsAtlas.G_STAR, CX + 47 + rw, LOW_Y + 22, 0xFFFFB800);
        text(g, rating, CX + 57 + rw, LOW_Y + 22, Theme.TEXT2, false, 30);

        int st = v.status();
        if (st < Order.DELIVERED) {
            if (v.tip() < 0) {
                text(g, tr("os.retrotech.order.tip"), CX + 10, LOW_Y + 44, Theme.TEXT, true, HALF - 20);
                for (int k = 0; k < 3; k++) {
                    int[] r = tipRect(k);
                    boolean over = in(r[0], r[1], r[2], r[3], mx, my);
                    pill(g, r[0], r[1], r[2], r[3], over ? Theme.ACCENT_SOFT : Theme.CONTROL);
                    if (com.retrotech.money.Dollars.on()) {
                        textCentered(g, com.retrotech.money.Dollars.text(com.retrotech.money.Dollars.TIPS[k]), r[0] + r[2] / 2, r[1] + 3, Theme.TEXT, true, 36);
                        continue;
                    }
                    sprite(g, Ui.currency(k), r[0] + 8, r[1] + 2);
                    text(g, "+1", r[0] + 20, r[1] + 3, Theme.TEXT, true, 20);
                }
            } else {
                glyph(g, OsAtlas.G_HEART, CX + 10, LOW_Y + 45, 0xFFFF5A6E);
                text(g, tr("os.retrotech.order.tipped"), CX + 22, LOW_Y + 45, Theme.TEXT, true, HALF - 30);
                text(g, tr("os.retrotech.order.tipped2"), CX + 10, LOW_Y + 57, Theme.TEXT2, false, HALF - 20);
            }
            if (cancellable(v)) {
                int[] c = cancelRect();
                boolean over = in(c[0], c[1], c[2], c[3], mx, my);
                if (over) rect(g, c[0], c[1], c[2], c[3], 2, Theme.alpha(Theme.BAD, 0x22));
                text(g, tr("os.retrotech.order.cancel"), c[0] + 8, c[1] + 3, Theme.BAD, false, 120);
            } else {
                text(g, tr(st == Order.ARRIVED ? "os.retrotech.order.hint_here" : "os.retrotech.order.hint_route"), CX + 10, LOW_Y + LOW_H - 15, Theme.TEXT3, false, HALF - 20);
            }
        } else {
            text(g, tr(v.rating() > 0 ? "os.retrotech.order.rated" : "os.retrotech.order.rate"), CX + 10, LOW_Y + 44, Theme.TEXT, true, HALF - 20);
            int hover = -1;
            for (int k = 0; k < 5; k++) {
                int[] r = starRect(k);
                if (v.rating() == 0 && in(r[0], r[1] - 2, r[2] + 2, r[3] + 4, mx, my)) hover = k;
            }
            for (int k = 0; k < 5; k++) {
                int[] r = starRect(k);
                boolean full = v.rating() > 0 ? k < v.rating() : k <= hover;
                glyph(g, full ? OsAtlas.G_STAR : OsAtlas.G_STAR_O, r[0] + 2, r[1] + 2, full ? 0xFFFFB800 : Theme.TEXT3);
            }
            if (v.tip() >= 0) {
                glyph(g, OsAtlas.G_HEART, CX + 10, LOW_Y + 74, 0xFFFF5A6E);
                text(g, tr("os.retrotech.order.gift"), CX + 22, LOW_Y + 74, Theme.TEXT2, false, HALF - 30);
            }
        }
    }

    // ---- contents card
    private static void contents(ShopApp app, GuiGraphics g, OrderView v) {
        int x0 = CX + HALF + 8, w = CW - HALF - 8;
        Ui.group(g, x0, LOW_Y, w, LOW_H);
        int badge = 0;
        if (v.express()) {
            String s = tr("os.retrotech.shop.express");
            badge = OsDraw.width(s, false) + 11;
            pill(g, x0 + w - 7 - badge, LOW_Y + 6, badge, 13, app.brand().color());
            text(g, s, x0 + w - 1 - badge, LOW_Y + 9, Theme.WHITE, false, badge);
            badge += 4;
        }
        text(g, tr("os.retrotech.order.box"), x0 + 10, LOW_Y + 9, Theme.TEXT, true, w - 17 - badge);
        List<Integer> l = v.lines();
        int[] paid = new int[Catalog.CURRENCIES.size()];
        if (v.express()) paid[Order.expressCurrency()] += Order.expressPrice();
        for (int i = 0; i + 1 < l.size(); i += 2) {
            Catalog.Entry e = Catalog.get(l.get(i));
            if (e == null) continue;
            int k = i / 2, cx = x0 + 10 + (k % 5) * 26, cy = LOW_Y + 22 + (k / 5) * 22;
            item(g, new ItemStack(e.item()), cx, cy, 16);
            g.pose().pushPose();
            g.pose().translate(0, 0, 400);     // число поверх предмета (блоки вроде торта рисуются «толстыми»)
            String n = String.valueOf(e.count() * l.get(i + 1));
            int nw = OsDraw.width(n, true) + 4;
            rect(g, cx + 20 - nw, cy + 9, nw, 9, 2, 0xEE2A2A2E);
            textRight(g, n, cx + 18, cy + 10, Theme.WHITE, true, 20);
            g.pose().popPose();
            paid[e.currency()] += e.price() * l.get(i + 1);
        }
        int x = x0 + 10;
        text(g, tr("os.retrotech.order.paid"), x, LOW_Y + LOW_H - 15, Theme.TEXT2, false, 60);
        x += OsDraw.width(tr("os.retrotech.order.paid"), false) + 5;
        for (int c = 0; c < paid.length; c++) {
            if (paid[c] == 0) continue;
            x += Ui.price(g, paid[c], c, x, LOW_Y + LOW_H - 16, Theme.TEXT, true) + 5;
        }
    }

    // ------------------------------------------------------------------ input
    static boolean click(ShopApp app, int mx, int my) {
        layout(app);
        List<OrderView> list = ClientOrders.forShop(app.shopIndex());
        OrderView v = selected(app, list);
        if (v == null) {
            int[] b = emptyButton();
            if (in(b[0], b[1], b[2], b[3], mx, my)) { app.openCatalog(); return true; }
            return false;
        }
        int x = CX;
        for (int i = 0; i < list.size() && i < 5; i++) {
            OrderView o = list.get(i);
            int w = OsDraw.width(tr("os.retrotech.order.num", o.id()), o == v) + 18;
            if (in(x, 24, w, 13, mx, my)) { app.os().click(); app.selectOrder(o.id()); return true; }
            x += w + 5;
        }
        if (v.status() < Order.DELIVERED) {
            if (v.tip() < 0) {
                for (int k = 0; k < 3; k++) {
                    int[] r = tipRect(k);
                    if (in(r[0], r[1], r[2], r[3], mx, my)) { send(app, v, ModNetwork.OrderAction.TIP, k); return true; }
                }
            }
            int[] c = cancelRect();
            if (cancellable(v) && in(c[0], c[1], c[2], c[3], mx, my)) { send(app, v, ModNetwork.OrderAction.CANCEL, 0); return true; }
        } else if (v.rating() == 0) {
            for (int k = 0; k < 5; k++) {
                int[] r = starRect(k);
                if (in(r[0], r[1] - 2, r[2] + 2, r[3] + 4, mx, my)) { send(app, v, ModNetwork.OrderAction.RATE, k + 1); return true; }
            }
        }
        return false;
    }

    private static void send(ShopApp app, OrderView v, int action, int arg) {
        app.os().click();
        PacketDistributor.sendToServer(new ModNetwork.OrderAction(v.id(), action, arg));
    }

    private OrdersView() {}
}
