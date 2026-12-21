package com.retrotech.games.client;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.SpriteBatch;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.ShopApp;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.delivery.Order;
import com.retrotech.games.RetroGames;
import com.retrotech.shop.Catalog;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Магазин игр: витрина с игрой и карточки «скоро». Корзина, кошелёк, заказы и котик-курьер — те же, что у доставки еды. */
final class GamesApp extends ShopApp {
    private static final Brand BRAND = new Brand(0xFF6F54D9, GamesArt.TEX, new int[] {0xFF8062E2}, "games", Order.GAMES);
    private static final Catalog.Shop SHOP = new Catalog.Shop("retrotech_games.shop.title", "", "", RetroGames.GOODS_CAKES, -1,
            List.of(new Catalog.Category("games", new int[] {RetroGames.GOODS_CAKES})), new int[] {RetroGames.GOODS_CAKES});
    private static final int TOP = 24, HERO = 0xFF5C42BE, GAP = 6, ROW = 64;
    private static final String[] SOON = {"lids", "granny", "courier", "race"};

    GamesApp(OsScreen os) {
        super(os, SHOP, BRAND);
    }

    // ------------------------------------------------------------------ главная
    /** Витрина ужимается вместе с окном, чтобы карточкам под ней всегда хватало места. */
    private int heroH() {
        return Math.max(68, Math.min(GamesArt.HERO.h(), h - TOP - 107));
    }

    private int[] buyButton() {
        return new int[] {CX + 12, TOP + heroH() - 23, OsDraw.width(tr("os.retrotech.shop.add"), true) + 14 + Ui.priceWidth(price().price(), true) + 14, 15};
    }

    private static Catalog.Entry price() {
        return Catalog.get(RetroGames.GOODS_CAKES);
    }

    private static void image(GuiGraphics g, Sprite s, int x, int y, int w, int h, int u, int v) {
        SpriteBatch.add(g, s.tex(), s.size(), s.size(), x, y, w, h, s.u() + u, s.v() + v, w, h, OsDraw.faded(0xFFFFFFFF));
    }

    /** Кусок картинки по центру, если она шире места. */
    private static void cover(GuiGraphics g, Sprite s, int x, int y, int w, int h) {
        int cw = Math.min(w, s.w()), ch = Math.min(h, s.h());
        image(g, s, x + (w - cw) / 2, y + (h - ch) / 2, cw, ch, (s.w() - cw) / 2, (s.h() - ch) / 2);
    }

    @Override
    protected void home(GuiGraphics g, int mx, int my) {
        int w = cw(), hh = heroH(), art = Math.min(w, GamesArt.HERO.w());
        rect(g, CX, TOP, w, hh, 3, HERO);
        image(g, GamesArt.HERO, CX + w - art, TOP, art, hh, GamesArt.HERO.w() - art, Math.max(0, Math.min(GamesArt.HERO.h() - hh, 118 - hh)));
        int sw = Math.min(w, GamesArt.SHADE.w());
        for (int y = 0; y < hh; y += 4) image(g, GamesArt.SHADE, CX, TOP + y, sw, Math.min(4, hh - y), 0, 0);
        roundCorners(g, CX, TOP, w, hh, Theme.BG);
        boolean roomy = hh >= 96;
        int tx = CX + 12, ty = TOP + (roomy ? 11 : 7);
        text(g, tr("retrotech_games.shop.new"), tx, ty, 0xFFFFD56A, true, 120);
        String[] name = tr("retrotech_games.shop.cakes.big").split("\n");
        if (roomy) {
            for (int i = 0; i < name.length; i++) textBig(g, name[i], tx, ty + 11 + i * 18, Theme.WHITE, 2, true, 140);
            text(g, tr("retrotech_games.shop.cakes.sub"), tx, ty + 13 + name.length * 18, 0xE6FFFFFF, false, 150);
        } else text(g, String.join(" ", name), tx, ty + 12, Theme.WHITE, true, 150);
        int[] b = buyButton();
        boolean over = in(b[0], b[1], b[2], b[3], mx, my);
        pill(g, b[0], b[1], b[2], b[3], over ? 0xFFEDE8FF : Theme.WHITE);
        text(g, tr("os.retrotech.shop.add"), b[0] + 9, b[1] + 4, BRAND.color(), true, 100);
        Ui.price(g, price().price(), price().currency(), b[0] + b[2] - 9 - Ui.priceWidth(price().price(), true), b[1] + 3, 0xFF2B2440, true);

        int y = TOP + hh + 8;
        text(g, tr("retrotech_games.shop.soon"), CX, y, Theme.TEXT, true, 200);
        int cw = (w - 3 * GAP) / 4, extra = w - 4 * cw - 3 * GAP;
        for (int i = 0; i < 4; i++) soon(g, i, CX + i * (cw + GAP) + Math.min(i, extra), y + 12, cw, mx, my);
    }

    /** Карточка будущей игры: кадр, название и пометка «скоро». */
    private void soon(GuiGraphics g, int i, int x, int y, int w, int mx, int my) {
        int ph = Math.min(56, h - y - 8 - 16), ch = ph + 16;
        float hv = Anim.hover(x, y, 60 + i, in(x, y, w, ch, mx, my));
        rect(g, x, y, w, ch, 3, Theme.mix(Theme.CARD, BRAND.color(), 0.05F * hv));
        fill(g, x, y, w, ph, 0xFF2B2440);
        cover(g, GamesArt.SOON[i], x, y, w, ph);
        fill(g, x, y, w, ph, Theme.alpha(0xFF2B2440, (int) (70 * (1 - hv))));
        roundCorners(g, x, y, w, ch, Theme.BG);
        outline(g, x, y, w, ch, 3, Theme.dark ? 0x14FFFFFF : 0x12000000);
        textCentered(g, tr("retrotech_games.shop." + SOON[i]), x + w / 2, y + ph + 5, Theme.TEXT2, false, w - 2);
    }

    @Override
    protected boolean homeClick(int mx, int my) {
        int[] b = buyButton();
        if (!in(b[0], b[1], b[2], b[3], mx, my) && !in(CX, TOP, cw(), heroH(), mx, my)) return false;
        add(RetroGames.GOODS_CAKES);
        return true;
    }

    // ------------------------------------------------------------------ каталог
    private int rows() {
        return Math.max(1, (h - TOP - 4) / ROW);
    }

    @Override
    protected void catalog(GuiGraphics g, int mx, int my) {
        int n = 1 + SOON.length;
        catScroll = Math.max(0, Math.min(catScroll, n - rows()));
        for (int k = 0; k < rows() && k + catScroll < n; k++) row(g, k + catScroll, TOP + k * ROW, mx, my);
    }

    private int[] plusButton(int y) {
        return new int[] {CX + cw() - 24, y + 22, 15, 15};
    }

    private void row(GuiGraphics g, int i, int y, int mx, int my) {
        int w = cw(), rh = ROW - 4, pw = Math.min(GamesArt.THUMB.w(), w / 3);
        boolean sale = i == 0, over = sale && in(CX, y, w, rh, mx, my);
        float hv = Anim.hover(CX, y, 70, over);
        rect(g, CX, y, w, rh, 3, Theme.mix(Theme.CARD, BRAND.color(), 0.05F * hv));
        cover(g, sale ? GamesArt.THUMB : GamesArt.SOON[i - 1], CX + 2, y + 2, pw, rh - 4);
        if (!sale) fill(g, CX + 2, y + 2, pw, rh - 4, 0x502B2440);
        outline(g, CX, y, w, rh, 3, Theme.mix(Theme.dark ? 0x14FFFFFF : 0x12000000, Theme.alpha(BRAND.color(), 0x80), hv));
        int tx = CX + pw + 10, tw = w - pw - 16;
        text(g, tr(sale ? "retrotech_games.cakes.name" : "retrotech_games.shop." + SOON[i - 1]), tx, y + 8, sale ? Theme.TEXT : Theme.TEXT2, true, tw);
        String[] info = tr("retrotech_games.shop." + (sale ? "cakes" : SOON[i - 1]) + ".info").split("\n");
        for (int k = 0; k < info.length; k++) text(g, info[k], tx, y + 20 + k * 10, Theme.TEXT2, false, tw - (sale ? 26 : 0));
        if (sale) {
            Ui.price(g, price().price(), price().currency(), tx, y + rh - 14, Theme.TEXT, true);
            int[] b = plusButton(y);
            boolean plus = in(b[0], b[1], b[2], b[3], mx, my);
            rect(g, b[0], b[1], b[2], b[3], 3, plus ? Theme.mix(BRAND.color(), 0xFF000000, 0.15F) : BRAND.color());
            glyph(g, OsAtlas.G_PLUS, b[0] + 4, b[1] + 4, Theme.WHITE);
        } else text(g, tr("retrotech_games.shop.wait"), tx, y + rh - 13, BRAND.color(), true, tw);
    }

    @Override
    protected boolean catalogClick(int mx, int my) {
        if (catScroll > 0 || !in(CX, TOP, cw(), ROW - 4, mx, my)) return false;
        add(RetroGames.GOODS_CAKES);
        return true;
    }
}
