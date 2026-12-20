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
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Интерфейс банкомата. Не окно: камера наезжает на стекло терминала (см. {@link AtmCamera}), и экран рисуется ровно
 * по стеклу — пиксель-арт 222x162 растягивается на прямоугольник экрана модели.
 */
public class AtmScreen extends Screen {
    static final int LW = 222, LH = 162;
    private static final int[] ACC = {0xFFE0A869, 0xFFF0A63A, 0xFF5B9BE6, 0xFFE8749F};
    private static final int[] CARD_TOP = {0xFF5BB8F5, 0xFFFFE08A, 0xFF4A4F5C};
    private static final int[] CARD_BOT = {0xFF2866C9, 0xFFC88F2A, 0xFF15171D};
    private static final int[] CARD_INK = {0xFFFFFFFF, 0xFF5E3C0A, 0xFFD9DEE8};
    private static final int[] QUICK = {5, 10, 20, 50, 100, 200, 500, 1000};
    private static final int BG1 = 0xFF1D2A4A, BG2 = 0xFF0F1630, PANEL = 0xFF27386A, PANEL_HI = 0xFF34498A;
    private static final int TEXT = 0xFFFFFFFF, MUTED = 0xFF9BAAD2, GOOD = 0xFF6BE095, BAD = 0xFFFF7D72, GOLD = 0xFFFFD27C;

    private enum View { HOME, DEPOSIT, WITHDRAW, CHPIN }

    private record Btn(int x, int y, int w, int h, boolean enabled, Runnable act) {}

    private final BlockPos pos;
    private final int ci;
    private AtmNet.State st;
    private View view = View.HOME;
    private final StringBuilder input = new StringBuilder();
    private String stash1 = "", stash2 = "";
    private int stage = 0;
    private String toast = "";
    private int toastColor = 0xFFFFFFFF;
    private long toastUntil, cashAnim, depositAnim, viewAt, readyAt;
    private int prevStatus = -1;
    private boolean closing, loggedOut;

    private final List<Btn> buttons = new ArrayList<>();
    private float sc = 1, rx, ry;
    private float lx, ly;

    public AtmScreen(BlockPos pos) {
        super(Component.translatable("gui.cash.bank"));
        this.pos = pos;
        int idx = 0;
        Block b = Minecraft.getInstance().level == null ? null : Minecraft.getInstance().level.getBlockState(pos).getBlock();
        for (int i = 0; i < Cash.ATMS.size(); i++) if (Cash.ATMS.get(i).get() == b) idx = i;
        this.ci = Math.min(idx, 3);
        this.viewAt = Util.getMillis();
    }

    @Override public boolean isPauseScreen() { return false; }

    /** Закрытие: камера уезжает назад, экран закроется, когда она вернётся на место. */
    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        logout();
        AtmCamera.close();
    }

    private void logout() {
        if (loggedOut) return;
        loggedOut = true;
        send(AtmNet.LOGOUT, "", "", 0, 0);
    }

    @Override
    public void tick() {
        if (closing && !AtmCamera.active()) minecraft.setScreen(null);
    }

    @Override
    public void removed() {
        logout();
        AtmCamera.close();
        super.removed();
    }

    private void send(int type, String s1, String s2, long n, int m) {
        PacketDistributor.sendToServer(new AtmNet.Action(pos, type, s1, s2, n, m));
    }

    // ---------------------------------------------------------------- состояние с сервера
    public void onState(AtmNet.State s) {
        boolean first = st == null;
        if (s.status() != prevStatus) {
            viewAt = Util.getMillis();
            input.setLength(0);
            stage = 0;
            if (s.status() != AtmNet.OK) view = View.HOME;
        }
        prevStatus = s.status();
        st = s;
        switch (s.result()) {
            case AtmNet.R_DEPOSIT -> { say("gui.cash.r_deposit", MoneyItem.usd(s.arg()), GOOD); depositAnim = Util.getMillis(); }
            case AtmNet.R_WITHDRAW -> { say("gui.cash.r_withdraw", MoneyItem.usd(s.arg()), GOOD); cashAnim = Util.getMillis(); }
            case AtmNet.R_BAD_PIN -> say("gui.cash.r_bad_pin", String.valueOf(s.arg()), BAD);
            case AtmNet.R_NO_FUNDS -> say("gui.cash.r_no_funds", "", BAD);
            case AtmNet.R_NO_CASH -> say("gui.cash.r_no_cash", "", GOLD);
            case AtmNet.R_PIN_CHANGED -> { say("gui.cash.r_pin_changed", "", GOOD); go(View.HOME); stage = 0; }
            case AtmNet.R_ACTIVATED -> say("gui.cash.r_activated", "", GOOD);
            case AtmNet.R_LOCKED -> say("gui.cash.r_locked", "", BAD);
            case AtmNet.R_TOO_MUCH -> say("gui.cash.r_too_much", "", GOLD);
            case AtmNet.R_FAIL -> say("gui.cash.r_fail", "", BAD);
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
            else { say("gui.cash.pin_mismatch", "", BAD); stage = 0; }
        } else {                                                              // смена PIN: старый, новый, повтор
            if (stage == 0) { stash1 = v; stage = 1; }
            else if (stage == 1) { stash2 = v; stage = 2; }
            else if (stash2.equals(v)) { send(AtmNet.CHANGE_PIN, stash1, stash2, 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", BAD); stage = 1; }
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


    private void go(View v) {
        view = v;
        viewAt = Util.getMillis();
        input.setLength(0);
        stage = 0;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button != 0 || closing || !AtmCamera.arrived()) return super.mouseClicked(mx, my, button);
        double x = (mx - rx) / sc, y = (my - ry) / sc;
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
        return (c & 0xFF000000) | ((int) r << 16) | ((int) g << 8) | (int) b;
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) (((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = (int) (((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = (int) ((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Прямоугольник со срезанными на 2 px углами. */
    private static void rr(GuiGraphics g, int x, int y, int w, int h, int c) {
        g.fill(x + 2, y, x + w - 2, y + h, c);
        g.fill(x, y + 2, x + w, y + h - 2, c);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, c);
    }

    private boolean over(int x, int y, int w, int h) {
        return lx >= x && lx < x + w && ly >= y && ly < y + h;
    }

    private void panel(GuiGraphics g, int x, int y, int w, int h, int c) {
        rr(g, x, y + 1, w, h, shade(c, -0.5));
        rr(g, x, y, w, h, c);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, shade(c, 0.12));
    }

    private boolean button(GuiGraphics g, int x, int y, int w, int h, int base, boolean enabled, Runnable act) {
        boolean hv = enabled && over(x, y, w, h);
        int c = !enabled ? shade(base, -0.5) : hv ? shade(base, 0.16) : base;
        rr(g, x, y + 1, w, h, shade(base, -0.55));
        rr(g, x, y, w, h, c);
        g.fill(x + 2, y + 1, x + w - 2, y + 2, shade(c, 0.3));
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

    private void wrap(GuiGraphics g, String s, int cx, int y, int w, int color) {
        for (FormattedCharSequence line : font.split(Component.literal(s), w)) {
            g.drawString(font, line, cx - font.width(line) / 2, y, color, false);
            y += 10;
        }
    }

    private static String tr(String key, Object... a) {
        return Component.translatable(key, a).getString();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        if (!AtmCamera.arrived() || closing) {                        // камера ещё едет: экран терминала в мире, наш кадр не нужен
            readyAt = Util.getMillis();
            return;
        }
        float rectH = (float) (AtmCamera.FILL * height);
        sc = rectH / LH;
        rx = width / 2f - LW * sc / 2f;
        ry = height / 2f - rectH / 2f;
        lx = (mx - rx) / sc;
        ly = (my - ry) / sc;
        buttons.clear();
        g.pose().pushPose();
        g.pose().translate(rx, ry, 0);
        g.pose().scale(sc, sc, 1);
        ui(g);
        long since = Util.getMillis() - readyAt;                       // включение экрана: быстро проявляется из чёрного
        if (since < 350) g.fill(0, 0, LW, LH, ((int) (255 * (1 - since / 350f)) << 24));
        g.pose().popPose();
    }

    private void ui(GuiGraphics g) {
        g.fillGradient(0, 0, LW, LH, BG1, BG2);
        g.fillGradient(0, 0, LW, 46, 0x1FFFFFFF, 0x00FFFFFF);
        for (int i = 0; i < 6; i++) g.fill(LW - 30 + i * 4, 17, LW - 28 + i * 4, LH, 0x06FFFFFF);        // косые блики
        topBar(g);
        float e = Math.min(1f, (Util.getMillis() - viewAt) / 260f);
        e = 1 - (1 - e) * (1 - e);
        g.pose().pushPose();
        g.pose().translate((1 - e) * 16, 0, 0);
        if (st == null) ctext(g, "...", LW / 2, 70, MUTED);
        else body(g);
        g.pose().popPose();
        if (Util.getMillis() < toastUntil) {
            int w = font.width(toast) + 18;
            panel(g, LW / 2 - w / 2, LH - 19, w, 13, shade(toastColor, -0.72));
            ctext(g, toast, LW / 2, LH - 16, toastColor);
        }
    }

    private void topBar(GuiGraphics g) {
        g.fill(0, 0, LW, 16, 0xCC0A1022);
        g.fill(0, 16, LW, 17, ACC[ci]);
        rr(g, 5, 3, 10, 10, 0xFFFFD27C);
        rr(g, 7, 5, 6, 6, 0xFFE2A93A);
        g.fill(9, 6, 10, 10, 0xFFFFF1C2);
        text(g, tr("gui.cash.bank"), 19, 4, TEXT);
        if (st != null && st.status() != AtmNet.NO_CARD) {
            String t = tr("gui.cash.tier" + st.tier());
            text(g, t, 98, 4, MUTED);
        }
        boolean sub = st != null && st.status() == AtmNet.OK && view != View.HOME;
        String label = tr(sub ? "gui.cash.back" : "gui.cash.exit");
        int w = font.width(label) + 14;
        boolean hv = button(g, LW - w - 4, 2, w, 12, sub ? 0xFF3B5288 : 0xFF8A3B4A, true, sub ? () -> go(View.HOME) : this::onClose);
        text(g, label, LW - w - 4 + 7, 4, hv ? TEXT : 0xFFE9EEFF);
    }

    private int countOf(Item item) {
        int n = 0;
        var player = Minecraft.getInstance().player;
        if (player == null) return 0;
        for (ItemStack s : player.getInventory().items) if (s.getItem() == item) n += s.getCount();
        for (ItemStack s : player.getInventory().offhand) if (s.getItem() == item) n += s.getCount();
        return n;
    }

    private void body(GuiGraphics g) {
        int cx = LW / 2;
        switch (st.status()) {
            case AtmNet.NO_CARD -> {
                float bob = (float) Math.sin(Util.getMillis() / 380.0) * 2f;
                card(g, cx - 50, 30 + Math.round(bob), 100, 63, 0, "", 0, true);
                big(g, tr("gui.cash.insert"), cx, 106, 1.25f, TEXT);
                ctext(g, tr("gui.cash.insert_hint"), cx, 123, MUTED);
            }
            case AtmNet.FOREIGN -> {
                card(g, cx - 40, 28, 80, 50, st.tier(), st.owner(), st.last4(), false);
                wrap(g, tr("gui.cash.foreign", st.owner()), cx, 90, 190, BAD);
                ctext(g, tr("gui.cash.insert_hint"), cx, 118, MUTED);
            }
            case AtmNet.LOCKED -> {
                big(g, tr("gui.cash.locked", String.valueOf(st.arg())), cx, 66, 1.0f, BAD);
                ctext(g, tr("gui.cash.insert_hint"), cx, 84, MUTED);
            }
            case AtmNet.UNBOUND -> {
                String me = Minecraft.getInstance().player == null ? "" : Minecraft.getInstance().player.getGameProfile().getName();
                card(g, 22, 26, 80, 50, st.tier(), me, 0, false);
                String key = st.hasPin() ? "gui.cash.pin_enter_bind" : stage == 0 ? "gui.cash.set_pin" : "gui.cash.repeat_pin";
                ctext(g, tr("gui.cash.new_card"), 62, 82, TEXT);
                wrap(g, tr(key), 62, 94, 108, MUTED);
                dots(g, 62, 116);
                keypad(g, 120, 24);
            }
            case AtmNet.NEED_PIN -> {
                card(g, 22, 26, 80, 50, st.tier(), st.owner(), st.last4(), false);
                ctext(g, tr("gui.cash.enter_pin"), 62, 84, TEXT);
                dots(g, 62, 100);
                keypad(g, 120, 24);
            }
            default -> home(g, cx);
        }
    }

    private void dots(GuiGraphics g, int cx, int y) {
        for (int i = 0; i < 4; i++) {
            int x = cx - 40 + i * 21;
            boolean cur = i == input.length() && (Util.getMillis() / 450) % 2 == 0;
            rr(g, x, y, 17, 20, 0xFF0A1022);
            rr(g, x + 1, y + 1, 15, 18, i < input.length() ? PANEL_HI : PANEL);
            if (i < input.length()) rr(g, x + 5, y + 7, 7, 7, TEXT);
            else if (cur) g.fill(x + 4, y + 16, x + 13, y + 17, ACC[ci]);
        }
        String hint = (st.status() == AtmNet.UNBOUND && !st.hasPin()) ? stage + 1 + "/2" : (st.status() == AtmNet.OK && view == View.CHPIN) ? stage + 1 + "/3" : "";
        if (!hint.isEmpty()) ctext(g, hint, cx, y + 24, MUTED);
    }

    private void keypad(GuiGraphics g, int x, int y) {
        String[] labels = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "<", "0", "OK"};
        boolean on = inputMode() != 0;
        for (int i = 0; i < 12; i++) {
            int kx = x + (i % 3) * 31, ky = y + (i / 3) * 23;
            final int idx = i;
            int base = i == 9 ? 0xFF9B3F48 : i == 11 ? 0xFF2F8F57 : PANEL_HI;
            boolean hv = button(g, kx, ky, 28, 20, base, on, () -> {
                if (idx == 9) backspace();
                else if (idx == 11) submit();
                else digit(labels[idx].charAt(0));
            });
            big(g, labels[i], kx + 14, ky + 6, 1.2f, on ? (hv ? 0xFFFFFFFF : 0xFFEAF0FF) : 0xFF6C7BA6);
        }
    }

    private void home(GuiGraphics g, int cx) {
        switch (view) {
            case HOME -> {
                card(g, 8, 24, 100, 63, st.tier(), st.owner(), st.last4(), false);
                panel(g, 8, 94, 100, 54, PANEL);
                ctext(g, tr("gui.cash.balance"), 58, 99, MUTED);
                String b = MoneyItem.usd(st.balance());
                big(g, b, 58, 112, Math.min(1.9f, 92f / Math.max(1, font.width(b))), TEXT);
                ctext(g, tr("gui.cash.cash_on_hand", MoneyItem.usd(st.wallet())), 58, 133, MUTED);
                tile(g, 116, 24, 98, 38, 0, tr("gui.cash.deposit"), () -> go(View.DEPOSIT));
                tile(g, 116, 68, 98, 38, 1, tr("gui.cash.withdraw"), () -> go(View.WITHDRAW));
                tile(g, 116, 112, 98, 36, 2, tr("gui.cash.change_pin"), () -> go(View.CHPIN));
            }
            case DEPOSIT -> {
                ctext(g, tr("gui.cash.deposit_hint"), cx, 22, MUTED);
                for (int i = 0; i < Cash.MONEY.size(); i++) {
                    int x = 8 + (i % 5) * 42, y = 34 + (i / 5) * 48;
                    final int idx = i;
                    Item item = Cash.MONEY.get(i).get();
                    int n = countOf(item);
                    boolean hv = button(g, x, y, 38, 44, n > 0 ? PANEL_HI : 0xFF1F2B4D, n > 0, () -> send(AtmNet.DEPOSIT, "", "", idx, hasShiftDown() ? 0 : 1));
                    g.renderItem(new ItemStack(item), x + 11, y + 5);
                    ctext(g, MoneyItem.format(((MoneyItem) item).cents()), x + 19, y + 24, n > 0 ? TEXT : 0xFF6C7BA6);
                    ctext(g, "x" + n, x + 19, y + 34, n > 0 ? (hv ? GOLD : MUTED) : 0xFF56628A);
                }
                button(g, 8, 134, 100, 18, st.wallet() > 0 ? 0xFF2F8F57 : 0xFF23325A, st.wallet() > 0, () -> send(AtmNet.DEPOSIT, "", "", -1, 1));
                ctext(g, tr("gui.cash.deposit_all"), 58, 139, st.wallet() > 0 ? TEXT : 0xFF6C7BA6);
            }
            case WITHDRAW -> {
                for (int i = 0; i < QUICK.length; i++) {
                    int x = 8 + (i % 2) * 52, y = 24 + (i / 2) * 26;
                    long cents = QUICK[i] * 100L;
                    boolean ok = st.balance() >= cents;
                    button(g, x, y, 48, 22, ok ? PANEL_HI : 0xFF1F2B4D, ok, () -> send(AtmNet.WITHDRAW, "", "", cents, 0));
                    ctext(g, "$" + QUICK[i], x + 24, y + 7, ok ? TEXT : 0xFF6C7BA6);
                }
                boolean can = input.length() > 0;
                button(g, 8, 130, 100, 20, can ? 0xFF2F8F57 : 0xFF23325A, can, this::submit);
                ctext(g, tr("gui.cash.withdraw"), 58, 136, can ? TEXT : 0xFF6C7BA6);
                panel(g, 114, 24, 98, 24, 0xFF0A1022);
                String v = input.length() == 0 ? "$0" : "$" + input;
                big(g, v, 163, 30, 1.4f, TEXT);
                keypad(g, 117, 54);
            }
            case CHPIN -> {
                String key = stage == 0 ? "gui.cash.old_pin" : stage == 1 ? "gui.cash.new_pin" : "gui.cash.confirm_pin";
                tileIcon(g, 2, 62, 50, 3, BG1);
                ctext(g, tr(key), 62, 84, TEXT);
                dots(g, 62, 100);
                keypad(g, 120, 24);
            }
        }
    }

    private void tile(GuiGraphics g, int x, int y, int w, int h, int icon, String label, Runnable act) {
        boolean hv = button(g, x, y, w, h, PANEL_HI, true, act);
        tileIcon(g, icon, x + 19, y + h / 2, 2, PANEL_HI);
        text(g, label, x + 38, y + h / 2 - 4, hv ? TEXT : 0xFFE9EEFF);
    }

    /** Пиксельные значки 11x11: 0 — внести, 1 — снять, 2 — ключ (PIN). Центр в (cx, cy), масштаб s. */
    private void tileIcon(GuiGraphics g, int icon, int cx, int cy, int s, int bg) {
        g.pose().pushPose();
        g.pose().translate(cx - 5.5f * s, cy - 5.5f * s, 0);
        g.pose().scale(s, s, 1);
        int c = 0xFFFFFFFF, a = ACC[ci];
        switch (icon) {
            case 0 -> {
                g.fill(0, 9, 11, 11, a);
                g.fill(5, 0, 6, 6, c);
                for (int i = 0; i < 3; i++) g.fill(3 + i, 4 + i, 8 - i, 5 + i, c);
            }
            case 1 -> {
                g.fill(0, 9, 11, 11, a);
                g.fill(5, 3, 6, 8, c);
                for (int i = 0; i < 3; i++) g.fill(3 + i, 2 - i, 8 - i, 3 - i, c);
            }
            default -> {
                g.fill(0, 1, 6, 6, c);
                g.fill(2, 3, 4, 4, bg);
                g.fill(1, 2, 5, 5, c);
                g.fill(2, 3, 4, 4, bg);
                g.fill(5, 3, 11, 4, c);
                g.fill(8, 4, 9, 6, a);
                g.fill(10, 4, 11, 7, a);
            }
        }
        g.pose().popPose();
    }

    /** Карта в стиле предмета: градиент по тиру, чип, значок бесконтактной оплаты, логотип, имя владельца и последние цифры. */
    private void card(GuiGraphics g, int x, int y, int w, int h, int tier, String name, int last4, boolean ghost) {
        int t = Math.min(2, tier);
        int top = ghost ? 0xFF3A4B7A : CARD_TOP[t], bot = ghost ? 0xFF222F55 : CARD_BOT[t], ink = ghost ? 0xFF8C9BC7 : CARD_INK[t];
        for (int r = 0; r < h; r++) {
            int inset = (r == 0 || r == h - 1) ? 3 : (r == 1 || r == h - 2) ? 1 : 0;
            int c = lerp(top, bot, r / (float) (h - 1));
            g.fill(x + inset, y + r, x + w - inset, y + r + 1, c);
            int b0 = x + (int) (w * 0.58f) + r;
            if (b0 + 5 < x + w - inset) g.fill(b0, y + r, b0 + 5, y + r + 1, 0x1FFFFFFF);
        }
        g.fill(x + 3, y, x + w - 3, y + 1, 0x55FFFFFF);
        int cw = Math.max(12, w / 6), ch = Math.max(9, h / 6);
        int cxp = x + w / 8, cyp = y + h / 4;
        rr(g, cxp, cyp, cw, ch, ghost ? 0xFF6A7BAA : 0xFFE9C25A);
        g.fill(cxp + cw / 2, cyp + 1, cxp + cw / 2 + 1, cyp + ch - 1, 0x44000000);
        g.fill(cxp + 1, cyp + ch / 2, cxp + cw - 1, cyp + ch / 2 + 1, 0x44000000);
        int ax = x + w / 3 + 6;
        for (int i = 0; i < 3; i++) g.fill(ax + i * 3, cyp + 1 + (2 - i) , ax + i * 3 + 1, cyp + ch - 1 - (2 - i), ink);
        if (ghost) return;
        rr(g, x + w - 24, y + h - 17, 11, 11, 0xFFE8504F);
        rr(g, x + w - 17, y + h - 17, 11, 11, 0xCCF5B93C);
        String num = last4 > 0 ? "•••• " + last4 : "•••• ••••";
        g.drawString(font, num, x + 8, y + h - 27, ink, false);
        String nm = name.toUpperCase(java.util.Locale.ROOT);
        float s = Math.min(1f, (w - 36f) / Math.max(1, font.width(nm)));
        g.pose().pushPose();
        g.pose().translate(x + 8, y + h - 14, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, nm, 0, 0, ink, false);
        g.pose().popPose();
    }
}
