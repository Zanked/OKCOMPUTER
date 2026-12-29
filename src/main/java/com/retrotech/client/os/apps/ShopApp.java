package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.net.ModNetwork;
import com.retrotech.delivery.Order;
import com.retrotech.money.Dollars;
import com.retrotech.shop.Catalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Доставка еды и магазин инструментов: один макет, разный фирменный цвет и баннер.
 * Главная (баннер, категории, популярное), каталог с фильтром, корзина с кошельком. Цену проверяет сервер.
 */
public class ShopApp implements OsApp {
    /** Фирменный стиль: цвет, баннер, цвета категорий, ключ текстов и чья доставка везёт заказы (см. {@code Order}). */
    public record Brand(int color, ResourceLocation banner, int[] chips, String key, int shopIndex) {
        public static final Brand FOOD = new Brand(0xFFF0475E, tex("banner_food"), new int[] {0xFFF59E0B, 0xFFEF4444, 0xFF3B82F6, 0xFFEC4899}, "food", 0);
        public static final Brand TOOLS = new Brand(0xFF128A7F, tex("banner_tools"), new int[] {0xFF6366F1, 0xFFEF4444, 0xFFD97706, 0xFF10B981}, "tools", 1);
    }

    protected enum View { HOME, CATALOG, CART, ORDERS }

    protected static final int SIDE = 60, CX = 74, NAV_Y = 50, NAV_STEP = 27;
    private static final int BANNER_Y = 24, CHIP_Y = 108, CARD_Y = 146, CARD_W = 72, CARD_H = 102;
    private static final int TILE_Y = 46, TILE_W = 58, TILE_GAP = 3, TILE_H = 64;
    private static final int ROW_H = 27, SUM_W = 100, DLV_H = 22;

    protected final OsScreen os;
    private final Catalog.Shop shop;
    protected final Brand brand;
    private View view = View.HOME;
    private int filter = -1;
    /** Строки корзины: [id, qty]. */
    private final List<int[]> cart = new ArrayList<>();
    private long resultUntil, waitingUntil;
    private int resultCode;
    /** Выбрана быстрая доставка с надбавкой. После заказа сбрасывается, чтобы никто не платил за неё случайно. */
    private boolean express;
    /** Выбранный заказ на экране «Заказы» (id) и номер магазина для заказов: 0 — еда, 1 — инструменты. */
    private int selectedOrder = -1;
    private final int shopIndex;

    public ShopApp(OsScreen os, Catalog.Shop shop, Brand brand) {
        this.os = os;
        this.shop = shop;
        this.brand = brand;
        this.shopIndex = brand.shopIndex();
    }

    @Override
    public String title() {
        return tr(shop.titleKey());
    }

    protected int w = 400, h = 256;
    /** До какого ряда каталога докрутили; сам список подъезжает к нему плавно. */
    protected int catScroll;
    private final com.retrotech.client.os.Smooth slide = new com.retrotech.client.os.Smooth();

    /** Кадр прокрутки каталога: ряды высотой step, крутить можно на max рядов. Возвращает сдвиг в пикселях. */
    protected final int slide(int step, int max) {
        catScroll = Math.max(0, Math.min(catScroll, max));
        slide.to(catScroll * step);
        return slide.step(Math.max(0, max) * step);
    }

    protected final int slid() {
        return slide.now();
    }
    private long viewAt;

    @Override
    public int width() {
        return w;
    }

    @Override
    public int height() {
        return h;
    }

    @Override
    public void setSize(int w, int h) {
        this.w = w;
        this.h = h;
    }

    @Override
    public int defaultWidth() {
        return 400;
    }

    @Override
    public int defaultHeight() {
        return 256;
    }

    @Override
    public int minWidth() {
        return 330;
    }

    @Override
    public int minHeight() {
        return 252;                    // ниже обрезаются карточки, заказы и длинная корзина
    }

    /** Ширина области содержимого (справа от боковой панели). */
    protected int cw() {
        return w - CX - 14;
    }

    private int listW() {
        return cw() - SUM_W - 8;
    }

    private int sumX() {
        return CX + cw() - SUM_W;
    }

    private static final int CARD_GAP = 6;

    /** Сколько карточек «Популярного» помещается в ряд (не меньше трёх). */
    private int cardCols() {
        return Math.max(3, Math.min(shop.popular().length, (cw() + CARD_GAP) / (CARD_W + CARD_GAP)));
    }

    /** Ширина карточки: ряд всегда заполняет всю ширину, без пустот. */
    private int cardW() {
        int n = cardCols();
        return (cw() - (n - 1) * CARD_GAP) / n;
    }

    private int cardX(int i) {
        int n = cardCols(), w = cardW(), extra = cw() - (n * w + (n - 1) * CARD_GAP);
        return CX + i * (w + CARD_GAP) + Math.min(i, extra);
    }

    /** Ширины чипов категорий: свободное место делится поровну, ряд доходит до правого края. */
    private int[] chipWidths() {
        int n = Math.min(4, shop.categories().size());
        int[] w = new int[n];
        int sum = 0;
        for (int c = 0; c < n; c++) sum += w[c] = chipWidth(c);
        int extra = Math.max(0, cw() - sum - (n - 1) * 6);
        for (int c = 0; c < n; c++) w[c] += extra / n + (c < extra % n ? 1 : 0);
        return w;
    }

    private int cols() {
        return Math.max(1, (cw() + TILE_GAP) / (TILE_W + TILE_GAP));
    }

    /** Плитки делят всю ширину между собой: названиям остаётся больше места. */
    private int tileW() {
        int c = cols();
        return (cw() - (c - 1) * TILE_GAP) / c;
    }

    private static final int TILE_TOP = TILE_Y - 4;

    private int rows() {
        return Math.max(1, (h - TILE_Y + 4) / (TILE_H + 4));
    }

    /** Позиция плитки каталога номер i с учётом прокрутки, или null — не видна. */
    private int[] tilePos(int i) {
        int c = cols(), y = TILE_Y + i / c * (TILE_H + 4) - slide.now();
        if (y + TILE_H <= TILE_TOP || y >= h) return null;
        return new int[] {CX + (i % c) * (cw() + TILE_GAP) / c, y};
    }

    private static ItemStack stack(Catalog.Entry e) {
        return new ItemStack(e.item(), e.count());
    }

    private static String name(Catalog.Entry e) {
        return tr("os.retrotech.item." + e.key());
    }

    private int pastel(int k) {
        return Theme.dark ? Theme.mix(brand.chips[k], Theme.CARD, 0.62F) : Theme.mix(brand.chips[k], 0xFFFFFFFF, 0.8F);
    }

    private int categoryOf(int id) {
        for (int k = 0; k < shop.categories().size(); k++) for (int e : shop.categories().get(k).entries()) if (e == id) return k;
        return 0;
    }

    private int items() {
        int n = 0;
        for (int[] line : cart) n += line[1];
        return n;
    }

    // ------------------------------------------------------------------ render
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        sidebar(g, mx, my);
        text(g, title(), CX, 9, Theme.TEXT, true, 200);
        cartButton(g, mx, my);
        switch (view) {
            case HOME -> home(g, mx, my);
            case CATALOG -> catalog(g, mx, my);
            case CART -> cartView(g, mx, my);
            case ORDERS -> OrdersView.render(this, g, mx, my);
        }
        Ui.fadeIn(g, SIDE, 22, w - SIDE, h - 22, viewAt, Theme.BG);
    }

    private int[] cartPill() {
        String n = String.valueOf(items());
        int w = 9 + 4 + OsDraw.width(n, true) + 14;
        return new int[] {CX + cw() - w, 6, w, 13};
    }

    private void cartButton(GuiGraphics g, int mx, int my) {
        int[] r = cartPill();
        boolean on = !cart.isEmpty(), over = in(r[0], r[1], r[2], r[3], mx, my);
        int bg = on ? brand.color : Theme.CONTROL;
        if (over) bg = Theme.mix(bg, 0xFF000000, 0.1F);
        pill(g, r[0], r[1], r[2], r[3], bg);
        int fg = on ? Theme.WHITE : Theme.TEXT2;
        glyph(g, OsAtlas.G_CART, r[0] + 7, r[1] + 2, fg);
        text(g, String.valueOf(items()), r[0] + 20, r[1] + 3, fg, true, 30);
    }

    private void sidebar(GuiGraphics g, int mx, int my) {
        rect(g, 0, 0, SIDE, h, OsDraw.winR, brand.color, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.mix(brand.color, 0xFF000000, 0.12F));
        var player = Minecraft.getInstance().player;
        rect(g, 20, 22, 20, 20, 3, 0x40FFFFFF);
        if (player != null) OsDraw.playerFace(g, player.getSkin(), 22, 24, 16);
        String[] labels = {tr("os.retrotech.shop.nav.home"), tr("os.retrotech.shop.nav.catalog"), tr("os.retrotech.shop.nav.cart"), tr("os.retrotech.shop.nav.orders")};
        Sprite[] icons = {OsAtlas.G_HOME, OsAtlas.G_GRID, OsAtlas.G_CART, OsAtlas.G_BOX};
        for (int k = 0; k < 4; k++) {
            int y = NAV_Y + NAV_STEP * k;
            boolean sel = view.ordinal() == k, over = in(4, y - 2, 52, NAV_STEP - 1, mx, my);
            if (sel) rect(g, 18, y, 24, 13, 3, Theme.WHITE);
            else if (over) rect(g, 18, y, 24, 13, 3, 0x33FFFFFF);
            Sprite ic = icons[k];
            glyph(g, ic, 30 - ic.w() / 2, y + 7 - ic.h() / 2, sel ? brand.color : 0xE6FFFFFF);
            textCentered(g, labels[k], 30, y + 15, sel ? Theme.WHITE : 0xCCFFFFFF, sel, 56);
            if (k == 2 && !cart.isEmpty()) Ui.counter(g, 42, y - 4, items(), Theme.WHITE, brand.color);
            int active = com.retrotech.client.ClientOrders.active(shopIndex);
            if (k == 3 && active > 0) Ui.counter(g, 42, y - 4, active, Theme.WHITE, brand.color);
        }
        fill(g, 10, 160, 40, 1, 0x40FFFFFF);
        textCentered(g, tr("os.retrotech.shop.wallet"), 30, 166, 0xB3FFFFFF, true, 56);
        if (Dollars.on()) {
            long n = com.retrotech.client.apps.ClientApps.bank().balance();
            glyphCentered(g, OsAtlas.G_CARD, 30, 185, n > 0 ? Theme.WHITE : 0x80FFFFFF);
            textCentered(g, Dollars.tight(n), 30, 193, n > 0 ? Theme.WHITE : 0x80FFFFFF, true, 57);
        } else for (int k = 0; k < 4; k++) {
            int y = 180 + 15 * k;
            sprite(g, Ui.currency(k), 11, y);
            int n = player != null ? player.getInventory().countItem(Catalog.CURRENCIES.get(k)) : 0;
            text(g, n > 999 ? "999+" : String.valueOf(n), 24, y + 1, n > 0 ? Theme.WHITE : 0x80FFFFFF, n > 0, 32);
        }
    }

    // ---- home
    private int[] bannerButton() {
        int w = OsDraw.width(tr("os.retrotech.shop.add"), true) + 18;
        return new int[] {CX + 12, BANNER_Y + 46, w, 13};
    }

    protected void home(GuiGraphics g, int mx, int my) {
        blit(g, brand.banner, CX, BANNER_Y, cw(), 64, OsAtlas.BANNER_W - cw(), 0, cw(), 64, OsAtlas.BANNER_W, 64);
        roundCorners(g, CX, BANNER_Y, cw(), 64, Theme.BG);
        String k = "os.retrotech.shop." + brand.key;
        text(g, tr(k + ".kicker"), CX + 12, BANNER_Y + 8, 0xCCFFFFFF, true, 180);
        textBig(g, tr(k + ".title"), CX + 12, BANNER_Y + 18, Theme.WHITE, 2, true, 200);
        text(g, tr(k + ".sub"), CX + 12 + 0, BANNER_Y + 35, 0xE6FFFFFF, false, 200);
        int[] b = bannerButton();
        boolean over = in(b[0], b[1], b[2], b[3], mx, my);
        pill(g, b[0], b[1], b[2], b[3], over ? 0xFFF2F2F2 : Theme.WHITE);
        textCentered(g, tr("os.retrotech.shop.add"), b[0] + b[2] / 2, b[1] + 3, brand.color, true, 120);
        item(g, new ItemStack(Catalog.get(shop.bannerEntry()).item()), CX + cw() - 78, BANNER_Y + 8, 48);

        text(g, tr("os.retrotech.shop.categories"), CX, 96, Theme.TEXT, true, 200);
        int x = CX;
        int[] cws = chipWidths();
        for (int c = 0; c < cws.length; c++) {
            int w = cws[c];
            boolean hover = in(x, CHIP_Y, w, 18, mx, my);
            int col = brand.chips[c];
            rect(g, x, CHIP_Y, w, 18, 3, hover ? Theme.mix(col, 0xFF000000, 0.12F) : col);
            fill(g, x + 3, CHIP_Y, w - 6, 1, Theme.mix(col, 0xFFFFFFFF, 0.3F));
            item(g, new ItemStack(Catalog.get(shop.categories().get(c).entries()[0]).item()), x + 3, CHIP_Y + 1, 16);
            text(g, tr("os.retrotech.cat." + shop.categories().get(c).key()), x + 22, CHIP_Y + 6, Theme.WHITE, true, 80);
            x += w + 6;
        }

        text(g, tr("os.retrotech.shop.popular"), CX, CARD_Y - 12, Theme.TEXT, true, 200);
        boolean allOver = in(CX + cw() - 80, CARD_Y - 14, 80, 11, mx, my);
        int aw = OsDraw.width(tr("os.retrotech.shop.all"), false);
        text(g, tr("os.retrotech.shop.all"), CX + cw() - aw - 6, CARD_Y - 12, allOver ? brand.color : Theme.TEXT2, false, 80);
        glyph(g, OsAtlas.G_CHEV_R_S, CX + cw() - 3, CARD_Y - 11, allOver ? brand.color : Theme.TEXT2);
        int[] ids = shop.popular();
        for (int i = 0; i < cardCols() && i < ids.length; i++) card(g, Catalog.get(ids[i]), cardX(i), CARD_Y, cardW(), mx, my);
    }

    private int chipWidth(int c) {
        return 22 + OsDraw.width(tr("os.retrotech.cat." + shop.categories().get(c).key()), true) + 7;
    }

    private void card(GuiGraphics g, Catalog.Entry e, int x, int y, int cwd, int mx, int my) {
        boolean over = in(x, y, cwd, CARD_H, mx, my);
        float hv = Anim.hover(x, y, 20, over);
        rect(g, x, y, cwd, CARD_H, 3, Theme.mix(Theme.CARD, brand.color, 0.05F * hv));
        outline(g, x, y, cwd, CARD_H, 3, Theme.mix(Theme.dark ? 0x14FFFFFF : 0x12000000, Theme.alpha(brand.color, 0x80), hv));
        int cat = categoryOf(e.id());
        rect(g, x + 3, y + 3, cwd - 6, 46, 2, pastel(cat));
        tile(g, OsAtlas.PATTERN, x + 3, y + 3, cwd - 6, 46, Theme.dark ? 0x1AFFFFFF : 0x80FFFFFF);
        item(g, stack(e), x + cwd / 2 - 16, y + 10, 32);
        text(g, name(e), x + 5, y + 54, Theme.TEXT, false, cwd - 10);
        text(g, meta(e), x + 5, y + 64, Theme.TEXT2, false, cwd - 10);
        Ui.price(g, e.price(), e.currency(), x + 6, y + 86, Theme.TEXT, true);
        int bx = x + cwd - 19, by = y + 84;
        boolean plus = in(bx, by, 13, 13, mx, my);
        rect(g, bx, by, 13, 13, 2, plus ? Theme.mix(brand.color, 0xFF000000, 0.15F) : brand.color);
        glyph(g, OsAtlas.G_PLUS, bx + 3, by + 3, Theme.WHITE);
    }

    private static String meta(Catalog.Entry e) {
        ItemStack s = stack(e);
        return s.getMaxDamage() > 0 ? tr("os.retrotech.shop.dur", s.getMaxDamage()) : tr("os.retrotech.shop.pcs", e.count());
    }

    // ---- catalog
    private String[] filterLabels() {
        String[] l = new String[5];
        l[0] = tr("os.retrotech.shop.everything");
        for (int k = 0; k < 4; k++) l[k + 1] = tr("os.retrotech.cat." + shop.categories().get(k).key());
        return l;
    }

    private int[] shown() {
        if (filter >= 0) return shop.categories().get(filter).entries();
        List<Integer> all = new ArrayList<>();
        for (Catalog.Category c : shop.categories()) for (int e : c.entries()) all.add(e);
        for (int p : shop.popular()) if (!all.contains(p)) all.add(p);
        return all.stream().mapToInt(Integer::intValue).toArray();
    }

    protected void catalog(GuiGraphics g, int mx, int my) {
        Ui.segmented(g, CX, 24, cw(), 14, filterLabels(), filter + 1, mx, my);
        int[] ids = shown();
        slide(TILE_H + 4, (ids.length + cols() - 1) / cols() - rows());
        int tw = tileW();
        if (my < TILE_TOP) my = -999;
        clip(g, SIDE, TILE_TOP, w - SIDE, h - TILE_TOP);
        for (int i = 0; i < ids.length; i++) {
            int[] tp = tilePos(i);
            if (tp == null) continue;
            int x = tp[0], y = tp[1];
            Catalog.Entry e = Catalog.get(ids[i]);
            boolean over = in(x, y, tw, TILE_H, mx, my);
            float hv = Anim.hover(x, i, 21, over);
            rect(g, x, y, tw, TILE_H, 3, Theme.mix(Theme.CARD, brand.color, 0.06F * hv));
            outline(g, x, y, tw, TILE_H, 3, Theme.mix(Theme.dark ? 0x14FFFFFF : 0x12000000, Theme.alpha(brand.color, 0x80), hv));
            item(g, stack(e), x + tw / 2 - 16, y + 5, 32);
            textCentered(g, name(e), x + tw / 2, y + 41, Theme.TEXT, false, tw - 1);
            int pw = Ui.priceWidth(e.price(), false);
            Ui.price(g, e.price(), e.currency(), x + tw / 2 - pw / 2, y + 52, Theme.TEXT2, false);
        }
        unclip(g);
    }

    // ---- cart
    private int[] cost() {
        int[] c = new int[Catalog.CURRENCIES.size()];
        for (int[] line : cart) {
            Catalog.Entry e = Catalog.get(line[0]);
            c[e.currency()] += e.price() * line[1];
        }
        if (express && !cart.isEmpty()) c[Order.expressCurrency()] += Order.expressPrice();
        return c;
    }

    private void cartView(GuiGraphics g, int mx, int my) {
        Ui.group(g, CX, 24, listW(), h - 32);
        if (cart.isEmpty()) {
            int cx = CX + listW() / 2;
            glyph(g, OsAtlas.G_CART, cx - 13, 84, Theme.TEXT3, 3);
            textCentered(g, tr("os.retrotech.shop.empty"), cx, 120, Theme.TEXT, true, listW() - 16);
            textCentered(g, tr("os.retrotech.shop.empty2"), cx, 131, Theme.TEXT2, false, listW() - 16);
            int[] b = emptyButton();
            Ui.button(g, b[0], b[1], tr("os.retrotech.shop.nav.catalog"), OsAtlas.G_GRID, true, brand.color, in(b[0], b[1], b[2], b[3], mx, my));
        }
        for (int i = 0; i < cart.size(); i++) {
            int[] line = cart.get(i);
            Catalog.Entry e = Catalog.get(line[0]);
            int y = 26 + i * ROW_H;
            item(g, new ItemStack(e.item()), CX + 7, y + 5, 16);
            String n = name(e) + (e.count() > 1 ? " ×" + e.count() : "");
            text(g, n, CX + 29, y + 5, Theme.TEXT, true, listW() - 29 - 56);
            Ui.price(g, e.price() * line[1], e.currency(), CX + 29, y + 14, Theme.TEXT2, false);
            int sx = CX + listW() - 52, sy = y + 6;
            rect(g, sx, sy, 44, 13, 2, Theme.CONTROL);
            if (in(sx, sy, 14, 13, mx, my)) rect(g, sx, sy, 14, 13, 2, Theme.HOVER);
            if (in(sx + 30, sy, 14, 13, mx, my)) rect(g, sx + 30, sy, 14, 13, 2, Theme.HOVER);
            glyph(g, OsAtlas.G_MINUS, sx + 4, sy + 6, Theme.TEXT);
            glyph(g, OsAtlas.G_PLUS, sx + 33, sy + 3, Theme.TEXT);
            textCentered(g, String.valueOf(line[1]), sx + 22, sy + 3, Theme.TEXT, true, 14);
            if (i < cart.size() - 1) Ui.separator(g, CX + 29, y + ROW_H - 1, listW() - 35);
        }
        summary(g, mx, my);
    }

    private int[] emptyButton() {
        int w = Ui.buttonWidth(tr("os.retrotech.shop.nav.catalog"), OsAtlas.G_GRID);
        return new int[] {CX + listW() / 2 - w / 2, 146, w, Ui.BTN_H};
    }

    /** Где начинается выбор доставки: под суммой, сколько бы валют в ней ни было. */
    private int dlvY() {
        int rows = 0;
        for (int v : cost()) if (v != 0) rows++;
        return Dollars.on() ? 84 : Math.max(84, 48 + rows * 14);
    }

    private int sumH() {
        return dlvY() + 82 - 24;
    }

    private int[] deliveryRect(int k) {
        return new int[] {sumX() + 6, dlvY() + k * (DLV_H + 2), SUM_W - 12, DLV_H};
    }

    private int[] checkoutRect() {
        return new int[] {sumX() + 8, dlvY() + 61, SUM_W - 16, 13};
    }

    /** Обычная доставка или экспресс: через сколько выедет котик и какая надбавка. */
    private void deliveryChoice(GuiGraphics g, int mx, int my) {
        for (int k = 0; k < 2; k++) {
            int[] r = deliveryRect(k);
            boolean sel = express == (k == 1), over = in(r[0], r[1], r[2], r[3], mx, my);
            rect(g, r[0], r[1], r[2], r[3], 2, sel ? Theme.alpha(brand.color, 0x1C) : over ? Theme.CONTROL2 : Theme.CONTROL);
            if (sel) outline(g, r[0], r[1], r[2], r[3], 2, brand.color);
            disc(g, r[0] + 5, r[1] + 7, 7, sel ? brand.color : Theme.TEXT3);
            disc(g, r[0] + (sel ? 7 : 6), r[1] + (sel ? 9 : 8), sel ? 3 : 5, sel ? Theme.WHITE : Theme.CARD);
            text(g, tr(k == 1 ? "os.retrotech.shop.express" : "os.retrotech.shop.regular"), r[0] + 16, r[1] + 3, Theme.TEXT, true, r[2] - 18);
            int s = Order.seconds(shopIndex, cart.size(), k == 1);
            int x = r[0] + 16 + text(g, String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60), r[0] + 16, r[1] + 12, Theme.TEXT2, false, 30);
            if (k == 0) continue;
            x += 5 + text(g, "+", x + 5, r[1] + 12, Theme.TEXT2, false, 8);
            Ui.price(g, Order.expressPrice(), Order.expressCurrency(), x, r[1] + 11, Theme.TEXT2, false);
        }
    }

    private void summary(GuiGraphics g, int mx, int my) {
        int msgY = dlvY() + 49, noteY = 24 + sumH() + 10;
        Ui.group(g, sumX(), 24, SUM_W, sumH());
        text(g, tr("os.retrotech.shop.total"), sumX() + 8, 32, Theme.TEXT, true, SUM_W - 16);
        var player = Minecraft.getInstance().player;
        boolean creative = player != null && player.isCreative();
        int[] c = cost();
        int row = 0;
        boolean enough = true;
        for (int k = 0; k < c.length; k++) {
            if (c[k] == 0) continue;
            int y = 46 + row++ * 14;
            if (k == Catalog.DOLLARS) {
                long card = com.retrotech.client.apps.ClientApps.bank().balance();
                boolean ok = creative || card >= c[k];
                enough &= ok;
                Ui.sum(g, Dollars.text(c[k]), sumX() + 8, y, Theme.TEXT, 2, true, SUM_W - 16);
                glyph(g, OsAtlas.G_CARD, sumX() + 8, y + 24, ok ? Theme.TEXT2 : Theme.BAD);
                text(g, Dollars.tight(card), sumX() + 21, y + 23, ok ? Theme.TEXT2 : Theme.BAD, false, SUM_W - 28);
                continue;
            }
            int have = player != null ? player.getInventory().countItem(Catalog.CURRENCIES.get(k)) : 0;
            if (k == Catalog.EMERALD && os.installed("bank"))                  // не хватит в кармане — доплатит карта «Изумруд»
                have = (int) Math.min(Integer.MAX_VALUE, have + com.retrotech.client.apps.ClientApps.bank().balance());
            boolean ok = creative || have >= c[k];
            enough &= ok;
            Ui.price(g, c[k], k, sumX() + 8, y, Theme.TEXT, true);
            textRight(g, tr("os.retrotech.shop.have", have > 999 ? "999+" : have), sumX() + SUM_W - 8, y + 1, ok ? Theme.TEXT2 : Theme.BAD, false, 50);
        }
        if (cart.isEmpty()) text(g, "—", sumX() + 8, 46, Theme.TEXT3, false, 20);
        else deliveryChoice(g, mx, my);
        if (creative) text(g, tr("os.retrotech.shop.free"), sumX() + 8, msgY, Theme.OK, false, SUM_W - 16);
        else if (!enough) text(g, tr("os.retrotech.shop.poor"), sumX() + 8, msgY, Theme.BAD, false, SUM_W - 16);

        int[] b = checkoutRect();
        boolean result = System.currentTimeMillis() < resultUntil;
        boolean live = !cart.isEmpty() && System.currentTimeMillis() > waitingUntil;
        int bg = result ? Theme.BAD : live ? brand.color : Theme.CONTROL;
        if (live && !result && in(b[0], b[1], b[2], b[3], mx, my)) bg = Theme.mix(bg, 0xFF000000, 0.12F);
        rect(g, b[0], b[1], b[2], b[3], 2, bg);
        String label = result ? tr(resultCode == 2 ? "os.retrotech.shop.busy" : "os.retrotech.shop.fail") : tr("os.retrotech.shop.checkout");
        textCentered(g, label, b[0] + b[2] / 2, b[1] + 3, result || live ? Theme.WHITE : Theme.TEXT3, true, b[2] - 6);

        text(g, tr("os.retrotech.shop.note1"), sumX() + 2, noteY, Theme.TEXT3, false, SUM_W + 8);
        text(g, tr("os.retrotech.shop.note2"), sumX() + 2, noteY + 10, Theme.TEXT3, false, SUM_W + 8);
    }

    // ------------------------------------------------------------------ input
    protected void add(int id) {
        os.click();
        Catalog.Entry e = Catalog.get(id);
        int[] line = null;
        for (int[] l : cart) if (l[0] == id) line = l;
        boolean full = line != null ? line[1] >= Catalog.MAX_QTY : cart.size() >= Catalog.MAX_LINES;
        if (!full && line != null) line[1]++;
        else if (!full) cart.add(new int[] {id, 1});
        os.notify(this, title(), full ? tr("os.retrotech.shop.full") : tr("os.retrotech.shop.added", name(e) + (e.count() > 1 ? " ×" + e.count() : "")));
    }

    protected void go(View v) {
        os.click();
        if (view != v) viewAt = System.nanoTime();
        view = v;
        catScroll = 0;
        slide.reset();
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (view != View.CATALOG) return false;
        catScroll = Math.max(0, catScroll + (delta > 0 ? -1 : 1));
        return true;
    }

    protected boolean homeClick(int mx, int my) {
        int[] b = bannerButton();
        if (in(b[0], b[1], b[2], b[3], mx, my)) { add(shop.bannerEntry()); return true; }
        int x = CX;
        int[] cws = chipWidths();
        for (int c = 0; c < cws.length; c++) {
            int w = cws[c];
            if (in(x, CHIP_Y, w, 18, mx, my)) { filter = c; go(View.CATALOG); return true; }
            x += w + 6;
        }
        if (in(CX + cw() - 80, CARD_Y - 14, 80, 11, mx, my)) { filter = -1; go(View.CATALOG); return true; }
        int[] ids = shop.popular();
        for (int i = 0; i < cardCols() && i < ids.length; i++) {
            if (in(cardX(i), CARD_Y, cardW(), CARD_H, mx, my)) { add(ids[i]); return true; }
        }
        return false;
    }

    protected boolean catalogClick(int mx, int my) {
        int seg = Ui.segmentAt(CX, 24, cw(), 14, 5, mx, my);
        if (seg >= 0) { os.click(); filter = seg - 1; return true; }
        if (my < TILE_TOP) return false;
        int[] ids = shown();
        int tw = tileW();
        for (int i = 0; i < ids.length; i++) {
            int[] tp = tilePos(i);
            if (tp == null) continue;
            int x = tp[0], y = tp[1];
            if (in(x, y, tw, TILE_H, mx, my)) { add(ids[i]); return true; }
        }
        return false;
    }

    @Override
    public boolean click(int mx, int my) {
        int[] cp = cartPill();
        if (in(cp[0], cp[1], cp[2], cp[3], mx, my)) { go(View.CART); return true; }
        for (int k = 0; k < 4; k++) {
            if (in(4, NAV_Y - 2 + NAV_STEP * k, 52, NAV_STEP - 1, mx, my)) {
                if (k == 1) filter = -1;
                go(View.values()[k]);
                return true;
            }
        }
        switch (view) {
            case HOME -> {
                return homeClick(mx, my);
            }
            case CATALOG -> {
                return catalogClick(mx, my);
            }
            case ORDERS -> {
                return OrdersView.click(this, mx, my);
            }
            case CART -> {
                if (cart.isEmpty()) {
                    int[] b = emptyButton();
                    if (in(b[0], b[1], b[2], b[3], mx, my)) { filter = -1; go(View.CATALOG); return true; }
                }
                for (int i = 0; i < cart.size(); i++) {
                    int[] line = cart.get(i);
                    int sx = CX + listW() - 52, sy = 26 + i * ROW_H + 6;
                    if (in(sx, sy, 14, 13, mx, my)) {
                        os.click();
                        if (--line[1] <= 0) cart.remove(i);
                        return true;
                    }
                    if (in(sx + 30, sy, 14, 13, mx, my)) {
                        os.click();
                        line[1] = Math.min(Catalog.MAX_QTY, line[1] + 1);
                        return true;
                    }
                }
                for (int k = 0; k < 2 && !cart.isEmpty(); k++) {
                    int[] r = deliveryRect(k);
                    if (in(r[0], r[1], r[2], r[3], mx, my)) {
                        os.click();
                        if (System.currentTimeMillis() > waitingUntil) express = k == 1;    // пока заказ оформляется, выбор не меняется
                        return true;
                    }
                }
                int[] b = checkoutRect();
                if (in(b[0], b[1], b[2], b[3], mx, my) && !cart.isEmpty() && System.currentTimeMillis() > waitingUntil) {
                    os.click();
                    List<Integer> flat = new ArrayList<>();
                    for (int[] line : cart) {
                        flat.add(line[0]);
                        flat.add(line[1]);
                    }
                    waitingUntil = System.currentTimeMillis() + 3000;   // без ответа сервера кнопка оживёт сама
                    PacketDistributor.sendToServer(new ModNetwork.Checkout(os.pos, flat, express));
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public boolean back() {
        if (view == View.HOME) return false;
        go(View.HOME);
        return true;
    }

    public void checkoutResult(int code) {
        if (waitingUntil == 0) return;
        waitingUntil = 0;
        if (code == 0) {
            cart.clear();
            selectedOrder = -1;        // покажем самый новый заказ
            view = View.ORDERS;
            os.notify(this, tr("os.retrotech.order.placed"), tr(express ? "os.retrotech.order.placed3" : "os.retrotech.order.placed2"));
            express = false;
        } else {
            resultCode = code;
            resultUntil = System.currentTimeMillis() + 2500;
        }
    }

    // ---- доступ для экрана заказов
    OsScreen os() {
        return os;
    }

    public Brand brand() {
        return brand;
    }

    int shopIndex() {
        return shopIndex;
    }

    int selectedOrder() {
        return selectedOrder;
    }

    void selectOrder(int id) {
        selectedOrder = id;
    }

    void openCatalog() {
        filter = -1;
        go(View.CATALOG);
    }
}
