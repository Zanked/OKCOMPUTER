package com.retrotech.client.phone;

import static com.retrotech.client.os.OsDraw.*;

import com.retrotech.apps.AppData;
import com.retrotech.client.apps.ClientApps;
import com.retrotech.client.os.Anim;
import com.retrotech.client.os.Sprite;
import com.retrotech.client.os.Theme;
import com.retrotech.client.os.gen.OsAtlas;
import com.retrotech.money.Dollars;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Банк «Изумруд» на телефоне, в духе Wallet: карта с балансом, переводы игрокам, копилка и история операций.
 * Счёт тот же, что на компьютере. Внести и снять наличные можно только у компьютера (это проверяет сервер).
 */
final class PhoneBank implements PhoneApp {
    private static final int W = PhoneView.W, H = PhoneView.H, TOP = 13;
    private static final int GREEN = 0xFF1FB86A, DARK = 0xFF0B7A47;
    private static final ItemStack EMERALD = new ItemStack(Items.EMERALD);

    private enum Page { HOME, WHO, SAVINGS, AMOUNT }

    private record Hit(int x, int y, int w, int h, Runnable run) {}

    private final List<Hit> hits = new ArrayList<>();
    private Page page = Page.HOME;
    private long pageAt = System.nanoTime();
    private float scroll, target, max;
    private int pressX, pressY;
    private float scrollStart;
    private boolean pressed, moved;
    // сумма
    private int op;
    private UUID to;
    private String toName = "";
    private final StringBuilder amount = new StringBuilder();
    private long sentAt = -1;
    private boolean asked;

    @Override
    public boolean lightStatus() {
        return !Theme.dark;
    }

    @Override
    public boolean wantsText() {
        return page == Page.AMOUNT;
    }

    private static boolean usd() {
        return Dollars.on();
    }

    private static String sum(long n) {
        return usd() ? Dollars.text(n) : String.valueOf(n);
    }

    private long typed() {
        return amount.length() == 0 ? 0 : usd() ? Dollars.parse(amount.toString()) : Long.parseLong(amount.toString());
    }

    private static void gem(GuiGraphics g, int x, int y) {
        if (!usd()) item(g, EMERALD, x, y, 12);
    }

    private void go(Page p) {
        page = p;
        pageAt = System.nanoTime();
        scroll = target = 0;
        PhoneOs.click(1.3F);
    }

    @Override
    public boolean back() {
        if (page == Page.HOME) return false;
        go(page == Page.AMOUNT && op == AppData.B_SEND ? Page.WHO : page == Page.AMOUNT ? Page.SAVINGS : Page.HOME);
        return true;
    }

    // ------------------------------------------------------------------ кадр
    @Override
    public void render(GuiGraphics g, int mx, int my) {
        hits.clear();
        if (!asked && !ClientApps.bankSynced()) {
            asked = true;
            ClientApps.bankOp(AppData.B_SYNC, 0, null, "", BlockPos.ZERO);
        }
        fill(g, 0, 0, W, H, Theme.BG2);
        scroll += (target - scroll) * 0.35F;
        if (Math.abs(target - scroll) < 0.05F) scroll = target;
        float in = Anim.easeOut(Math.min(1, (System.nanoTime() - pageAt) / 2.2e8F));
        g.pose().pushPose();
        g.pose().translate(Math.round(16 * (1 - in)), 0, 0);
        int y0 = TOP + (page == Page.HOME ? 1 : 12), y = y0 - Math.round(scroll), start = y;
        AppData.Bank b = ClientApps.bank();
        try {
            y = switch (page) {
                case HOME -> home(g, y, b, mx, my);
                case WHO -> who(g, y, mx, my);
                case SAVINGS -> savings(g, y, b, mx, my);
                case AMOUNT -> amountPage(g, y, b, mx, my);
            };
        } finally {
            g.pose().popPose();
        }
        max = Math.max(0, y - start - (H - 8 - y0));
        target = Math.max(0, Math.min(max, target));
        fill(g, 0, 0, W, TOP, Theme.BG2);
        if (page != Page.HOME) {
            fill(g, 0, TOP, W, 11, Theme.BG2);
            boolean ob = in(0, TOP, 60, 11, mx, my);
            glyph(g, OsAtlas.G_CHEV_L, 5, TOP + 2, ob ? Theme.mix(GREEN, Theme.BG2, 0.35F) : GREEN);
            text(g, tr("os.retrotech.bank.brand"), 12, TOP + 2, ob ? Theme.mix(GREEN, Theme.BG2, 0.35F) : GREEN, false, 60);
            hits.add(new Hit(0, TOP, 70, 11, this::back));
            if (scroll > 2) fill(g, 0, TOP + 11, W, 1, Theme.SEP);
        } else if (scroll > 2) fill(g, 0, TOP, W, 1, Theme.SEP);
    }

    private int title(GuiGraphics g, String s, int y) {
        text(g, s, 7, y + 3, Theme.TEXT, true, W - 14);
        fill(g, 7, y + 13, Math.min(width(s, true), W - 14), 1, Theme.alpha(GREEN, 0xA0));
        return y + 18;
    }

    private int home(GuiGraphics g, int y, AppData.Bank b, int mx, int my) {
        y = title(g, tr("os.retrotech.bank.brand"), y);
        card(g, 6, y, W - 12, 62, b);
        y += 68;
        // действия — список, как в настройках iOS
        rect(g, 6, y, W - 12, (usd() ? 2 : 3) * 16, 6, Theme.CARD);
        y = row(g, y, OsAtlas.G_SEND, 0xFF0A84FF, tr("os.retrotech.bank.a.send"), mx, my, () -> go(Page.WHO), true);
        y = row(g, y, OsAtlas.G_PIGGY, 0xFFFF9F0A, tr("os.retrotech.bank.ph.savings"), mx, my, () -> go(Page.SAVINGS), !usd());
        if (usd()) {                                                    // сколько ушло за неделю: сумма и столбики по дням
            y += 6;
            long[] days = ClientApps.spent(b);
            rect(g, 6, y, W - 12, 34, 6, Theme.CARD);
            text(g, tr("os.retrotech.bank.week"), 12, y + 6, Theme.TEXT2, false, 52);
            text(g, Dollars.tight(java.util.Arrays.stream(days).sum()), 12, y + 18, Theme.TEXT, true, 52);
            com.retrotech.client.os.Ui.days(g, 68, y + 7, W - 80, 20, days, GREEN);
            y += 40;
        } else {
            rect(g, 10, y + 3, 10, 10, 3, 0xFF8E8E93);
            glyphCentered(g, OsAtlas.G_IN, 15, y + 8, Theme.WHITE);
            text(g, tr("os.retrotech.bank.ph.near"), 25, y + 4, Theme.TEXT2, false, W - 31);
            y += 22;
        }
        // операции
        text(g, tr("os.retrotech.bank.ph.ops"), 9, y, Theme.TEXT, true, W - 18);
        y += 11;
        List<AppData.Txn> txns = b.txns();
        if (txns.isEmpty()) {
            textCentered(g, tr("os.retrotech.bank.ph.none"), W / 2, y + 8, Theme.TEXT2, false, W - 12);
            return y + 24;
        }
        int n = Math.min(30, txns.size());
        rect(g, 6, y, W - 12, n * 20, 6, Theme.CARD);
        for (int i = 0; i < n; i++) {
            AppData.Txn t = txns.get(i);
            if (y + 20 > TOP && y < H) txn(g, y, t, i < n - 1);
            y += 20;
        }
        return y + 6;
    }

    /** Карта как в Wallet: зелёная, с бликом, логотип, изумруд, баланс крупно и последние цифры номера. */
    private void card(GuiGraphics g, int x, int y, int w, int h, AppData.Bank b) {
        rect(g, x, y + 2, w, h, 8, 0x26000000);
        for (int i = 0; i < h; i++) {
            int[] p = corner(8);
            int cut = i < p.length ? p[i] : i >= h - p.length ? p[h - 1 - i] : 0;
            fill(g, x + cut, y + i, w - 2 * cut, 1, Theme.mix(GREEN, DARK, i / (float) h));
        }
        // косой блик
        for (int i = 0; i < 14; i++) fill(g, x + 40 + i * 2 - (i), y + i * 2 + 4, 10, 2, 0x10FFFFFF);
        text(g, tr(usd() ? "os.retrotech.bank.card_kind" : "os.retrotech.bank.brand"), x + 7, y + 6, Theme.WHITE, true, w - 30);
        if (usd()) com.retrotech.client.os.Ui.coin(g, x + w - 17, y + 6);
        else item(g, EMERALD, x + w - 19, y + 4, 12);
        text(g, tr("os.retrotech.bank.ph.balance"), x + 7, y + 20, 0xCCFFFFFF, false, w - 14);
        String bal = ClientApps.bankSynced() ? sum(b.balance()) : "…";
        int bw = com.retrotech.client.os.Ui.sum(g, bal, x + 7, y + 30, Theme.WHITE, 2, true, w - (usd() ? 12 : 30));
        gem(g, x + 7 + bw + 3, y + 31);
        text(g, "•••• " + String.format(java.util.Locale.ROOT, "%04d", b.card() % 10000), x + 7, y + h - 11, 0xD9FFFFFF, false, w - 14);
    }

    private int row(GuiGraphics g, int y, Sprite icon, int color, String label, int mx, int my, Runnable r, boolean sep) {
        int rh = 16;
        boolean over = in(6, y, W - 12, rh, mx, my);
        if (over) fill(g, 6, y, W - 12, rh, Theme.HOVER);
        rect(g, 10, y + 3, 10, 10, 3, color);
        glyphCentered(g, icon, 15, y + 8, Theme.WHITE);
        text(g, label, 25, y + 4, Theme.TEXT, false, W - 46);
        glyph(g, OsAtlas.G_CHEV_R, W - 14, y + 4, Theme.TEXT3);
        if (sep) fill(g, 25, y + rh - 1, W - 31, 1, Theme.SEP);
        hits.add(new Hit(6, y, W - 12, rh, r));
        return y + rh;
    }

    private void txn(GuiGraphics g, int y, AppData.Txn t, boolean sep) {
        boolean plus = t.kind() == AppData.DEPOSIT || t.kind() == AppData.RECEIVE || t.kind() == AppData.INTEREST || t.kind() == AppData.FROM_SAVINGS || t.kind() == AppData.SALE;
        Sprite icon = switch (t.kind()) {
            case AppData.DEPOSIT -> OsAtlas.G_IN;
            case AppData.WITHDRAW -> OsAtlas.G_OUT;
            case AppData.SEND, AppData.RECEIVE -> OsAtlas.G_SWAP;
            case AppData.INTEREST -> OsAtlas.G_PERCENT;
            case AppData.SHOP, AppData.SALE -> OsAtlas.G_BOX;
            default -> OsAtlas.G_PIGGY;
        };
        disc(g, 10, y + 3, 14, plus ? Theme.alpha(GREEN, 0x33) : Theme.CONTROL);
        glyphCentered(g, icon, 17, y + 10, plus ? GREEN : Theme.TEXT2);
        String key = switch (t.kind()) {
            case AppData.DEPOSIT -> "deposit";
            case AppData.WITHDRAW -> "withdraw";
            case AppData.SEND -> "send";
            case AppData.RECEIVE -> "receive";
            case AppData.INTEREST -> "interest";
            case AppData.SHOP -> "shop";
            case AppData.SALE -> "sale";
            case AppData.TO_SAVINGS -> "to_savings";
            default -> "from_savings";
        };
        String who = t.otherName() != null ? t.otherName() : "";
        String amt = (plus ? "+" : "−") + (usd() ? Dollars.tight(t.amount()) : t.amount());
        int aw = width(amt, true);
        boolean named = usd() && t.kind() == AppData.SHOP && t.note() != null && !t.note().isEmpty();   // что куплено — понятнее, чем «Покупка»
        text(g, named ? t.note() : tr("os.retrotech.bank.t." + key, who), 28, y + 2, Theme.TEXT, false, W - 40 - aw);
        text(g, tr("os.retrotech.bank.day_n", t.day()), 28, y + 11, Theme.TEXT3, false, W - 40 - aw);
        textRight(g, amt, W - 10, y + 6, plus ? GREEN : Theme.TEXT, true, aw + 2);
        if (sep) fill(g, 28, y + 19, W - 34, 1, Theme.SEP);
    }

    private int who(GuiGraphics g, int y, int mx, int my) {
        y = title(g, tr("os.retrotech.bank.ph.who"), y);
        var mc = Minecraft.getInstance();
        List<PlayerInfo> online = new ArrayList<>();
        if (mc.getConnection() != null && mc.player != null) {
            for (PlayerInfo p : mc.getConnection().getOnlinePlayers()) if (!p.getProfile().getId().equals(mc.player.getUUID())) online.add(p);
            online.sort((a, b) -> a.getProfile().getName().compareToIgnoreCase(b.getProfile().getName()));
        }
        if (online.isEmpty()) {
            textCentered(g, tr("os.retrotech.call.none_online"), W / 2, y + 10, Theme.TEXT2, false, W - 12);
            return y + 26;
        }
        rect(g, 6, y, W - 12, online.size() * 18, 6, Theme.CARD);
        for (int i = 0; i < online.size(); i++) {
            PlayerInfo p = online.get(i);
            boolean over = in(6, y, W - 12, 18, mx, my);
            if (over) fill(g, 6, y, W - 12, 18, Theme.HOVER);
            playerFace(g, p.getSkin(), 10, y + 3, 12);
            text(g, p.getProfile().getName(), 27, y + 5, Theme.TEXT, false, W - 46);
            glyph(g, OsAtlas.G_CHEV_R, W - 14, y + 5, Theme.TEXT3);
            if (i < online.size() - 1) fill(g, 27, y + 17, W - 33, 1, Theme.SEP);
            UUID id = p.getProfile().getId();
            String n = p.getProfile().getName();
            hits.add(new Hit(6, y, W - 12, 18, () -> startAmount(AppData.B_SEND, id, n)));
            y += 18;
        }
        return y + 6;
    }

    private int savings(GuiGraphics g, int y, AppData.Bank b, int mx, int my) {
        y = title(g, tr("os.retrotech.bank.ph.savings"), y);
        rect(g, 6, y, W - 12, 40, 8, Theme.CARD);
        glyph(g, OsAtlas.G_PIGGY, 12, y + 7, 0xFFFF9F0A);
        int bw = com.retrotech.client.os.Ui.sum(g, sum(b.savings()), 24, y + 5, Theme.TEXT, 2, true, W - (usd() ? 34 : 50));
        gem(g, 24 + bw + 3, y + 6);
        text(g, tr("os.retrotech.bank.f.rate_v", AppData.INTEREST_PCT), 12, y + 26, 0xFF1FB86A, true, W - 24);
        y += 46;
        rect(g, 6, y, W - 12, 32, 6, Theme.CARD);
        y = row(g, y, OsAtlas.G_IN, GREEN, tr("os.retrotech.bank.a.put"), mx, my, () -> startAmount(AppData.B_TO_SAVINGS, null, ""), true);
        y = row(g, y, OsAtlas.G_OUT, 0xFFFF9F0A, tr("os.retrotech.bank.a.take"), mx, my, () -> startAmount(AppData.B_FROM_SAVINGS, null, ""), false);
        y += 6;
        textCentered(g, tr("os.retrotech.bank.min_savings"), W / 2, y, Theme.TEXT3, false, W - 12);
        return y + 14;
    }

    private void startAmount(int op, UUID to, String name) {
        this.op = op;
        this.to = to;
        this.toName = name;
        amount.setLength(0);
        sentAt = -1;
        go(Page.AMOUNT);
    }

    /** Сумма: крупно, «доступно», цифровая клавиатура 3x4 и кнопка «Отправить». */
    private int amountPage(GuiGraphics g, int y, AppData.Bank b, int mx, int my) {
        String head = op == AppData.B_SEND ? tr("os.retrotech.bank.send_to", toName)
                : tr(op == AppData.B_TO_SAVINGS ? "os.retrotech.bank.a.put" : "os.retrotech.bank.a.take");
        textCentered(g, head, W / 2, y + 1, Theme.TEXT2, false, W - 12);
        String a = (usd() ? "$" : "") + (amount.length() == 0 ? "0" : amount.toString());
        int big = width(a, true) * 3 + 2 > W - (usd() ? 12 : 30) ? 2 : 3, aw = width(a, true) * big;
        int ax = W / 2 - (aw + (usd() ? 0 : 15)) / 2;
        textBig(g, a, ax, y + 12 + (3 - big) * 4, amount.length() == 0 ? Theme.TEXT3 : Theme.TEXT, big, true, W - 6);
        gem(g, ax + aw + 3, y + 16);
        long avail = op == AppData.B_FROM_SAVINGS ? b.savings() : b.balance();
        long val = typed();
        boolean ok = val > 0 && val <= avail;
        textCentered(g, tr("os.retrotech.bank.available", sum(avail)), W / 2, y + 37, val > avail ? 0xFFFF3B30 : Theme.TEXT3, false, W - 12);
        // результат последнего действия
        int res = ClientApps.bankResult(op);
        if (sentAt > 0 && res >= 0) {
            String rk = switch (res) {
                case AppData.OK -> "ok";
                case AppData.POOR -> "poor";
                case AppData.NO_PLAYER -> "no_player";
                case AppData.SELF -> "self";
                case AppData.LIMIT -> "limit";
                case AppData.FAR -> "far";
                default -> "no_items";
            };
            textCentered(g, tr("os.retrotech.bank.r." + rk), W / 2, y + 47, res == AppData.OK ? GREEN : 0xFFFF3B30, true, W - 12);
            if (res == AppData.OK && System.currentTimeMillis() - ClientApps.bankResultAt() > 900) {
                sentAt = -1;
                go(op == AppData.B_SEND ? Page.HOME : Page.SAVINGS);
            }
        }
        // клавиатура
        int ky = y + 58, kw = (W - 12 - 8) / 3, kh = 13;
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", usd() ? "." : "", "0", "<"};
        for (int i = 0; i < 12; i++) {
            if (keys[i].isEmpty()) continue;
            int x = 6 + (i % 3) * (kw + 4), yy = ky + (i / 3) * (kh + 3);
            boolean over = in(x, yy, kw, kh, mx, my);
            rect(g, x, yy, kw, kh, 4, over ? Theme.CONTROL2 : Theme.CARD);
            if (keys[i].equals("<")) glyphCentered(g, OsAtlas.G_BKSP, x + kw / 2, yy + kh / 2, Theme.TEXT);
            else textCentered(g, keys[i], x + kw / 2, yy + 3, Theme.TEXT, true, kw);
            String k = keys[i];
            hits.add(new Hit(x, yy, kw, kh, () -> press(k)));
        }
        int by = ky + 4 * (kh + 3) + 2;
        boolean ob = ok && in(6, by, W - 12, 14, mx, my);
        rect(g, 6, by, W - 12, 14, 6, ok ? (ob ? Theme.mix(GREEN, 0xFFFFFFFF, 0.15F) : GREEN) : Theme.CONTROL);
        textCentered(g, tr("os.retrotech.bank.ph.send"), W / 2, by + 3, ok ? Theme.WHITE : Theme.TEXT3, true, W - 20);
        if (ok) hits.add(new Hit(6, by, W - 12, 14, this::send));
        return by + 20;
    }

    private void press(String k) {
        PhoneOs.click(1.5F);
        if (k.equals("<")) {
            if (amount.length() > 0) amount.setLength(amount.length() - 1);
        } else if (usd()) {
            int dot = amount.indexOf(".");
            if (k.equals(".") ? dot < 0 : dot >= 0 ? amount.length() - dot <= 2 : amount.length() < 6) {
                if (amount.length() == 1 && amount.charAt(0) == '0' && !k.equals(".")) amount.setLength(0);
                amount.append(amount.length() == 0 && k.equals(".") ? "0." : k);
            }
        } else if (amount.length() < 6 && !(amount.length() == 0 && k.equals("0"))) amount.append(k);
    }

    private void send() {
        long v = typed();
        if (v <= 0) return;
        PhoneOs.click(1.6F);
        ClientApps.bankOp(op, v, op == AppData.B_SEND ? to : null, "", BlockPos.ZERO);
        sentAt = System.currentTimeMillis();
    }

    // ------------------------------------------------------------------ ввод
    @Override
    public void press(int x, int y) {
        pressX = x;
        pressY = y;
        pressed = true;
        moved = false;
        scrollStart = target;
    }

    @Override
    public void drag(int x, int y) {
        if (!pressed) return;
        if (Math.abs(y - pressY) > 3) moved = true;
        if (moved) target = Math.max(0, Math.min(max, scrollStart - (y - pressY)));
    }

    @Override
    public void release(int x, int y) {
        if (pressed && !moved) {
            // под шапкой (статус-бар и «назад») прокрученные строки не нажимаются
            if (y < TOP + (page != Page.HOME ? 11 : 0)) {
                if (page != Page.HOME && !hits.isEmpty() && y >= TOP) hits.get(hits.size() - 1).run.run();
                pressed = false;
                return;
            }
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (in(h.x, h.y, h.w, h.h, x, y)) {
                    h.run.run();
                    break;
                }
            }
        }
        pressed = false;
    }

    @Override
    public void scroll(double delta) {
        target = Math.max(0, Math.min(max, target - (float) delta * 14));
    }

    @Override
    public boolean key(int key) {
        if (page != Page.AMOUNT) return false;
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) {
            press("<");
            return true;
        }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER) {
            send();
            return true;
        }
        return false;
    }

    @Override
    public void typed(char c) {
        if (page == Page.AMOUNT && (c >= '0' && c <= '9' || usd() && (c == '.' || c == ','))) press(c == ',' ? "." : String.valueOf(c));
    }
}
