package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.block.PrizeShopBlockEntity;
import com.zanked.dancearcade.game.Dollars;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.PrizeShelf;
import com.zanked.dancearcade.network.ShopBuyPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Витрина лавки: камера смотрит на полки, курсор выбирает приз. */
public class PrizeShopScreen extends Screen {
    /** Дороже этого переспрашиваем: случайный щелчок не должен стоить двух вечеров игры. */
    private static final int ASK = 100;
    /** Призы на полках, а за ними — карточки на прилавке. */
    public static final int SLOTS = PrizeShelf.SIZE + Plays.PACK.length;
    private static final float[] GLOW = new float[SLOTS], PREV = new float[SLOTS];
    private static int hovered = -1;

    private final BlockPos pos;
    private int asked = -1, askedAt, shake, wait, ticks, poor;
    private boolean askedDollars;

    public PrizeShopScreen(BlockPos pos) {
        super(Component.empty());
        this.pos = pos.immutable();
        hovered = -1;
        java.util.Arrays.fill(GLOW, 0f);
        java.util.Arrays.fill(PREV, 0f);
    }

    /** Насколько приз выдвинут к покупателю: 0 — стоит на полке, 1 — выбран. */
    public static float glow(int slot, float pt) { return Mth.lerp(pt, PREV[slot], GLOW[slot]); }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float pt) {}

    @Nullable
    private PrizeShopBlockEntity shop() {
        return minecraft != null && minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof PrizeShopBlockEntity be ? be : null;
    }

    /** За доллары — с Shift или когда билетов не хватает. */
    private boolean dollars(PrizeShelf.Offer o) { return Dollars.on() && !free() && (hasShiftDown() || TicketFeed.mine() < o.price()); }

    /** Ответ сервера: долларов не хватило. */
    void poor() {
        poor = 50;
        shake = 8;
        if (minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.HIT_MISS.get(), 1f, 0.6f));
    }

    private boolean free() { return minecraft != null && minecraft.player != null && minecraft.player.hasInfiniteMaterials(); }

    @Override
    public void tick() {
        ticks++;
        if (wait > 0) wait--;
        if (shake > 0) shake--;
        if (poor > 0) poor--;
        if (asked >= 0 && (ticks - askedAt > 80 || asked != hovered)) asked = -1;
        for (int i = 0; i < GLOW.length; i++) {
            PREV[i] = GLOW[i];
            GLOW[i] += ((i == hovered ? 1f : 0f) - GLOW[i]) * 0.4f;
            if (GLOW[i] < 0.004f) GLOW[i] = 0f;
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float frame) {
        PrizeShopBlockEntity be = shop();
        if (be == null) {
            onClose();
            return;
        }
        PrizeShelf.Offer[] offers = be.offers();
        int now = MiniArcadeCameraController.pickPrize(mx, my, width, height);
        if (now != hovered) {
            hovered = now;
            if (now >= 0 && minecraft != null) minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.TICKET_PRINT.get(), 1.5f, 0.25f));
        }
        int have = TicketFeed.mine();
        long left = PrizeShelf.PERIOD - Math.floorMod(minecraft.level.getGameTime(), PrizeShelf.PERIOD), sec = left / 20;
        String next = String.format(java.util.Locale.ROOT, "%d:%02d", sec / 60, sec % 60);
        int plays = TicketFeed.plays();
        top(g, plays < 0 ? Component.translatable("hud.dancearcade.shop_top", have, next) : Component.translatable("hud.dancearcade.shop_top_card", have, plays, next));
        Component hint = Component.translatable(Dollars.on() && !free() ? "hud.dancearcade.shop_hint_usd" : "hud.dancearcade.shop_hint");
        int hw = font.width(hint);
        g.fill(width / 2 - hw / 2 - 8, height - 20, width / 2 + hw / 2 + 8, height - 6, 0x90121622);
        g.drawCenteredString(font, hint, width / 2, height - 17, 0xCFC8E4);
        if (hovered >= PrizeShelf.SIZE) plays(g, hovered - PrizeShelf.SIZE, mx, my);
        else if (hovered >= 0 && be.serveSlot() != hovered) card(g, offers[hovered], have, mx, my);
    }

    private void top(GuiGraphics g, Component text) {
        int w = font.width(text), max = Math.max(100, width - 40);
        float k = w > max ? max / (float) w : 1f;
        int dw = Math.round(w * k), cx = width / 2;
        g.fill(cx - dw / 2 - 24, 7, cx + dw / 2 + 12, 25, 0xB8121622);
        g.fill(cx - dw / 2 - 24, 24, cx + dw / 2 + 12, 25, 0xFFFF8CA8);
        g.renderItem(new ItemStack(DanceArcadeMod.TICKET.get()), cx - dw / 2 - 20, 8);
        g.pose().pushPose();
        g.pose().translate(cx - dw / 2f, 12, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(font, text, 0, 0, 0xFFE07A, true);
        g.pose().popPose();
    }

    private int emeralds() { return minecraft == null || minecraft.player == null ? 0 : minecraft.player.getInventory().countItem(net.minecraft.world.item.Items.EMERALD); }

    /** Подсказка у карточки: сколько игр, сколько стоит и пополнит ли она ту, что уже есть. */
    private void plays(GuiGraphics g, int pack, int mx, int my) {
        boolean usd = Dollars.on(), ok = free() || (usd ? poor == 0 : emeralds() >= Plays.EMERALDS[pack]);
        ItemStack fill = minecraft == null || minecraft.player == null ? ItemStack.EMPTY : Plays.toFill(minecraft.player, Plays.PACK[pack]);
        Component name = Component.translatable("hud.dancearcade.card_pack", Plays.PACK[pack]), price = Component.literal(usd ? Dollars.text(Plays.CENTS[pack]) : String.valueOf(Plays.EMERALDS[pack])),
                what = fill.isEmpty() ? Component.translatable("hud.dancearcade.card_new") : Component.translatable("hud.dancearcade.card_fill", Plays.of(fill), Plays.of(fill) + Plays.PACK[pack]),
                act = Component.translatable(!ok ? usd ? "hud.dancearcade.shop_poor" : "hud.dancearcade.card_poor" : asked == hovered ? "hud.dancearcade.shop_sure" : "hud.dancearcade.card_buy");
        int w = Math.min(width - 8, Math.max(Math.max(font.width(name), font.width(what)), Math.max(font.width(act), font.width(price) + 18)) + 16), h = 60;
        int x = mx + 14, y = my - h / 2;
        if (x + w > width - 4) x = mx - 14 - w;
        x = Mth.clamp(x, 4, Math.max(4, width - 4 - w));
        y = Mth.clamp(y, 30, Math.max(30, height - 26 - h));
        if (shake > 0) x += (shake & 1) == 0 ? 2 : -2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + w, y + h, 0xE61E1A2E);
        g.fill(x, y, x + 2, y + h, ok ? 0xFFB9A6FF : 0xFFFF6B7B);
        g.drawString(font, name, x + 8, y + 5, 0xFFFFFF, true);
        g.drawString(font, what, x + 8, y + 17, 0xCFC8E4, true);
        int px = x + 8;
        if (!usd) {
            g.renderItem(new ItemStack(net.minecraft.world.item.Items.EMERALD), px - 2, y + 27);
            px += 17;
        }
        g.drawString(font, price, px, y + 31, 0x8EF2B2, true);
        g.drawString(font, act, x + 8, y + 46, !ok ? 0xFF8A96 : asked == hovered ? 0xFFE07A : 0x8EF2B2, true);
        g.pose().popPose();
    }

    private void card(GuiGraphics g, PrizeShelf.Offer o, int have, int mx, int my) {
        boolean usd = dollars(o), ok = (free() || have >= o.price() || usd) && poor == 0;
        String cost = Dollars.text(Dollars.price(o.price()));
        if (asked == hovered && askedDollars != usd) asked = -1;
        Component name = o.stack().getHoverName(), what;
        if (poor > 0) what = Component.translatable("hud.dancearcade.shop_poor");
        else if (usd) what = Component.translatable(asked == hovered ? "hud.dancearcade.shop_sure_usd" : "hud.dancearcade.shop_take_usd", cost);
        else if (!ok) what = Component.translatable("hud.dancearcade.shop_need", o.price() - have);
        else if (asked == hovered) what = Component.translatable("hud.dancearcade.shop_sure");
        else what = Component.translatable("hud.dancearcade.shop_take");
        MutableComponent price = Component.literal(String.valueOf(o.price()));
        Component old = o.sale() ? Component.literal(String.valueOf(o.usual())).withStyle(ChatFormatting.STRIKETHROUGH) : Component.empty(), sale = o.sale() ? Component.translatable("hud.dancearcade.shop_sale") : Component.empty();
        int pw = 22 + font.width(price) + (o.sale() ? 6 + font.width(old) + 8 + font.width(sale) : 0);
        boolean both = Dollars.on() && !free();
        if (both) pw += 12 + font.width(cost);
        int w = Math.max(Math.max(font.width(name), font.width(what)), pw) + 14, h = 48;
        w = Math.min(w, width - 8);
        int x = mx + 14, y = my - h / 2;
        if (x + w > width - 4) x = mx - 14 - w;
        x = Mth.clamp(x, 4, Math.max(4, width - 4 - w));
        y = Mth.clamp(y, 30, Math.max(30, height - 26 - h));
        if (shake > 0) x += (shake & 1) == 0 ? 2 : -2;
        int edge = !ok ? 0xFFFF6B7B : o.sale() ? 0xFFFFCC50 : 0xFF8EF2B2;
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        g.fill(x, y, x + w, y + h, 0xE61E1A2E);
        g.fill(x, y, x + 2, y + h, edge);
        g.enableScissor(x + 2, y, x + w - 3, y + h);
        g.drawString(font, name, x + 8, y + 5, 0xFFFFFF, true);
        g.disableScissor();
        g.renderItem(new ItemStack(DanceArcadeMod.TICKET.get()), x + 5, y + 14);
        int px = x + 24;
        g.drawString(font, price, px, y + 19, o.sale() ? 0xFFCC50 : 0xFFD9E2, true);
        px += font.width(price) + 6;
        if (o.sale()) {
            g.drawString(font, old, px, y + 19, 0x9C92B8, false);
            g.drawString(font, sale, px + font.width(old) + 8, y + 19, 0xFFCC50, true);
            px += font.width(old) + 8 + font.width(sale) + 6;
        }
        if (both) g.drawString(font, cost, px + 6, y + 19, 0x8EF2B2, true);
        g.drawString(font, what, x + 8, y + 34, ok ? asked == hovered ? 0xFFE07A : 0x8EF2B2 : 0xFF8A96, true);
        g.pose().popPose();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 1) {
            onClose();
            return true;
        }
        PrizeShopBlockEntity be = shop();
        if (button != 0 || be == null || minecraft == null || wait > 0) return super.mouseClicked(mx, my, button);
        int slot = MiniArcadeCameraController.pickPrize(mx, my, width, height);
        if (slot >= PrizeShelf.SIZE) {
            int pack = slot - PrizeShelf.SIZE;
            if (!free() && !Dollars.on() && emeralds() < Plays.EMERALDS[pack]) {
                shake = 8;
                asked = -1;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.HIT_MISS.get(), 1f, 0.6f));
            } else if (asked != slot) {
                asked = slot;
                hovered = slot;
                askedAt = ticks;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.KEYCAP_THOCK.get(), 1f, 0.6f));
            } else {
                asked = -1;
                wait = 10;
                PacketDistributor.sendToServer(new ShopBuyPayload(pos, slot, 0L, false));
            }
            return true;
        }
        if (slot < 0 || be.serveSlot() == slot) return true;
        PrizeShelf.Offer o = be.offers()[slot];
        boolean usd = dollars(o);
        if (!usd && !free() && TicketFeed.mine() < o.price()) {
            shake = 8;
            asked = -1;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.HIT_MISS.get(), 1f, 0.6f));
        } else if ((usd || o.price() >= ASK) && (asked != slot || askedDollars != usd)) {   // за деньги переспрашиваем всегда
            asked = slot;
            askedDollars = usd;
            hovered = slot;
            askedAt = ticks;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(DanceArcadeMod.KEYCAP_THOCK.get(), 1f, 0.6f));
        } else {
            asked = -1;
            wait = 10;                          // пока ответ идёт с сервера, второй щелчок не считается
            PacketDistributor.sendToServer(new ShopBuyPayload(pos, slot, be.turn(), usd));
        }
        return true;
    }

    @Override
    public void onClose() {
        MiniArcadeCameraController.stopFocus(true);
        super.onClose();
    }
}
