package com.retrotech.client.os.apps;

import static com.retrotech.client.os.OsDraw.*;

import com.mojang.blaze3d.platform.InputConstants;
import com.retrotech.apps.AppData;
import com.retrotech.chat.ChatData;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.chat.ClientChat;
import com.retrotech.client.chat.Faces;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.OsApp;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.OsScreen;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.Ui;
import com.retrotech.client.os.WeatherModel;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.money.Dollars;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Items;

/**
 * Банк «Изумруд»: счёт в изумрудах на сервере. Карта с балансом, операции по дням, тёмная панель с подробностями
 * и стадиями перевода, переводы игрокам, копилка с процентами каждое игровое утро. Покупки в доставке
 * оплачиваются с карты, если в инвентаре не хватает изумрудов.
 */
public final class BankApp implements OsApp {
    static final int GREEN = 0xFF10B26C, GREEN_DARK = 0xFF0A7A4A, PANEL = 0xFF1C1C21, PANEL2 = 0xFF2A2A31, LIME = 0xFFC8F25A;
    private static final int SIDE = 104, DETAIL = 150, TOP = 26;

    private final OsScreen os;
    private int w = 452, h = 272;

    private record Hit(int x, int y, int w, int h, Runnable action) {}

    private final List<Hit> hits = new ArrayList<>(), topHits = new ArrayList<>();

    private enum Page { HOME, SEND, SAVINGS, HISTORY }

    private Page page = Page.HOME;
    private long pageAt = System.nanoTime();
    private AppData.Txn detail;
    private long detailAt;
    private float scroll, scrollTarget;
    private int maxScroll, historyFilter;
    private long lastFrame = System.nanoTime();

    /** Окно суммы: какое действие (AppData.B_*) или −1. */
    private int dialog = -1;
    private long dialogAt;
    private final TextField amount = new TextField(9);
    private int sentOp = -1;
    private long sentAt;

    // переводы
    private UUID sendTo;
    private final TextField sendAmount = new TextField(9), sendNote = new TextField(AppData.MAX_NOTE);

    public BankApp(OsScreen os) {
        this.os = os;
    }

    @Override public String title() { return tr("os.retrotech.app.bank"); }
    @Override public int width() { return w; }
    @Override public int height() { return h; }
    @Override public void setSize(int w, int h) { this.w = w; this.h = h; }
    @Override public int defaultWidth() { return 452; }
    @Override public int defaultHeight() { return 272; }
    @Override public int minWidth() { return 300; }
    @Override public int minHeight() { return 200; }

    @Override
    public void opened() {
        ClientApps.bankOp(AppData.B_SYNC, 0, null, "", os.pos);
        pageAt = System.nanoTime();
    }

    private boolean side() {
        return w >= 380;
    }

    private int x0() {
        return side() ? SIDE : 0;
    }

    /** Ширина основной части (панель подробностей в широком окне стоит справа). */
    private int mainW() {
        return w - x0() - (detail != null && w >= 440 ? DETAIL : 0);
    }

    // ================================================================== числа и подписи
    private static boolean usd() {
        return Dollars.on();
    }

    static String money(long n) {
        if (usd()) return Dollars.text(n);
        String s = Long.toString(Math.abs(n));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (i > 0 && (s.length() - i) % 3 == 0) out.append(' ');
            out.append(s.charAt(i));
        }
        return (n < 0 ? "−" : "") + out;
    }

    private static boolean plus(AppData.Txn t) {
        return t.kind() == AppData.DEPOSIT || t.kind() == AppData.RECEIVE || t.kind() == AppData.INTEREST || t.kind() == AppData.FROM_SAVINGS || t.kind() == AppData.SALE;
    }

    private static Sprite icon(AppData.Txn t) {
        return switch (t.kind()) {
            case AppData.DEPOSIT -> OsAtlas.G_IN;
            case AppData.WITHDRAW -> OsAtlas.G_OUT;
            case AppData.SEND -> OsAtlas.G_SEND;
            case AppData.RECEIVE -> OsAtlas.G_SWAP;
            case AppData.INTEREST -> OsAtlas.G_PERCENT;
            case AppData.SHOP, AppData.SALE -> OsAtlas.G_BAG;
            default -> OsAtlas.G_PIGGY;
        };
    }

    private static String titleOf(AppData.Txn t) {
        return switch (t.kind()) {
            case AppData.DEPOSIT -> tr("os.retrotech.bank.t.deposit");
            case AppData.WITHDRAW -> tr("os.retrotech.bank.t.withdraw");
            case AppData.SEND -> tr("os.retrotech.bank.t.send", t.otherName());
            case AppData.RECEIVE -> tr("os.retrotech.bank.t.receive", t.otherName());
            case AppData.INTEREST -> tr("os.retrotech.bank.t.interest");
            case AppData.SHOP -> tr("os.retrotech.bank.t.shop");
            case AppData.SALE -> tr("os.retrotech.bank.t.sale");
            case AppData.TO_SAVINGS -> tr("os.retrotech.bank.t.to_savings");
            default -> tr("os.retrotech.bank.t.from_savings");
        };
    }

    private static String subOf(AppData.Txn t) {
        if (usd() && t.note() != null && !t.note().isEmpty()) return t.note();
        if ((t.kind() == AppData.SEND || t.kind() == AppData.RECEIVE) && t.note() != null && !t.note().isEmpty()) return t.note();
        return switch (t.kind()) {
            case AppData.DEPOSIT -> tr("os.retrotech.bank.s.deposit");
            case AppData.WITHDRAW -> tr("os.retrotech.bank.s.withdraw");
            case AppData.SEND, AppData.RECEIVE -> tr("os.retrotech.bank.s.transfer");
            case AppData.INTEREST, AppData.TO_SAVINGS, AppData.FROM_SAVINGS -> tr("os.retrotech.bank.s.savings");
            default -> tr("os.retrotech.bank.s.shop");
        };
    }

    private static String dayLabel(long day, long today) {
        if (day == today) return tr("os.retrotech.bank.today");
        if (day == today - 1) return tr("os.retrotech.bank.yesterday");
        return tr("os.retrotech.bank.day_n", day);
    }

    private static long emeraldsInInventory() {
        var p = Minecraft.getInstance().player;
        return p != null ? p.getInventory().countItem(Items.EMERALD) : 0;
    }

    // ================================================================== отрисовка
    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hits.clear();
        topHits.clear();
        long now = System.nanoTime();
        float dt = Math.min(0.1F, (now - lastFrame) / 1e9F);
        lastFrame = now;
        scroll += (scrollTarget - scroll) * (1 - (float) Math.exp(-dt * 16));
        AppData.Bank bank = ClientApps.bank();
        if (detail != null) {                                           // подробности обновляются вместе со счётом
            for (AppData.Txn t : bank.txns()) if (t.id() == detail.id()) detail = t;
        }
        fill(g, 0, 0, w, h, Theme.BG);
        int x0 = x0(), mw = mainW();
        int contentH = switch (page) {
            case HOME -> home(g, bank, x0, mw, mx, my);
            case SEND -> send(g, bank, x0, mw, mx, my);
            case SAVINGS -> savings(g, bank, x0, mw, mx, my);
            case HISTORY -> history(g, bank, x0, mw, mx, my);
        };
        maxScroll = Math.max(0, contentH - h + 6);
        if (scrollTarget > maxScroll) scrollTarget = maxScroll;
        Ui.fadeIn(g, x0, 0, mw, h, pageAt, Theme.BG);
        header(g, bank, x0, mw, mx, my);
        if (side()) sidebar(g, bank, mx, my);
        if (detail != null) detailPanel(g, bank, mx, my);
        if (!ClientApps.bankSynced()) {
            textCentered(g, tr("os.retrotech.bank.loading"), x0 + mw / 2, h / 2, Theme.TEXT3, false, mw - 20);
        }
        if (dialog >= 0) dialog(g, bank, mx, my);
    }

    private void header(GuiGraphics g, AppData.Bank bank, int x0, int mw, int mx, int my) {
        fill(g, x0, 0, mw, TOP, Theme.BG);
        if (scroll > 1) fill(g, x0, TOP - 1, mw, 1, Theme.SEP);
        int tx = side() ? x0 + 12 : x0 + 50;
        String t = tr("os.retrotech.bank.page." + page.name().toLowerCase(java.util.Locale.ROOT));
        text(g, t, tx, 9, Theme.TEXT, true, mw - (tx - x0) - 70);
        if (!side()) {                                                  // узкое окно: страницы — кнопками вверху справа
            Page[] ps = Page.values();
            Sprite[] ic = {OsAtlas.G_WALLET, OsAtlas.G_SWAP, OsAtlas.G_PIGGY, OsAtlas.G_LIST};
            int bx = x0 + mw - 4 - ps.length * 17;
            for (int i = 0; i < ps.length; i++) {
                int x = bx + i * 17;
                boolean on = page == ps[i];
                if (on) rect(g, x, 5, 15, 15, 4, Theme.alpha(GREEN, 0x30));
                Ui.iconButton(g, ic[i], x, 5, 15, on ? GREEN : Theme.TEXT2, in(x, 5, 15, 15, mx, my));
                Page p = ps[i];
                hits.add(new Hit(x, 5, 15, 15, () -> go(p)));
            }
        }
    }

    // ---- боковая панель
    private void sidebar(GuiGraphics g, AppData.Bank bank, int mx, int my) {
        rect(g, 0, 0, SIDE, h, winR, Theme.SIDEBAR, TL | BL);
        fill(g, SIDE - 1, 0, 1, h, Theme.SEP);
        // логотип: изумруд и название
        Ui.coin(g, 11, 26);
        text(g, tr("os.retrotech.bank.brand"), 27, 27, Theme.TEXT, true, SIDE - 32);
        Page[] ps = Page.values();
        Sprite[] ic = {OsAtlas.G_WALLET, OsAtlas.G_SWAP, OsAtlas.G_PIGGY, OsAtlas.G_LIST};
        for (int i = 0; i < ps.length; i++) {
            int y = 46 + i * 17;
            boolean on = page == ps[i], over = in(6, y, SIDE - 12, 15, mx, my);
            float s = Anim.to(Anim.key(i, y, 140), on, 1.6F), hv = Anim.hover(6, y, 141, over && !on);
            if (hv > 0.02F) rect(g, 6, y, SIDE - 12, 15, 4, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
            if (s > 0.02F) rect(g, 6, y, SIDE - 12, 15, 4, Theme.alpha(GREEN, (int) (0xFF * s)));
            glyph(g, ic[i], 12, y + (15 - ic[i].h()) / 2, Theme.mix(Theme.TEXT2, Theme.WHITE, s));
            int pend = 0;
            if (ps[i] == Page.SEND) for (AppData.Txn t : bank.txns()) if (t.kind() == AppData.SEND && t.stage() < AppData.ST_DONE) pend++;
            text(g, tr("os.retrotech.bank.page." + ps[i].name().toLowerCase(java.util.Locale.ROOT)), 25, Ui.ty(y, 15), Theme.mix(Theme.TEXT, Theme.WHITE, s), on,
                    SIDE - 34 - (pend > 0 ? 14 : 0));
            if (pend > 0) Ui.counter(g, SIDE - 15, y + 3, pend, on ? Theme.WHITE : GREEN, on ? GREEN : Theme.WHITE);
            Page p = ps[i];
            hits.add(new Hit(6, y, SIDE - 12, 15, () -> go(p)));
        }
        // кто вошёл
        int by = h - 34;
        fill(g, 10, by - 6, SIDE - 20, 1, Theme.SEP);
        var p = Minecraft.getInstance().player;
        if (p != null) {
            disc(g, 9, by + 1, 18, Theme.CONTROL);
            OsDraw.playerFace(g, p.getSkin(), 12, by + 4, 12);
            text(g, p.getGameProfile().getName(), 31, by + 1, Theme.TEXT, true, SIDE - 38);
        }
        text(g, "•• " + (bank.card() > 0 ? bank.card() : "····"), 31, by + 11, Theme.TEXT3, false, SIDE - 38);
    }

    private void go(Page p) {
        if (page == p) return;
        os.click();
        page = p;
        pageAt = System.nanoTime();
        scroll = scrollTarget = 0;
    }

    // ---- главная: карты, кнопки, операции по дням
    private int home(GuiGraphics g, AppData.Bank bank, int x0, int mw, int mx, int my) {
        int pad = 12, x = x0 + pad, cw = mw - pad * 2;
        int y = TOP + 6 - Math.round(scroll);
        // полоса карт на сером фоне (как в референсе)
        int stripH = 104;
        fill(g, x0, y - 4, mw, stripH, Theme.BG2);
        int big = Math.min(156, cw - (cw >= 300 ? 2 * 74 + 12 : 0));
        if (cw < 300) big = cw;
        bankCard(g, x, y + 6, big, 88, bank);
        if (cw >= 300) {
            int sx = x + big + 6;
            int sw = (x + cw - sx - 6) / 2;
            miniCard(g, sx, y + 6, sw, 88, OsAtlas.G_PIGGY, tr("os.retrotech.bank.savings"), money(bank.savings()),
                    tr("os.retrotech.bank.rate_short", AppData.INTEREST_PCT), in(sx, y + 6, sw, 88, mx, my) && my >= TOP);
            hitIn(sx, y + 6, sw, 88, () -> go(Page.SAVINGS));
            int ix = sx + sw + 6;
            if (usd()) {                                                // наличные — дело банкомата, здесь — на что уходят деньги
                long[] days = ClientApps.spent(bank);
                miniCard(g, ix, y + 6, sw, 88, OsAtlas.G_BAG, tr("os.retrotech.bank.week"), Dollars.tight(java.util.Arrays.stream(days).sum()), "", false);
                Ui.days(g, ix + 8, y + 64, sw - 16, 22, days, GREEN);
            } else miniCard(g, ix, y + 6, sw, 88, OsAtlas.G_BAG, tr("os.retrotech.bank.pocket"), money(emeraldsInInventory()),
                    tr("os.retrotech.bank.pocket_sub"), false);
        }
        y += stripH + 6;
        // действия
        String[] labels = usd() ? new String[] {tr("os.retrotech.bank.a.send"), tr("os.retrotech.bank.t.to_savings")}
                : new String[] {tr("os.retrotech.bank.a.deposit"), tr("os.retrotech.bank.a.withdraw"), tr("os.retrotech.bank.a.send")};
        Sprite[] icons = usd() ? new Sprite[] {OsAtlas.G_SEND, OsAtlas.G_PIGGY} : new Sprite[] {OsAtlas.G_IN, OsAtlas.G_OUT, OsAtlas.G_SEND};
        int bx = x;
        for (int i = 0; i < labels.length; i++) {
            int bw = Ui.buttonWidth(labels[i], icons[i]);
            if (bx + bw > x + cw) break;
            boolean over = in(bx, y, bw, Ui.BTN_H, mx, my) && my >= TOP;
            Ui.button(g, bx, y, labels[i], icons[i], i == 0, GREEN, over);
            int k = i;
            hitIn(bx, y, bw, Ui.BTN_H, () -> {
                if (usd()) {
                    go(k == 0 ? Page.SEND : Page.SAVINGS);
                    if (k == 1) openDialog(AppData.B_TO_SAVINGS);
                } else if (k == 2) go(Page.SEND);
                else openDialog(k == 0 ? AppData.B_DEPOSIT : AppData.B_WITHDRAW);
            });
            bx += bw + 6;
        }
        if (usd()) {
            String s = tr("os.retrotech.bank.atm");
            int room = x + cw - bx - 4;
            if (OsDraw.width(s, false) <= room) textRight(g, s, x + cw, y + 3, Theme.TEXT3, false, room);
        } else if (sentOp == AppData.B_DEPOSIT || sentOp == AppData.B_WITHDRAW) result(g, sentOp, bx + 2, y + 3, x + cw - bx - 2);
        y += Ui.BTN_H + 10;
        // операции по дням
        List<AppData.Txn> list = bank.txns();
        if (list.isEmpty()) {
            glyph(g, OsAtlas.G_CARD, x + cw / 2 - 9, y + 14, Theme.TEXT3, 2);
            textCentered(g, tr("os.retrotech.bank.empty"), x + cw / 2, y + 34, Theme.TEXT2, false, cw - 10);
            return y + 60 + Math.round(scroll);
        }
        return txnList(g, list, bank.day(), x0, x, y, cw, mx, my, 40) + Math.round(scroll);
    }

    /** Список операций с заголовками дней; возвращает низ. */
    private int txnList(GuiGraphics g, List<AppData.Txn> list, long today, int x0, int x, int y, int cw, int mx, int my, int max) {
        long lastDay = Long.MIN_VALUE;
        int shown = 0;
        for (AppData.Txn t : list) {
            if (shown++ >= max) break;
            if (t.day() != lastDay) {
                lastDay = t.day();
                y += 4;
                text(g, dayLabel(t.day(), today), x, y, Theme.TEXT, true, cw);
                y += 14;
            }
            int rh = 26;
            if (y + rh > TOP && y < h) {
                boolean sel = detail != null && detail.id() == t.id();
                boolean over = in(x0, y, cw + (x - x0) * 2, rh, mx, my) && my >= TOP;
                float hv = Anim.hover(x0, y, 142, over && !sel);
                if (sel) fill(g, x0, y, cw + (x - x0) * 2, rh, GREEN);
                else if (hv > 0.02F) fill(g, x0, y, cw + (x - x0) * 2, rh, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
                int fg = sel ? Theme.WHITE : Theme.TEXT, fg2 = sel ? 0xCCFFFFFF : Theme.TEXT3;
                if (cw >= 260) text(g, WeatherModel.clockAt(t.tod()), x, y + 9, fg2, false, 38);
                int ix = x + (cw >= 260 ? 44 : 0);
                disc(g, ix, y + 4, 18, sel ? Theme.WHITE : Theme.CONTROL);
                Sprite ic = icon(t);
                glyph(g, ic, ix + 9 - ic.w() / 2, y + 13 - ic.h() / 2, sel ? GREEN : Theme.TEXT2);
                String amt = (plus(t) ? "+" : "−") + money(t.amount());
                int aw = OsDraw.width(amt, true) + 12;
                int tx = ix + 24, tw = x + cw - aw - tx - 4;
                text(g, titleOf(t), tx, y + 4, fg, true, tw);
                text(g, subOf(t), tx, y + 14, fg2, false, tw);
                int ac = sel ? Theme.WHITE : plus(t) ? GREEN : Theme.TEXT;
                textRight(g, amt, x + cw - (usd() ? 0 : 12), y + 4, ac, true, aw);
                if (!usd()) sprite(g, Ui.currency(2), x + cw - 10, y + 3);
                if (t.kind() == AppData.SEND && t.stage() < AppData.ST_DONE) {
                    float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 2e8);
                    textRight(g, tr(t.stage() == AppData.ST_SENT ? "os.retrotech.bank.st.sent" : "os.retrotech.bank.st.pending"), x + cw, y + 14,
                            sel ? Theme.WHITE : Theme.mix(Theme.TEXT3, GREEN, pulse), false, aw + 30);
                } else {
                    textRight(g, money(t.balance()), x + cw, y + 14, fg2, false, aw + 30);
                }
                AppData.Txn tt = t;
                hitIn(x0, y, cw + (x - x0) * 2, rh, () -> openDetail(tt));
            }
            y += rh;
        }
        return y + 8;
    }

    private void openDetail(AppData.Txn t) {
        os.click();
        if (detail != null && detail.id() == t.id()) {
            detail = null;
            return;
        }
        detail = t;
        detailAt = System.nanoTime();
    }

    /** Большая карта «Изумруд»: зелёный градиент, узор, чип, баланс. */
    private void bankCard(GuiGraphics g, int x, int y, int cw, int ch, AppData.Bank bank) {
        shadow(g, x, y, cw, ch, 6, Theme.dark ? 0x60 : 0x2A);
        int bands = 6;
        for (int i = 0; i < bands; i++) {
            int by = y + i * ch / bands, bh = (i + 1) * ch / bands - i * ch / bands;
            int c = Theme.mix(0xFF19C47E, 0xFF0B7A4B, i / (float) (bands - 1));
            if (i == 0) rect(g, x, by, cw, bh, 7, c, TL | TR);
            else if (i == bands - 1) rect(g, x, by, cw, bh, 7, c, BL | BR);
            else fill(g, x, by, cw, bh, c);
        }
        // узор: дуга, как на референсе
        int r = ch - 10, ccx = x + cw - 18, ccy = y + 22;
        for (int k = 0; k < 40; k++) {
            double a = Math.PI * (0.5 + k / 40.0);
            int px = ccx + (int) Math.round(Math.cos(a) * r * 0.55), py = ccy + (int) Math.round(Math.sin(a) * r * 0.55);
            if (px > x + 4 && px < x + cw - 4 && py > y + 2 && py < y + ch - 26) fill(g, px, py, 3, 3, 0x1FFFFFFF);
        }
        glyph(g, OsAtlas.G_CARD, x + 8, y + 7, 0xCCFFFFFF);
        text(g, tr("os.retrotech.bank.card_kind"), x + 20, y + 7, 0xE6FFFFFF, false, cw - 50);
        // чип
        rect(g, x + 9, y + 24, 14, 10, 2, 0xFFFFD36A);
        fill(g, x + 13, y + 24, 1, 10, 0xFFE0A830);
        fill(g, x + 9, y + 28, 14, 1, 0xFFE0A830);
        // нижняя тёмная полоса с балансом
        rect(g, x, y + ch - 24, cw, 24, 7, 0x59000000, BL | BR);
        if (usd()) {                                                  // сумма с центами длиннее: ей вся ширина карты
            Ui.sum(g, money(bank.balance()), x + 8, y + ch - 46, Theme.WHITE, 2, true, cw - 14);
            text(g, tr("os.retrotech.bank.ph.balance"), x + 8, y + ch - 15, 0xB3FFFFFF, false, cw - 66);
        } else {
            sprite(g, Ui.currency(2), x + 8, y + ch - 18);
            textBig(g, money(bank.balance()), x + 24, y + ch - 19, Theme.WHITE, 2, true, cw - 80);
        }
        textRight(g, "•• " + (bank.card() > 0 ? bank.card() : "····"), x + cw - 8, y + ch - 15, 0xE6FFFFFF, true, 50);
    }

    private void miniCard(GuiGraphics g, int x, int y, int cw, int ch, Sprite icon, String label, String value, String sub, boolean over) {
        shadow(g, x, y, cw, ch, 6, Theme.dark ? 0x40 : 0x18);
        rect(g, x, y, cw, ch, 7, over ? Theme.mix(Theme.CARD, Theme.HOVER | 0xFF000000, 0.3F) : Theme.dark ? Theme.CONTROL : Theme.CARD);
        glyph(g, icon, x + 8, y + 8, Theme.TEXT2);
        text(g, label, x + 8 + icon.w() + 4, y + 8, Theme.TEXT2, false, cw - icon.w() - 16);
        Ui.sum(g, value, x + 8, y + 36, Theme.TEXT, 2, false, cw - 14);
        text(g, sub, x + 8, y + ch - 14, Theme.TEXT3, false, cw - 16);
    }

    // ---- переводы
    private int send(GuiGraphics g, AppData.Bank bank, int x0, int mw, int mx, int my) {
        int pad = 12, x = x0 + pad, cw = mw - pad * 2;
        int y = TOP + 6 - Math.round(scroll);
        UUID me = ClientChat.me();
        List<ChatData.Person> people = new ArrayList<>();
        for (ChatData.Person p : ClientChat.people()) if (me == null || !p.id().equals(me)) people.add(p);
        people.sort((a, b) -> a.online() != b.online() ? (a.online() ? -1 : 1) : a.name().compareToIgnoreCase(b.name()));
        text(g, tr("os.retrotech.bank.to"), x, y, Theme.TEXT2, false, cw);
        y += 13;
        if (people.isEmpty()) {
            text(g, tr("os.retrotech.bank.nobody"), x, y, Theme.TEXT3, false, cw);
            y += 16;
        }
        // игроки — кружки с лицами, переносятся строками
        int cell = 44, cols = Math.max(1, cw / cell);
        for (int i = 0; i < people.size(); i++) {
            ChatData.Person p = people.get(i);
            int px = x + (i % cols) * cell, py = y + (i / cols) * 44;
            boolean sel = p.id().equals(sendTo), over = in(px, py, cell - 4, 40, mx, my) && my >= TOP;
            float hv = Anim.hover(px, py, 143, over || sel);
            if (sel) disc(g, px + 7, py - 1, 28, GREEN);
            else if (hv > 0.02F) disc(g, px + 7, py - 1, 28, Theme.alpha(Theme.HOVER, (int) ((Theme.HOVER >>> 24) * hv)));
            face(g, p.id(), px + 10, py + 2, 22);
            if (p.online()) {
                disc(g, px + 26, py + 18, 7, Theme.BG);
                disc(g, px + 27, py + 19, 5, Theme.OK);
            }
            textCentered(g, p.name(), px + 21, py + 29, sel ? GREEN : Theme.TEXT, sel, cell - 4);
            UUID id = p.id();
            hitIn(px, py, cell - 4, 40, () -> {
                os.click();
                sendTo = id;
                sendAmount.focused = true;
                sendNote.focused = false;
            });
        }
        y += ((people.size() + cols - 1) / Math.max(1, cols)) * 44 + 6;
        // сумма и комментарий
        fill(g, x, y, cw, 1, Theme.SEP);
        y += 8;
        text(g, tr("os.retrotech.bank.amount"), x, y, Theme.TEXT2, false, cw);
        textRight(g, tr("os.retrotech.bank.available", money(bank.balance())), x + cw, y, Theme.TEXT3, false, cw * 2 / 3);
        y += 12;
        field(g, sendAmount, x, y, Math.min(140, cw), "0", mx, my);
        y += 21;
        field(g, sendNote, x, y, cw, tr("os.retrotech.bank.note"), mx, my);
        y += 22;
        long amt = parse(sendAmount.text());
        boolean ok = sendTo != null && amt > 0 && amt <= bank.balance();
        String label = sendTo != null ? tr("os.retrotech.bank.send_to", ClientChat.name(sendTo)) : tr("os.retrotech.bank.a.send");
        int bw = Math.min(cw, Ui.buttonWidth(label, OsAtlas.G_SEND));
        boolean overB = in(x, y, bw, Ui.BTN_H, mx, my) && my >= TOP && ok;
        Ui.button(g, x, y, label, OsAtlas.G_SEND, ok, ok ? GREEN : Theme.CONTROL, overB);
        if (ok) hitIn(x, y, bw, Ui.BTN_H, () -> {
            os.click();
            ClientApps.bankOp(AppData.B_SEND, amt, sendTo, sendNote.text(), os.pos);
            sentOp = AppData.B_SEND;
            sentAt = System.currentTimeMillis();
            sendAmount.set("");
            sendNote.set("");
        });
        result(g, AppData.B_SEND, x + bw + 8, y + 3, cw - bw - 8);
        y += Ui.BTN_H + 12;
        // недавние переводы
        List<AppData.Txn> tr = new ArrayList<>();
        for (AppData.Txn t : bank.txns()) if (t.kind() == AppData.SEND || t.kind() == AppData.RECEIVE) tr.add(t);
        if (!tr.isEmpty()) {
            text(g, tr("os.retrotech.bank.recent"), x, y, Theme.TEXT, true, cw);
            y += 10;
            y = txnList(g, tr, bank.day(), x0, x, y, cw, mx, my, 20);
        }
        return y + Math.round(scroll);
    }

    // ---- копилка
    private int savings(GuiGraphics g, AppData.Bank bank, int x0, int mw, int mx, int my) {
        int pad = 12, x = x0 + pad, cw = mw - pad * 2;
        int y = TOP + 6 - Math.round(scroll);
        int hh = 86;
        rect(g, x, y, cw, hh, 8, Theme.dark ? 0xFF14382A : 0xFFE3F7EC);
        glyph(g, OsAtlas.G_PIGGY, x + 10, y + 10, GREEN, 2);
        text(g, tr("os.retrotech.bank.savings"), x + 34, y + 13, GREEN, true, cw - 44);
        if (!usd()) sprite(g, Ui.currency(2), x + 10, y + 36);
        Ui.sum(g, money(bank.savings()), x + (usd() ? 10 : 28), y + 33, Theme.TEXT, 3, true, cw - 40);
        long next = bank.savings() < AppData.interestFrom() ? 0 : Math.max(1, Math.min(AppData.interestCap(), bank.savings() * AppData.INTEREST_PCT / 100));
        String nl = next > 0 ? tr("os.retrotech.bank.next_interest", "+" + money(next)) : tr("os.retrotech.bank.min_savings");
        text(g, nl, x + 10, y + hh - 14, Theme.TEXT2, false, cw - 20);
        y += hh + 8;
        String[] labels = {tr("os.retrotech.bank.a.put"), tr("os.retrotech.bank.a.take")};
        int bx = x;
        for (int i = 0; i < 2; i++) {
            int bw = Ui.buttonWidth(labels[i], i == 0 ? OsAtlas.G_IN : OsAtlas.G_OUT);
            boolean over = in(bx, y, bw, Ui.BTN_H, mx, my) && my >= TOP;
            Ui.button(g, bx, y, labels[i], i == 0 ? OsAtlas.G_IN : OsAtlas.G_OUT, i == 0, GREEN, over);
            int k = i;
            hitIn(bx, y, bw, Ui.BTN_H, () -> openDialog(k == 0 ? AppData.B_TO_SAVINGS : AppData.B_FROM_SAVINGS));
            bx += bw + 6;
        }
        if (sentOp == AppData.B_TO_SAVINGS || sentOp == AppData.B_FROM_SAVINGS) result(g, sentOp, bx + 2, y + 3, x + cw - bx - 2);
        y += Ui.BTN_H + 12;
        // как это работает: три факта плитками
        String[][] facts = {{tr("os.retrotech.bank.f.rate"), tr("os.retrotech.bank.f.rate_v", AppData.INTEREST_PCT)},
                {tr("os.retrotech.bank.f.cap"), tr("os.retrotech.bank.f.cap_v", money(AppData.interestCap()))},
                {tr("os.retrotech.bank.f.earned"), "+" + money(bank.earned())}};
        int cols = cw >= 300 ? 3 : 1, gap = 6, fw = (cw - gap * (cols - 1)) / cols;
        for (int i = 0; i < 3; i++) {
            int fx = x + (i % cols) * (fw + gap), fy = y + (i / cols) * 38;
            rect(g, fx, fy, fw, 32, 6, Theme.BG2);
            text(g, facts[i][0], fx + 8, fy + 6, Theme.TEXT3, false, fw - 16);
            text(g, facts[i][1], fx + 8, fy + 18, Theme.TEXT, true, fw - 16);
        }
        y += ((3 + cols - 1) / cols) * 38 + 6;
        // проценты за последние дни — столбики
        List<AppData.Txn> in = new ArrayList<>();
        for (AppData.Txn t : bank.txns()) if (t.kind() == AppData.INTEREST) in.add(t);
        text(g, tr("os.retrotech.bank.chart"), x, y, Theme.TEXT, true, cw);
        y += 14;
        int ch = 46, n = 7, bw = Math.max(8, (cw - (n - 1) * 6) / n);
        int k = Math.min(n, in.size());
        long top = 1;
        for (int i = 0; i < k; i++) top = Math.max(top, in.get(i).amount());
        for (int i = 0; i < n; i++) {
            int bxx = x + i * (bw + 6);
            int idx = i - (n - k);                          // старые слева, свежие справа
            AppData.Txn t = idx >= 0 ? in.get(k - 1 - idx) : null;
            rect(g, bxx, y, bw, ch, 3, Theme.BG2);
            if (t == null) continue;
            int bh = Math.max(3, Math.round(ch * t.amount() / (float) top));
            rect(g, bxx, y + ch - bh, bw, bh, 3, GREEN, bh >= ch - 2 ? ALL : BL | BR);
            boolean inside = bh >= 14;
            textCentered(g, usd() ? Dollars.tight(t.amount()) : "+" + t.amount(), bxx + bw / 2, inside ? y + ch - bh + 3 : y + ch - bh - 10, inside ? Theme.WHITE : Theme.TEXT2, false, bw + 4);
            textCentered(g, String.valueOf(t.day()), bxx + bw / 2, y + ch + 3, Theme.TEXT3, false, bw + 4);
        }
        y += ch + 16;
        return y + Math.round(scroll);
    }

    // ---- вся история с фильтром
    private int history(GuiGraphics g, AppData.Bank bank, int x0, int mw, int mx, int my) {
        int pad = 12, x = x0 + pad, cw = mw - pad * 2;
        int y = TOP + 6 - Math.round(scroll);
        String[] seg = {tr("os.retrotech.bank.f.all"), tr("os.retrotech.bank.f.in"), tr("os.retrotech.bank.f.out")};
        int sw = Math.min(cw, 210);
        Ui.segmented(g, x, y, sw, 15, seg, historyFilter, mx, my);
        int segY = y;
        hitIn(x, y, sw, 15, () -> {
            int s = Ui.segmentAt(x, segY, sw, 15, 3, lastMx, lastMy);
            if (s >= 0 && s != historyFilter) {
                os.click();
                historyFilter = s;
            }
        });
        y += 22;
        List<AppData.Txn> l = new ArrayList<>();
        for (AppData.Txn t : bank.txns()) if (historyFilter == 0 || (historyFilter == 1) == plus(t)) l.add(t);
        if (l.isEmpty()) {
            textCentered(g, tr("os.retrotech.bank.empty"), x + cw / 2, y + 30, Theme.TEXT2, false, cw - 10);
            return y + 60 + Math.round(scroll);
        }
        return txnList(g, l, bank.day(), x0, x, y, cw, mx, my, 60) + Math.round(scroll);
    }

    private int lastMx, lastMy;

    // ---- тёмная панель подробностей
    private void detailPanel(GuiGraphics g, AppData.Bank bank, int mx, int my) {
        float a = Math.min(1, (System.nanoTime() - detailAt) / 1.8e8F);
        int pw = Math.min(DETAIL, w - 20);
        int px = w - pw + Math.round((1 - Anim.easeOut(a)) * 20);
        boolean overlay = w < 440;
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        if (overlay) fill(g, 0, 0, w, h, 0x40000000);
        rect(g, px, 0, pw, h, winR, PANEL, TR | BR);
        AppData.Txn t = detail;
        int x = px + 12, iw = pw - 24;
        boolean overX = in(px + pw - 20, 6, 14, 14, mx, my);
        Ui.iconButton(g, OsAtlas.G_X, px + pw - 20, 6, 14, 0xB3FFFFFF, overX);
        topHits.add(new Hit(px + pw - 20, 6, 14, 14, () -> detail = null));
        topHits.add(new Hit(px, 0, pw, h, () -> {}));
        int y = 26;
        disc(g, x, y, 28, GREEN);
        Sprite ic = icon(t);
        glyph(g, ic, x + 14 - ic.w() / 2, y + 14 - ic.h() / 2, Theme.WHITE);
        if (t.stage() == AppData.ST_DONE) {
            disc(g, x + 20, y + 20, 9, PANEL);
            disc(g, x + 21, y + 21, 7, LIME);
        }
        List<String> tl = Wrap.clamp(titleOf(t), iw - 34, true, 2);
        for (int i = 0; i < tl.size(); i++) text(g, tl.get(i), x + 34, y + 3 + i * 10, Theme.WHITE, true, iw - 34);
        text(g, tr("os.retrotech.bank.when", t.day(), WeatherModel.clockAt(t.tod())), x + 34, y + 3 + tl.size() * 10, 0x99FFFFFF, false, iw - 34);
        y += 40;
        text(g, tr("os.retrotech.bank.amount"), x, y, 0x99FFFFFF, false, iw);
        y += 11;
        String amt = (plus(t) ? "+" : "−") + money(t.amount());
        if (!usd()) sprite(g, Ui.currency(2), x, y + 2);
        Ui.sum(g, amt, x + (usd() ? 0 : 16), y, Theme.WHITE, 2, true, iw - (usd() ? 0 : 16));
        y += 20;
        String rest = tr("os.retrotech.bank.after", money(t.balance()));
        int rw = OsDraw.width(rest, false) + 10;
        if (rw <= iw) {
            pill(g, x, y, rw, 12, 0x333DD68C);
            text(g, rest, x + 5, y + 2, LIME, false, iw);
        }
        y += 20;
        // кому / от кого
        if (t.other() != null) {
            fill(g, x + 6, y, 1, 26, 0x33FFFFFF);
            face(g, t.other(), x + 14, y + 2, 14);
            text(g, tr(t.kind() == AppData.SEND ? "os.retrotech.bank.d.to" : "os.retrotech.bank.d.from"), x + 34, y, 0x99FFFFFF, false, iw - 34);
            text(g, t.otherName(), x + 34, y + 10, Theme.WHITE, true, iw - 34);
            y += 30;
        }
        if (t.note() != null && !t.note().isEmpty()) {
            text(g, tr("os.retrotech.bank.d.note"), x, y, 0x99FFFFFF, false, iw);
            y += 10;
            for (String l : Wrap.clamp(t.note(), iw, false, 3)) {
                text(g, l, x, y, Theme.WHITE, false, iw);
                y += 10;
            }
            y += 4;
        }
        text(g, tr("os.retrotech.bank.d.fee"), x, y, 0x99FFFFFF, false, iw / 2);
        text(g, "0%", x + iw / 2, y, Theme.WHITE, true, iw / 2);
        y += 16;
        // стадии перевода — столбиком: точка, линия, подпись
        if (t.kind() == AppData.SEND || t.kind() == AppData.RECEIVE) {
            int st = t.kind() == AppData.RECEIVE ? AppData.ST_DONE : t.stage();
            String[] names = {tr("os.retrotech.bank.st.sent"), tr("os.retrotech.bank.st.pending"), tr("os.retrotech.bank.st.done")};
            int sy = Math.max(y + 2, h - 50);
            for (int i = 0; i < 3; i++) {
                int dy = sy + i * 15;
                boolean reached = i <= st;
                if (i < 2) fill(g, x + 3, dy + 7, 1, 8, i < st ? GREEN : 0xFF55555E);
                if (i == st && st < AppData.ST_DONE) {
                    float pulse = 0.5F + 0.5F * (float) Math.sin(System.nanoTime() / 1.6e8);
                    disc(g, x - 3, dy - 3, 13, Theme.alpha(GREEN, (int) (0x30 + 0x50 * pulse)));
                }
                disc(g, x, dy, 7, reached ? GREEN : 0xFF55555E);
                if (i == st) disc(g, x + 2, dy + 2, 3, Theme.WHITE);
                text(g, names[i], x + 12, dy, i == st ? Theme.WHITE : reached ? 0xB3FFFFFF : 0x66FFFFFF, i == st, iw - 12);
            }
        }
        g.pose().popPose();
    }

    // ---- окно суммы
    private void openDialog(int op) {
        os.click();
        dialog = op;
        dialogAt = System.nanoTime();
        amount.set("");
        amount.focused = true;
    }

    private long dialogMax(AppData.Bank bank) {
        return switch (dialog) {
            case AppData.B_DEPOSIT -> emeraldsInInventory();
            case AppData.B_WITHDRAW, AppData.B_TO_SAVINGS -> bank.balance();
            default -> bank.savings();
        };
    }

    private void dialog(GuiGraphics g, AppData.Bank bank, int mx, int my) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 100);
        fill(g, 0, 0, w, h, 0x59000000);
        int dw = Math.min(220, w - 20), dh = 124;
        float a = Math.min(1, (System.nanoTime() - dialogAt) / 1.4e8F);
        int x = (w - dw) / 2, y = (h - dh) / 2 + Math.round((1 - Anim.easeOut(a)) * 6);
        shadow(g, x, y, dw, dh, 6, 0x50);
        rect(g, x, y, dw, dh, 8, Theme.dark ? 0xFF2A2A2E : 0xFFFFFFFF);
        topHits.add(new Hit(0, 0, w, h, () -> {}));
        String title = switch (dialog) {
            case AppData.B_DEPOSIT -> tr("os.retrotech.bank.a.deposit");
            case AppData.B_WITHDRAW -> tr("os.retrotech.bank.a.withdraw");
            case AppData.B_TO_SAVINGS -> tr("os.retrotech.bank.a.put");
            default -> tr("os.retrotech.bank.a.take");
        };
        String hint = switch (dialog) {
            case AppData.B_DEPOSIT -> tr("os.retrotech.bank.h.deposit", money(emeraldsInInventory()));
            case AppData.B_WITHDRAW -> tr("os.retrotech.bank.h.withdraw", money(bank.balance()));
            case AppData.B_TO_SAVINGS -> tr("os.retrotech.bank.h.withdraw", money(bank.balance()));
            default -> tr("os.retrotech.bank.h.savings", money(bank.savings()));
        };
        text(g, title, x + 12, y + 10, Theme.TEXT, true, dw - 24);
        text(g, hint, x + 12, y + 22, Theme.TEXT3, false, dw - 24);
        // сумма крупно
        int fy = y + 38;
        rect(g, x + 12, fy, dw - 24, 24, 6, Theme.CARD);
        outline(g, x + 11, fy - 1, dw - 22, 26, 7, Theme.alpha(GREEN, 0xB0));
        if (!usd()) sprite(g, Ui.currency(2), x + 18, fy + 4);
        String shown = usd() ? "$" + (amount.text().isEmpty() ? "0" : amount.text()) : amount.text().isEmpty() ? "0" : money(parse(amount.text()));
        int sx = usd() ? 20 : 36, tw = Ui.sum(g, shown, x + sx, fy + 5, amount.text().isEmpty() ? Theme.TEXT3 : Theme.TEXT, 2, true, dw - 24 - sx);
        if ((System.nanoTime() / 500_000_000L) % 2 == 0) fill(g, x + sx + 1 + tw, fy + 4, 1, 16, GREEN);
        // быстрые суммы
        long max = dialogMax(bank);
        long[] quick = usd() ? new long[] {2000, 10000, 50000, max} : new long[] {1, 10, 64, max};
        String[] ql = usd() ? new String[] {"$20", "$100", "$500", tr("os.retrotech.bank.all")} : new String[] {"1", "10", "64", tr("os.retrotech.bank.all")};
        int qx = x + 12, qy = fy + 30;
        for (int i = 0; i < 4; i++) {
            int qw = OsDraw.width(ql[i], true) + 14;
            boolean ok = quick[i] > 0 && quick[i] <= max, over = ok && in(qx, qy, qw, 13, mx, my);
            pill(g, qx, qy, qw, 13, over ? Theme.alpha(GREEN, 0x40) : Theme.CONTROL);
            textCentered(g, ql[i], qx + qw / 2, qy + 3, ok ? Theme.TEXT : Theme.TEXT3, true, qw);
            long v = quick[i];
            if (ok) topHits.add(new Hit(qx, qy, qw, 13, () -> {
                os.click();
                amount.set(usd() ? Dollars.plain(v) : Long.toString(v));
            }));
            qx += qw + 5;
        }
        // кнопки
        long val = parse(amount.text());
        boolean ok = val > 0 && val <= max;
        String okL = tr("os.retrotech.bank.ok"), noL = tr("os.retrotech.chat.cancel");
        int okW = Ui.buttonWidth(okL, null), noW = Ui.buttonWidth(noL, null);
        int by = y + dh - 20, okX = x + dw - 12 - okW, noX = okX - 6 - noW;
        Ui.button(g, noX, by, noL, null, false, 0, in(noX, by, noW, Ui.BTN_H, mx, my));
        Ui.button(g, okX, by, okL, null, ok, ok ? GREEN : Theme.CONTROL, ok && in(okX, by, okW, Ui.BTN_H, mx, my));
        topHits.add(new Hit(noX, by, noW, Ui.BTN_H, () -> {
            os.click();
            dialog = -1;
        }));
        if (ok) topHits.add(new Hit(okX, by, okW, Ui.BTN_H, this::confirm));
        if (val > max && max >= 0) text(g, tr("os.retrotech.bank.too_much"), x + 12, qy + 18, Theme.BAD, false, dw - 24);
        g.pose().popPose();
    }

    private void confirm() {
        long val = parse(amount.text());
        if (val <= 0) return;
        os.click();
        ClientApps.bankOp(dialog, val, null, "", os.pos);
        sentOp = dialog;
        sentAt = System.currentTimeMillis();
        dialog = -1;
    }

    /** Ответ сервера на действие — строкой (ошибка красным, «готово» зелёным). */
    private void result(GuiGraphics g, int op, int x, int y, int maxW) {
        int r = ClientApps.bankResult(op);
        if (r < 0 || sentOp != op || ClientApps.bankResultAt() < sentAt) return;
        String key = switch (r) {
            case AppData.OK -> "os.retrotech.bank.r.ok";
            case AppData.POOR -> "os.retrotech.bank.r.poor";
            case AppData.NO_ITEMS -> "os.retrotech.bank.r.no_items";
            case AppData.FAR -> "os.retrotech.bank.r.far";
            case AppData.NO_PLAYER -> "os.retrotech.bank.r.no_player";
            case AppData.SELF -> "os.retrotech.bank.r.self";
            default -> "os.retrotech.bank.r.limit";
        };
        text(g, tr(key), x, y, r == AppData.OK ? GREEN : Theme.BAD, false, maxW);
    }

    // ---- поля и лица
    private void field(GuiGraphics g, TextField f, int x, int y, int fw, String placeholder, int mx, int my) {
        pill(g, x, y, fw, 15, Theme.CARD);
        outline(g, x - 1, y - 1, fw + 2, 17, 7, Theme.alpha(GREEN, f.focused ? 0xB0 : 0x40));
        f.render(g, x + 7, y + 4, fw - 14, placeholder, GREEN);
        hitIn(x, y, fw, 15, () -> {
            sendAmount.focused = f == sendAmount;
            sendNote.focused = f == sendNote;
            f.clickAt(x + 7, lastMx);
        });
    }

    private static void face(GuiGraphics g, UUID id, int x, int y, int size) {
        ResourceLocation skin = Faces.skin(id);
        blit(g, skin, x, y, size, size, 8, 8, 8, 8, 64, 64);
        blit(g, skin, x, y, size, size, 40, 8, 8, 8, 64, 64);
    }

    /** Цифры и одна точка с центами; в изумрудах — только цифры. */
    private static boolean fits(TextField f, char c) {
        String s = f.text();
        if (!usd()) return Character.isDigit(c);
        int dot = s.indexOf('.');
        return c == '.' ? dot < 0 : Character.isDigit(c) && (dot < 0 || s.length() - dot <= 2);
    }

    private static long parse(String s) {
        if (usd()) return Dollars.parse(s);
        if (s == null || s.isBlank()) return 0;
        try {
            return Math.max(0, Long.parseLong(s.replaceAll("[^0-9]", "")));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void hitIn(int x, int y, int hw, int hh, Runnable r) {
        int top = Math.max(y, TOP);
        if (y + hh <= top) return;
        hits.add(new Hit(x, top, hw, y + hh - top, r));
    }

    // ================================================================== ввод
    @Override
    public boolean click(int mx, int my) {
        lastMx = mx;
        lastMy = my;
        for (int i = topHits.size() - 1; i >= 0; i--) {
            Hit hit = topHits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.action().run();
                return true;
            }
        }
        boolean focusedBefore = sendAmount.focused || sendNote.focused;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (in(hit.x(), hit.y(), hit.w(), hit.h(), mx, my)) {
                hit.action().run();
                return true;
            }
        }
        if (focusedBefore) {
            sendAmount.focused = false;
            sendNote.focused = false;
        }
        return my >= 22;
    }

    @Override
    public boolean scroll(int mx, int my, double delta) {
        if (dialog >= 0) return true;
        scrollTarget = Math.max(0, Math.min(maxScroll, scrollTarget - (float) delta * 26));
        return true;
    }

    @Override
    public boolean key(int key, int mods) {
        if (dialog >= 0) {
            if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                if (parse(amount.text()) > 0 && parse(amount.text()) <= dialogMax(ClientApps.bank())) confirm();
                return true;
            }
            return amount.key(key, mods) || true;
        }
        if (sendAmount.focused) {
            if (key == InputConstants.KEY_TAB) {
                sendAmount.focused = false;
                sendNote.focused = true;
                return true;
            }
            return sendAmount.key(key, mods);
        }
        if (sendNote.focused) return sendNote.key(key, mods);
        return false;
    }

    @Override
    public boolean typed(char c) {
        if (dialog >= 0) {
            if (c == ',') c = '.';
            if (fits(amount, c) && amount.text().length() < 9) amount.typed(c);
            return true;
        }
        if (sendAmount.focused) {
            if (c == ',') c = '.';
            if (fits(sendAmount, c)) sendAmount.typed(c);
            return true;
        }
        if (sendNote.focused) return sendNote.typed(c);
        return false;
    }

    @Override
    public boolean back() {
        if (dialog >= 0) {
            dialog = -1;
            return true;
        }
        if (sendAmount.focused || sendNote.focused) {
            sendAmount.focused = false;
            sendNote.focused = false;
            return true;
        }
        if (detail != null) {
            detail = null;
            return true;
        }
        return false;
    }

    @Override
    public void release() {}
}
