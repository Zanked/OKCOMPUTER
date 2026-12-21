package com.retrotech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.retrotech.RetroTech;
import com.retrotech.block.ParcelBlock;
import com.retrotech.block.ParcelBlockEntity;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Открытие посылки (только пока она открывается; закрытая коробка — обычная модель блока, ничего не стоит).
 * Коробка подпрыгивает и покачивается, две створки распахиваются с пружинкой, в конце коробка сплющивается и исчезает.
 */
public class ParcelRenderer implements BlockEntityRenderer<ParcelBlockEntity> {
    /** По номеру магазина: еда, инструменты, игры. */
    private static final ResourceLocation[] SHOPS = {tex("food"), tex("tools"), tex("games")};

    private static ResourceLocation tex(String shop) {
        return ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/block/parcel_" + shop + ".png");
    }

    // области листа 64x64 (как LAYOUT в gen_delivery.py), в пикселях
    private static final int[] TOP = {0, 0, 20, 20}, BOTTOM = {20, 0, 20, 20}, INNER = {40, 0, 20, 20},
            FRONT = {0, 20, 20, 18}, BACK = {20, 20, 20, 18}, SIDE = {40, 20, 20, 18}, WALL = {0, 38, 20, 18};
    private static final float P = 1 / 16F, X0 = -5 * P, X1 = 5 * P, Y1 = 9 * P;

    public ParcelRenderer(BlockEntityRendererProvider.Context ctx) {}

    @Override
    public void render(ParcelBlockEntity box, float pt, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (box.openedAt() < 0 || box.getLevel() == null) return;
        float t = box.getLevel().getGameTime() - box.openedAt() + pt;
        int end = ParcelBlockEntity.end(box.count());
        if (t > end + 2) return;
        int shop = box.getBlockState().getBlock() instanceof ParcelBlock pb ? pb.shop() : 0;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(SHOPS[shop]));
        Direction facing = box.getBlockState().getValue(ParcelBlock.FACING);
        int times = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * times));
        if (t < ParcelBlockEntity.SHAKE) {                       // подпрыгивает и покачивается
            float k = t / ParcelBlockEntity.SHAKE;
            pose.translate(0, Mth.sin(k * Mth.PI) * 0.09F, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 1.7F) * 7F * (1 - k)));
        }
        float fold = Mth.clamp((end - t) / ParcelBlockEntity.FOLD, 0, 1);   // складывается в конце
        if (fold < 1) {
            float s = fold * fold;
            pose.scale(0.6F + 0.4F * fold, s, 0.6F + 0.4F * fold);
        }
        PoseStack.Pose m = pose.last();
        // стенки снаружи и изнутри, дно
        quad(vc, m, X1, 0, X0, X0, 0, X0, X0, Y1, X0, X1, Y1, X0, FRONT, 0, 0, -1, light, overlay);
        quad(vc, m, X0, 0, X1, X1, 0, X1, X1, Y1, X1, X0, Y1, X1, BACK, 0, 0, 1, light, overlay);
        quad(vc, m, X0, 0, X0, X0, 0, X1, X0, Y1, X1, X0, Y1, X0, SIDE, -1, 0, 0, light, overlay);
        quad(vc, m, X1, 0, X1, X1, 0, X0, X1, Y1, X0, X1, Y1, X1, SIDE, 1, 0, 0, light, overlay);
        quad(vc, m, X0, 0, X0, X1, 0, X0, X1, 0, X1, X0, 0, X1, BOTTOM, 0, -1, 0, light, overlay);
        float i = 0.4F * P, f = 0.5F * P;
        quad(vc, m, X0 + i, f, X0 + i, X1 - i, f, X0 + i, X1 - i, Y1, X0 + i, X0 + i, Y1, X0 + i, WALL, 0, 0, 1, light, overlay);
        quad(vc, m, X1 - i, f, X1 - i, X0 + i, f, X1 - i, X0 + i, Y1, X1 - i, X1 - i, Y1, X1 - i, WALL, 0, 0, -1, light, overlay);
        quad(vc, m, X0 + i, f, X1 - i, X0 + i, f, X0 + i, X0 + i, Y1, X0 + i, X0 + i, Y1, X1 - i, WALL, 1, 0, 0, light, overlay);
        quad(vc, m, X1 - i, f, X0 + i, X1 - i, f, X1 - i, X1 - i, Y1, X1 - i, X1 - i, Y1, X0 + i, WALL, -1, 0, 0, light, overlay);
        quad(vc, m, X0 + i, f, X1 - i, X1 - i, f, X1 - i, X1 - i, f, X0 + i, X0 + i, f, X0 + i, INNER, 0, 1, 0, light, overlay);
        // створки на петлях по левому и правому краю
        float a = t < ParcelBlockEntity.SHAKE ? 0 : easeOutBack(Math.min(1, (t - ParcelBlockEntity.SHAKE) / 8F)) * 118F;
        flap(vc, pose, X0, -a, true, light, overlay);
        flap(vc, pose, X1, a, false, light, overlay);
        pose.popPose();
    }

    private static void flap(VertexConsumer vc, PoseStack pose, float hingeX, float angle, boolean left, int light, int overlay) {
        pose.pushPose();
        pose.translate(hingeX, Y1, 0);
        pose.mulPose(Axis.ZP.rotationDegrees(angle));
        PoseStack.Pose m = pose.last();
        float w = 5 * P * (left ? 1 : -1), z0 = X0, z1 = X1;
        int[] topHalf = left ? new int[] {TOP[0], TOP[1], 10, 20} : new int[] {TOP[0] + 10, TOP[1], 10, 20};
        float y = 0.01F;
        quad(vc, m, 0, y, z1, w, y, z1, w, y, z0, 0, y, z0, left ? topHalf : flip(topHalf), 0, 1, 0, light, overlay);
        quad(vc, m, 0, 0, z0, w, 0, z0, w, 0, z1, 0, 0, z1, new int[] {INNER[0], INNER[1], 10, 20}, 0, -1, 0, light, overlay);
        pose.popPose();
    }

    private static int[] flip(int[] r) {
        return new int[] {r[0] + r[2], r[1], -r[2], r[3]};
    }

    private static float easeOutBack(float x) {
        float c1 = 1.9F, c3 = c1 + 1;
        return 1 + c3 * (float) Math.pow(x - 1, 3) + c1 * (float) Math.pow(x - 1, 2);
    }

    /** Четырёхугольник a-b-c-d (низ-лево, низ-право, верх-право, верх-лево) с областью листа r = {x, y, w, h}. */
    private static void quad(VertexConsumer vc, PoseStack.Pose m, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int[] r, float nx, float ny, float nz, int light, int overlay) {
        float u0 = r[0] / 64F, v0 = r[1] / 64F, u1 = (r[0] + r[2]) / 64F, v1 = (r[1] + r[3]) / 64F;
        vertex(vc, m, ax, ay, az, u0, v1, nx, ny, nz, light, overlay);
        vertex(vc, m, bx, by, bz, u1, v1, nx, ny, nz, light, overlay);
        vertex(vc, m, cx, cy, cz, u1, v0, nx, ny, nz, light, overlay);
        vertex(vc, m, dx, dy, dz, u0, v0, nx, ny, nz, light, overlay);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose m, float x, float y, float z, float u, float v, float nx, float ny, float nz, int light, int overlay) {
        vc.addVertex(m, x, y, z).setColor(255, 255, 255, 255).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(m, nx, ny, nz);
    }

    @Override
    public boolean shouldRenderOffScreen(ParcelBlockEntity box) {
        return false;
    }
}
