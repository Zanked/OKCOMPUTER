package com.zanked.dancearcade.client;

import com.zanked.dancearcade.DanceArcadeMod;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.Tickets;
import com.zanked.dancearcade.network.TicketPayload;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/** Ленты билетов, которые сейчас ползут из автоматов, и табличка «+26» у того, кто их выиграл. */
@EventBusSubscriber(modid = DanceArcadeMod.MODID, value = Dist.CLIENT)
public final class TicketFeed {
    /** Одна лента. count — вместе с золотым билетом, он выходит последним. */
    public static final class Feed {
        public final int count;
        public final boolean gold, eat;
        public final float print;
        private int age;

        Feed(int count, boolean gold, boolean eat) {
            this.count = count;
            this.gold = gold;
            this.eat = eat;
            this.print = eat ? 24f : Mth.clamp(count * 1.7f, 8f, 56f);
        }

        public float age(float pt) { return age + pt; }
        /** Лента напечатана, полежала и собрана. */
        public static final float DROP = 12f, LIE = 26f, COLLECT = 9f;
        boolean over() { return age > (eat ? print : print + DROP + LIE + COLLECT); }
    }

    private static final Map<BlockPos, Feed> FEEDS = new HashMap<>();
    private static final int TOAST = 74;
    private static int toastAge = TOAST, toastCount, mine, mineAge;
    private static boolean toastGold;
    /** Карточки: сколько их и сколько на них игр; табличка появляется, когда автомат списал одну. */
    private static final int CARD_TOAST = 46;
    private static int cards = -1, plays, cardAge = CARD_TOAST;

    private TicketFeed() {}

    @Nullable
    public static Feed at(BlockPos pos) { return FEEDS.isEmpty() ? null : FEEDS.get(pos); }

    /** Сколько билетов у игрока за этим компьютером. */
    public static int mine() { return mine; }

    /** Сколько игр на карточках игрока или -1, если карточки нет. */
    public static int plays() { return cards <= 0 ? -1 : plays; }

    public static void start(TicketPayload p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (p.player() == TicketPayload.POOR) {
            if (mc.screen instanceof PrizeShopScreen s) s.poor();
            return;
        }
        FEEDS.put(p.pos().immutable(), new Feed(p.count() + (p.gold() ? 1 : 0), p.gold(), p.eat()));
        if (p.eat()) mc.level.playLocalSound(p.pos(), DanceArcadeMod.TICKET_EAT.get(), SoundSource.BLOCKS, 0.6f, 1f, false);
        else if (mc.player != null && mc.player.getId() == p.player()) {
            // новая награда, пока ещё висит прошлая табличка, складывается с ней
            boolean add = toastAge < TOAST - 14;
            toastCount = p.count() + (add ? toastCount : 0);
            toastGold = p.gold() || add && toastGold;
            toastAge = add ? Math.min(toastAge, 6) : 0;
        }
        mineAge = 0;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            FEEDS.clear();
            toastAge = TOAST;
            cardAge = CARD_TOAST;
            cards = -1;
            return;
        }
        if (mc.isPaused()) return;
        if (toastAge < TOAST) toastAge++;
        if (cardAge < CARD_TOAST) cardAge++;
        if (--mineAge <= 0) {
            mineAge = 5;
            mine = Tickets.count(mc.player);
            int[] c = Plays.count(mc.player);
            if (c[0] == cards && c[1] == plays - 1) cardAge = 0;
            cards = c[0];
            plays = c[1];
        }
        if (FEEDS.isEmpty()) return;
        for (var it = FEEDS.entrySet().iterator(); it.hasNext(); ) {
            var en = it.next();
            Feed f = en.getValue();
            f.age++;
            if (!f.eat && f.age <= f.print && f.age % 2 == 1) mc.level.playLocalSound(en.getKey(), DanceArcadeMod.TICKET_PRINT.get(), SoundSource.BLOCKS, 0.4f, 0.94f + mc.level.random.nextFloat() * 0.12f, false);
            if (f.over()) it.remove();
        }
    }

    @SubscribeEvent
    public static void gui(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.font == null) return;
        if (cardAge < CARD_TOAST) spent(e.getGuiGraphics(), mc, cardAge + e.getPartialTick().getGameTimeDeltaPartialTick(true));
        if (toastAge >= TOAST) return;
        DeltaTracker d = e.getPartialTick();
        float t = toastAge + d.getGameTimeDeltaPartialTick(true), in = ease(t / 8f), out = 1f - ease((t - TOAST + 10f) / 10f), a = Math.min(in, out);
        if (a <= 0.02f) return;
        GuiGraphics g = e.getGuiGraphics();
        int shown = Math.round(toastCount * ease(t / 26f));
        Component line = Component.translatable("hud.dancearcade.tickets", shown), gold = Component.translatable("hud.dancearcade.gold_ticket");
        int rows = (toastCount > 0 ? 1 : 0) + (toastGold ? 1 : 0), w = Math.max(toastCount > 0 ? mc.font.width(Component.translatable("hud.dancearcade.tickets", toastCount)) : 0, toastGold ? mc.font.width(gold) : 0) + 32, h = rows * 18 + 6;
        // сбоку от автомата: по центру табличка закрывала бы его экран со счётом
        int x = Mth.clamp(Math.round(g.guiWidth() * 0.78f - w / 2f), 4, Math.max(4, g.guiWidth() - w - 8)), y = Math.round(g.guiHeight() * 0.36f + (1f - a) * 14);
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        int al = Math.round(a * 255);
        g.fill(x, y, x + w, y + h, Math.round(a * 0xC8) << 24 | 0x1E1A2E);
        g.fill(x, y + h - 1, x + w, y + h, al << 24 | (toastGold ? 0xFFCC50 : 0xFF8CA8));
        int ry = y + 4;
        if (toastCount > 0) {
            row(g, new ItemStack(DanceArcadeMod.TICKET.get()), line, x, ry, 0xFFD9E2, al);
            ry += 18;
        }
        if (toastGold) row(g, new ItemStack(DanceArcadeMod.GOLDEN_TICKET.get()), gold, x, ry, 0xFFE07A, al);
        g.pose().popPose();
    }

    /** «Осталось игр: 6» — чуть выше таблички с билетами. */
    private static void spent(GuiGraphics g, Minecraft mc, float t) {
        float a = Math.min(ease(t / 6f), 1f - ease((t - CARD_TOAST + 10f) / 10f));
        if (a <= 0.02f) return;
        Component text = Component.translatable("hud.dancearcade.card_left", Math.max(0, plays));
        int w = mc.font.width(text) + 32, x = Mth.clamp(Math.round(g.guiWidth() * 0.78f - w / 2f), 4, Math.max(4, g.guiWidth() - w - 8)), y = Math.round(g.guiHeight() * 0.36f - 30 + (1f - a) * 10);
        g.pose().pushPose();
        g.pose().translate(0, 0, 60);
        int al = Math.round(a * 255);
        g.fill(x, y, x + w, y + 24, Math.round(a * 0xC8) << 24 | 0x1E1A2E);
        g.fill(x, y + 23, x + w, y + 24, al << 24 | 0xB9A6FF);
        row(g, new ItemStack(DanceArcadeMod.ARCADE_CARD.get()), text, x, y + 4, plays > 0 ? 0xE4DCFF : 0xFF8A96, al);
        g.pose().popPose();
    }

    private static void row(GuiGraphics g, ItemStack icon, Component text, int x, int y, int color, int alpha) {
        if (alpha > 90) g.renderItem(icon, x + 5, y - 1);
        g.drawString(Minecraft.getInstance().font, text, x + 25, y + 4, Math.max(alpha, 8) << 24 | color, true);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
