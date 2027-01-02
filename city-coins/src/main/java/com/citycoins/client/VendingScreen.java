package com.citycoins.client;

import com.citycoins.bank.VendNet;
import com.citycoins.block.Shelf;
import com.citycoins.block.VendingBlock;
import com.citycoins.block.VendingBlockEntity;
import com.citycoins.block.VendingBlockEntity.Offer;
import com.citycoins.item.MoneyItem;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Покупка прямо на автомате: окна нет, камера стоит перед витриной ({@link VendCamera}), а мышь нажимает на сами товары, клавиши,
 * щель для карты и лоток. Всё живое на автомате рисует {@link VendingRenderer}; здесь — ввод, подпись у курсора и полоска внизу.
 */
public class VendingScreen extends Screen {
    private static final int BG = 0xFFFAF3E0, INK = 0xFF422E24, SUB = 0xFF8A7050, LINE = 0xFFDCC79C, KEY_C = 0xFFF2E6C8, KEY_HV = 0xFFEADAB2, WHITE = 0xFFFFFBF0,
            GOOD = 0xFF4E9A5E, BAD = 0xFFD2493F;
    /** На что показывает мышь: 0..15 — места на полках, дальше части панели. */
    public static final int NOTHING = -1, KEY = 20, SAVE = 30, REMOVE = 31, CARD = 32, COIN = 33, CANCEL = 34, TRAY = 35;
    /** Галочка и крестик на экранчике. */
    static final float SAVE_X = 12.95F, REMOVE_X = 15.85F, BOX_Y = 46.2F, BOX = 2.4F;
    private static final int[] QTY = {1, 4, 8, 16};

    private record Hit(int x, int y, int w, int h, Runnable act) {}

    private static VendingScreen current;

    private final BlockPos pos;
    private final Direction facing;
    private VendNet.State st;
    private Shelf seen = Shelf.NONE;
    private int sel = NOTHING, qty = 1, hot = NOTHING, trayCount, traySlot, landing;
    private boolean edit, closing, payingCard, fresh;
    private final StringBuilder price = new StringBuilder();
    private String toast = "", payMesh;
    private boolean toastGood;
    private long toastAt = -10_000, okAt = -10_000, badAt = -10_000, sentAt = -10_000, payAt = -10_000, hotAt, landAt, closeAt, beepAt;
    private ItemStack tray = ItemStack.EMPTY, landingStack = ItemStack.EMPTY;
    private final List<Hit> hits = new ArrayList<>();
    private int mx, my, barTop;

    public VendingScreen(VendNet.State s) {
        super(Component.translatable("gui.city_coins.vending"));
        pos = s.pos().immutable();
        Minecraft mc = Minecraft.getInstance();
        BlockState bs = mc.level == null ? null : mc.level.getBlockState(pos);
        facing = bs != null && bs.hasProperty(VendingBlock.FACING) ? bs.getValue(VendingBlock.FACING) : Direction.SOUTH;
        st = s;
        current = this;
        seen = shelf();
        if (seen.isEmpty() && s.admin()) setEdit(true);                 // пустой автомат админу показываем сразу для настройки
    }

    // ================================================================ для рисования
    /** Экран, открытый у этого автомата, пока камера у него. */
    @Nullable
    static VendingScreen live(BlockPos p) {
        return current != null && current.pos.equals(p) ? current : null;
    }

    int hot() { return hot; }
    int selected() { return sel; }
    int quantity() { return qty; }
    boolean editing() { return edit; }
    String typed() { return price.toString(); }
    boolean typedOk() { return parsePrice() > 0; }
    long sinceBad() { return Util.getMillis() - badAt; }
    long sinceOk() { return Util.getMillis() - okAt; }
    ItemStack tray() { return tray; }
    int trayCount() { return trayCount; }
    int traySlot() { return traySlot; }
    /** Насколько товар под мышкой уже выехал вперёд, 0..1. */
    float lift() { float t = Math.min(1F, (Util.getMillis() - hotAt) / 110F); return t * (2 - t); }
    float payTime() { long t = Util.getMillis() - payAt; return t > 1200 ? -1 : t / 1000F; }
    @Nullable String payCard() { return payingCard ? payMesh : null; }

    public boolean at(BlockPos p) { return pos.equals(p); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float pt) {}

    @Nullable
    private VendingBlockEntity be() {
        return minecraftLevel() != null && minecraftLevel().getBlockEntity(pos) instanceof VendingBlockEntity v ? v : null;
    }

    private static net.minecraft.client.multiplayer.ClientLevel minecraftLevel() {
        return Minecraft.getInstance().level;
    }

    private Shelf shelf() {
        VendingBlockEntity v = be();
        return v == null ? Shelf.NONE : v.shelf();
    }

    // ================================================================ сервер -> экран
    public void onState(VendNet.State s) {
        st = s;
        sentAt = -10_000;
        switch (s.result()) {
            case VendNet.R_BOUGHT -> {
                say(tr("gui.city_coins.v_bought", MoneyItem.usd(s.arg())), true);
                okAt = payAt = Util.getMillis();
                Offer o = shelf().at(sel);
                if (o != null) {
                    landingStack = o.stack().copyWithCount(1);
                    landing = qty;
                    traySlot = Math.max(0, sel);
                    landAt = Util.getMillis() + 520 + 90L * Math.min(3, qty - 1);
                }
            }
            case VendNet.R_NO_FUNDS -> refuse(tr("gui.city_coins.r_no_funds"));
            case VendNet.R_NO_CARD -> refuse(tr("gui.city_coins.v_no_card"));
            case VendNet.R_ADDED -> {
                say(tr("gui.city_coins.v_added"), true);
                sel = (int) s.arg();
                price.setLength(0);
                price.append('1');
            }
            case VendNet.R_REMOVED -> { say(tr("gui.city_coins.v_removed"), true); sel = NOTHING; }
            case VendNet.R_PRICE -> say(tr("gui.city_coins.v_price", MoneyItem.usd(s.arg())), true);
            case VendNet.R_FULL -> say(tr("gui.city_coins.v_full", VendingBlockEntity.MAX), false);
            case VendNet.R_EMPTY_HAND -> say(tr("gui.city_coins.v_empty_hand"), false);
            case VendNet.R_CHANGED -> { say(tr("gui.city_coins.v_changed"), false); qty = 1; }
            case VendNet.R_DENIED -> { say(tr("gui.city_coins.v_denied"), false); setEdit(false); }
            default -> { }
        }
        if (!s.admin() && edit) setEdit(false);
    }

    /** Не хватает денег: экранчик мигает красным, два низких писка. */
    private void refuse(String why) {
        say(why, false);
        badAt = Util.getMillis();
        beep(0.7F);
        beepAt = badAt + 190;
    }

    private void say(String s, boolean good) {
        toast = s;
        toastGood = good;
        toastAt = Util.getMillis();
    }

    private void send(int kind, int index, long n) {
        Offer o = shelf().at(index);
        sentAt = Util.getMillis();
        PacketDistributor.sendToServer(new VendNet.Action(pos, kind, index, n, o == null ? 0 : VendNet.check(o.stack(), o.price())));
    }

    /** Ответ ещё не пришёл: второе нажатие не должно купить дважды. */
    private boolean busy() {
        return Util.getMillis() - sentAt < 3000;
    }

    private void setEdit(boolean on) {
        edit = on;
        sel = NOTHING;
        qty = 1;
        bare(on);
    }

    /** Пустой автомат при настройке показывает пустые полки, а не нарисованные товары. */
    private void bare(boolean on) {
        VendingBlockEntity v = be();
        if (v == null || v.bare == on) return;
        v.bare = on;
        if (v.shelf().isEmpty()) v.redraw();
    }

    private void select(int i) {
        sel = i;
        qty = 1;
        loadPrice();
    }

    private void loadPrice() {
        price.setLength(0);
        fresh = true;
        Offer o = shelf().at(sel);
        if (o == null) return;
        price.append(o.price() / 100);
        if (o.price() % 100 != 0) price.append(String.format(java.util.Locale.ROOT, ".%02d", o.price() % 100));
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
        return v <= 0 ? -1 : Math.min(v, VendingBlockEntity.MAX_PRICE);
    }

    private void beep(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BIT.value(), pitch, 0.22F));
    }

    // ================================================================ мышь -> автомат
    /** Что под мышью (координаты GUI). */
    public int pick(double x, double y) {
        if (closing || !VendCamera.arrived()) return NOTHING;
        Vec3 d = AtmView.ray(x, y);
        if (d == null) return NOTHING;
        Vec3 c = AtmView.camera().subtract(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        int fx = facing.getStepX(), fz = facing.getStepZ();
        double ox = (c.x * fz - c.z * fx) * 32, oy = c.y * 32, oz = (c.x * fx + c.z * fz) * 32;
        double dx = d.x * fz - d.z * fx, dy = d.y, dz = d.x * fx + d.z * fz;
        if (dz >= -1e-6) return NOTHING;
        double t = (12.9 - oz) / dz, u = ox + dx * t, v = oy + dy * t;
        if (u > 11.4 && u < 19.8 && v > 22.4 && v < 55.4) return panel((u - 11.4) * 17 / 8.4, (55.4 - v) * 2, u, v);
        if (u > 11.3 && u < 19.7 && v > 6.8 && v < 17.2) return tray.isEmpty() ? NOTHING : TRAY;
        if (u < -19.5 || u > 8 || v < 13 || v > 56.5) return NOTHING;
        t = (8.6 - oz) / dz;
        u = ox + dx * t;
        v = oy + dy * t;
        int col = (int) Math.floor((u + 19.15) / 6.7), row = v >= 44.5 ? 0 : v >= 33.5 ? 1 : v >= 22.5 ? 2 : 3;
        if (col < 0 || col >= Shelf.COLS) return NOTHING;
        int i = row * Shelf.COLS + col;
        return edit || shelf().at(i) != null ? i : NOTHING;
    }

    private int panel(double px, double py, double u, double v) {
        Offer o = shelf().at(sel);
        if (o == null) return NOTHING;
        if (edit) {
            if (v >= BOX_Y && v <= BOX_Y + BOX) {
                if (u >= SAVE_X && u <= SAVE_X + BOX) return SAVE;
                if (u >= REMOVE_X && u <= REMOVE_X + BOX) return REMOVE;
            }
        } else {
            if (px >= 2.5 && px <= 14.5 && py >= 42 && py <= 48.5) return CARD;
            if (px >= 2.5 && px <= 10.5 && py >= 50 && py <= 60.5) return COIN;
            if (px >= 10.5 && px <= 14.5 && py >= 56.2 && py <= 60) return CANCEL;
        }
        if (px >= 3 && px < 14 && py >= 23 && py < 41) {
            int c = px < 8.5 ? 0 : 1, r = (int) ((py - 23) / 6);
            if ((py - 23) % 6 < 5.3 && (!edit || r == 0)) return KEY + r * 2 + c;
        }
        return NOTHING;
    }

    private void press(int what) {
        if (what == NOTHING) return;
        if (what < Shelf.SIZE) {
            if (shelf().at(what) != null) {
                beep(1.5F);
                select(what);
            } else if (edit && !busy()) {
                if (minecraft.player.getMainHandItem().isEmpty()) { say(tr("gui.city_coins.v_empty_hand"), false); beep(0.7F); return; }
                beep(1.2F);
                send(VendNet.ADD, what, 100);
            }
        } else if (what >= KEY && what < KEY + 6) {
            int k = what - KEY;
            beep(1.6F);
            if (edit) {
                long v = Math.max(0, parsePrice()) + (k == 0 ? -100 : 100);
                v = Math.max(1, Math.min(VendingBlockEntity.MAX_PRICE, v));
                price.setLength(0);
                price.append(v / 100);
                if (v % 100 != 0) price.append(String.format(java.util.Locale.ROOT, ".%02d", v % 100));
            } else qty = k == 0 ? Math.max(1, qty - 1) : k == 1 ? Math.min(VendNet.MAX_QTY, qty + 1) : QTY[k - 2];
        } else switch (what) {
            case SAVE -> savePrice();
            case REMOVE -> { if (!busy()) { beep(0.9F); send(VendNet.REMOVE, sel, 0); } }
            case CARD -> buy(true);
            case COIN -> buy(false);
            case CANCEL -> { beep(1F); sel = NOTHING; qty = 1; }
            case TRAY -> take();
            default -> { }
        }
    }

    private void buy(boolean card) {
        if (busy() || shelf().at(sel) == null || Util.getMillis() - payAt < 700) return;
        payingCard = card;
        payMesh = Cards.mine();
        send(card ? VendNet.BUY_CARD : VendNet.BUY_CASH, sel, qty);
    }

    /** Купленное уже в инвентаре: лоток — только картинка. */
    private void take() {
        tray = ItemStack.EMPTY;
        trayCount = 0;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, 1.2F, 0.6F));
    }

    private void savePrice() {
        long v = parsePrice();
        if (v <= 0) { say(tr("gui.city_coins.v_bad_price"), false); beep(0.7F); return; }
        if (busy() || shelf().at(sel) == null) return;
        beep(1.3F);
        send(VendNet.PRICE, sel, v);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button != 0 || closing) return true;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit h = hits.get(i);
            if (x >= h.x && x < h.x + h.w && y >= h.y && y < h.y + h.h) { h.act.run(); return true; }
        }
        if (y < barTop) press(pick(x, y));
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double sx, double sy) {
        if (!edit && shelf().at(sel) != null && sy != 0) qty = Math.max(1, Math.min(VendNet.MAX_QTY, qty + (sy > 0 ? 1 : -1)));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || minecraft.options.keyInventory.matches(key, scan)) { onClose(); return true; }
        if (!closing && edit && shelf().at(sel) != null) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) { fresh = false; if (price.length() > 0) price.setLength(price.length() - 1); return true; }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { savePrice(); return true; }
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean charTyped(char c, int mods) {
        if (closing || !edit || shelf().at(sel) == null) return false;
        if ((c >= '0' && c <= '9' || c == '.' || c == ',') && fresh) {      // первая цифра заменяет старую цену
            price.setLength(0);
            fresh = false;
        }
        int dot = price.indexOf(".");
        if (c >= '0' && c <= '9') {
            if (dot >= 0 ? price.length() - dot <= 2 : price.length() < 7) price.append(c);
            return true;
        }
        if ((c == '.' || c == ',') && dot < 0) { price.append('.'); return true; }
        return false;
    }

    // ================================================================ жизненный цикл
    @Override
    public void onClose() {
        if (closing) return;
        closing = true;
        closeAt = Util.getMillis();
        hot = NOTHING;
        if (!tray.isEmpty()) take();
        VendCamera.close();
    }

    @Override
    public void tick() {
        if (closing) {
            if (!VendCamera.active() || Util.getMillis() - closeAt > 2000) minecraft.setScreen(null);
            return;
        }
        var p = minecraft.player;
        if (p == null || minecraft.level == null || !(minecraft.level.getBlockState(pos).getBlock() instanceof VendingBlock)
                || p.position().distanceToSqr(Vec3.atCenterOf(pos)) > 7.5 * 7.5) {
            onClose();
            return;
        }
        long now = Util.getMillis();
        if (beepAt != 0 && now > beepAt) { beepAt = 0; beep(0.55F); }
        if (!landingStack.isEmpty() && now >= landAt) {
            tray = landingStack;
            trayCount = landing;
            landingStack = ItemStack.EMPTY;
        }
        Shelf s = shelf();
        if (s != seen) {                                               // админ поменял витрину
            Offer was = seen.at(sel), is = s.at(sel);
            seen = s;
            if (sel >= 0 && is == null && !busy() && was != null) sel = NOTHING;
            else if (is != null && (was == null || was.price() != is.price())) { loadPrice(); if (!edit) qty = 1; }
        }
    }

    @Override
    public void removed() {
        if (current == this) current = null;
        bare(false);
        VendCamera.close();
        super.removed();
    }

    // ================================================================ кадр: подпись и полоска
    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        mx = mouseX;
        my = mouseY;
        hits.clear();
        barTop = height - 26;
        int now = my >= barTop ? NOTHING : pick(mouseX, mouseY);
        if (now != hot) { hot = now; hotAt = Util.getMillis(); }
        if (closing) return;
        float in = VendCamera.value();
        if (in > 0.6F) bar(g);
        toast(g);
        if (hot != NOTHING) label(g);
    }

    private void bar(GuiGraphics g) {
        String cash = tr("gui.city_coins.v_cash", MoneyItem.usd(st.wallet()));
        String card = st.balance() >= 0 ? tr("gui.city_coins.v_card", MoneyItem.usd(st.balance())) : tr("gui.city_coins.v_no_card_short");
        String exit = tr("gui.city_coins.exit"), setup = tr(edit ? "gui.city_coins.v_done" : "gui.city_coins.v_setup");
        int bw = Math.max(44, font.width(exit) + 14), aw = st.admin() ? Math.max(44, font.width(setup) + 14) + 4 : 0;
        String hint = tr(edit ? sel == NOTHING ? "gui.city_coins.v_hint_edit" : "gui.city_coins.v_hint_price" : "gui.city_coins.v_hint");
        int textW = edit ? font.width(hint) : font.width(cash) + 14 + font.width(card);
        int w = Math.min(width - 8, textW + 20 + bw + aw), x = (width - w) / 2, y = height - 24;
        g.fill(x + 1, y + 2, x + w + 1, y + 22, 0x44000000);
        g.fill(x, y, x + w, y + 20, LINE);
        g.fill(x + 1, y + 1, x + w - 1, y + 19, BG);
        int room = w - 20 - bw - aw;
        if (edit) txt(g, hint, x + 8, y + 6, INK, room + 4);
        else {
            int cw = Math.min(font.width(cash), room * 55 / 100 + 2);
            if (font.width(cash) + 14 + font.width(card) <= room) cw = font.width(cash);
            txt(g, cash, x + 8, y + 6, INK, cw);
            txt(g, card, x + 8 + cw + 14, y + 6, SUB, room - cw - 12);
        }
        int bx = x + w - 2 - bw;
        button(g, bx, y + 2, bw, 16, exit, this::onClose);
        if (st.admin()) button(g, bx - aw, y + 2, aw - 4, 16, setup, () -> setEdit(!edit));
    }

    private void button(GuiGraphics g, int x, int y, int w, int h, String label, Runnable act) {
        boolean hv = mx >= x && mx < x + w && my >= y && my < y + h;
        g.fill(x, y, x + w, y + h, 0xFFD0B98A);
        g.fill(x, y, x + w, y + h - 1, hv ? KEY_HV : KEY_C);
        g.drawString(font, label, x + (w - font.width(label)) / 2, y + (h - 8) / 2, INK, false);
        hits.add(new Hit(x, y, w, h, () -> { beep(1.2F); act.run(); }));
    }

    /** Подпись у курсора: название и цена товара или что сделает нажатие. */
    private void label(GuiGraphics g) {
        if (edit && hot == sel) return;                               // набирают цену: ничего не закрываем
        List<String> lines = new ArrayList<>();
        if (hot < Shelf.SIZE) {
            Offer o = shelf().at(hot);
            if (o == null) lines.add(minecraft.player.getMainHandItem().isEmpty() ? tr("gui.city_coins.v_empty_hand") : minecraft.player.getMainHandItem().getHoverName().getString());
            else {
                for (Component c : getTooltipFromItem(minecraft, o.stack())) {
                    String t = net.minecraft.ChatFormatting.stripFormatting(c.getString());      // чужие цвета на светлой подписи не видны
                    if (lines.size() < 5 && t != null && !t.isBlank()) lines.add(t);
                }
                if (o.stack().getCount() > 1) lines.add(tr("gui.city_coins.v_pack", o.stack().getCount()));
                lines.add(tr("gui.city_coins.v_each", MoneyItem.usd(o.price())));
            }
        } else {
            String s = switch (hot) {
                case CARD -> tr("gui.city_coins.v_pay_card");
                case COIN -> tr("gui.city_coins.v_pay_cash");
                case CANCEL -> tr("gui.city_coins.cancel");
                case TRAY -> tr("gui.city_coins.v_take");
                case SAVE -> tr("gui.city_coins.v_save");
                case REMOVE -> tr("gui.city_coins.v_remove");
                default -> "";
            };
            if (s.isEmpty()) return;
            lines.add(s);
        }
        int max = Math.min(190, width - 24), w = 0;
        for (String s : lines) w = Math.max(w, Math.min(max, font.width(s)));
        int h = lines.size() * 10 + 7, x = mx + 12, y = my - h - 2;
        if (hot < Shelf.SIZE && mx - w - 18 > 4 || x + w + 14 > width) x = mx - w - 18;   // подпись товара слева от мышки, чтобы не закрывать панель
        x = Math.max(4, x);
        y = Math.max(4, Math.min(y, barTop - h - 2));
        g.pose().pushPose();
        g.pose().translate(0, 0, 300);
        g.fill(x + 1, y + 2, x + w + 13, y + h + 2, 0x44000000);
        g.fill(x, y, x + w + 12, y + h, LINE);
        g.fill(x + 1, y + 1, x + w + 11, y + h - 1, WHITE);
        for (int i = 0; i < lines.size(); i++) txt(g, lines.get(i), x + 6, y + 5 + i * 10, i == 0 ? INK : SUB, max);
        g.pose().popPose();
    }

    private void toast(GuiGraphics g) {
        long age = Util.getMillis() - toastAt;
        if (age > 2600 || toast.isEmpty()) return;
        int a = (int) (255 * Math.min(Math.min(1F, age / 150F), age > 2350 ? (2600 - age) / 250F : 1F));
        if (a <= 4) return;
        int w = Math.min(width - 12, font.width(toast) + 24), x = (width - w) / 2, y = 8;
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);
        g.fill(x, y, x + w, y + 17, a << 24 | INK & 0xFFFFFF);
        g.fill(x + 7, y + 6, x + 12, y + 11, a << 24 | (toastGood ? GOOD : BAD) & 0xFFFFFF);
        txt(g, toast, x + 17, y + 5, a << 24 | 0xFFFFFF, w - 23);
        g.pose().popPose();
    }

    /** Строка, которая всегда влезает: чуть длиннее места — сжимается, совсем длинная обрезается многоточием. */
    private void txt(GuiGraphics g, String s, int x, int y, int color, int maxW) {
        if (s.isEmpty() || maxW < 6) return;
        float k = Math.min(1F, Math.max(0.75F, maxW / (float) font.width(s)));
        if (font.width(s) * k > maxW + 0.5F) {
            int n = s.length();
            while (n > 0 && font.width(s.substring(0, n) + "...") * k > maxW) n--;
            s = s.substring(0, n) + "...";
        }
        g.pose().pushPose();
        g.pose().translate(x, y + (1 - k) * 4F, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, s, 0, 0, color, false);
        g.pose().popPose();
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    /** Какая карта у игрока: она и заедет в щель. */
    private static final class Cards {
        static String mine() {
            var p = Minecraft.getInstance().player;
            if (p != null) for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
                ItemStack s = p.getInventory().getItem(i);
                if (s.getItem() instanceof MoneyItem m && m.isCard()) return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
            }
            return "card_classic";
        }
    }
}
