package com.cityvehicles.client;

import com.cityvehicles.CityVehicles;
import com.cityvehicles.block.KioskBlock;
import com.cityvehicles.block.KioskBlockEntity;
import com.cityvehicles.client.mesh.Mesh;
import com.cityvehicles.item.TicketData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.joml.Matrix4f;

/** Живое на автомате: точка-автобус бегает по схеме на экране, а после покупки из щели вылезает билет. Корпус запечён в чанк. */
public final class KioskRenderer implements BlockEntityRenderer<KioskBlockEntity> {
    private static final float U = 1 / 32F;
    /** Красная линия схемы, точки картинки экрана 76×96. */
    private static final float[][] LINE = {{9, 46}, {20, 46}, {28, 36}, {42, 36}, {52, 26}, {66, 26}};
    private final ItemStack[] tickets = new ItemStack[CityVehicles.COLORS.length];

    public KioskRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(KioskBlockEntity be, float pt, PoseStack pose, MultiBufferSource buf, int light, int overlay) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-be.getBlockState().getValue(KioskBlock.FACING).toYRot()));
        boolean metro = be.getBlockState().getBlock() instanceof com.cityvehicles.block.MetroKioskBlock;
        if (metro) {                                                         // огонёк бежит по средней линии
            float t = (be.getLevel() == null ? 0 : be.getLevel().getGameTime() % 24000 + pt) / 60F % 2;
            if (t > 1) t = 2 - t;
            VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
            pose.pushPose();
            pose.translate(0, 21F * U, 5F * U);
            mark(pose, vc, (22 + 43 * t), 3.4F, 0.18F, 0xFF1E2436);
            mark(pose, vc, (22 + 43 * t), 2.2F, 0.22F, 0xFFFFC24A);
            pose.popPose();
        } else {
        float t = (be.getLevel() == null ? 0 : be.getLevel().getGameTime() % 24000 + pt) / 34F % (LINE.length * 2 - 2);
        if (t > LINE.length - 1) t = LINE.length * 2 - 2 - t;
        int i = Math.min((int) t, LINE.length - 2);
        float f = t - i, px = Mth.lerp(f, LINE[i][0], LINE[i + 1][0]), py = Mth.lerp(f, LINE[i][1], LINE[i + 1][1]);
        pose.pushPose();
        pose.translate(0, 34.3F * U, 9.6F * U);
        pose.mulPose(Axis.XP.rotationDegrees(-9.5F));
        VertexConsumer vc = buf.getBuffer(Sheets.cutoutBlockSheet());
        dot(pose, vc, px, py, 3.6F, 0.16F, 0xFF423C52);
        dot(pose, vc, px, py, 2.2F, 0.20F, 0xFFFFC24A);
        pose.popPose();
        }
        KioskCam.draw(be.getBlockPos(), pose, buf);
        float p = be.printing(pt);
        if (p >= 0 && p <= KioskBlockEntity.PRINT_TICKS) {
            int c = Math.floorMod(be.printColor(), tickets.length);
            if (tickets[c] == null) {
                tickets[c] = new ItemStack(CityVehicles.TICKET.get());
                tickets[c].set(CityVehicles.TICKET_DATA.get(), new TicketData(0, 0, "", "", 1, c, 0, 0));
            }
            float out = Mth.clamp(p / 18F, 0, 1);
            if (metro) pose.translate(0, (7.4F - out * 0.6F) * U, (4.2F + out * 3.6F) * U);
            else pose.translate(3.3F * U, (16.4F - out * 0.8F) * U, (8.4F + out * 4.2F) * U);
            pose.mulPose(Axis.XP.rotationDegrees(-90 + 30 * out));
            pose.scale(0.26F, 0.26F, 0.26F);
            Minecraft.getInstance().getItemRenderer().renderStatic(tickets[c], ItemDisplayContext.FIXED, light, OverlayTexture.NO_OVERLAY, pose, buf, be.getLevel(), 0);
        }
        pose.popPose();
    }

    private static void mark(PoseStack pose, VertexConsumer vc, float py, float r, float z, int color) {
        float y = 31.4F * (1 - (py + 0.5F) / 100) * U, w = r * 21.2F / 64 * U;
        Matrix4f m = pose.last().pose();
        for (int k = 0; k < 4; k++)
            vc.addVertex(m, (k == 1 || k == 2 ? w : -w) + 0.16F * U, y + (k > 1 ? w : -w), z * U).setColor(color).setUv(Mesh.whiteU(), Mesh.whiteV()).setOverlay(OverlayTexture.NO_OVERLAY).setLight(Mesh.FULL_LIGHT).setNormal(pose.last(), 0, 1, 0);
    }

    private static void dot(PoseStack pose, VertexConsumer vc, float px, float py, float r, float z, int color) {
        float x = (-9.6F + px * 19.2F / 76) * U, y = (2.2F + 22 * (1 - py / 96)) * U, w = r * 19.2F / 76 * U;
        Matrix4f m = pose.last().pose();
        float u = Mesh.whiteU(), v = Mesh.whiteV();
        for (int k = 0; k < 4; k++)
            vc.addVertex(m, x + (k == 1 || k == 2 ? w : -w), y + (k > 1 ? w : -w), z * U).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(Mesh.FULL_LIGHT).setNormal(pose.last(), 0, 1, 0);
    }

    @Override public int getViewDistance() { return 24; }
    /** Экран — в верхнем блоке: не терять его, когда нижний вне кадра. */
    @Override public boolean shouldRenderOffScreen(KioskBlockEntity be) { return true; }

    @Override
    public AABB getRenderBoundingBox(KioskBlockEntity be) { return new AABB(be.getBlockPos()).expandTowards(0, 1, 0).inflate(0.2); }
}
