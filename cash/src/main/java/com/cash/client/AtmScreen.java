package com.cash.client;

import com.cash.Cash;
import com.cash.bank.AtmNet;
import com.cash.bank.Bank;
import com.cash.block.AtmBlock;
import com.cash.item.MoneyItem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Банкомат. Это не окно: камера наезжает на стекло (см. {@link AtmCamera}), а интерфейс рисуется в буфер {@link AtmLayer},
 * который {@link AtmRenderer} натягивает на экран модели в мире. Мышь проецируется на стекло ({@link AtmView}),
 * курсор рисуется прямо на экране. Вид — как у компьютеров мода: светлая шапка со знаком банка, крупные цветные кнопки, спокойный фон.
 */
public class AtmScreen extends Screen {
    private static final int W = AtmLayer.W, H = AtmLayer.H;
    private static final int BG = 0xFFFAF3E0, INK = 0xFF422E24, SUB = 0xFF8A7050, LINE = 0xFFDCC79C, KEY = 0xFFF2E6C8, KEY_HV = 0xFFEADAB2,
            KEY_DN = 0xFFDCC896, KEY_LIP = 0xFFD0B98A, BAR = 0xFFECDEBE, WHITE = 0xFFFFFBF0, GOOD = 0xFF4E9A5E, BAD = 0xFFD2493F;
    /** Главный цвет — как подсветка корпуса: кремовый, медовый, небесный, сакура, мятный. */
    private static final int[] ACCENT = {0xFFC4604C, 0xFFBE6636, 0xFF4675A8, 0xFFB94F60, 0xFF3F8676};
    private static final int[] DEPOSIT_C = {0xFF5C94AE, 0xFF5C94AE, 0xFF4E9A78, 0xFF5C94AE, 0xFF5C94AE};
    private static final int SEND_C = 0xFFD99A34;
    /** Карты: обычная, золотая, чёрная, розовая. */
    private static final int[] CARD_C = {0xFF6AA2D6, 0xFFEEBE5C, 0xFF484454, 0xFFEE9CAE};
    private static final int BARS = 9;
    private static final long[] QUICK = {20, 50, 100, 500};
    private static final long MAX_WITHDRAW = 10_000, MAX_SEND = 100_000;          // в долларах, как на сервере
    private static final long TIMEOUT_MS = 90_000;
    private static final int LIST_ROWS = 5;

    private enum View { HOME, DEPOSIT, WITHDRAW, PICK, SEND, HISTORY, CHPIN }

    private record Hit(float x, float y, float w, float h, Runnable act, boolean enabled) {}

    private final BlockPos pos;
    private final int acc, depositC;
    private AtmNet.State st;
    private List<Bank.Entry> history = List.of();
    private View view = View.HOME;
    private final StringBuilder input = new StringBuilder();
    private String stash1 = "", stash2 = "", target = "";
    private int stage, scroll, prevStatus = -1, pressedKey = -1, lastBad;
    private String toast = "";
    private boolean toastGood;
    private long toastAt = -10_000, openedAt, viewAt, shakeAt = -10_000, lastInput, pressedAt, closeAt;
    private boolean closing, loggedOut, cursorHidden;
    /** «Забыли PIN?»: задаём новый PIN дважды; сервер разрешает это только владельцу карты. */
    private boolean resetting, refreshSent;
    private long lockUntil;
    private final List<Hit> hits = new ArrayList<>();
    private double mx = -1, my = -1;

    public AtmScreen(BlockPos pos) {
        super(Component.translatable("gui.cash.bank"));
        this.pos = pos.immutable();
        Minecraft mc = Minecraft.getInstance();
        BlockState bs = mc.level == null ? null : mc.level.getBlockState(pos);
        int idx = 0;
        for (int i = 0; i < Cash.ATMS.size(); i++) if (bs != null && Cash.ATMS.get(i).get() == bs.getBlock()) idx = i;
        this.acc = ACCENT[Math.min(idx, ACCENT.length - 1)];
        this.depositC = DEPOSIT_C[Math.min(idx, ACCENT.length - 1)];
        Direction facing = bs != null && bs.hasProperty(AtmBlock.FACING) ? bs.getValue(AtmBlock.FACING) : Direction.NORTH;
        AtmView.show(this.pos, facing);
        AtmLayer.prepare();
        openedAt = viewAt = lastInput = Util.getMillis();
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}
    @Override public void render(GuiGraphics g, int x, int y, float pt) {}

    // ================================================================ жизненный цикл
    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        closeAt = Util.getMillis();
        logout();
        AtmFx.eject();
        AtmCamera.close();
    }

    private void logout() {
        if (loggedOut) return;
        loggedOut = true;
        send(AtmNet.LOGOUT, "", "", 0, 0);
    }

    @Override
    public void tick() {
        if (closing) {
            if (!AtmCamera.active() || Util.getMillis() - closeAt > 3000) minecraft.setScreen(null);
            return;
        }
        var p = minecraft.player;
        if (p == null || minecraft.level == null || !AtmBlock.isLowerAtm(minecraft.level.getBlockState(pos))
                || p.position().distanceToSqr(Vec3.atCenterOf(pos.above())) > 7 * 7) {
            onClose();
            return;
        }
        if (Util.getMillis() - lastInput > TIMEOUT_MS) {
            say("gui.cash.r_timeout", "", false);
            onClose();
        }
    }

    @Override
    public void removed() {
        logout();
        AtmView.hide();
        AtmFx.eject();
        AtmCamera.close();
        hideCursor(false);
        super.removed();
    }

    private void send(int kind, String s1, String s2, long n, int m) {
        PacketDistributor.sendToServer(new AtmNet.Action(pos, kind, s1, s2, n, m));
    }

    // ================================================================ сервер -> экран
    public void onState(AtmNet.State s) {
        if (s.status() != prevStatus) {
            viewAt = Util.getMillis();
            input.setLength(0);
            stage = 0;
            if (s.status() != AtmNet.OK) view = View.HOME;
            if (s.status() == AtmNet.NO_CARD) AtmFx.eject();
            else AtmFx.cardIn(pos, cardStack(s.tier()));
            if (s.status() == AtmNet.OK || s.status() == AtmNet.NO_CARD || s.status() == AtmNet.FOREIGN) resetting = false;
        }
        if (s.status() == AtmNet.LOCKED) {
            lockUntil = Util.getMillis() + Math.max(1, s.extra()) * 1000L;
            refreshSent = false;
        }
        prevStatus = s.status();
        st = s;
        switch (s.result()) {
            case AtmNet.R_DEPOSIT -> say("gui.cash.r_deposit", MoneyItem.usd(s.arg()), true);
            case AtmNet.R_WITHDRAW -> {
                say("gui.cash.r_withdraw", MoneyItem.usd(s.arg()), true);
                AtmFx.cash(pos, billsFor(s.arg()));
                AtmCamera.peek();
                go(View.HOME);
            }
            case AtmNet.R_SENT -> { say("gui.cash.r_sent", MoneyItem.usd(s.arg()), true); go(View.HOME); }
            case AtmNet.R_BAD_PIN -> { lastBad = (int) s.arg(); shakeAt = Util.getMillis(); say("gui.cash.r_bad_pin", "", false); }
            case AtmNet.R_NO_FUNDS -> { shakeAt = Util.getMillis(); say("gui.cash.r_no_funds", "", false); }
            case AtmNet.R_NO_CASH -> say("gui.cash.r_no_cash", "", false);
            case AtmNet.R_PIN_CHANGED -> { say("gui.cash.r_pin_changed", "", true); go(View.HOME); }
            case AtmNet.R_ACTIVATED -> say("gui.cash.r_activated", "", true);
            case AtmNet.R_LOCKED -> say("gui.cash.r_locked", "", false);
            case AtmNet.R_TOO_MUCH -> say("gui.cash.r_too_much", "", false);
            case AtmNet.R_NO_TARGET -> { say("gui.cash.r_no_target", "", false); go(View.PICK); }
            case AtmNet.R_FAIL -> say("gui.cash.r_fail", "", false);
            case AtmNet.R_PIN_RESET -> { resetting = false; say("gui.cash.r_pin_reset", "", true); }
            default -> { }
        }
        if (s.result() == AtmNet.R_BAD_PIN || s.result() == AtmNet.R_LOCKED) {
            input.setLength(0);
            stage = 0;
        }
        if (s.status() == AtmNet.OK) lastBad = 0;
    }

    public void onHistory(List<Bank.Entry> list) {
        history = List.copyOf(list);
    }

    private static ItemStack cardStack(int tier) {
        Item it = tier == 1 ? Cash.CARD_GOLD.get() : tier == 2 ? Cash.CARD_BLACK.get() : tier == 3 ? Cash.CARD_SAKURA.get() : Cash.CARD_CLASSIC.get();
        return new ItemStack(it);
    }

    /** До трёх самых крупных купюр (или монет) из выданной суммы — они и видны в окошке; нижняя первой. */
    private static List<ItemStack> billsFor(long cents) {
        List<ItemStack> out = new ArrayList<>();
        for (int i = Cash.MONEY.size() - 1; i >= 0 && out.size() < 3; ) {
            Item item = Cash.MONEY.get(i).get();
            long v = ((MoneyItem) item).cents();
            if (v > cents) { i--; continue; }
            cents -= v;
            out.add(0, new ItemStack(item));
        }
        return out;
    }

    private void say(String key, String arg, boolean good) {
        toast = Component.translatable(key, arg).getString();
        toastGood = good;
        toastAt = Util.getMillis();
    }

    private void go(View v) {
        view = v;
        viewAt = Util.getMillis();
        input.setLength(0);
        stage = 0;
        scroll = 0;
    }

    private void back() {
        if (st != null && st.status() == AtmNet.OK && view != View.HOME) go(view == View.SEND ? View.PICK : View.HOME);
        else onClose();
    }

    // ================================================================ ввод
    /** 0 — ввод не нужен, 1 — PIN (4 цифры), 2 — сумма в долларах. */
    private int inputMode() {
        if (st == null || closing) return 0;
        if (resetting && resettable()) return 1;
        if (st.status() == AtmNet.UNBOUND || st.status() == AtmNet.NEED_PIN) return 1;
        if (st.status() == AtmNet.OK && view == View.CHPIN) return 1;
        if (st.status() == AtmNet.OK && (view == View.WITHDRAW || view == View.SEND)) return 2;
        return 0;
    }

    private long amount() {
        return input.length() == 0 ? 0 : Long.parseLong(input.toString());
    }

    private void digit(char c) {
        int mode = inputMode();
        if (mode == 0) return;
        if (mode == 2 && input.length() == 0 && c == '0') return;
        if (input.length() >= (mode == 1 ? 4 : 6)) { shakeAt = Util.getMillis(); return; }
        input.append(c);
        if (mode == 1 && input.length() == 4) submit();
    }

    private void backspace() {
        if (input.length() > 0) input.setLength(input.length() - 1);
    }

    private boolean canSubmitAmount() {
        long a = amount();
        if (a <= 0 || st == null) return false;
        long max = view == View.SEND ? MAX_SEND : MAX_WITHDRAW;
        return a <= max && a * 100 <= st.balance();
    }

    private void submit() {
        int mode = inputMode();
        if (mode == 2) {
            if (!canSubmitAmount()) { shakeAt = Util.getMillis(); return; }
            if (view == View.SEND) send(AtmNet.TRANSFER, target, "", amount() * 100, 0);
            else send(AtmNet.WITHDRAW, "", "", amount() * 100, 0);
            input.setLength(0);
            return;
        }
        if (mode != 1) return;
        String v = input.toString();
        if (v.length() != 4) { shakeAt = Util.getMillis(); return; }
        input.setLength(0);
        if (resetting && resettable()) {
            if (stage == 0) { stash1 = v; stage = 1; }
            else if (stash1.equals(v)) { send(AtmNet.RESET_PIN, v, "", 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", false); shakeAt = Util.getMillis(); stage = 0; }
            return;
        }
        if (st.status() == AtmNet.NEED_PIN) {
            send(AtmNet.LOGIN, v, "", 0, 0);
        } else if (st.status() == AtmNet.UNBOUND) {
            if (st.hasPin()) send(AtmNet.ACTIVATE, v, "", 0, 0);
            else if (stage == 0) { stash1 = v; stage = 1; }
            else if (stash1.equals(v)) { send(AtmNet.ACTIVATE, v, "", 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", false); shakeAt = Util.getMillis(); stage = 0; }
        } else {                                                                  // смена PIN: старый, новый, повтор
            if (stage == 0) { stash1 = v; stage = 1; }
            else if (stage == 1) { stash2 = v; stage = 2; }
            else if (stash2.equals(v)) { send(AtmNet.CHANGE_PIN, stash1, stash2, 0, 0); stage = 0; }
            else { say("gui.cash.pin_mismatch", "", false); shakeAt = Util.getMillis(); stage = 1; }
        }
    }

    /** Статусы, в которых можно восстановить PIN. */
    private boolean resettable() {
        int s = st.status();
        return s == AtmNet.NEED_PIN || s == AtmNet.LOCKED || (s == AtmNet.UNBOUND && st.hasPin());
    }

    private void startReset() {
        resetting = true;
        stage = 0;
        input.setLength(0);
        viewAt = Util.getMillis();
        beep(1.5F);
    }

    private void press(int key) {
        pressedKey = key;
        pressedAt = Util.getMillis();
        beep(key == 11 ? 1.2F : 1.6F + (key % 3) * 0.08F);
    }

    private void beep(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, 0.22F));
    }

    private boolean ready() {
        return !closing && st != null && AtmCamera.arrived() && Util.getMillis() - openedAt > 500;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        lastInput = Util.getMillis();
        if (key == GLFW.GLFW_KEY_ESCAPE) { back(); return true; }
        if (!ready()) return true;
        int d = key >= GLFW.GLFW_KEY_0 && key <= GLFW.GLFW_KEY_9 ? key - GLFW.GLFW_KEY_0
                : key >= GLFW.GLFW_KEY_KP_0 && key <= GLFW.GLFW_KEY_KP_9 ? key - GLFW.GLFW_KEY_KP_0 : -1;
        if (d >= 0 && inputMode() != 0) { press(d == 0 ? 10 : d - 1); digit((char) ('0' + d)); return true; }
        if (key == GLFW.GLFW_KEY_BACKSPACE && inputMode() != 0) { press(9); backspace(); return true; }
        if ((key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) && inputMode() != 0) { press(11); submit(); return true; }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        lastInput = Util.getMillis();
        if (button != 0 || !ready()) return true;
        double[] m = AtmView.map(x, y);
        if (m == null) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (m[0] >= h.x && m[0] < h.x + h.w && m[1] >= h.y && m[1] < h.y + h.h) {
                if (h.enabled) h.act.run();
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        lastInput = Util.getMillis();
        if (sy != 0) scroll = Math.max(0, scroll + (sy > 0 ? -1 : 1));
        return true;
    }

    // ================================================================ кадр
    /** Рисует экран в буфер (каждый кадр, до мира). */
    public void renderLayer() {
        var win = minecraft.getWindow();
        double gx = minecraft.mouseHandler.xpos() * win.getGuiScaledWidth() / Math.max(1, win.getScreenWidth());
        double gy = minecraft.mouseHandler.ypos() * win.getGuiScaledHeight() / Math.max(1, win.getScreenHeight());
        double[] m = AtmCamera.arrived() && !closing ? AtmView.map(gx, gy) : null;
        mx = m == null ? -1 : m[0];
        my = m == null ? -1 : m[1];
        hideCursor(m != null);
        hits.clear();
        GuiGraphics g = AtmLayer.begin();
        try {
            frame(g);
        } finally {
            AtmLayer.end(g);
        }
    }

    private void hideCursor(boolean hide) {
        if (hide == cursorHidden) return;
        cursorHidden = hide;
        GLFW.glfwSetInputMode(minecraft.getWindow().getWindow(), GLFW.GLFW_CURSOR, hide ? GLFW.GLFW_CURSOR_HIDDEN : GLFW.GLFW_CURSOR_NORMAL);
    }

    private void frame(GuiGraphics g) {
        long now = Util.getMillis();
        g.fill(0, 0, W, H, BG);
        float boot = (now - openedAt) / 1000F;
        if (boot < 0.5F || st == null) {
            splash(g, 1F);
            return;
        }
        statusBar(g);
        body(g);
        float e = Math.min(1F, (now - viewAt) / 170F);                     // смена экрана: короткое проявление
        if (e < 1F) over(g, 0, 17, W, H - 17, BG, 1 - e);
        toast(g, now);
        if (boot < 0.75F) splash(g, 1 - (boot - 0.5F) / 0.25F);
        if (closing) bye(g, Math.min(1F, (now - closeAt) / 220F));
        if (mx >= 0 && !closing) cursor(g, (int) mx, (int) my);
    }

    private void body(GuiGraphics g) {
        if (resetting && resettable()) {
            pinView(g);
            return;
        }
        switch (st.status()) {
            case AtmNet.NO_CARD -> insertCard(g);
            case AtmNet.FOREIGN -> message(g, tr("gui.cash.foreign_title"), tr("gui.cash.foreign", st.owner()), false);
            case AtmNet.LOCKED -> {
                long left = (lockUntil - Util.getMillis() + 999) / 1000;     // секунды идут на клиенте, без пакетов
                if (left <= 0 && !refreshSent) { refreshSent = true; send(AtmNet.REFRESH, "", "", 0, 0); }
                message(g, tr("gui.cash.locked_title"), tr("gui.cash.locked", String.valueOf(Math.max(0, left))), true);
            }
            case AtmNet.UNBOUND, AtmNet.NEED_PIN -> pinView(g);
            default -> {
                switch (view) {
                    case HOME -> home(g);
                    case DEPOSIT -> deposit(g);
                    case WITHDRAW -> amountView(g, false);
                    case PICK -> pick(g);
                    case SEND -> amountView(g, true);
                    case HISTORY -> historyView(g);
                    case CHPIN -> pinView(g);
                }
            }
        }
    }

    // ================================================================ экраны
    private void splash(GuiGraphics g, float alpha) {
        if (alpha <= 0) return;
        over(g, 0, 0, W, H, BG, alpha);
        int a = (int) (alpha * 255) << 24;
        g.pose().pushPose();
        g.pose().translate(0, 0, 450);
        coin(g, W / 2 - 18, 46, 4, a);
        txt(g, tr("gui.cash.bank"), W / 2F, 90, (INK & 0xFFFFFF) | a, 1.5F, 1, 220);
        long t = (Util.getMillis() / 220) % 4;
        for (int i = 0; i < 3; i++) g.fill(W / 2 - 10 + i * 8, 112, W / 2 - 6 + i * 8, 116, ((i < t ? acc : LINE) & 0xFFFFFF) | a);
        g.pose().popPose();
    }

    private static final String[] COIN = {"..hhhhh..", ".h#####s.", "h####dd#s", "h###ddd#s", "h##dddd#s", "h##ddd##s", "h#d#####s", ".h#####s.", "..sssss.."};

    /** Знак банка: монета с листком, 9x9 клеток по k пикселей. */
    static void coin(GuiGraphics g, int x, int y, int k, int alpha) {
        for (int r = 0; r < 9; r++)
            for (int c = 0; c < 9; c++) {
                char ch = COIN[r].charAt(c);
                if (ch != '.') g.fill(x + c * k, y + r * k, x + c * k + k, y + r * k + k, alpha | (ch == 'h' ? 0xFFE9A8 : ch == 's' ? 0xBB9A4F : ch == 'd' ? 0x987D40 : 0xF6CA68));
            }
    }

    private void statusBar(GuiGraphics g) {
        g.fill(0, 0, W, 16, BAR);
        g.fill(0, 16, W, 17, LINE);
        coin(g, 8, 4, 1, 0xFF000000);
        boolean in = st.status() == AtmNet.OK;
        txt(g, tr("gui.cash.bank"), 20, 5, INK, 1, 0, in ? 100 : W - 62);
        for (int i = 0; i < 3; i++) g.fill(W - 14 - i * 7, 6, W - 10 - i * 7, 10, i == 0 ? acc : KEY_DN);
        if (in) txt(g, st.owner(), W - 34, 5, SUB, 1, 2, W - 160);
    }

    private void insertCard(GuiGraphics g) {
        float t = (Util.getMillis() % 2000) / 2000F;
        float k = t < 0.55F ? t / 0.55F : 1;
        k = k * k * (3 - 2 * k);
        int alpha = t < 0.72F ? 255 : (int) (255 * Math.max(0, 1 - (t - 0.72F) / 0.2F));
        miniCard(g, W / 2 - 26, 24 + Math.round(k * 24), 52, 34, alpha, acc);
        g.fill(W / 2 - 40, 71, W / 2 + 40, 100, BG);                           // карта уходит в щель
        rr(g, W / 2 - 38, 68, 76, 4, 2, INK);
        txt(g, tr("gui.cash.insert"), W / 2F, 86, INK, 1.5F, 1, W - 30);
        wrap(g, tr("gui.cash.insert_hint"), W / 2, 106, 190, SUB, 1);
        ghost(g, W / 2F - 40, 146, 80, 20, tr("gui.cash.exit"), true, this::onClose);
    }

    private void message(GuiGraphics g, String title, String text, boolean reset) {
        rr(g, W / 2 - 11, 30, 22, 22, 7, BAD);
        g.fill(W / 2 - 1, 35, W / 2 + 1, 43, WHITE);
        g.fill(W / 2 - 1, 45, W / 2 + 1, 47, WHITE);
        txt(g, title, W / 2F, 64, INK, 1.5F, 1, W - 30);
        wrap(g, text, W / 2, 84, 196, SUB, 1);
        if (reset) {
            ghost(g, W / 2F - 86, 144, 82, 20, tr("gui.cash.exit"), true, this::onClose);
            primary(g, W / 2F + 4, 144, 82, 20, tr("gui.cash.forgot"), true, this::startReset);
        } else {
            ghost(g, W / 2F - 32, 144, 64, 20, tr("gui.cash.exit"), true, this::onClose);
        }
    }

    private void pinView(GuiGraphics g) {
        String title, sub, hint = "";
        int hintColor = SUB;
        boolean reset = resetting && resettable();
        boolean chpin = st.status() == AtmNet.OK || reset;
        if (reset) {
            title = tr(stage == 0 ? "gui.cash.new_pin" : "gui.cash.confirm_pin");
            sub = tr("gui.cash.t_reset");
            hint = tr("gui.cash.step", stage + 1, 2);
        } else if (chpin) {
            title = tr(stage == 0 ? "gui.cash.old_pin" : stage == 1 ? "gui.cash.new_pin" : "gui.cash.confirm_pin");
            sub = tr("gui.cash.t_pin");
            hint = tr("gui.cash.step", stage + 1, 3);
        } else if (st.status() == AtmNet.UNBOUND) {
            title = tr(st.hasPin() ? "gui.cash.confirm_bind" : stage == 0 ? "gui.cash.set_pin" : "gui.cash.repeat_pin");
            sub = tr("gui.cash.new_card");
            if (!st.hasPin()) hint = tr("gui.cash.step", stage + 1, 2);
        } else {
            title = tr("gui.cash.enter_pin");
            sub = st.owner() + "  \u2022\u2022 " + st.last4();
            if (lastBad > 0) { hint = tr("gui.cash.tries", lastBad); hintColor = BAD; }
        }
        if (!chpin) miniCard(g, 14, 24, 30, 20, 255, cardColor());
        int ty = chpin ? 30 : 52;
        int lines = wrap(g, title, 14, ty, 104, INK, 0);
        txt(g, sub, 14, ty + lines * 10 + 2, SUB, 1, 0, 104);
        dots(g, 14, 90);
        if (!hint.isEmpty()) txt(g, hint, 14, 117, hintColor, 1, 0, 104);
        if (!chpin && resettable()) {                                         // ссылка «Забыли PIN?»
            String f = tr("gui.cash.forgot_q");
            int fw = Math.min(104, font.width(f));
            boolean hv = hover(12, 128, fw + 4, 12);
            txt(g, f, 14, 130, hv ? shadeAcc(0.2F) : acc, 1, 0, 104);
            g.fill(14, 139, 14 + fw, 140, hv ? shadeAcc(0.2F) : acc);
            hit(12, 128, fw + 4, 12, this::startReset, true);
        }
        Runnable cancel = reset ? () -> { resetting = false; stage = 0; input.setLength(0); viewAt = Util.getMillis(); }
                : chpin ? () -> go(View.HOME) : this::onClose;
        ghost(g, 14, 148, 60, 18, tr(chpin ? "gui.cash.cancel" : "gui.cash.exit"), true, cancel);
        keypad(g, 128, 34);
    }

    private void home(GuiGraphics g) {
        txt(g, tr("gui.cash.balance"), 12, 23, SUB, 1, 0, 100);
        txt(g, MoneyItem.usd(st.balance()), 12, 34, INK, 2, 0, 102);
        txt(g, tr("gui.cash.cash_on_hand", MoneyItem.usd(st.wallet())), 12, 54, SUB, 1, 0, 102);
        miniCard(g, 12, 68, 28, 19, 255, cardColor());
        txt(g, "\u2022\u2022\u2022\u2022 " + st.last4(), 46, 69, INK, 1, 0, 68);
        txt(g, tr("gui.cash.tier" + Math.max(0, Math.min(3, st.tier()))), 46, 79, SUB, 1, 0, 68);
        g.fill(12, 94, 114, 95, LINE);
        chart(g);
        big(g, 122, 22, tr("gui.cash.m_withdraw"), 1, acc, () -> go(View.WITHDRAW));
        big(g, 122, 53, tr("gui.cash.m_deposit"), 0, depositC, () -> go(View.DEPOSIT));
        big(g, 122, 84, tr("gui.cash.m_send"), 2, SEND_C, () -> go(View.PICK));
        soft(g, 122, 117, 53, 22, tr("gui.cash.m_history"), INK, () -> go(View.HISTORY));
        soft(g, 178, 117, 53, 22, tr("gui.cash.m_pin"), INK, () -> go(View.CHPIN));
        soft(g, 122, 144, 109, 22, tr("gui.cash.m_exit"), BAD, this::onClose);
    }

    /** Последние операции столбиками: пришло — зелёные, ушло — цвета корпуса. Наведёшь мышь — видно, что это было. */
    private void chart(GuiGraphics g) {
        int n = Math.min(BARS, history.size()), base = 150, tall = 34;
        if (n == 0) {
            txt(g, tr("gui.cash.recent"), 12, 101, SUB, 1, 0, 100);
            for (int i = 0; i < BARS; i++) rr(g, 12 + i * 11, base - 6 - (i * 5) % 9, 8, 6 + (i * 5) % 9, 2, KEY);
            txt(g, tr("gui.cash.empty"), 12, 156, SUB, 1, 0, 102);
            return;
        }
        long max = 1;
        for (int i = 0; i < n; i++) max = Math.max(max, history.get(i).cents());
        int pick = 0;
        for (int i = 0; i < BARS; i++) if (i < n && hover(12 + (BARS - 1 - i) * 11 - 1, 108, 11, base - 108)) pick = i;
        for (int i = 0; i < BARS; i++) {
            int x = 12 + (BARS - 1 - i) * 11;                               // свежие — справа
            if (i >= n) { rr(g, x, base - 4, 8, 4, 1, KEY); continue; }
            Bank.Entry e = history.get(i);
            int h = Math.max(5, (int) Math.round(tall * Math.sqrt(e.cents() / (double) max)));
            int c = plus(e) ? GOOD : acc;
            rr(g, x, base - h, 8, h, 2, i == pick ? c : pale(c));
        }
        Bank.Entry e = history.get(pick);
        txt(g, tr("gui.cash.recent"), 12, 101, SUB, 1, 0, 102);
        String amt = signed(e);
        int aw = Math.min(70, font.width(amt));
        txt(g, amt, 114, 156, plus(e) ? GOOD : INK, 1, 2, 70);
        txt(g, shortLabel(e), 12, 156, INK, 1, 0, Math.max(12, 98 - aw));
    }

    private static int pale(int c) {
        int r = c >> 16 & 255, gg = c >> 8 & 255, b = c & 255;
        return 0xFF000000 | (r + (250 - r) * 55 / 100) << 16 | (gg + (243 - gg) * 55 / 100) << 8 | (b + (224 - b) * 55 / 100);
    }

    private int cardColor() {
        return CARD_C[st == null ? 0 : Math.max(0, Math.min(3, st.tier()))];
    }

    private static int shade(int c, float f) {
        int r = (c >> 16) & 255, gg = (c >> 8) & 255, b = c & 255;
        return 0xFF000000 | ((int) (r * (1 - f)) << 16) | ((int) (gg * (1 - f)) << 8) | (int) (b * (1 - f));
    }

    /** Крупная цветная кнопка со значком. */
    private void big(GuiGraphics g, int x, int y, String label, int icon, int color, Runnable act) {
        boolean hv = hover(x, y, 109, 27);
        rr(g, x, y + 1, 109, 27, 5, shade(color, 0.22F));
        rr(g, x, y, 109, 26, 5, hv ? shade(color, 0.07F) : color);
        icon(g, icon, x + 10, y + 13, WHITE);
        txt(g, label, x + 27, y + 9, WHITE, 1, 0, 68);
        chevron(g, x + 98, y + 10, WHITE, false);
        hit(x, y, 109, 28, () -> { beep(1.5F); act.run(); }, true);
    }

    /** Спокойная кнопка: надпись по центру. */
    private void soft(GuiGraphics g, int x, int y, int w, int h, String label, int color, Runnable act) {
        boolean hv = hover(x, y, w, h);
        rr(g, x, y + 1, w, h, 4, KEY_LIP);
        rr(g, x, y, w, h, 4, hv ? KEY_HV : KEY);
        txt(g, label, x + w / 2F, y + (h - 8) / 2F, color, 1, 1, w - 6);
        hit(x, y, w, h + 1, () -> { beep(1.5F); act.run(); }, true);
    }

    private void header(GuiGraphics g, String title, String right) {
        boolean hv = hover(8, 19, 110, 17);
        if (hv) rr(g, 8, 19, Math.min(110, font.width(title) + 24), 17, 3, KEY);
        chevron(g, 14, 24, INK, true);
        txt(g, title, 22, 24, INK, 1, 0, right.isEmpty() ? 200 : 110);
        if (!right.isEmpty()) txt(g, right, W - 14, 24, SUB, 1, 2, 100);
        hit(8, 19, Math.min(110, font.width(title) + 24), 17, this::back, true);
    }

    private void deposit(GuiGraphics g) {
        header(g, tr("gui.cash.t_deposit"), "");
        for (int i = 0; i < Math.min(10, Cash.MONEY.size()); i++) {
            int x = 14 + (i % 5) * 43, y = 40 + (i / 5) * 48;
            final int idx = i;
            Item item = Cash.MONEY.get(i).get();
            int n = countOf(item);
            boolean on = n > 0, hv = on && hover(x, y, 39, 44);
            if (on) rr(g, x, y, 39, 44, 3, hv ? KEY_HV : KEY);
            else outline(g, x, y, 39, 44, LINE);
            g.pose().pushPose();
            g.pose().translate(x + 7.5F, y, 0);
            g.pose().scale(1.5F, 1.5F, 1.5F);
            g.renderItem(new ItemStack(item), 0, 0);
            g.pose().popPose();
            if (!on) over(g, x + 1, y + 1, 37, 42, BG, 0.6F);
            txt(g, MoneyItem.format(((MoneyItem) item).cents()), x + 19.5F, y + 23, on ? INK : SUB, 1, 1, 37);
            txt(g, "\u00d7" + n, x + 19.5F, y + 33, SUB, 1, 1, 37);
            hit(x, y, 39, 44, () -> { beep(1.4F); send(AtmNet.DEPOSIT, "", "", idx, hasShiftDown() ? 0 : 1); }, on);
        }
        txt(g, tr("gui.cash.you_have", MoneyItem.usd(st.wallet())), 14, 144, INK, 1, 0, 108);
        txt(g, tr("gui.cash.shift_one"), 14, 156, SUB, 1, 0, 108);
        primary(g, 130, 144, 96, 22, tr("gui.cash.deposit_all"), st.wallet() > 0, () -> send(AtmNet.DEPOSIT, "", "", -1, 1));
    }

    private void amountView(GuiGraphics g, boolean transfer) {
        header(g, tr(transfer ? "gui.cash.t_send" : "gui.cash.t_withdraw"), "");
        int y0 = 40;
        if (transfer) {
            PlayerInfo info = minecraft.getConnection() == null ? null : minecraft.getConnection().getPlayerInfo(target);
            if (info != null) PlayerFaceRenderer.draw(g, info.getSkin(), 14, 40, 12);
            txt(g, target, info != null ? 31 : 14, 42, INK, 1, 0, info != null ? 85 : 102);
            y0 = 58;
        }
        float dx = shake();
        String amt = "$" + (input.length() == 0 ? "0" : group(input.toString()));
        g.pose().pushPose();
        g.pose().translate(dx, 0, 0);
        txt(g, amt, 14, y0 + 2, input.length() == 0 ? SUB : INK, 2.5F, 0, 102);
        g.pose().popPose();
        g.fill(14, y0 + 26, 116, y0 + 27, input.length() == 0 ? LINE : acc);
        txt(g, tr("gui.cash.available", MoneyItem.usd(st.balance())), 14, y0 + 31, SUB, 1, 0, 102);
        if (!transfer) {
            for (int i = 0; i < QUICK.length; i++) {
                final long v = QUICK[i];
                ghost(g, 14 + (i % 2) * 52, 92 + (i / 2) * 24, 50, 20, "$" + v, st.balance() >= v * 100, () -> {
                    beep(1.5F);
                    input.setLength(0);
                    input.append(v);
                });
            }
        }
        primary(g, 14, 146, 102, 22, tr(transfer ? "gui.cash.do_send" : "gui.cash.do_withdraw"), canSubmitAmount(), this::submit);
        keypad(g, 128, 34);
    }

    private void pick(GuiGraphics g) {
        header(g, tr("gui.cash.t_send"), tr("gui.cash.pick"));
        List<PlayerInfo> list = others();
        if (list.isEmpty()) {
            wrap(g, tr("gui.cash.nobody"), W / 2, 90, 190, SUB, 1);
            return;
        }
        scroll = Math.min(scroll, Math.max(0, list.size() - LIST_ROWS));
        for (int i = 0; i < Math.min(LIST_ROWS, list.size() - scroll); i++) {
            PlayerInfo p = list.get(scroll + i);
            String name = p.getProfile().getName();
            int y = 40 + i * 25;
            boolean hv = hover(10, y, 220, 24);
            if (hv) rr(g, 10, y, 220, 24, 3, KEY);
            PlayerFaceRenderer.draw(g, p.getSkin(), 16, y + 4, 16);
            txt(g, name, 40, y + 8, INK, 1, 0, 160);
            chevron(g, 222, y + 9, SUB, false);
            if (i < LIST_ROWS - 1 && !hv) g.fill(40, y + 24, 226, y + 25, LINE);
            hit(10, y, 220, 24, () -> { beep(1.5F); target = name; go(View.SEND); }, true);
        }
        scrollBar(g, list.size());
    }

    private void historyView(GuiGraphics g) {
        header(g, tr("gui.cash.t_history"), "");
        if (history.isEmpty()) {
            txt(g, tr("gui.cash.no_ops"), W / 2F, 90, SUB, 1, 1, 200);
            return;
        }
        scroll = Math.min(scroll, Math.max(0, history.size() - LIST_ROWS));
        for (int i = 0; i < Math.min(LIST_ROWS, history.size() - scroll); i++) {
            Bank.Entry e = history.get(scroll + i);
            int y = 40 + i * 26;
            String amt = signed(e);
            txt(g, amt, 222, y + 7, plus(e) ? GOOD : INK, 1, 2, 80);
            int aw = Math.min(80, font.width(amt));
            txt(g, label(e), 14, y + 2, INK, 1, 0, 200 - aw);
            txt(g, tr("gui.cash.when", e.time() / 24000 + 1, clock(e.time())), 14, y + 12, SUB, 1, 0, 200 - aw);
            if (i < LIST_ROWS - 1) g.fill(14, y + 24, 226, y + 25, LINE);
        }
        scrollBar(g, history.size());
    }

    private void scrollBar(GuiGraphics g, int total) {
        if (total <= LIST_ROWS) return;
        int track = 124, h = Math.max(12, track * LIST_ROWS / total);
        int y = 40 + (track - h) * scroll / Math.max(1, total - LIST_ROWS);
        g.fill(W - 5, 40, W - 4, 40 + track, LINE);
        g.fill(W - 6, y, W - 3, y + h, SUB);
    }

    private void bye(GuiGraphics g, float a) {
        over(g, 0, 0, W, H, BG, a);
        int al = (int) (a * 255) << 24;
        g.pose().pushPose();
        g.pose().translate(0, 0, 450);
        txt(g, tr("gui.cash.bye"), W / 2F, 74, (INK & 0xFFFFFF) | al, 1.5F, 1, W - 30);
        txt(g, tr("gui.cash.bye2"), W / 2F, 94, (SUB & 0xFFFFFF) | al, 1, 1, W - 30);
        g.pose().popPose();
    }

    /** Сообщение выезжает поверх шапки: кнопки и цифры под ним не прячутся. */
    private void toast(GuiGraphics g, long now) {
        long age = now - toastAt;
        if (age > 2600 || toast.isEmpty()) return;
        float in = Math.min(1F, age / 160F), out = age > 2350 ? (2600 - age) / 250F : 1F;
        int y = Math.round(-17 + 17 * Math.min(in, out));
        String s = ellipsize(toast, W - 40);
        int x = W / 2 - (font.width(s) + 12) / 2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(0, y, W, y + 17, toastGood ? GOOD : BAD);
        g.fill(0, y + 16, W, y + 17, toastGood ? 0xFF3C7D4A : 0xFFA8362E);
        if (toastGood) {                                                    // галочка
            for (int i = 0; i < 3; i++) g.fill(x + i, y + 8 + i, x + i + 2, y + 9 + i, WHITE);
            for (int i = 0; i < 5; i++) g.fill(x + 3 + i, y + 9 - i, x + 5 + i, y + 10 - i, WHITE);
        } else {
            g.fill(x + 3, y + 4, x + 5, y + 9, WHITE);
            g.fill(x + 3, y + 10, x + 5, y + 12, WHITE);
        }
        g.drawString(font, s, x + 12, y + 4, WHITE, false);
        g.pose().popPose();
    }

    // ================================================================ детали
    private void keypad(GuiGraphics g, int x0, int y0) {
        boolean on = inputMode() != 0;
        boolean amountMode = inputMode() == 2;
        for (int i = 0; i < 12; i++) {
            int x = x0 + (i % 3) * 34, y = y0 + (i / 3) * 29;
            final int k = i;
            boolean down = pressedKey == i && Util.getMillis() - pressedAt < 130;
            boolean ok = i == 11, hv = on && hover(x, y, 32, 27);
            boolean okEnabled = !ok || (amountMode ? canSubmitAmount() : input.length() == 4);
            int fill = ok ? (okEnabled ? acc : LINE) : down ? KEY_DN : hv ? KEY_HV : KEY;
            if (ok && okEnabled && (hv || down)) fill = shadeAcc(down ? 0.2F : 0.1F);
            rr(g, x, y + 1, 32, 27, 4, ok && okEnabled ? shadeAcc(0.24F) : KEY_LIP);          // толщина клавиши
            rr(g, x, down ? y + 1 : y, 32, down ? 27 : 26, 4, fill);
            if (i == 9) backIcon(g, x + 16, y + 13, on ? INK : SUB);
            else if (ok) txt(g, "OK", x + 16, y + 9, okEnabled ? WHITE : SUB, 1, 1, 30);
            else txt(g, String.valueOf(i == 10 ? 0 : i + 1), x + 16.5F, y + 8, on ? INK : SUB, 1.5F, 1, 30);
            hit(x, y, 32, 27, () -> {
                press(k);
                if (k == 9) backspace();
                else if (k == 11) submit();
                else digit((char) ('0' + (k == 10 ? 0 : k + 1)));
            }, on);
        }
    }

    private void dots(GuiGraphics g, int x0, int y) {
        float dx = shake();
        for (int i = 0; i < 4; i++) {
            int x = Math.round(x0 + i * 25 + dx);
            boolean cur = i == input.length();
            rr(g, x, y, 21, 24, 5, cur ? acc : LINE);
            rr(g, x + 1, y + 1, 19, 22, 4, WHITE);
            if (i < input.length()) rr(g, x + 7, y + 8, 7, 7, 2, INK);
            else if (cur && (Util.getMillis() / 450) % 2 == 0) g.fill(x + 7, y + 17, x + 14, y + 18, acc);
        }
    }

    private float shake() {
        long t = Util.getMillis() - shakeAt;
        if (t > 360) return 0;
        return (float) Math.sin(t / 22.0) * 3F * (1 - t / 360F);
    }

    private void miniCard(GuiGraphics g, int x, int y, int w, int h, int alpha, int color) {
        if (alpha <= 4) return;
        int a = alpha << 24, sy = y + Math.max(2, h / 6), sh = Math.max(2, h / 6);
        rr(g, x, y, w, h, h > 24 ? 4 : 2, a | (color & 0xFFFFFF));
        g.fill(x, sy, x + w, sy + sh, a | ((color & 0xFFFFFF) == 0x484454 ? 0x74707E : INK & 0xFFFFFF));
        int cw = Math.max(4, w / 6), ch = Math.max(3, h / 6), cy = y + h * 6 / 11;
        g.fill(x + w / 8, cy, x + w / 8 + cw, cy + ch, a | 0xECBE58);
        g.fill(x + w - w / 8 - w / 4, cy + ch - 1, x + w - w / 8, cy + ch, a | 0xFFFFFF);
    }

    /** Значки кнопок 9x9 (центр строки — y): внести, снять, перевести. */
    private void icon(GuiGraphics g, int kind, int x, int y, int c) {
        switch (kind) {
            case 0 -> {                                                     // стрелка вниз в лоток
                g.fill(x + 4, y - 4, x + 5, y + 2, c);
                g.fill(x + 2, y, x + 7, y + 1, c); g.fill(x + 3, y + 1, x + 6, y + 2, c);
                g.fill(x, y + 3, x + 9, y + 4, c); g.fill(x, y + 2, x + 1, y + 4, c); g.fill(x + 8, y + 2, x + 9, y + 4, c);
            }
            case 1 -> {                                                     // стрелка вверх из лотка
                g.fill(x + 4, y - 3, x + 5, y + 2, c);
                g.fill(x + 2, y - 2, x + 7, y - 1, c); g.fill(x + 3, y - 3, x + 6, y - 2, c);
                g.fill(x, y + 3, x + 9, y + 4, c); g.fill(x, y + 2, x + 1, y + 4, c); g.fill(x + 8, y + 2, x + 9, y + 4, c);
            }
            case 2 -> {                                                     // две стрелки
                g.fill(x, y - 2, x + 8, y - 1, c); g.fill(x + 6, y - 4, x + 7, y + 1, c); g.fill(x + 7, y - 3, x + 8, y, c);
                g.fill(x + 1, y + 2, x + 9, y + 3, c); g.fill(x + 2, y, x + 3, y + 5, c); g.fill(x + 1, y + 1, x + 2, y + 4, c);
            }
            default -> { }
        }
    }

    private static void chevron(GuiGraphics g, int x, int y, int c, boolean left) {
        for (int i = 0; i < 4; i++) {
            int dx = left ? 3 - i : i, row = i;
            g.fill(x + dx, y + row, x + dx + 1, y + row + 1, c);
            g.fill(x + dx, y + 6 - row, x + dx + 1, y + 7 - row, c);
        }
    }

    private static void backIcon(GuiGraphics g, int cx, int cy, int c) {
        g.fill(cx - 2, cy - 4, cx + 6, cy - 3, c);
        g.fill(cx - 2, cy + 3, cx + 6, cy + 4, c);
        g.fill(cx + 5, cy - 3, cx + 6, cy + 3, c);
        for (int i = 0; i < 4; i++) {
            g.fill(cx - 6 + i, cy - i, cx - 5 + i, cy - i + 1, c);
            g.fill(cx - 6 + i, cy + i, cx - 5 + i, cy + i + 1, c);
        }
        for (int i = 0; i < 3; i++) {
            g.fill(cx + i, cy - 1 + i, cx + i + 1, cy + i, c);
            g.fill(cx + 2 - i, cy - 1 + i, cx + 3 - i, cy + i, c);
        }
    }

    private void cursor(GuiGraphics g, int x, int y) {
        String[] rows = {"X", "XX", "XoX", "XooX", "XoooX", "XooooX", "XoooooX", "XooooXXX", "XoXoX", "XX XoX", "X  XoX", "    XX"};
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        for (int r = 0; r < rows.length; r++)
            for (int c = 0; c < rows[r].length(); c++) {
                char ch = rows[r].charAt(c);
                if (ch == 'X') g.fill(x + c, y + r, x + c + 1, y + r + 1, INK);
                else if (ch == 'o') g.fill(x + c, y + r, x + c + 1, y + r + 1, BG);
            }
        g.pose().popPose();
    }

    private void primary(GuiGraphics g, float x, float y, int w, int h, String label, boolean on, Runnable act) {
        boolean hv = on && hover(x, y, w, h);
        rr(g, (int) x, (int) y + 1, w, h, 4, on ? shadeAcc(0.22F) : LINE);
        rr(g, (int) x, (int) y, w, h, 4, on ? (hv ? shadeAcc(0.08F) : acc) : KEY);
        txt(g, label, x + w / 2F, y + (h - 8) / 2F, on ? WHITE : SUB, 1, 1, w - 8);
        hit(x, y, w, h, () -> { beep(1.3F); act.run(); }, on);
    }

    private void ghost(GuiGraphics g, float x, float y, int w, int h, String label, boolean on, Runnable act) {
        boolean hv = on && hover(x, y, w, h);
        if (hv) rr(g, (int) x, (int) y, w, h, 4, KEY);
        else outline(g, (int) x, (int) y, w, h, LINE);
        txt(g, label, x + w / 2F, y + (h - 8) / 2F, on ? INK : SUB, 1, 1, w - 6);
        hit(x, y, w, h, act, on);
    }

    private int shadeAcc(float f) {
        int r = (acc >> 16) & 255, gg = (acc >> 8) & 255, b = acc & 255;
        return 0xFF000000 | ((int) (r * (1 - f)) << 16) | ((int) (gg * (1 - f)) << 8) | (int) (b * (1 - f));
    }

    // ================================================================ примитивы
    private boolean hover(float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void hit(float x, float y, float w, float h, Runnable act, boolean on) {
        hits.add(new Hit(x, y, w, h, act, on));
    }

    /** Скруглённый прямоугольник радиуса r (лесенкой, по пикселям холста). */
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

    /** Полупрозрачная заливка поверх всего (в том числе значков предметов). */
    private static void over(GuiGraphics g, int x, int y, int w, int h, int color, float a) {
        if (a <= 0.003F) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x, y, x + w, y + h, ((int) (Math.min(1, a) * 255) << 24) | (color & 0xFFFFFF));
        g.pose().popPose();
    }

    /**
     * Текст, который всегда влезает: крупный кегль уменьшается шагами по 0.5 (пиксели остаются чёткими), а если и в
     * кегле 1 не влезает — чуть сжимается и только потом обрезается многоточием. align: 0 — слева, 1 — по центру, 2 — справа от x.
     */
    private void txt(GuiGraphics g, String s, float x, float y, int color, float scale, int align, int maxW) {
        if (s == null || s.isEmpty()) return;
        float sc = scale;
        while (sc > 1 && font.width(s) * sc > maxW) sc -= 0.5F;
        float w0 = font.width(s) * sc;                                        // чуть длиннее места — сжимается, и только потом многоточие
        if (w0 > maxW) sc *= Math.max(0.72F, maxW / w0);
        if (font.width(s) * sc > maxW + 0.5F) s = ellipsize(s, (int) (maxW / sc));
        float w = font.width(s) * sc;
        float dx = align == 0 ? x : align == 1 ? x - w / 2 : x - w;
        dx = Math.round(dx * 2) / 2F;
        float dy = Math.round((y + (scale - sc) * 3.5F) * 2) / 2F;
        g.pose().pushPose();
        g.pose().translate(dx, dy, 0);
        g.pose().scale(sc, sc, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    /** Перенос по словам; возвращает число строк. align 0 — от x, 1 — по центру x. */
    private int wrap(GuiGraphics g, String s, int x, int y, int maxW, int color, int align) {
        List<FormattedCharSequence> lines = font.split(FormattedText.of(s), maxW);
        int n = Math.min(lines.size(), 4);
        for (int i = 0; i < n; i++) {
            FormattedCharSequence l = lines.get(i);
            int lx = align == 1 ? x - font.width(l) / 2 : x;
            g.drawString(font, l, lx, y + i * 10, color, false);
        }
        return Math.max(1, n);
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

    private static String clock(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        long h = (t / 1000 + 6) % 24, m = (t % 1000) * 60 / 1000;
        return String.format("%02d:%02d", h, m);
    }

    /** 12500 -> «12 500». */
    private static String group(String digits) {
        StringBuilder sb = new StringBuilder();
        int n = digits.length();
        for (int i = 0; i < n; i++) {
            if (i > 0 && (n - i) % 3 == 0) sb.append(' ');
            sb.append(digits.charAt(i));
        }
        return sb.toString();
    }

    private static boolean plus(Bank.Entry e) {
        return e.kind() == Bank.K_DEPOSIT || e.kind() == Bank.K_RECEIVED || e.kind() == Bank.K_SALE;
    }

    private static String signed(Bank.Entry e) {
        return (plus(e) ? "+" : "\u2212") + MoneyItem.usd(e.cents());
    }

    private static String label(Bank.Entry e) {
        return tr("gui.cash.h" + Math.max(0, Math.min(5, e.kind())), e.other());
    }

    private static String shortLabel(Bank.Entry e) {
        return e.kind() == Bank.K_SENT || e.kind() == Bank.K_RECEIVED ? e.other() : tr("gui.cash.s" + Math.max(0, Math.min(5, e.kind())));
    }

    private int countOf(Item item) {
        var p = minecraft.player;
        if (p == null) return 0;
        int n = 0;
        for (ItemStack s : p.getInventory().items) if (s.getItem() == item) n += s.getCount();
        for (ItemStack s : p.getInventory().offhand) if (s.getItem() == item) n += s.getCount();
        return n;
    }

    private List<PlayerInfo> others() {
        var conn = minecraft.getConnection();
        if (conn == null || minecraft.player == null) return List.of();
        var me = minecraft.player.getUUID();
        List<PlayerInfo> out = new ArrayList<>();
        for (PlayerInfo p : conn.getOnlinePlayers()) if (!p.getProfile().getId().equals(me)) out.add(p);
        out.sort(Comparator.comparing(p -> p.getProfile().getName().toLowerCase(java.util.Locale.ROOT)));
        return out;
    }
}
