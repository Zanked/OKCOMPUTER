package com.retrotech.games.client;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.apps.ShopApp;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.delivery.Order;
import com.retrotech.games.RetroGames;
import com.retrotech.shop.Catalog;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;

/** Магазин игр: витрина листает игры на дисках, под ней — карточки остальных. Корзина, кошелёк, заказы и котик-курьер — те же, что у доставки еды. */
final class GamesApp extends ShopApp {
    private static final Brand BRAND = new Brand(0xFF6F54D9, GamesArt.TEX, new int[] {0xFF8062E2}, "games", Order.GAMES);
    /** Игры, которые уже продаются: программа на диске, товар, цвет под текстом витрины. */
    private record Game(String id, int goods, int color) {}

    private static final Game[] GAMES = {new Game(RetroGames.CAKES, RetroGames.GOODS_CAKES, 0xFF5C42BE), new Game(RetroGames.LIDS, RetroGames.GOODS_LIDS, 0xFF3C2E80),
            new Game(RetroGames.GRANNY, RetroGames.GOODS_GRANNY, 0xFF26685C), new Game(RetroGames.COURIER, RetroGames.GOODS_COURIER, 0xFF341C70),
            new Game(RetroGames.BOMBERS, RetroGames.GOODS_BOMBERS, 0xFF225C30), new Game(RetroGames.RACE, RetroGames.GOODS_RACE, 0xFF1E4C8C),
            new Game(RetroGames.TOWER, RetroGames.GOODS_TOWER, 0xFF8A3C78), new Game(RetroGames.PINBALL, RetroGames.GOODS_PINBALL, 0xFF2A2468)};
    private static final int[] ALL = Arrays.stream(GAMES).mapToInt(Game::goods).toArray();
    private static final Catalog.Shop SHOP = new Catalog.Shop("retrotech_games.shop.title", "", "", RetroGames.GOODS_CAKES, -1, List.of(new Catalog.Category("games", ALL)), ALL);
    private static final int TOP = 24, GAP = 6, ROW = 64;
    /** Сколько миллисекунд витрина показывает одну игру. */
    private static final long TURN = 6500;
    /** Игра на витрине: листается сама, пока её не выбрали точками или не держат на ней мышь. */
    private int shown = GAMES.length - 1;
    private long shownAt = System.currentTimeMillis();

    GamesApp(OsScreen os) {
        super(os, SHOP, BRAND);
    }

    // ------------------------------------------------------------------ главная
    /** Витрина ужимается вместе с окном, чтобы карточкам под ней всегда хватало места. */
    private int heroH() {
        return Math.max(68, Math.min(128, h - TOP - 107));
    }

    private int[] buyButton() {
        return new int[] {CX + 12, TOP + heroH() - 23, OsDraw.width(tr("os.retrotech.shop.add"), true) + 14 + Ui.priceWidth(price(shown).price(), true) + 14, 15};
    }

    private static Catalog.Entry price(int game) {
        return Catalog.get(GAMES[game].goods);
    }

    private static void image(GuiGraphics g, Sprite s, int x, int y, int w, int h, int u, int v) {
        blit(g, s.tex(), x, y, w, h, s.u() + u, s.v() + v, w, h, s.size(), s.size());
    }

    /** Кусок картинки по центру, если она шире места. */
    private static void cover(GuiGraphics g, Sprite s, int x, int y, int w, int h) {
        int cw = Math.min(w, s.w()), ch = Math.min(h, s.h());
        image(g, s, x + (w - cw) / 2, y + (h - ch) / 2, cw, ch, (s.w() - cw) / 2, (s.h() - ch) / 2);
    }

    /** Точки под витриной: левый край i-й. */
    private int dotX(int i) {
        return CX + cw() - 12 - (GAMES.length - i) * 11;
    }

    @Override
    protected void home(GuiGraphics g, int mx, int my) {
        int w = cw(), hh = heroH();
        long now = System.currentTimeMillis();
        boolean held = in(CX, TOP, w, hh, mx, my);
        if (held) shownAt = Math.max(shownAt, now - TURN / 2);
        else if (now - shownAt > TURN) show((shown + 1) % GAMES.length);
        Game game = GAMES[shown];
        Sprite hero = GamesArt.hero(shown), shade = GamesArt.SHADE[shown];
        int art = Math.min(w, hero.w());
        rect(g, CX, TOP, w, hh, 3, game.color);
        image(g, hero, CX + w - art, TOP, art, hh, hero.w() - art, Math.max(0, Math.min(hero.h() - hh, 118 - hh)));
        int sw = Math.min(w, shade.w());
        image(g, shade, CX, TOP, sw, hh, 0, 0);
        float in = Math.min(1, (now - shownAt) / 220F);
        if (in < 1) fill(g, CX, TOP, w, hh, Theme.alpha(game.color, (int) (255 * (1 - in))));
        roundCorners(g, CX, TOP, w, hh, Theme.BG);
        boolean roomy = hh >= 96;
        int tx = CX + 12, ty = TOP + (roomy ? 11 : 7);
        String key = "retrotech_games.shop." + game.id;
        text(g, tr(key + ".tag"), tx, ty, 0xFFFFD56A, true, 120);
        String[] name = tr(key + ".big").split("\n");
        if (roomy) {
            for (int i = 0; i < name.length; i++) textBig(g, name[i], tx, ty + 11 + i * 18, Theme.WHITE, 2, true, 150);
            text(g, tr(key + ".sub"), tx, ty + 13 + name.length * 18, 0xE6FFFFFF, false, 150);
        } else text(g, String.join(" ", name), tx, ty + 12, Theme.WHITE, true, 150);
        int[] b = buyButton();
        boolean over = in(b[0], b[1], b[2], b[3], mx, my);
        pill(g, b[0], b[1], b[2], b[3], over ? 0xFFEDE8FF : Theme.WHITE);
        text(g, tr("os.retrotech.shop.add"), b[0] + 9, b[1] + 4, BRAND.color(), true, 100);
        Ui.price(g, price(shown).price(), price(shown).currency(), b[0] + b[2] - 9 - Ui.priceWidth(price(shown).price(), true), b[1] + 3, 0xFF2B2440, true);
        int dy = TOP + hh - 13;
        pill(g, dotX(0) - 5, dy - 4, GAMES.length * 11 + 5, 13, 0x66201838);
        for (int i = 0; i < GAMES.length; i++) rect(g, dotX(i), dy, 5, 5, 2, i == shown ? Theme.WHITE : in(dotX(i) - 3, dy - 4, 11, 13, mx, my) ? 0xC0FFFFFF : 0x70FFFFFF);

        text(g, tr("retrotech_games.shop.more"), CX, TOP + hh + 8, Theme.TEXT, true, 200);
        for (int i = 0; i < cards(); i++) card(g, i, mx, my);
    }

    /** Сколько карточек помещается под витриной: картинка у них не шире 132. */
    private int cards() {
        return Math.min(GAMES.length - 1, Math.max(2, (cw() + GAP + 137) / 138));
    }

    /** Игры, которые идут за той, что на витрине. */
    private int after(int i) {
        return (shown + 1 + i) % GAMES.length;
    }

    /** Место i-й карточки: x, y, ширина, высота. */
    private int[] place(int i) {
        int n = cards(), w = cw() + GAP, x = i * w / n, y = TOP + heroH() + 20;
        return new int[] {CX + x, y, (i + 1) * w / n - x - GAP, Math.min(58, h - y - 24) + 16};
    }

    private void show(int game) {
        shown = game;
        shownAt = System.currentTimeMillis();
    }

    /** Карточка ещё одной игры: кадр и название; нажали — она на витрине. */
    private void card(GuiGraphics g, int i, int mx, int my) {
        int[] q = place(i);
        int x = q[0], y = q[1], w = q[2], ch = q[3], ph = ch - 16, game = after(i);
        float hv = Anim.hover(x, y, 60 + i, in(x, y, w, ch, mx, my));
        rect(g, x, y, w, ch, 3, Theme.mix(Theme.CARD, BRAND.color(), 0.05F * hv));
        fill(g, x, y, w, ph, GAMES[game].color);
        cover(g, GamesArt.cover(game), x, y, w, ph);
        fill(g, x, y, w, ph, Theme.alpha(0xFF2B2440, (int) (36 * (1 - hv))));
        roundCorners(g, x, y, w, ch, Theme.BG);
        outline(g, x, y, w, ch, 3, Theme.mix(Theme.dark ? 0x14FFFFFF : 0x12000000, Theme.alpha(BRAND.color(), 0x80), hv));
        textCentered(g, tr("retrotech_games." + GAMES[game].id + ".name"), x + w / 2, y + ph + 5, hv > 0.5F ? Theme.TEXT : Theme.TEXT2, false, w - 4);
    }

    @Override
    protected boolean homeClick(int mx, int my) {
        int dy = TOP + heroH() - 17;
        for (int i = 0; i < GAMES.length; i++) if (in(dotX(i) - 3, dy, 11, 13, mx, my)) {
            show(i);
            return true;
        }
        for (int i = 0; i < cards(); i++) {
            int[] q = place(i);
            if (!in(q[0], q[1], q[2], q[3], mx, my)) continue;
            show(after(i));
            return true;
        }
        if (!in(CX, TOP, cw(), heroH(), mx, my)) return false;
        add(GAMES[shown].goods);
        return true;
    }

    // ------------------------------------------------------------------ каталог
    private int rows() {
        return Math.max(1, (h - TOP - 4) / ROW);
    }

    @Override
    protected void catalog(GuiGraphics g, int mx, int my) {
        int n = GAMES.length;
        int s = slide(ROW, n - rows());
        if (my < TOP) my = -999;
        clip(g, CX - 2, TOP, cw() + 4, h - TOP);
        for (int k = s / ROW; k < n && TOP + k * ROW - s < h; k++) row(g, k, TOP + k * ROW - s, mx, my);
        unclip(g);
    }

    private int[] plusButton(int y) {
        return new int[] {CX + cw() - 24, y + 22, 15, 15};
    }

    private void row(GuiGraphics g, int i, int y, int mx, int my) {
        int w = cw(), rh = ROW - 4, pw = Math.min(96, w / 3);
        boolean over = in(CX, y, w, rh, mx, my);
        String id = GAMES[i].id, key = "retrotech_games.shop." + id;
        float hv = Anim.hover(CX, i, 70, over);
        rect(g, CX, y, w, rh, 3, Theme.mix(Theme.CARD, BRAND.color(), 0.05F * hv));
        cover(g, GamesArt.thumb(i), CX + 2, y + 2, pw, rh - 4);
        outline(g, CX, y, w, rh, 3, Theme.mix(Theme.dark ? 0x14FFFFFF : 0x12000000, Theme.alpha(BRAND.color(), 0x80), hv));
        int tx = CX + pw + 10, tw = w - pw - 16;
        text(g, tr("retrotech_games." + id + ".name"), tx, y + 8, Theme.TEXT, true, tw);
        String[] info = tr(key + ".info").split("\n");
        for (int k = 0; k < info.length; k++) text(g, info[k], tx, y + 20 + k * 10, Theme.TEXT2, false, tw - 26);
        Ui.price(g, price(i).price(), price(i).currency(), tx, y + rh - 14, Theme.TEXT, true);
        int[] b = plusButton(y);
        boolean plus = in(b[0], b[1], b[2], b[3], mx, my);
        rect(g, b[0], b[1], b[2], b[3], 3, plus ? Theme.mix(BRAND.color(), 0xFF000000, 0.15F) : BRAND.color());
        glyph(g, OsAtlas.G_PLUS, b[0] + 4, b[1] + 4, Theme.WHITE);
    }

    @Override
    protected boolean catalogClick(int mx, int my) {
        if (my < TOP) return false;
        for (int k = 0; k < GAMES.length; k++) if (in(CX, TOP + k * ROW - slid(), cw(), ROW - 4, mx, my)) {
            add(GAMES[k].goods);
            return true;
        }
        return false;
    }
}
