package com.zanked.dancearcade.client;

import com.zanked.dancearcade.block.PrizeShopBlockEntity;
import com.zanked.dancearcade.client.arc.ArcMesh;
import com.zanked.dancearcade.client.arc.ArcRenderer;
import com.zanked.dancearcade.game.Dollars;
import com.zanked.dancearcade.game.Plays;
import com.zanked.dancearcade.game.PrizeShelf;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.util.Mth;

/** Лавка призов: игрушки на полках, ценники, экранчик с билетами и хомяк, который приносит покупку. */
public class PrizeShopRenderer extends ArcRenderer<PrizeShopBlockEntity> {
    private static final float SCALE = 0.69f, UNIT = SCALE / 32f, CX = 16f / SCALE, CZ = 5f;
    /** Места на полках: x, низ игрушки, z — как на чертеже. */
    private static final float[][] SHELF = {
            {-33f, 64f, -14f}, {-16.5f, 64f, -14f}, {0f, 64f, -14f}, {16.5f, 64f, -14f}, {33f, 64f, -14f},
            {-33f, 44f, -14f}, {-16.5f, 44f, -14f}, {0f, 44f, -14f}, {16.5f, 44f, -14f}, {33f, 44f, -14f},
            {-33f, 5.4f, 8f}, {-19.4f, 5.4f, 8f}, {-5.8f, 5.4f, 8f}, {7.2f, 5.4f, 8f}};
    private static final float HOME_X = 13.5f, DECK = 27.4f, HOME_Z = 4f;
    /** Карточки стоят на прилавке слева от продавца: x середины, низ, z; ширина. */
    private static final float[] CARD_X = {-34f, -20.5f, -7f};
    private static final float CARD_Z = 9f, CARD_W = 11.6f;
    private static final float[] SLOT = {CX + 35.6f, 15.4f, CZ + 16.1f, 0f, 5f};

    private final ArcMesh.Part seller = mesh.part("seller"), sale = mesh.part("sale");
    private static final ArcMesh.Part TAG = ArcMesh.get("tag").part("tag");
    private final ToyRenderer toys = new ToyRenderer();

    public PrizeShopRenderer(BlockEntityRendererProvider.Context ctx) {
        super("shop", SCALE, 1.75, 2.5);
    }

    @Override protected float[] slot() { return SLOT; }

    public static float slotX(int i) { return ((i < PrizeShelf.SIZE ? SHELF[i][0] : CARD_X[i - PrizeShelf.SIZE]) + CX) * UNIT; }
    public static float slotY(int i) { return (i < PrizeShelf.SIZE ? SHELF[i][1] : DECK) * UNIT; }
    public static float slotZ(int i) { return ((i < PrizeShelf.SIZE ? SHELF[i][2] : CARD_Z) + CZ) * UNIT; }
    /** Высота места на полке в блоках. */
    public static float room(int i) { return (i >= PrizeShelf.SIZE ? 7f : i < PrizeShelf.TOP ? 18f : i < PrizeShelf.TOP + PrizeShelf.MIDDLE ? 14.4f : 11.4f) * UNIT; }
    private static float wide(int i) { return (i < PrizeShelf.TOP + PrizeShelf.MIDDLE ? 14.6f : 12f) * UNIT; }

    private void shop(float x, float y, float z) { at(x + CX, y, z + CZ); }

    @Override
    protected void moving(PrizeShopBlockEntity be) {
        int busy = be.serveSlot();
        float t = be.serveTime(pt);
        seller(busy, t);
        if (!near) return;
        PrizeShelf.Offer[] offers = be.offers();
        boolean mine = be.getBlockPos().equals(MiniArcadeCameraController.getActivePos());
        for (int i = 0; i < offers.length; i++) {
            float size = i == busy && t > 13f ? t < PrizeShopBlockEntity.REFILL ? 0f : smooth((t - PrizeShopBlockEntity.REFILL) / 10f) : 1f, look = mine ? PrizeShopScreen.glow(i, pt) : 0f;
            float[] p = SHELF[i];
            if (size > 0.02f) {
                ps.pushPose();
                shop(p[0], p[1] + look * (0.6f + 0.5f * Mth.sin(time * 0.35f)), p[2] + look * 2.5f);
                ry(look * Mth.sin(time * 0.16f) * 16f);
                size *= 1f + look * 0.14f;
                ps.scale(size, size, size);
                toys.shelf(offers[i].stack(), ps, buffer, light, wide(i), room(i));
                ps.popPose();
            }
        }
        if (busy >= 0 && t > 13f && t < PrizeShopBlockEntity.SERVE) {
            float[] h = hop(busy, t);
            float fly = smooth((t - 25f) / 9f), k = 1f - Math.max(0f, fly - 0.7f) / 0.3f;
            ps.pushPose();
            shop(h[0], h[1] + 16.5f + fly * 9f, h[2] + fly * 30f);
            ry(fly * 200f);
            ps.scale(k, k, k);
            toys.shelf(offers[busy].stack(), ps, buffer, light, wide(busy), room(busy));
            ps.popPose();
        }
        cards(be, mine);
        solid();
        for (int i = 0; i < offers.length; i++) {
            PrizeShelf.Offer o = offers[i];
            float[] p = SHELF[i];
            boolean low = i >= PrizeShelf.TOP + PrizeShelf.MIDDLE;
            ps.pushPose();
            if (low) shop(p[0] + 0.9f, 2.55f, 16.2f);
            else shop(p[0] + 1.1f, p[1] - 1.75f, -7.62f);
            text(String.valueOf(o.price()), low ? 1.9f : 2.5f, low ? 5.4f : 6.6f, o.sale() ? 0xD8412F : 0x7A463C);
            ps.popPose();
            if (o.sale()) {
                ps.pushPose();
                if (low) shop(p[0] + 7f, 3.6f, 16.6f);
                else shop(p[0] + 6.2f, p[1] + 0.6f, -7.2f);
                rz(Mth.sin(time * 0.12f) * 12f);
                part(sale);
                ps.popPose();
            }
        }
        // экранчик на прилавке
        ps.pushPose();
        shop(33.6f, 27.4f, 7f);
        ry(-8f);
        at(0f, 7.75f, 3.68f);
        text(String.valueOf(TicketFeed.mine()), 4.2f, 11f, 0xFFD45C);
        ps.popPose();
    }

    private static final net.minecraft.world.item.ItemStack[] CARDS = new net.minecraft.world.item.ItemStack[Plays.PACK.length];
    private static final net.minecraft.world.item.ItemStack EMERALD = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.EMERALD);

    private void item(net.minecraft.world.item.ItemStack s) {
        net.minecraft.client.Minecraft.getInstance().getItemRenderer().renderStatic(s, net.minecraft.world.item.ItemDisplayContext.NONE, light, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, ps, buffer, null, 0);
    }

    /** Аркадные карточки на 5, 10 и 20 игр и цены на краю прилавка. Проданная улетает к покупателю, на её место встаёт такая же. */
    private void cards(PrizeShopBlockEntity be, boolean mine) {
        for (int i = 0; i < CARDS.length; i++) {
            if (CARDS[i] == null) CARDS[i] = Plays.card(Plays.PACK[i]);
            float look = mine ? PrizeShopScreen.glow(PrizeShelf.SIZE + i, pt) : 0f, t = be.cardTime(i, pt), size = 1f, up = 0f, out = 0f;
            if (t < PrizeShopBlockEntity.FLY) {
                float f = smooth(t / PrizeShopBlockEntity.FLY);
                up = f * 14f;
                out = f * 26f;
                size = 1f - Math.max(0f, f - 0.7f) / 0.3f;
            } else if (t < PrizeShopBlockEntity.FLY + 10f) size = smooth((t - PrizeShopBlockEntity.FLY) / 10f);
            if (size > 0.02f) {
                float k = CARD_W * unit * size * (1f + look * 0.12f);
                ps.pushPose();
                shop(CARD_X[i], DECK + 0.1f + up + look * 0.8f, CARD_Z + out + look * 1.5f);
                rx(-24f);
                ry(look * Mth.sin(time * 0.16f) * 12f);
                ps.scale(k, k, k);
                ps.translate(0f, 0.3125f, 0f);
                item(CARDS[i]);
                ps.popPose();
            }
            boolean usd = Dollars.on();
            ps.pushPose();
            shop(CARD_X[i], DECK, 15.4f);
            rx(-14f);
            solid();
            part(TAG, 0xFFFFFF, 0);
            at(usd ? 0f : 1.6f, 1.75f, 0.32f);
            text(usd ? Dollars.text(Plays.CENTS[i]) : String.valueOf(Plays.EMERALDS[i]), 2.1f, 11f, 0x7A463C);
            if (!usd) {
                at(-3.6f, 0f, 0f);
                float k = 4f * unit;
                ps.scale(k, k, k * 0.3f);
                item(EMERALD);
            }
            ps.popPose();
        }
    }

    private void seller(int busy, float t) {
        float x = HOME_X, y = DECK, z = HOME_Z, turn = 0f, squash = 0f;
        if (busy >= 0 && t < PrizeShopBlockEntity.SERVE) {
            float[] h = hop(busy, t);
            x = h[0];
            y = h[1];
            z = h[2];
            turn = h[3];
        } else {
            float b = Mth.sin(time * 0.13f);
            squash = b * 0.02f;
            turn = Mth.sin(time * 0.031f) * 14f;
        }
        ps.pushPose();
        shop(x, y, z);
        ry(turn);
        ps.scale(1f - squash, 1f + squash, 1f - squash);
        part(seller);
        ps.popPose();
    }

    /** Путь продавца: к полке, прыжок за призом, обратно на своё место. За товаром из витрины он ныряет под прилавок. {x, y, z, поворот} */
    private static float[] hop(int slot, float t) {
        boolean low = slot >= PrizeShelf.TOP + PrizeShelf.MIDDLE;
        float tx = SHELF[slot][0], ty = low ? 9f : SHELF[slot][1] - 13f, tz = low ? -9.5f : -3.5f;
        float go = smooth(t / 7f), jump = smooth((t - 6f) / 7f), back = smooth((t - 14f) / 10f);
        float x = Mth.lerp(go, HOME_X, tx), y = DECK + Math.abs(Mth.sin(go * Mth.PI * 2f)) * 2.6f, z = Mth.lerp(go, HOME_Z, tz);
        y = Mth.lerp(jump, y, Math.min(ty, 58f));
        x = Mth.lerp(back, x, HOME_X);
        z = Mth.lerp(back, z, HOME_Z);
        y = Mth.lerp(back, y, DECK) + (low ? Mth.sin(back * Mth.PI) * 8f : 0f);
        float turn = 160f * (smooth((t - 3f) / 4f) - smooth((t - 14f) / 6f));
        return new float[]{x, y, z, turn};
    }

    private static float smooth(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }
}
