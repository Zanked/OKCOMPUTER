package com.cash.client;

import com.cash.Cash;
import com.cash.bank.VendNet;
import com.cash.item.MoneyItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Витрина торгового автомата: слева сетка товаров, справа выбранный товар, количество, итог и оплата картой или
 * наличными. Админы включают «Настройку»: «+ Из руки» добавляет любой предмет, цену можно вписать до цента.
 * Вид как у банкомата: светлая шапка со знаком банка, рамка цвета автомата; любой текст ужимается или обрезается многоточием и не вылезает за рамки.
 */
public class VendingScreen extends Screen {
    private static final int W = 300, H = 200;
    private static final int BG = 0xFFFAF3E0, INK = 0xFF422E24, SUB = 0xFF8A7050, LINE = 0xFFDCC79C, KEY = 0xFFF2E6C8, KEY_HV = 0xFFEADAB2,
            KEY_LIP = 0xFFD0B98A, HEAD = 0xFFECDEBE, WHITE = 0xFFFFFBF0, GOOD = 0xFF4E9A5E, BAD = 0xFFD2493F;
    /** Белый, жёлтый, синий, красный и мятный автоматы. */
    private static final int[] ACCENT = {0xFFC4604C, 0xFFBE6636, 0xFF4675A8, 0xFFB04A4A, 0xFF3F8676};
    private static final int COLS = 4, TW = 40, TH = 46, GAP = 4;

    private record Hit(int x, int y, int w, int h, Runnable act, boolean on) {}

    private final BlockPos pos;
    private final int acc;
    private VendNet.State st;
    private int sel, qty = 1;
    private boolean edit;
    private final StringBuilder price = new StringBuilder();
    private String toast = "";
    private boolean toastGood;
    private long toastAt = -10_000;
    private final List<Hit> hits = new ArrayList<>();
    private int x0, y0, mx, my;

    public VendingScreen(VendNet.State s) {
        super(Component.translatable("gui.cash.vending"));
        this.pos = s.pos();
        Minecraft mc = Minecraft.getInstance();
        BlockState bs = mc.level == null ? null : mc.level.getBlockState(pos);
        int idx = 2;
        for (int i = 0; i < Cash.VENDING.size(); i++) if (bs != null && Cash.VENDING.get(i).get() == bs.getBlock()) idx = i;
        acc = ACCENT[Math.min(idx, ACCENT.length - 1)];
        st = s;
    }

    public boolean at(BlockPos p) {
        return pos.equals(p);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void renderBackground(GuiGraphics g, int x, int y, float pt) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    // ================================================================ сервер -> экран
    public void onState(VendNet.State s) {
        int before = st.items().size();
        st = s;
        int n = s.items().size();
        if (s.result() == VendNet.R_ADDED && n > before) select(n - 1);
        else if (sel >= n) select(Math.max(0, n - 1));
        else if (s.result() == VendNet.R_PRICE) loadPrice();
        else if (s.result() == VendNet.R_CHANGED || s.result() == VendNet.R_REMOVED) select(sel);
        switch (s.result()) {
            case VendNet.R_BOUGHT -> say(tr("gui.cash.v_bought", MoneyItem.usd(s.arg())), true);
            case VendNet.R_NO_FUNDS -> say(tr("gui.cash.r_no_funds"), false);
            case VendNet.R_NO_CARD -> say(tr("gui.cash.v_no_card"), false);
            case VendNet.R_ADDED -> say(tr("gui.cash.v_added"), true);
            case VendNet.R_REMOVED -> say(tr("gui.cash.v_removed"), true);
            case VendNet.R_PRICE -> say(tr("gui.cash.v_price", MoneyItem.usd(s.arg())), true);
            case VendNet.R_FULL -> say(tr("gui.cash.v_full", 12), false);
            case VendNet.R_EMPTY_HAND -> say(tr("gui.cash.v_empty_hand"), false);
            case VendNet.R_CHANGED -> say(tr("gui.cash.v_changed"), false);
            case VendNet.R_DENIED -> { say(tr("gui.cash.v_denied"), false); edit = false; }
            default -> { }
        }
        if (!s.admin()) edit = false;
    }

    private void say(String s, boolean good) {
        toast = s;
        toastGood = good;
        toastAt = Util.getMillis();
    }

    private void send(int kind, int index, long n) {
        PacketDistributor.sendToServer(new VendNet.Action(pos, kind, index, n, index >= 0 && index < st.items().size() ? VendNet.check(st.items().get(index), st.prices().get(index)) : 0));
    }

    private void select(int i) {
        sel = i;
        qty = 1;
        loadPrice();
    }

    private void loadPrice() {
        price.setLength(0);
        if (sel >= 0 && sel < st.prices().size()) {
            long c = st.prices().get(sel);
            price.append(c / 100);
            if (c % 100 != 0) price.append('.').append(String.format("%02d", c % 100));
        }
    }

    /** «12.5» -> 1250 центов; -1, если ввод пустой или неверный. */
    private long parsePrice() {
        String s = price.toString();
        if (s.isEmpty() || s.equals(".")) return -1;
        int dot = s.indexOf('.');
        String d = dot < 0 ? s : s.substring(0, dot), c = dot < 0 ? "" : s.substring(dot + 1);
        if (d.length() > 7 || c.length() > 2) return -1;
        long dollars = d.isEmpty() ? 0 : Long.parseLong(d);
        long cents = c.isEmpty() ? 0 : Long.parseLong(c.length() == 1 ? c + "0" : c);
        long v = dollars * 100 + cents;
        return v <= 0 ? -1 : Math.min(v, 100_000_000L);
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.6F));
    }

    // ================================================================ ввод
    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE) { onClose(); return true; }
        if (edit && hasOffer()) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) { if (price.length() > 0) price.setLength(price.length() - 1); return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { savePrice(); return true; }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (!edit || !hasOffer()) return false;
        int dot = price.indexOf(".");
        if (c >= '0' && c <= '9') {
            if (dot >= 0 && price.length() - dot > 2) return true;               // не больше двух знаков после точки
            if (dot < 0 && price.length() >= 7) return true;
            price.append(c);
            return true;
        }
        if ((c == '.' || c == ',') && dot < 0) { price.append('.'); return true; }
        return false;
    }

    private void savePrice() {
        long v = parsePrice();
        if (v <= 0) { say(tr("gui.cash.v_bad_price"), false); return; }
        send(VendNet.PRICE, sel, v);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0) return super.mouseClicked(x, y, button);
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) {
                if (h.on) h.act.run();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (!edit && hasOffer() && sy != 0) qty = Math.max(1, Math.min(VendNet.MAX_QTY, qty + (sy > 0 ? 1 : -1)));
        return true;
    }

    @Override
    public void tick() {
        var p = minecraft.player;
        if (p == null || minecraft.level == null || !(minecraft.level.getBlockState(pos).getBlock() instanceof com.cash.block.VendingBlock)
                || p.position().distanceToSqr(Vec3.atCenterOf(pos)) > 8 * 8) onClose();
    }

    // ================================================================ кадр
    private boolean hasOffer() {
        return sel >= 0 && sel < st.items().size();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        renderBackground(g, mouseX, mouseY, pt);
        x0 = (width - W) / 2;
        y0 = (height - H) / 2;
        mx = mouseX;
        my = mouseY;
        hits.clear();
        rr(g, x0 - 5, y0 - 3, W + 10, H + 10, 9, 0x33000000);
        rr(g, x0 - 5, y0 - 5, W + 10, H + 10, 9, shade(acc, 0.18F));                // рамка цвета автомата
        rr(g, x0 - 5, y0 - 5, W + 10, H + 8, 9, acc);
        rr(g, x0 - 1, y0 - 1, W + 2, H + 2, 6, shade(acc, 0.3F));
        rr(g, x0, y0, W, H, 5, BG);
        header(g);
        ItemStack hover = grid(g);
        g.fill(x0 + 190, y0 + 34, x0 + 191, y0 + H - 10, LINE);
        if (edit) adminPanel(g);
        else detail(g);
        if (st.admin()) {
            boolean hv = hover(x0 + 10, y0 + H - 18, 84, 12);
            txt(g, (edit ? "\u2713 " : "") + tr(edit ? "gui.cash.v_done" : "gui.cash.v_setup"), x0 + 12, y0 + H - 16, hv ? acc : SUB, 0, 80);
            hit(x0 + 10, y0 + H - 18, 84, 12, () -> { click(1.2F); edit = !edit; loadPrice(); }, true);
        }
        toast(g);
        if (!hover.isEmpty()) g.renderTooltip(font, hover, mouseX, mouseY);
    }


    private void header(GuiGraphics g) {
        rr(g, x0, y0, W, 20, 5, HEAD);
        g.fill(x0, y0 + 10, x0 + W, y0 + 28, HEAD);
        AtmScreen.coin(g, x0 + 9, y0 + 5, 2, 0xFF000000);
        String cash = tr("gui.cash.v_cash", MoneyItem.usd(st.wallet()));
        String card = st.balance() >= 0 ? tr("gui.cash.v_card", MoneyItem.usd(st.balance())) : tr("gui.cash.v_no_card_short");
        int rw = Math.max(font.width(cash), font.width(card));
        rw = Math.min(rw, 130);
        txt(g, tr("gui.cash.vending"), x0 + 32, y0 + 10, INK, 0, W - 52 - rw);
        txt(g, cash, x0 + W - 10, y0 + 6, INK, 2, 130);
        txt(g, card, x0 + W - 10, y0 + 16, SUB, 2, 130);
        g.fill(x0, y0 + 28, x0 + W, y0 + 29, LINE);
    }

    /** Сетка товаров; возвращает товар под мышью (для подсказки). */
    private ItemStack grid(GuiGraphics g) {
        ItemStack hover = ItemStack.EMPTY;
        int n = st.items().size();
        int gx = x0 + 10, gy = y0 + 34;
        if (n == 0 && !edit) {
            txt(g, tr("gui.cash.v_empty"), gx + 86, gy + 66, SUB, 1, 170);
            return hover;
        }
        for (int i = 0; i < n; i++) {
            int x = gx + (i % COLS) * (TW + GAP), y = gy + (i / COLS) * (TH + GAP);
            ItemStack s = st.items().get(i);
            boolean hv = hover(x, y, TW, TH), on = i == sel;
            if (on) { rr(g, x, y, TW, TH, 4, acc); rr(g, x + 1, y + 1, TW - 2, TH - 2, 3, WHITE); }
            else {
                rr(g, x, y + 1, TW, TH, 4, KEY_LIP);
                rr(g, x, y, TW, TH, 4, hv ? KEY_HV : KEY);
            }
            g.renderItem(s, x + 12, y + 8);                                      // название — справа и в подсказке: в ячейку оно не влезает
            g.renderItemDecorations(font, s, x + 12, y + 8);
            price(g, st.prices().get(i), x + TW / 2, y + 32, TW - 4);
            final int k = i;
            hit(x, y, TW, TH, () -> { click(1.4F); select(k); }, true);
            if (edit) {                                                          // крестик: убрать товар
                boolean xh = hover(x + TW - 10, y, 10, 10);
                rr(g, x + TW - 10, y + 1, 9, 9, 4, xh ? BAD : 0xFFF2CDBE);
                g.drawString(font, "\u00d7", x + TW - 8, y + 1, xh ? BG : BAD, false);
                final int kk = i;
                hit(x + TW - 10, y, 10, 10, () -> { click(0.8F); send(VendNet.REMOVE, kk, 0); }, true);
            }
            if (hv) hover = s;
        }
        if (edit && n < 12) {                                                    // «+ Из руки»
            int x = gx + (n % COLS) * (TW + GAP), y = gy + (n / COLS) * (TH + GAP);
            boolean hv = hover(x, y, TW, TH);
            outline(g, x, y, TW, TH, hv ? acc : LINE);
            txt(g, "+", x + TW / 2, y + 10, hv ? acc : SUB, 1, TW);
            wrapC(g, tr("gui.cash.v_add"), x + TW / 2, y + 22, TW - 4, hv ? acc : SUB, 2);
            hit(x, y, TW, TH, () -> { click(1.2F); send(VendNet.ADD, -1, 100); }, true);
        }
        return hover;
    }

    /** Цена в ячейке: без лишних нулей, а длинная чуть мельче, но всегда целиком. */
    private void price(GuiGraphics g, long cents, int cx, int y, int maxW) {
        String s = MoneyItem.format(cents);
        int w = font.width(s);
        float k = Math.min(1F, maxW / (float) w);
        g.pose().pushPose();
        g.pose().translate(cx - w * k / 2F, y + (1 - k) * 4F, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, s, 0, 0, INK, false);
        g.pose().popPose();
    }

    private void detail(GuiGraphics g) {
        int px = x0 + 198, pw = W - 208, cx = px + pw / 2;
        if (!hasOffer()) {
            wrapC(g, tr("gui.cash.v_pick"), cx, y0 + 90, pw, SUB, 3);
            return;
        }
        ItemStack s = st.items().get(sel);
        long p = st.prices().get(sel);
        g.pose().pushPose();
        g.pose().translate(cx - 16, y0 + 36, 0);
        g.pose().scale(2, 2, 2);
        g.renderItem(s, 0, 0);
        g.pose().popPose();
        int lines = wrapC(g, s.getHoverName().getString(), cx, y0 + 74, pw, INK, 2);
        int y = y0 + 74 + lines * 10;
        if (s.getCount() > 1) { txt(g, tr("gui.cash.v_pack", s.getCount()), cx, y, SUB, 1, pw); y += 10; }
        txt(g, tr("gui.cash.v_each", MoneyItem.usd(p)), cx, y, SUB, 1, pw);

        int sy = y0 + 124;                                                       // количество
        stepper(g, cx - 34, sy, "\u2212", qty > 1, () -> qty--);
        rr(g, cx - 14, sy, 28, 16, 3, KEY);
        txt(g, String.valueOf(qty), cx, sy + 4, INK, 1, 26);
        stepper(g, cx + 16, sy, "+", qty < VendNet.MAX_QTY, () -> qty++);

        long total = p * qty;
        txt(g, tr("gui.cash.v_total", MoneyItem.usd(total)), cx, y0 + 146, INK, 1, pw);
        boolean card = st.balance() >= total, cash = st.wallet() >= total;
        button(g, px, y0 + 158, pw, 16, tr("gui.cash.v_pay_card"), card, true, () -> send(VendNet.BUY_CARD, sel, qty));
        button(g, px, y0 + 178, pw, 16, tr("gui.cash.v_pay_cash"), cash, false, () -> send(VendNet.BUY_CASH, sel, qty));
    }

    private void adminPanel(GuiGraphics g) {
        int px = x0 + 198, pw = W - 208, cx = px + pw / 2;
        txt(g, tr("gui.cash.v_setup_title"), px, y0 + 36, INK, 0, pw);
        wrapC(g, tr("gui.cash.v_setup_hint"), cx, y0 + 50, pw, SUB, 4);
        if (!hasOffer()) return;
        ItemStack s = st.items().get(sel);
        g.renderItem(s, px, y0 + 96);
        txt(g, s.getHoverName().getString(), px + 20, y0 + 100, INK, 0, pw - 20);
        txt(g, tr("gui.cash.v_price_label"), px, y0 + 118, SUB, 0, pw);
        long v = parsePrice();
        outline(g, px, y0 + 128, pw, 18, v > 0 ? acc : BAD);
        boolean caret = (Util.getMillis() / 500) % 2 == 0;
        txt(g, "$" + price + (caret ? "_" : ""), px + 5, y0 + 133, INK, 0, pw - 10);
        button(g, px, y0 + 152, pw, 16, tr("gui.cash.v_save"), v > 0, true, this::savePrice);
        button(g, px, y0 + 172, pw, 16, tr("gui.cash.v_remove"), true, false, () -> send(VendNet.REMOVE, sel, 0));
    }

    private void stepper(GuiGraphics g, int x, int y, String label, boolean on, Runnable act) {
        boolean hv = on && hover(x, y, 18, 16);
        rr(g, x, y, 18, 16, 3, !on ? LINE : hv ? KEY_HV : KEY);
        txt(g, label, x + 9, y + 4, on ? INK : SUB, 1, 16);
        hit(x, y, 18, 16, () -> { click(1.6F); act.run(); }, on);
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean on, boolean primary, Runnable act) {
        boolean hv = on && hover(x, y, w, h);
        if (primary) {
            rr(g, x, y + 1, w, h, 4, !on ? LINE : shade(acc, 0.24F));
            rr(g, x, y, w, h, 4, !on ? KEY : hv ? shade(acc, 0.1F) : acc);
            txt(g, label, x + w / 2, y + (h - 8) / 2, on ? WHITE : SUB, 1, w - 6);
        } else {
            if (hv) rr(g, x, y, w, h, 3, KEY);
            else outline(g, x, y, w, h, LINE);
            txt(g, label, x + w / 2, y + (h - 8) / 2, on ? INK : SUB, 1, w - 6);
        }
        hit(x, y, w, h, () -> { click(1.3F); act.run(); }, on);
    }

    private void toast(GuiGraphics g) {
        long age = Util.getMillis() - toastAt;
        if (age > 2600 || toast.isEmpty()) return;
        int a = (int) (255 * Math.min(Math.min(1F, age / 150F), age > 2350 ? (2600 - age) / 250F : 1F));
        if (a <= 4) return;
        String s = ellipsize(toast, W - 40);
        int w = font.width(s) + 22, x = width / 2 - w / 2, y = y0 + H + 9;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        rr(g, x, y, w, 17, 4, (a << 24) | (INK & 0xFFFFFF));
        rr(g, x + 7, y + 6, 5, 5, 2, (a << 24) | ((toastGood ? GOOD : BAD) & 0xFFFFFF));
        g.drawString(font, s, x + 16, y + 5, (a << 24) | 0xFFFFFF, false);
        g.pose().popPose();
    }

    // ================================================================ примитивы
    private boolean hover(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void hit(int x, int y, int w, int h, Runnable act, boolean on) {
        hits.add(new Hit(x, y, w, h, act, on));
    }

    private static int shade(int c, float f) {
        int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | ((int) (r * (1 - f)) << 16) | ((int) (gg * (1 - f)) << 8) | (int) (b * (1 - f));
    }

    private static void rr(GuiGraphics g, int x, int y, int w, int h, int r, int c) {
        r = Math.min(Math.min(r, 2), Math.min(w, h) / 2);                    // углы почти прямые, как у клавиш автоматов
        if (r <= 0) { g.fill(x, y, x + w, y + h, c); return; }
        g.fill(x, y + r, x + w, y + h - r, c);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int in = (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
            g.fill(x + in, y + i, x + w - in, y + i + 1, c);
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, c);
        }
    }

    private static void outline(GuiGraphics g, int x, int y, int w, int h, int c) {
        rr(g, x, y, w, h, 4, c);
        rr(g, x + 1, y + 1, w - 2, h - 2, 3, WHITE);
    }

    /** Текст в одну строку, который всегда влезает: длинное чуть сжимается, а совсем длинное обрезается многоточием. align 0 — слева, 1 — центр, 2 — справа. */
    private void txt(GuiGraphics g, String s, int x, int y, int color, int align, int maxW) {
        if (s == null || s.isEmpty()) return;
        float k = Math.min(1F, Math.max(0.75F, maxW / (float) font.width(s)));   // чуть длиннее места — сжимается, и только потом многоточие
        if (k < 1) s = ellipsize(s, (int) Math.ceil(maxW / k));
        float w = font.width(s) * k;
        if (k == 1) {
            g.drawString(font, s, align == 0 ? x : align == 1 ? x - (int) w / 2 : x - (int) w, y, color, false);
            return;
        }
        g.pose().pushPose();
        g.pose().translate(align == 0 ? x : align == 1 ? x - w / 2 : x - w, y + (1 - k) * 4F, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Перенос по словам по центру, не больше maxLines строк (последняя — с многоточием). Возвращает число строк. */
    private int wrapC(GuiGraphics g, String s, int cx, int y, int maxW, int color, int maxLines) {
        List<FormattedCharSequence> lines = font.split(FormattedText.of(s), maxW);
        int n = Math.min(lines.size(), maxLines);
        for (int i = 0; i < n; i++) {
            if (i == n - 1 && lines.size() > maxLines) {
                String rest = ellipsize(lastLine(s, lines, i) + "...", maxW);
                g.drawString(font, rest, cx - font.width(rest) / 2, y + i * 10, color, false);
            } else {
                FormattedCharSequence l = lines.get(i);
                g.drawString(font, l, cx - font.width(l) / 2, y + i * 10, color, false);
            }
        }
        return Math.max(1, n);
    }

    private String lastLine(String s, List<FormattedCharSequence> lines, int i) {
        StringBuilder sb = new StringBuilder();
        lines.get(i).accept((idx, style, cp) -> { sb.appendCodePoint(cp); return true; });
        return sb.toString();
    }

    private String ellipsize(String s, int maxW) {
        if (font.width(s) <= maxW) return s;
        String e = "...";
        int n = s.length();
        while (n > 0 && font.width(s.substring(0, n) + e) > maxW) n--;
        return s.substring(0, n) + e;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }
}
