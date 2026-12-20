package com.cash.client;

import com.cash.Cash;
import com.cash.bank.AtmNet;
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
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

/** Экран банкомата: корпус в цвет блока, монитор с боковыми кнопками, слот карты, цифровая клавиатура и выдача наличных. */
public class AtmScreen extends Screen {
    private static final int W = 300, H = 232;
    private static final int[] BODY = {0xFFF2E8CF, 0xFFF1C65A, 0xFFB7E0EE, 0xFFF4C2D2};
    private static final int[] DARK = {0xFF4B4A58, 0xFF4A4636, 0xFF3C4766, 0xFF5B4660};
    private static final int[] ACC = {0xFFD9A66A, 0xFFC77B1E, 0xFF4F8FD6, 0xFFD96A94};
    private static final int[] CARD_TOP = {0xFF5BB8F5, 0xFFFFE08A, 0xFF4A4F5C};
    private static final int[] CARD_BOT = {0xFF2866C9, 0xFFC88F2A, 0xFF15171D};
    private static final int[] QUICK = {5, 10, 20, 50, 100, 200, 500, 1000};

    private enum View { HOME, DEPOSIT, WITHDRAW, CHPIN }

    private record Btn(int x, int y, int w, int h, boolean enabled, Runnable act) {}
    private record Soft(String label, Runnable act, boolean enabled) {}

    private final BlockPos pos;
    private final int ci;
    private AtmNet.State st;
    private View view = View.HOME;
    private final StringBuilder input = new StringBuilder();
    private String stash1 = "", stash2 = "";
    private int stage = 0;
    private String toast = "";
    private int toastColor = 0xFFFFFFFF;
    private long toastUntil, cardAnim, cashAnim, depositAnim;
    private int prevStatus = -1;

    private final List<Btn> buttons = new ArrayList<>();
    private final Soft[] left = new Soft[4], right = new Soft[4];
    private float sc = 1;
    private int ox, oy;
    private float lx, ly;

    public AtmScreen(BlockPos pos) {
        super(Component.translatable("gui.cash.bank"));
        this.pos = pos;
        int idx = 0;
        Block b = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getBlockState(pos).getBlock();
        for (int i = 0; i < Cash.ATMS.size(); i++) if (Cash.ATMS.get(i).get() == b) idx = i;
        this.ci = Math.min(idx, 3);
    }

    @Override public boolean isPauseScreen() { return false; }

    @Override
    public void removed() {
        send(AtmNet.LOGOUT, "", "", 0, 0);
        super.removed();
    }

    private void send(int type, String s1, String s2, long n, int m) {
        PacketDistributor.sendToServer(new AtmNet.Action(pos, type, s1, s2, n, m));
    }

    // ---------------------------------------------------------------- состояние с сервера
    public void onState(AtmNet.State s) {
        boolean first = st == null;
        if (s.status() != prevStatus) {
            if (!first) cardAnim = Util.getMillis();
            input.setLength(0);
            stage = 0;
            if (s.status() != AtmNet.OK) view = View.HOME;
        }
        prevStatus = s.status();
        st = s;
        if (first) cardAnim = Util.getMillis() - 400;
        switch (s.result()) {
            case AtmNet.R_DEPOSIT -> { say("gui.cash.r_deposit", MoneyItem.usd(s.arg()), 0xFF7CE08A); depositAnim = Util.getMillis(); }
            case AtmNet.R_WITHDRAW -> { say("gui.cash.r_withdraw", MoneyItem.usd(s.arg()), 0xFF7CE08A); cashAnim = Util.getMillis(); }
            case AtmNet.R_BAD_PIN -> say("gui.cash.r_bad_pin", String.valueOf(s.arg()), 0xFFFF8B80);
            case AtmNet.R_NO_FUNDS -> say("gui.cash.r_no_funds", "", 0xFFFF8B80);
            case AtmNet.R_NO_CASH -> say("gui.cash.r_no_cash", "", 0xFFFFD27C);
            case AtmNet.R_PIN_CHANGED -> { say("gui.cash.r_pin_changed", "", 0xFF7CE08A); view = View.HOME; stage = 0; }
            case AtmNet.R_ACTIVATED -> say("gui.cash.r_activated", "", 0xFF7CE08A);
            case AtmNet.R_LOCKED -> say("gui.cash.r_locked", "", 0xFFFF8B80);
            case AtmNet.R_TOO_MUCH -> say("gui.cash.r_too_much", "", 0xFFFFD27C);
            case AtmNet.R_FAIL -> say("gui.cash.r_fail", "", 0xFFFF8B80);
            default -> { }
        }
        if (s.result() != AtmNet.R_NONE) {
            input.setLength(0);
            if (s.result() == AtmNet.R_BAD_PIN || s.result() == AtmNet.R_LOCKED) stage = 0;
        }
    }

    private void say(String key, String arg, int color) {
        toast = Component.translatable(key, arg).getString();
        toastColor = color;
        toastUntil = Util.getMillis() + 2800;
    }

    // ---------------------------------------------------------------- ввод
    /** 0 — ввод не нужен, 1 — PIN (4 цифры), 2 — сумма. */
    private int inputMode() {
        if (st == null) return 0;
        if (st.status() == AtmNet.UNBOUND || st.status() == AtmNet.NEED_PIN) return 1;
        if (st.status() == AtmNet.OK && view == View.CHPIN) return 1;
        if (st.status() == AtmNet.OK && view == View.WITHDRAW) return 2;
        return 0;
    }

    private void digit(char c) {
        int mode = inputMode();
        if (mode == 0) return;
        if (input.length() >= (mode == 1 ? 4 : 5)) return;
        input.append(c);
        if (mode == 1 && input.length() == 4) submit();
    }

    private void backspace() {
        if (input.length() > 0) input.setLength(input.length() - 1);
    }

    private void submit() {
        int mode = inputMode();
        if (mode == 0) return;
        String v = input.toString();
        if (mode == 2) {
            if (v.isEmpty()) return;
            send(AtmNet.WITHDRAW, "", "", Long.parseLong(v) * 100, 0);
            input.setLength(0);
            return;
        }
        if (v.length() != 4) return;
        input.setLength(0);
        if (st.status() == AtmNet.NEED_PIN) {
            send(AtmNet.LOGIN, v, "", 0, 0);
        } else if (st.status() == AtmNet.UNBOUND) {
            if (st.hasPin()) send(AtmNet.ACTIVATE, v, "", 0, 0);
            else if (stage == 0) { stash1 = v; stage = 1; }
            else if (stash1.equals(v)) { send(AtmNet.ACTIVATE, v, "", 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", 0xFFFF8B80); stage = 0; }
        } else {                                                              // смена PIN: старый, новый, повтор
            if (stage == 0) { stash1 = v; stage = 1; }
            else if (stage == 1) { stash2 = v; stage = 2; }
            else if (stash2.equals(v)) { send(AtmNet.CHANGE_PIN, stash1, stash2, 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", 0xFFFF8B80); stage = 1; }
        }
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key >= 48 && key <= 57) { digit((char) key); return true; }
        if (key >= 320 && key <= 329) { digit((char) ('0' + key - 320)); return true; }
        if (key == 259) { backspace(); return true; }
        if (key == 257 || key == 335) { submit(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0) return super.mouseClicked(mx, my, button);
        double x = (mx - ox) / sc, y = (my - oy) / sc;
        for (int i = buttons.size() - 1; i >= 0; i--) {
            Btn b = buttons.get(i);
            if (x >= b.x && x < b.x + b.w && y >= b.y && y < b.y + b.h) {
                if (b.enabled) {
                    Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    b.act.run();
                }
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    // ---------------------------------------------------------------- рисование
    private static int shade(int c, double f) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        if (f >= 0) { r += (255 - r) * f; g += (255 - g) * f; b += (255 - b) * f; }
        else { r *= 1 + f; g *= 1 + f; b *= 1 + f; }
        return 0xFF000000 | ((int) r << 16) | ((int) g << 8) | (int) b;
    }

    /** Прямоугольник со срезанными на 2 px углами. */
    private static void rr(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 2, y, x + w - 2, y + h, c);
        g.fill(x, y + 2, x + w, y + h - 2, c);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c);
    }

    private boolean hover(int x, int y, int w, int h) {
        return lx >= x && lx < x + w && ly >= y && ly < y + h;
    }

    private boolean btn(GuiGraphics g, int x, int y, int w, int h, int color, boolean enabled, Runnable act) {
        boolean hv = enabled && hover(x, y, w, h);
        rr(g, x, y + 1, w, h, shade(color, -0.45));
        rr(g, x, y, w, h, hv ? shade(color, 0.18) : enabled ? color : shade(color, -0.3));
        g.fill(x + 2, y + 1, x + w - 2, y + 2, shade(color, hv ? 0.5 : 0.35f));
        buttons.add(new Btn(x, y, w, h, enabled, act));
        return hv;
    }

    private void text(GuiGraphics g, String s, int x, int y, int color) {
        g.drawString(font, s, x, y, color, false);
    }

    private void ctext(GuiGraphics g, String s, int cx, int y, int color) {
        g.drawString(font, s, cx - font.width(s) / 2, y, color, false);
    }

    private void big(GuiGraphics g, String s, int cx, int y, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, y, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, s, -font.width(s) / 2, 0, color, false);
        g.pose().popPose();
    }

    private static String tr(String key, Object... a) {
        return Component.translatable(key, a).getString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        g.fillGradient(0, 0, width, height, 0xC0101420, 0xC0080A10);
        sc = Math.min(1f, Math.min((width - 8f) / W, (height - 8f) / H));
        ox = Math.round((width - W * sc) / 2f);
        oy = Math.round((height - H * sc) / 2f);
        lx = (mx - ox) / sc;
        ly = (my - oy) / sc;
        buttons.clear();
        java.util.Arrays.fill(left, null);
        java.util.Arrays.fill(right, null);
        g.pose().pushPose();
        g.pose().translate(ox, oy, 0);
        g.pose().scale(sc, sc, 1);
        machine(g);
        g.pose().popPose();
    }

    private void machine(GuiGraphics g) {
        int body = BODY[ci], dark = DARK[ci], acc = ACC[ci];
        rr(g, 0, 0, W, H, shade(body, -0.35));
        rr(g, 1, 1, W - 2, H - 2, body);
        g.fill(5, 5, W - 5, 8, acc);
        g.fill(5, 8, W - 5, 9, shade(acc, -0.3f));
        // монитор в рамке
        rr(g, 34, 12, 232, 134, dark);
        rr(g, 36, 14, 228, 130, 0xFF0B0D13);
        final int dx = 42, dy = 20, dw = 216, dh = 118;
        g.fillGradient(dx, dy, dx + dw, dy + dh, 0xFF22304F, 0xFF141B2E);
        content(g, dx, dy, dw, dh);
        g.fill(dx, dy, dx + dw, dy + 1, 0x22FFFFFF);
        // боковые кнопки и подписи
        for (int i = 0; i < 4; i++) {
            int ry = dy + 30 + i * 26;
            softKey(g, left[i], true, dx, ry, dw);
            softKey(g, right[i], false, dx, ry, dw);
        }
        // нижняя панель: слот карты, выдача, клавиатура
        reader(g, 22, 156);
        cash(g, 22, 196);
        keypad(g, 186, 156);
    }

    private void softKey(GuiGraphics g, Soft s, boolean isLeft, int dx, int ry, int dw) {
        int kx = isLeft ? 11 : W - 11 - 20;
        if (s == null) {
            rr(g, kx, ry - 5, 20, 10, shade(DARK[ci], 0.2f));
            return;
        }
        btn(g, kx, ry - 5, 20, 10, shade(DARK[ci], 0.45f), s.enabled, s.act);
        int tw = font.width(s.label) + 10;
        int px = isLeft ? dx + 3 : dx + dw - 3 - tw;
        boolean hv = btn(g, px, ry - 6, tw, 12, s.enabled ? 0xFF3B5288 : 0xFF2A3350, s.enabled, s.act);
        text(g, s.label, px + 5, ry - 4, s.enabled ? (hv ? 0xFFFFFFFF : 0xFFE7EEFF) : 0xFF7C88A8);
    }

    // ---------------------------------------------------------------- экран монитора
    private void content(GuiGraphics g, int dx, int dy, int dw, int dh) {
        g.fill(dx, dy, dx + dw, dy + 18, 0xFFE9EDF5);
        g.fill(dx, dy + 18, dx + dw, dy + 19, 0xFFB9C3DA);
        g.fill(dx + 6, dy + 5, dx + 14, dy + 13, 0xFFD6483E);
        g.fill(dx + 8, dy + 7, dx + 12, dy + 11, 0xFFFFD27C);
        text(g, tr("gui.cash.bank"), dx + 19, dy + 5, 0xFF1F3A6E);
        int cx = dx + dw / 2;
        if (st == null) {
            ctext(g, "...", cx, dy + 60, 0xFF9FB0D8);
            return;
        }
        String tier = tr("gui.cash.tier" + st.tier());
        if (st.status() != AtmNet.NO_CARD) {
            int w = font.width(tier);
            text(g, tier, dx + dw - 6 - w, dy + 5, 0xFF5B6B90);
        }
        switch (st.status()) {
            case AtmNet.NO_CARD -> {
                g.pose().pushPose();
                g.pose().translate(cx - 24, dy + 30, 0);
                g.pose().scale(3, 3, 1);
                g.renderItem(new ItemStack(Cash.CARD_CLASSIC.get()), 0, 0);
                g.pose().popPose();
                ctext(g, tr("gui.cash.insert"), cx, dy + 84, 0xFFFFFFFF);
                ctext(g, tr("gui.cash.insert_hint"), cx, dy + 97, 0xFF9FB0D8);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            case AtmNet.FOREIGN -> {
                ctext(g, tr("gui.cash.foreign", st.owner()), cx, dy + 55, 0xFFFF8B80);
                ctext(g, tr("gui.cash.insert_hint"), cx, dy + 72, 0xFF9FB0D8);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            case AtmNet.LOCKED -> {
                ctext(g, tr("gui.cash.locked", String.valueOf(st.arg())), cx, dy + 58, 0xFFFF8B80);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            case AtmNet.UNBOUND -> {
                String key = st.hasPin() ? "gui.cash.pin_enter_bind" : stage == 0 ? "gui.cash.set_pin" : "gui.cash.repeat_pin";
                ctext(g, tr("gui.cash.new_card"), cx, dy + 30, 0xFFFFFFFF);
                ctext(g, tr(key), cx, dy + 44, 0xFFBFD0F5);
                pinDots(g, cx, dy + 66);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            case AtmNet.NEED_PIN -> {
                ctext(g, tr("gui.cash.enter_pin"), cx, dy + 40, 0xFFFFFFFF);
                ctext(g, st.owner() + "  •••• " + st.last4(), cx, dy + 54, 0xFF9FB0D8);
                pinDots(g, cx, dy + 72);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            default -> home(g, dx, dy, dw, dh, cx);
        }
        if (Util.getMillis() < toastUntil) {
            int w = font.width(toast) + 16;
            rr(g, cx - w / 2, dy + dh - 20, w, 14, 0xFF0B0D13);
            rr(g, cx - w / 2 + 1, dy + dh - 19, w - 2, 12, shade(toastColor, -0.6f));
            ctext(g, toast, cx, dy + dh - 16, toastColor);
        }
    }

    private static void soft(Soft[] side, int row, String label, Runnable act, boolean enabled) {
        side[row] = new Soft(label, act, enabled);
    }

    private void pinDots(GuiGraphics g, int cx, int y) {
        for (int i = 0; i < 4; i++) {
            int x = cx - 38 + i * 20;
            rr(g, x, y, 16, 20, 0xFF0B0D13);
            rr(g, x + 1, y + 1, 14, 18, i == input.length() ? 0xFF2C3E6A : 0xFF1B2744);
            if (i < input.length()) g.fill(x + 5, y + 7, x + 11, y + 13, 0xFFFFFFFF);
        }
        String hint = (st.status() == AtmNet.UNBOUND && !st.hasPin()) ? stage + 1 + "/2"
                : (st.status() == AtmNet.OK && view == View.CHPIN) ? stage + 1 + "/3" : "";
        if (!hint.isEmpty()) ctext(g, hint, cx, y + 26, 0xFF7C88A8);
    }

    private int countOf(Item item) {
        int n = 0;
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        for (ItemStack s : player.getInventory().items) if (s.getItem() == item) n += s.getCount();
        for (ItemStack s : player.getInventory().offhand) if (s.getItem() == item) n += s.getCount();
        return n;
    }

    private void home(GuiGraphics g, int dx, int dy, int dw, int dh, int cx) {
        switch (view) {
            case HOME -> {
                ctext(g, tr("gui.cash.balance"), cx, dy + 28, 0xFF9FB0D8);
                String b = MoneyItem.usd(st.balance());
                float s = Math.min(2f, 100f / Math.max(1, font.width(b)));
                big(g, b, cx, dy + 42, s, 0xFFFFFFFF);
                ctext(g, tr("gui.cash.cash_on_hand", MoneyItem.usd(st.wallet())), cx, dy + 66, 0xFF9FB0D8);
                ctext(g, st.owner() + "  •••• " + st.last4(), cx, dy + 80, 0xFF6F7EA3);
                soft(left, 0, tr("gui.cash.deposit"), () -> view = View.DEPOSIT, true);
                soft(left, 1, tr("gui.cash.withdraw"), () -> { view = View.WITHDRAW; input.setLength(0); }, true);
                soft(left, 2, tr("gui.cash.change_pin"), () -> { view = View.CHPIN; input.setLength(0); stage = 0; }, true);
                soft(right, 3, tr("gui.cash.exit"), this::onClose, true);
            }
            case DEPOSIT -> {
                ctext(g, tr("gui.cash.deposit_hint"), cx, dy + 24, 0xFF9FB0D8);
                int gx = cx - 59, gy = dy + 38;
                for (int i = 0; i < Cash.MONEY.size(); i++) {
                    int x = gx + (i % 5) * 24, y = gy + (i / 5) * 34;
                    final int idx = i;
                    Item item = Cash.MONEY.get(i).get();
                    int n = countOf(item);
                    boolean hv = btn(g, x, y, 22, 31, n > 0 ? 0xFF33466F : 0xFF222B45, n > 0, () -> send(AtmNet.DEPOSIT, "", "", idx, hasShiftDown() ? 0 : 1));
                    g.renderItem(new ItemStack(item), x + 3, y + 3);
                    ctext(g, String.valueOf(n), x + 11, y + 21, n > 0 ? 0xFFFFFFFF : 0xFF5E6A8C);
                    if (hv) g.renderTooltip(font, Component.literal(MoneyItem.format(((MoneyItem) item).cents())), (int) lx, (int) ly);
                }
                soft(left, 0, tr("gui.cash.deposit_all"), () -> send(AtmNet.DEPOSIT, "", "", -1, 1), st.wallet() > 0);
                soft(right, 3, tr("gui.cash.back"), () -> view = View.HOME, true);
            }
            case WITHDRAW -> {
                ctext(g, tr("gui.cash.withdraw_hint"), cx, dy + 24, 0xFF9FB0D8);
                int gx = cx - 62, gy = dy + 38;
                for (int i = 0; i < QUICK.length; i++) {
                    int x = gx + (i % 4) * 32, y = gy + (i / 4) * 22;
                    long cents = QUICK[i] * 100L;
                    btn(g, x, y, 30, 18, 0xFF33466F, st.balance() >= cents, () -> send(AtmNet.WITHDRAW, "", "", cents, 0));
                    ctext(g, "$" + QUICK[i], x + 15, y + 5, st.balance() >= cents ? 0xFFFFFFFF : 0xFF5E6A8C);
                }
                String v = input.length() == 0 ? "___" : input.toString();
                ctext(g, tr("gui.cash.custom_amount", v), cx, dy + 86, 0xFFFFFFFF);
                soft(left, 0, tr("gui.cash.withdraw"), this::submit, input.length() > 0);
                soft(right, 3, tr("gui.cash.back"), () -> { view = View.HOME; input.setLength(0); }, true);
            }
            case CHPIN -> {
                String key = stage == 0 ? "gui.cash.old_pin" : stage == 1 ? "gui.cash.new_pin" : "gui.cash.confirm_pin";
                ctext(g, tr(key), cx, dy + 40, 0xFFFFFFFF);
                pinDots(g, cx, dy + 62);
                soft(right, 3, tr("gui.cash.back"), () -> { view = View.HOME; input.setLength(0); stage = 0; }, true);
            }
        }
    }

    // ---------------------------------------------------------------- железо: карта, наличные, клавиатура
    private void reader(GuiGraphics g, int x, int y) {
        int dark = DARK[ci];
        rr(g, x, y, 150, 34, shade(dark, -0.15f));
        rr(g, x + 2, y + 2, 146, 30, dark);
        text(g, "CARD", x + 8, y + 5, 0xFFD6DCEB);
        g.fill(x + 8, y + 18, x + 142, y + 23, 0xFF07080C);
        g.fill(x + 8, y + 23, x + 142, y + 24, 0xFFB9C3DA);
        boolean has = st != null && st.status() != AtmNet.NO_CARD;
        g.fill(x + 134, y + 6, x + 140, y + 10, has ? 0xFF49B25A : 0xFF3A3F4F);
        if (has) {
            float t = Math.min(1f, (Util.getMillis() - cardAnim) / 400f);
            float ins = st.status() == AtmNet.OK ? t : 0f;
            int vis = Math.round(2 + 14 * (1 - ins));
            int top = Math.max(2, 20 - vis);
            int t0 = CARD_TOP[Math.min(2, st.tier())], t1 = CARD_BOT[Math.min(2, st.tier())];
            g.fillGradient(x + 52, y + top, x + 98, y + 21, t0, t1);
            g.fill(x + 52, y + top, x + 98, y + top + 1, 0x66FFFFFF);
            if (vis > 8) g.fill(x + 58, y + top + 4, x + 66, y + top + 9, 0xFFE9C25A);
        }
    }

    private void cash(GuiGraphics g, int x, int y) {
        int dark = DARK[ci];
        rr(g, x, y, 150, 30, shade(dark, -0.15f));
        rr(g, x + 2, y + 2, 146, 26, dark);
        g.fill(x + 10, y + 12, x + 140, y + 18, 0xFF07080C);
        g.fill(x + 10, y + 18, x + 140, y + 19, ACC[ci]);
        long now = Util.getMillis();
        long a = Math.max(now - cashAnim, 0), b = Math.max(now - depositAnim, 0);
        if (a < 1400) {                                                        // купюры выезжают из щели
            float t = Math.min(1f, a / 500f);
            int up = Math.round(9 * t);
            for (int i = 0; i < 3; i++) {
                int bx = x + 36 + i * 24;
                g.fill(bx, y + 18 - up, bx + 20, y + 18, 0xFF7CC47A);
                g.fill(bx, y + 18 - up, bx + 20, y + 19 - up, 0xFFD9F2D4);
            }
        } else if (b < 700) {                                                  // внесённые уходят в щель
            float t = 1f - b / 700f;
            int up = Math.round(9 * t);
            if (up > 0) g.fill(x + 60, y + 18 - up, x + 80, y + 18, 0xFF7CC47A);
        }
    }

    private void keypad(GuiGraphics g, int x, int y) {
        String[] labels = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "OK"};
        int[] colors = new int[12];
        for (int i = 0; i < 12; i++) colors[i] = i == 9 ? 0xFFC9473F : i == 11 ? 0xFF3FA356 : shade(DARK[ci], 0.55f);
        rr(g, x - 6, y - 5, 100, 78, shade(DARK[ci], -0.12f));
        rr(g, x - 4, y - 3, 96, 74, DARK[ci]);
        for (int i = 0; i < 12; i++) {
            int kx = x + (i % 3) * 30, ky = y + (i / 3) * 18;
            final int idx = i;
            boolean on = inputMode() != 0;
            boolean hv = btn(g, kx, ky, 26, 15, colors[i], on, () -> {
                if (idx == 9) backspace();
                else if (idx == 11) submit();
                else digit(labels[idx].charAt(0));
            });
            ctext(g, labels[i], kx + 13, ky + 4, on ? (i == 9 || i == 11 ? 0xFFFFFFFF : 0xFF22283A) : 0xFF8B93A8);
        }
    }
}
