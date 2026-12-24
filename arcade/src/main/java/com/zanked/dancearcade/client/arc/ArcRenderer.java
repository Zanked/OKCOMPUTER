package com.zanked.dancearcade.client.arc;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.zanked.dancearcade.block.ArcColor;
import com.zanked.dancearcade.client.TicketFeed;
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
import net.minecraft.util.Mth;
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
        TicketFeed.Feed feed = near ? TicketFeed.at(pos) : null;
        if (feed != null) {
            float[] s = slot();
            if (s != null) {
                solid();
                ribbon(feed, s);
            }
        }
        ps.popPose();
        ps = null;
        buffer = null;
        vc = null;
    }

    // ------------------------------------------------------------------ лента билетов
    private static final float TICKET = 7f, OUT = 1.6f, BEND = 2.6f;
    private static final ArcMesh.Part PAPER = ArcMesh.get("feed").part("tick"), GOLD = ArcMesh.get("feed").part("gold");
    /** Масштаб, с которым сделана сетка билета. */
    private static final float PAPER_UNIT = 0.80f / 32f;

    /** Щель для билетов: x, y, z, высота пола под ней, ширина ленты — в единицах модели; null — щели нет. */
    @Nullable
    protected float[] slot() { return null; }

    /**
     * Лента целиком считается из времени: сколько билетов вышло из щели — такой и вид. Каждый билет сначала висит на дуге
     * от щели до пола, потом ложится гармошкой: чётные вперёд, нечётные назад.
     */
    private void ribbon(TicketFeed.Feed f, float[] s) {
        float len = TICKET * s[4] / 4f, age = f.age(pt), y0 = s[1], z0 = s[2], floor = s[3], out, k = 1f, lift = 0f;
        float bare = OUT + BEND * Mth.HALF_PI + Math.max(0f, y0 - floor - BEND);          // длина от щели до пола
        if (f.eat) out = (Math.min(f.count, bare / len) + 0.4f) * (1f - Mth.clamp(age / f.print, 0f, 1f));
        else {
            float t = age - f.print;
            out = f.count * Mth.clamp(age / f.print, 0f, 1f);
            if (t > 0f) out += (bare / len + 2f) * Math.min(1f, t * t / (TicketFeed.Feed.DROP * TicketFeed.Feed.DROP));   // оторвалась и упала
            float c = Mth.clamp((t - TicketFeed.Feed.DROP - TicketFeed.Feed.LIE) / TicketFeed.Feed.COLLECT, 0f, 1f);
            k = 1f - c * c;
            lift = c * 7f;
            if (k < 0.03f) return;
        }
        float fold = Math.min(0.42f, (y0 - floor - BEND - 1.4f) / Math.max(1, f.count));        // стопка не выше щели
        float top = floor + 0.2f + fold * Mth.clamp(out - bare / len, 0f, f.count), hang = OUT + BEND * Mth.HALF_PI + Math.max(0f, y0 - top - BEND), zc = z0 + OUT + BEND;
        ps.pushPose();
        at(s[0], floor + lift, zc);
        ps.scale(k, k, k);
        at(-s[0], -floor, -zc);
        for (int j = 0; j < f.count; j++) {
            float d = (out - j) * len;                                                      // путь нижнего края билета от щели
            if (d <= 0.05f) break;
            float e = (d - hang) / len, dir = (j & 1) == 0 ? 1f : -1f, lay = floor + 0.2f + fold * j, ay, az, by, bz;
            if (e <= 0f) {
                ay = hangY(d, y0);
                az = hangZ(d, z0);
            } else {
                ay = Mth.lerp(Math.min(1f, e), Math.max(top, lay), lay);
                az = zc + dir * Math.min(1f, e) * len * 0.5f;
            }
            float up = d - len;
            if (e <= 1f) {
                up = Math.max(0f, up);
                by = up >= hang ? top : hangY(up, y0);
                bz = up >= hang ? zc : hangZ(up, z0);
            } else {
                by = lay;
                bz = zc - dir * Math.min(1f, e - 1f) * len * 0.5f;
            }
            float loose = Mth.clamp(e, 0f, 1f);                                           // лежат не по линейке
            sheet(f.gold && j == f.count - 1 ? GOLD : PAPER, s[0] + loose * Mth.sin(j * 2.4f) * 0.4f, ay, az, by, bz, s[4], loose * Mth.sin(j * 1.7f) * 6f);
        }
        ps.popPose();
    }

    private static float hangY(float d, float y0) {
        if (d <= OUT) return y0;
        float a = (d - OUT) / BEND;
        return a < Mth.HALF_PI ? y0 - BEND * (1f - Mth.cos(a)) : y0 - BEND - (d - OUT - BEND * Mth.HALF_PI);
    }

    private static float hangZ(float d, float z0) {
        if (d <= OUT) return z0 + d;
        float a = (d - OUT) / BEND;
        return z0 + OUT + BEND * (a < Mth.HALF_PI ? Mth.sin(a) : 1f);
    }

    /** Билет от верхнего края (by, bz) к нижнему (ay, az). */
    private void sheet(ArcMesh.Part p, float x, float ay, float az, float by, float bz, float width, float yaw) {
        float dy = ay - by, dz = az - bz, l = Mth.sqrt(dy * dy + dz * dz);
        if (l < 0.05f) return;
        ps.pushPose();
        at(x, (ay + by) / 2f, (az + bz) / 2f);
        if (yaw != 0f) ry(yaw);
        at(0f, (by - ay) / 2f, (bz - az) / 2f);
        ps.mulPose(Axis.XP.rotation((float) -Mth.atan2(dy, dz)));
        float q = unit / PAPER_UNIT;
        ps.scale(q * width / 4f, q, q * l / TICKET);
        ArcMesh.draw(p, 0, ps.last(), vc, light, OverlayTexture.NO_OVERLAY, 0xFFFFFF, false, true);
        ps.popPose();
    }

    protected static boolean sectionVisible(BlockPos p) {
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
        ArcMesh.drawFacing(p, v, ps.last(), vc, light, OverlayTexture.NO_OVERLAY, tint, near);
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
