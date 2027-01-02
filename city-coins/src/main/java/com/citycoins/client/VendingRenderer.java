package com.citycoins.client;

import com.citycoins.CityCoins;
import com.citycoins.block.Shelf;
import com.citycoins.block.VendingBlock;
import com.citycoins.block.VendingBlockEntity;
import com.citycoins.client.mesh.CashMesh;
import com.citycoins.client.mesh.Goods;
import com.citycoins.client.mesh.Signs;
import com.citycoins.item.MoneyItem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Живое в автомате: падающий товар и то, что видит покупатель (выдвинутый товар, экранчик, карта, монета, лоток).
 * Сам автомат, товары и ценники запечены в мир, поэтому, пока им никто не пользуется, здесь нет никакой работы.
 */
public class VendingRenderer implements BlockEntityRenderer<VendingBlockEntity> {
    /** Единица модели автомата в блоках. */
    private static final float U = 1F / 32F;
    /** Экранчик на панели и плоскость чуть перед ней. */
    static final float DX0 = 12.39F, DX1 = 18.81F, DY0 = 45.4F, DY1 = 53.9F, PZ = 12.95F;
    private static final int GREEN = 0x84E89A, DIM = 0x4C9A60, DARK = 0x162022, RED = 0xF4685C;

    public VendingRenderer(BlockEntityRendererProvider.Context ctx) {}

    static TextureAtlasSprite sprite() {
        return Minecraft.getInstance().getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(CashMesh.TEXTURE);
    }

    @Override
    public boolean shouldRender(VendingBlockEntity be, Vec3 camera) {
        if (!be.shelf().isEmpty() && Goods.waits(be.shelf(), sprite())) VendFx.ask(be);
        return VendingScreen.live(be.getBlockPos()) != null || VendFx.any(be.getBlockPos())
                || !be.shelf().isEmpty() && camera.distanceToSqr(Vec3.atCenterOf(be.getBlockPos())) < 20 * 20 && special(be.shelf());
    }

    private static boolean special(Shelf s) {
        for (Goods.Piece p : Goods.of(s, sprite())) if (p != null && p.special()) return true;
        return false;
    }

    @Override
    public void render(VendingBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof VendingBlock)) return;
        Shelf shelf = be.shelf();
        VendingScreen ui = VendingScreen.live(be.getBlockPos());
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(VendingBlock.FACING).toYRot()));
        pose.scale(U, U, U);
        falls(be, pose, buffers);
        if (!shelf.isEmpty() && special(shelf)) {
            Goods.Piece[] at = Goods.of(shelf, sprite());
            for (int i = 0; i < at.length; i++) if (at[i] != null && at[i].special())
                item(be, shelf.stack(i), Goods.x(i), Goods.y(i) + Goods.UP, Goods.Z, 5F, 0, pose, buffers);
        }
        if (ui != null) live(ui, be, shelf, pose, buffers, light);
        pose.popPose();
    }

    private static void item(VendingBlockEntity be, ItemStack s, float x, float y, float z, float size, float roll, PoseStack pose, MultiBufferSource buffers) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.scale(size, size, size * 0.5F);
        if (Goods.own(s, pose, buffers)) { pose.popPose(); return; }
        pose.popPose();
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.scale(size, size, size * 0.5F);
        Minecraft.getInstance().getItemRenderer().renderStatic(s, ItemDisplayContext.GUI, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, buffers, be.getLevel(), 0);
        pose.popPose();
    }

    /** Товар с этой же витрины — теми же гранями, что на полке (свет одинаковый); если витрину уже сменили — обычным предметом. */
    private static void good(VendingBlockEntity be, int slot, ItemStack s, float x, float y, float z, float roll, PoseStack pose, MultiBufferSource buffers) {
        Goods.Piece p = ItemStack.isSameItemSameComponents(be.shelf().stack(slot), s) ? Goods.of(be.shelf(), sprite())[slot] : null;
        if (p == null || p.special()) { item(be, s, x, y, z, 4.8F, roll, pose, buffers); return; }
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.scale(0.86F, 0.86F, 0.5F);
        pose.translate(-Goods.x(slot), -Goods.y(slot) - Goods.UP, -Goods.Z);
        Goods.draw(p, pose.last().pose(), buffers);
        pose.popPose();
    }

    private static void falls(VendingBlockEntity be, PoseStack pose, MultiBufferSource buffers) {
        if (!VendFx.any(be.getBlockPos())) return;
        for (VendFx.Fall f : VendFx.all()) {
            if (!f.pos().equals(be.getBlockPos())) continue;
            int slot = Math.max(0, Math.min(Shelf.SIZE - 1, f.index()));
            float x = Goods.x(slot), top = Goods.y(slot) + Goods.UP;
            for (int i = 0; i < f.count(); i++) {
                float t = (VendFx.since(f) - i * VendFx.GAP) / VendFx.FALL;
                if (t <= 0 || t >= 1) continue;
                good(be, slot, f.stack(), x + i % 2 * 0.8F, top + (15F - top) * t * t, 9.9F, t * 90F + i * 30F, pose, buffers);
            }
        }
    }

    /** То, что видит только сам покупатель. */
    private static void live(VendingScreen ui, VendingBlockEntity be, Shelf shelf, PoseStack pose, MultiBufferSource buffers, int light) {
        TextureAtlasSprite tex = sprite();
        VertexConsumer vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
        var m = pose.last().pose();
        Signs.Sink out = Goods.live(m, vc, tex);
        int hot = ui.hot(), sel = ui.selected();
        for (int i = 0; i < Shelf.SIZE; i++) {
            boolean h = i == hot;
            float x = Goods.x(i), y = Goods.y(i);
            if (shelf.at(i) == null) {
                if (ui.editing()) plus(out, x, y, h);
            } else if (h || i == sel) Goods.price(out, shelf.at(i), x, y, i >= Shelf.SIZE - Shelf.COLS, true);
        }
        display(out, ui, shelf);
        if (hot >= VendingScreen.KEY && hot < VendingScreen.KEY + 6) key(out, hot - VendingScreen.KEY);
        else if (hot == VendingScreen.CARD) frame(out, px(3), py(48), px(14), py(43), PZ, 0.35F, 0xFFDE80);
        else if (hot == VendingScreen.COIN) frame(out, px(3), py(60), px(10), py(51), PZ, 0.35F, 0xFFDE80);
        else if (hot == VendingScreen.CANCEL) frame(out, px(11), py(59), px(14), py(57), PZ, 0.35F, 0xFFDE80);
        else if (hot == VendingScreen.TRAY) frame(out, 11.5F, 7, 19.5F, 17, 12.1F, 0.4F, 0xFFDE80);
        if (hot >= 0 && hot < Shelf.SIZE && shelf.at(hot) != null) {
            // товар едет точно к глазам, поэтому закрывает собой тот, что запечён на полке
            Goods.Piece p = Goods.of(shelf, tex)[hot];
            float x = Goods.x(hot), y = Goods.y(hot) + Goods.UP, k = 4.4F / (VendCamera.eyeZ() - Goods.Z) * ui.lift(), s = (1 - k) * (1 + 0.14F * ui.lift());
            pose.pushPose();
            pose.translate(x + (0 - x) * k, y + (VendCamera.EYE_Y - y) * k, Goods.Z + 4.4F * ui.lift());
            pose.scale(s, s, s * 0.6F);
            pose.translate(-x, -y, -Goods.Z);
            if (!p.special()) Goods.draw(p, pose.last().pose(), buffers);
            else item(be, shelf.stack(hot), x, y, Goods.Z, 5F, 0, pose, buffers);
            pose.popPose();
        }
        ItemStack tray = ui.tray();
        if (!tray.isEmpty()) {
            for (int i = 0; i < Math.min(3, ui.trayCount()); i++) good(be, ui.traySlot(), tray, 15.2F + (i == 1 ? -1.6F : i == 2 ? 1.7F : 0), 9.7F - i * 0.35F, 7F + i * 1.6F, -68 + i * 40, pose, buffers);
        }
        pay(ui, pose, buffers, tex, light);
    }

    /** Точка панели (её рисунок 17x66) -> единицы автомата. */
    static float px(float x) { return 11.4F + x * 8.4F / 17; }
    static float py(float y) { return 55.4F - y * 0.5F; }

    private static void frame(Signs.Sink out, float x0, float y0, float x1, float y1, float z, float w, int c) {
        Signs.fill(out, x0, y0, x1, y0 + w, z, c);
        Signs.fill(out, x0, y1 - w, x1, y1, z, c);
        Signs.fill(out, x0, y0 + w, x0 + w, y1 - w, z, c);
        Signs.fill(out, x1 - w, y0 + w, x1, y1 - w, z, c);
    }

    private static void plus(Signs.Sink out, float x, float y, boolean hot) {
        int c = hot ? 0xFFF0BE : 0x8C92A8;
        frame(out, x - 2.8F, y + 1.6F, x + 2.8F, y + 8.4F, 8.9F, 0.25F, c);
        Signs.text(out, "+", x, y + 5F, 8.9F, hot ? 0.9F : 0.7F, 5, c);
    }

    private static final String[] KEYS = {"-", "+", "1", "4", "8", "16"};

    private static void key(Signs.Sink out, int i) {
        float x0 = px(3 + i % 2 * 6), y1 = py(23 + i / 2 * 6), x1 = x0 + 5 * 8.4F / 17, y0 = y1 - 2.5F;
        Signs.fill(out, x0, y0, x1, y0 + 0.5F, PZ, 0xC89C48);
        Signs.fill(out, x0, y0 + 0.5F, x1, y1, PZ, 0xFFDE80);
        Signs.text(out, KEYS[i], (x0 + x1) / 2, y0 + 1.5F, PZ + 0.05F, 0.247F, 2.4F, 0x3C3C4C);
    }

    private static void display(Signs.Sink out, VendingScreen ui, Shelf shelf) {
        float cx = (DX0 + DX1) / 2, z = PZ + 0.05F, w = DX1 - DX0 - 0.6F;
        long bad = ui.sinceBad(), ok = ui.sinceOk();
        var offer = shelf.at(ui.selected());
        if (bad < 1500) {                                             // не хватает денег: мигает красным
            boolean on = bad / 170 % 2 == 0;
            Signs.fill(out, DX0, DY0, DX1, DY1, PZ, on ? 0x7A2428 : 0x35161A);
            if (offer != null) Signs.text(out, MoneyItem.usd(offer.price() * ui.quantity()), cx, 52F, z, 0.25F, w, on ? 0xFFD8D0 : RED);
            Signs.text(out, "!", cx, 48.3F, z, 0.75F, w, on ? 0xFFD8D0 : RED);
            return;
        }
        Signs.fill(out, DX0, DY0, DX1, DY1, PZ, DARK);
        if (ok < 1300) {
            Signs.text(out, String.valueOf(Signs.OK), cx, 49.6F, z, 0.5F, w, GREEN);
        } else if (offer == null) {
            Signs.text(out, String.valueOf(Signs.DOWN), cx, 49.6F + (float) Math.sin(System.nanoTime() / 2.4e8) * 0.6F, z, 0.4F, w, GREEN);
        } else if (ui.editing()) {
            boolean caret = System.nanoTime() / 450_000_000L % 2 == 0;
            Signs.text(out, "$" + ui.typed(), cx, 51.9F, z, 0.25F, w, ui.typedOk() ? GREEN : RED);
            Signs.fill(out, DX0 + 0.8F, 50.4F, DX1 - 0.8F, 50.6F, z, caret ? GREEN : DIM);
            box(out, VendingScreen.SAVE_X, Signs.OK, ui.hot() == VendingScreen.SAVE, GREEN, z);
            box(out, VendingScreen.REMOVE_X, Signs.NO, ui.hot() == VendingScreen.REMOVE, RED, z);
        } else {
            Signs.text(out, MoneyItem.usd(offer.price()), cx, 52.5F, z, 0.23F, w, DIM);
            Signs.text(out, "x" + ui.quantity(), cx, 50.1F, z, 0.36F, w, GREEN);
            Signs.fill(out, DX0 + 0.7F, 48.6F, DX1 - 0.7F, 48.75F, z, DIM);
            Signs.text(out, MoneyItem.usd(offer.price() * ui.quantity()), cx, 47.1F, z, 0.27F, w, GREEN);
        }
    }

    private static void box(Signs.Sink out, float x, char sign, boolean hot, int c, float z) {
        float s = VendingScreen.BOX, y = VendingScreen.BOX_Y;
        if (hot) Signs.fill(out, x, y, x + s, y + s, z, c);
        else frame(out, x, y, x + s, y + s, z, 0.18F, c);
        Signs.text(out, String.valueOf(sign), x + s / 2, y + s / 2, z + 0.05F, 0.2F, s - 0.6F, hot ? DARK : c);
    }

    /** Ставит вещь на луч «глаз — щель»: издалека она видна ровно напротив щели, хотя висит ближе к камере. */
    private static void aim(PoseStack pose, float x, float y, float z) {
        float k = Math.max(0F, z + 1.2F - PZ) / (VendCamera.eyeZ() - PZ);
        pose.translate(x - x * k, y + (VendCamera.EYE_Y - y) * k, z);
        pose.scale(1 - k, 1 - k, 1);
    }

    /** Карта заезжает в щель и выезжает, монета закатывается в монетоприёмник. */
    private static void pay(VendingScreen ui, PoseStack pose, MultiBufferSource buffers, TextureAtlasSprite tex, int light) {
        float t = ui.payTime();
        if (t < 0) return;
        String mesh = ui.payCard();
        pose.pushPose();
        if (mesh != null) {
            if (t > 1.1F) { pose.popPose(); return; }
            float in = t < 0.3F ? t / 0.3F : t > 0.75F ? 1 - (t - 0.75F) / 0.35F : 1;
            in = in * in * (3 - 2 * in);
            aim(pose, px(8.5F), py(45.5F), 14.15F - in * 2.3F);
            pose.mulPose(Axis.XP.rotationDegrees(-90F));
            pose.scale(32 * 0.245F, 32 * 0.245F, 32 * 0.245F);
        } else {
            if (t > 0.4F) { pose.popPose(); return; }
            float k = t / 0.4F;
            aim(pose, px(6.5F), py(55.5F), 16.5F - k * k * 5.5F);
            pose.mulPose(Axis.XP.rotationDegrees(k * 200F));
            pose.mulPose(Axis.YP.rotationDegrees(90F));
            pose.scale(32 * 0.5F, 32 * 0.5F, 32 * 0.5F);
            mesh = CityCoins.COIN_25C.getId().getPath();
        }
        pose.translate(0, -0.5F, 0);
        CashMesh.get(mesh).draw(pose.last(), buffers.getBuffer(Sheets.cutoutBlockSheet()), tex, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(VendingBlockEntity be) {
        return VendFx.any(be.getBlockPos()) || VendingScreen.live(be.getBlockPos()) != null;
    }

    @Override
    public AABB getRenderBoundingBox(VendingBlockEntity be) {
        var p = be.getBlockPos();
        return new AABB(p.getX() - 0.3, p.getY(), p.getZ() - 0.3, p.getX() + 1.3, p.getY() + 2.1, p.getZ() + 1.3);
    }
}
