package com.retrotech.client.os.apps;

import static com.retrotech.client.os.gen.OsLayout.*;

import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.net.ModNetwork;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Доставка еды и магазин инструментов: один макет, разные каталоги. Цену проверяет сервер. */
public class ShopApp implements OsApp {
    private static final ResourceLocation OVERLAY = OsDraw.tex("ov_shop");
    private static final int[][] CATS = {S_CAT_0, S_CAT_1, S_CAT_2, S_CAT_3};
    private static final int[][] CARDS = {S_CARD_0, S_CARD_1, S_CARD_2};

    private final OsScreen os;
    private final Catalog.Shop shop;
    private final Sprite icon;
    private int category = -1;
    /** Строки корзины: [id, qty]. */
    private final List<int[]> cart = new ArrayList<>();
    private int cartScroll;
    private long resultUntil;
    private boolean resultOk;
    private long waitingUntil;

    public ShopApp(OsScreen os, Catalog.Shop shop, Sprite icon) {
        this.os = os;
        this.shop = shop;
        this.icon = icon;
    }

    @Override
    public ResourceLocation overlay() {
        return OVERLAY;
    }

    private int[] shown() {
        return category < 0 ? shop.popular() : shop.categories().get(category).entries();
    }

    private static ItemStack stack(Catalog.Entry e) {
        return new ItemStack(e.item(), e.count());
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        TitleBar.render(g, icon, OsDraw.tr(shop.titleKey()), mx, my);

        // баннер
        OsDraw.text(g, OsDraw.tr(shop.banner1Key()), S_B_L1[0], S_B_L1[1], OsDraw.WHITE, true, 200);
        OsDraw.text(g, OsDraw.tr(shop.banner2Key()), S_B_L2[0], S_B_L2[1], OsDraw.LIGHT, false, 200);
        int[] btn = bannerButton();
        OsDraw.nine(g, OsAtlas.BTN_PRIMARY, btn);
        if (OsDraw.in(btn, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, btn);
        OsDraw.textCentered(g, OsDraw.tr("os.retrotech.shop.order"), btn[0] + btn[2] / 2, btn[1] + 3, OsDraw.WHITE, false, 140);
        OsDraw.item(g, stack(Catalog.get(shop.bannerEntry())).copyWithCount(1), S_B_ART[0], S_B_ART[1], 64, false);

        // категории
        for (int k = 0; k < 4; k++) {
            int[] r = CATS[k];
            Catalog.Category c = shop.categories().get(k);
            if (k == category) OsDraw.nine(g, OsAtlas.PILL_HL, r);
            else if (OsDraw.in(r, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, r);
            OsDraw.item(g, new ItemStack(Catalog.get(c.entries()[0]).item()), r[0] + r[2] / 2 - 16, r[1] + S_CAT_ICON_DY, 32, false);
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.cat." + c.key()), r[0] + r[2] / 2, r[1] + S_CAT_LABEL_DY, OsDraw.WHITE, false, r[2] - 2);
        }

        // карточки
        String head = category < 0 ? OsDraw.tr("os.retrotech.shop.popular") : OsDraw.tr("os.retrotech.cat." + shop.categories().get(category).key());
        OsDraw.text(g, head, S_POP[0], S_POP[1], OsDraw.WHITE, true, 200);
        OsDraw.textRight(g, OsDraw.tr("os.retrotech.shop.all"), S_ALL_R[0], S_ALL_R[1], OsDraw.LIGHT, false, 60);
        int[] ids = shown();
        for (int k = 0; k < 3 && k < ids.length; k++) {
            int[] r = CARDS[k];
            Catalog.Entry e = Catalog.get(ids[k]);
            if (OsDraw.in(r, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, r);
            int cx = r[0] + r[2] / 2;
            OsDraw.item(g, stack(e), cx - 16, r[1] + S_CARD_ICON_DY, 32, true);
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.item." + e.key()), cx, r[1] + S_CARD_NAME_DY, OsDraw.WHITE, false, r[2] - 10);
            price(g, e.price(), e.currency(), cx, r[1] + S_CARD_PRICE_DY, true);
        }

        // корзина
        OsDraw.text(g, OsDraw.tr("os.retrotech.shop.cart"), S_CART_T[0], S_CART_T[1], OsDraw.WHITE, true, 102);
        cartScroll = Math.max(0, Math.min(cartScroll, cart.size() - S_CART_ROWS));
        if (cart.isEmpty()) {
            OsDraw.textCentered(g, OsDraw.tr("os.retrotech.shop.empty"), S_CART[0] + S_CART[2] / 2, 150, OsDraw.LIGHT, false, 126);
        }
        for (int i = 0; i < S_CART_ROWS && cartScroll + i < cart.size(); i++) {
            int[] line = cart.get(cartScroll + i);
            Catalog.Entry e = Catalog.get(line[0]);
            int y = S_CART_Y0 + i * S_CART_STEP;
            OsDraw.item(g, stack(e), 330, y + 2, 32, true);
            OsDraw.text(g, OsDraw.tr("os.retrotech.item." + e.key()), 368, y + 2, OsDraw.WHITE, false, S_CART_NAME_MAX);
            price(g, e.price() * line[1], e.currency(), 368, y + 20, false);
            OsDraw.nine(g, OsAtlas.QTY, 416, y + 18, 50, 18);
            OsDraw.sprite(g, OsAtlas.I_MINUS, 420, y + 22);
            OsDraw.sprite(g, OsAtlas.I_PLUS, 452, y + 22);
            OsDraw.textCentered(g, String.valueOf(line[1]), 441, y + 19, OsDraw.WHITE, false, 20);
        }
        totals(g);
        boolean showResult = System.currentTimeMillis() < resultUntil;
        g.setColor(1, 1, 1, cart.isEmpty() && !showResult ? 0.55F : 1F);
        OsDraw.nine(g, showResult && !resultOk ? OsAtlas.ROW_HL : OsAtlas.BTN_PRIMARY, S_CHECKOUT);
        g.setColor(1, 1, 1, 1);
        if (!cart.isEmpty() && OsDraw.in(S_CHECKOUT, mx, my)) OsDraw.nine(g, OsAtlas.HOVER, S_CHECKOUT);
        String label = showResult ? OsDraw.tr(resultOk ? "os.retrotech.shop.ok" : "os.retrotech.shop.poor") : OsDraw.tr("os.retrotech.shop.checkout");
        OsDraw.textCentered(g, label, S_CHECKOUT[0] + S_CHECKOUT[2] / 2, S_CHECKOUT[1] + 3, OsDraw.WHITE, false, S_CHECKOUT[2] - 8);
    }

    private int[] bannerButton() {
        int w = OsDraw.width(OsDraw.tr("os.retrotech.shop.order"), false) + 28;
        return new int[] {S_B_BTN[0], S_B_BTN[1], w, S_B_BTN[3]};
    }

    /** Цена: число и иконка валюты (16 px). centered — по центру cx, иначе от левого края. */
    private static int price(GuiGraphics g, int amount, int currency, int x, int y, boolean centered) {
        String n = amount > 999 ? "999+" : String.valueOf(amount);
        int w = OsDraw.width(n, false) + 2 + 16;
        int x0 = centered ? x - w / 2 : x;
        OsDraw.text(g, n, x0, y, OsDraw.WHITE, false, 60);
        OsDraw.item(g, new ItemStack(Catalog.CURRENCIES.get(currency)), x0 + w - 16, y, 16, false);
        return w;
    }

    private int[] cost() {
        int[] c = new int[Catalog.CURRENCIES.size()];
        for (int[] line : cart) {
            Catalog.Entry e = Catalog.get(line[0]);
            c[e.currency()] += e.price() * line[1];
        }
        return c;
    }

    /** «Итого:» и суммы по валютам. Если сумм больше двух, они занимают обе строки без подписи. */
    private void totals(GuiGraphics g) {
        int[] c = cost();
        List<Integer> cur = new ArrayList<>();
        for (int k = 0; k < c.length; k++) if (c[k] > 0) cur.add(k);
        if (cur.isEmpty()) return;
        int right = S_TOTAL_R[0];
        if (cur.size() <= 2) {
            OsDraw.text(g, OsDraw.tr("os.retrotech.shop.total"), S_TOTAL_T[0], S_TOTAL_T[1], OsDraw.WHITE, true, 126);
            row(g, c, cur, right, S_TOTAL_R[1]);
        } else {
            row(g, c, cur.subList(0, 2), right, S_TOTAL_T[1]);
            row(g, c, cur.subList(2, cur.size()), right, S_TOTAL_R[1]);
        }
    }

    private static void row(GuiGraphics g, int[] c, List<Integer> cur, int right, int y) {
        int x = right;
        for (int i = cur.size() - 1; i >= 0; i--) {
            int k = cur.get(i);
            String n = c[k] > 999 ? "999+" : String.valueOf(c[k]);
            int w = OsDraw.width(n, false) + 2 + 16;
            x -= w;
            price(g, c[k], k, x, y, false);
            x -= 6;
        }
    }

    // ------------------------------------------------------------------ input
    private void add(int id) {
        os.click();
        for (int[] line : cart) {
            if (line[0] == id) {
                line[1] = Math.min(Catalog.MAX_QTY, line[1] + 1);
                return;
            }
        }
        if (cart.size() < Catalog.MAX_LINES) {
            cart.add(new int[] {id, 1});
            cartScroll = Math.max(0, cart.size() - S_CART_ROWS);
        }
    }

    @Override
    public boolean click(int mx, int my) {
        if (TitleBar.click(os, mx, my)) return true;
        if (OsDraw.in(bannerButton(), mx, my)) {
            if (shop.bannerCategory() >= 0) {
                os.click();
                category = shop.bannerCategory();
            } else add(shop.bannerEntry());
            return true;
        }
        for (int k = 0; k < 4; k++) {
            if (OsDraw.in(CATS[k], mx, my)) {
                os.click();
                category = category == k ? -1 : k;
                return true;
            }
        }
        if (OsDraw.in(S_ALL_R[0] - 60, S_ALL_R[1] - 2, 76, 20, mx, my)) {
            os.click();
            category = -1;
            return true;
        }
        int[] ids = shown();
        for (int k = 0; k < 3 && k < ids.length; k++) {
            if (OsDraw.in(CARDS[k], mx, my)) {
                add(ids[k]);
                return true;
            }
        }
        for (int i = 0; i < S_CART_ROWS && cartScroll + i < cart.size(); i++) {
            int y = S_CART_Y0 + i * S_CART_STEP;
            int[] line = cart.get(cartScroll + i);
            if (OsDraw.in(416, y + 18, 25, 18, mx, my)) {
                os.click();
                if (--line[1] <= 0) cart.remove(cartScroll + i);
                return true;
            }
            if (OsDraw.in(441, y + 18, 25, 18, mx, my)) {
                os.click();
                line[1] = Math.min(Catalog.MAX_QTY, line[1] + 1);
                return true;
            }
        }
        if (OsDraw.in(S_CHECKOUT, mx, my) && !cart.isEmpty() && System.currentTimeMillis() > waitingUntil) {
            os.click();
            List<Integer> flat = new ArrayList<>();
            for (int[] line : cart) {
                flat.add(line[0]);
                flat.add(line[1]);
            }
            waitingUntil = System.currentTimeMillis() + 3000;   // без ответа сервера кнопка оживёт сама
            PacketDistributor.sendToServer(new ModNetwork.Checkout(os.pos, flat));
            return true;
        }
        return false;
    }

    public void checkoutResult(boolean ok) {
        if (waitingUntil == 0) return;
        waitingUntil = 0;
        resultOk = ok;
        resultUntil = System.currentTimeMillis() + 2500;
        if (ok) cart.clear();
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (!OsDraw.in(S_CART, mx, my)) return false;
        cartScroll = Math.max(0, cartScroll + (delta > 0 ? -1 : 1));
        return true;
    }
}
