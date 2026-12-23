package com.zanked.dancearcade.client.arc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.block.ArcColor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Подвижные части автомата. Корпус рисует сам чанк (ArcModel); здесь — только то, что шевелится.
 * Координаты у наследников — в единицах модели (1/32 до масштаба), как на чертеже.
 */
public abstract class ArcRenderer<T extends BlockEntity> implements BlockEntityRenderer<T> {
    /** Дальше этого мелкие детали не видны. */
    private static final double DETAIL = 32 * 32;

    @Nullable private static Frustum frustum;

    protected final ArcMesh mesh;
    protected final float unit;
    private final ArcMesh.Part body;
    private final double radius, height;

    // то, что рисуется прямо сейчас (отрисовка однопоточная)
    protected PoseStack ps;
    protected MultiBufferSource buffer;
    protected VertexConsumer vc;
    protected int light, variant;
    protected float pt, time;
    protected boolean near;

    protected ArcRenderer(String mesh, float scale, double radius, double height) {
        this.mesh = ArcMesh.get(mesh);
        this.unit = scale / 32f;
        this.body = this.mesh.part("body");
        this.radius = radius;
        this.height = height;
    }

    /** Каждый кадр, до отрисовки сущностей блоков. */
    public static void frame(Frustum f) {
        frustum = f;
    }

    protected abstract void moving(T be);

    @Override public int getViewDistance() { return 72; }
    @Override public boolean shouldRenderOffScreen(T be) { return true; }

    @Override
    public AABB getRenderBoundingBox(T be) {
        BlockPos p = be.getBlockPos();
        double x = p.getX() + 0.5, z = p.getZ() + 0.5;
        return new AABB(x - radius, p.getY() - 0.1, z - radius, x + radius, p.getY() + height, z + radius);
    }

    @Override
    public void render(T be, float partialTick, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay) {
        if (!be.getBlockState().hasProperty(BlockStateProperties.HORIZONTAL_FACING)) return;
        BlockPos pos = be.getBlockPos();
        ps = poseStack;
        buffer = buffers;
        light = packedLight;
        pt = partialTick;
        variant = ArcColor.of(be.getBlockState());
        time = be.getLevel() == null ? 0f : be.getLevel().getGameTime() % 1_000_000L + partialTick;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        near = cam.distanceToSqr(pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5) < DETAIL;
        ps.pushPose();
        ps.translate(0.5f, 0f, 0.5f);
        ps.mulPose(Axis.YP.rotationDegrees(yaw(be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING))));
        solid();
        // Автомат выше и шире своего блока. Если чанк, в котором он стоит, ушёл за край экрана, игра его не рисует —
        // тогда корпус дорисовываем сами, чтобы верхушка не пропадала.
        if (!sectionVisible(pos)) {
            part(body);
            VertexConsumer g = buffer.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS));
            ArcMesh.draw(body, variant, ps.last(), g, light, OverlayTexture.NO_OVERLAY, 0xFFFFFF, true, true);
            solid();
        }
        moving(be);
        ps.popPose();
        ps = null;
        buffer = null;
        vc = null;
    }

    private static boolean sectionVisible(BlockPos p) {
        Frustum f = frustum;
        if (f == null) return true;
        int x = p.getX() & ~15, y = p.getY() & ~15, z = p.getZ() & ~15;
        return f.isVisible(new AABB(x, y, z, x + 16, y + 16, z + 16));
    }

    public static float yaw(Direction facing) {
        return switch (facing) {
            case WEST -> 270f;
            case NORTH -> 180f;
            case EAST -> 90f;
            default -> 0f;
        };
    }

    /** Вернуться к общей кисти после текста или стекла. */
    protected final void solid() {
        vc = buffer.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
    }

    protected final void part(ArcMesh.Part p) { part(p, 0xFFFFFF); }
    protected final void part(ArcMesh.Part p, int tint) { part(p, tint, variant); }
    protected final void part(ArcMesh.Part p, int tint, int v) {
        ArcMesh.draw(p, v, ps.last(), vc, light, OverlayTexture.NO_OVERLAY, tint, false, near);
    }

    /** Сдвиг в единицах модели. */
    protected final void at(float x, float y, float z) { ps.translate(x * unit, y * unit, z * unit); }
    protected final void pivot(ArcMesh.Part p) { ps.translate(p.px, p.py, p.pz); }
    protected final void rx(float a) { ps.mulPose(Axis.XP.rotationDegrees(a)); }
    protected final void ry(float a) { ps.mulPose(Axis.YP.rotationDegrees(a)); }
    protected final void rz(float a) { ps.mulPose(Axis.ZP.rotationDegrees(a)); }

    /** Светящаяся надпись по центру текущей точки, лицом к +Z; высота строки h и предельная ширина w — в единицах модели. */
    protected final void text(String s, float h, float w, int color) {
        if (s.isEmpty() || !near) return;
        Font font = Minecraft.getInstance().font;
        int sw = font.width(s);
        float k = h * unit / 7f;
        if (sw * k > w * unit) k = w * unit / sw;
        ps.pushPose();
        ps.scale(k, -k, k);
        font.drawInBatch(s, -(sw - 1) / 2f, -3.5f, 0xFF000000 | color, false, ps.last().pose(), buffer, Font.DisplayMode.POLYGON_OFFSET, 0, ArcMesh.FULL_LIGHT);
        ps.popPose();
        solid();
    }

    protected static int mix(int a, int b, float t) {
        int r = Math.round((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * t);
        int g = Math.round((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * t);
        int l = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return r << 16 | g << 8 | l;
    }
}
