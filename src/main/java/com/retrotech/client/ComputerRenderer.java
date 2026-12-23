package com.retrotech.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.retrotech.block.ComputerBlock;
import com.retrotech.block.ComputerBlockEntity;
import com.retrotech.client.os.MonitorView;
import com.retrotech.client.os.OsDraw;
import com.retrotech.client.os.WorldInfo;
import com.retrotech.client.os.gen.OsAtlas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * Включённый монитор в мире. Пока на этом компьютере открыта ParanoidOS — на стекле её живой кадр;
 * иначе — рабочий стол (обои, строка меню и док одной текстурой 480x320) и часы. Один квад и две строки текста; текст пропускается дальше 16 блоков.
 */
public class ComputerRenderer implements BlockEntityRenderer<ComputerBlockEntity> {
    /** Квад стекла с двух сторон; vTop/vBottom — координата v вверху и внизу (у буфера кадра они переставлены). */
    private static void quad(VertexConsumer vc, Matrix4f m, int light, float vTop, float vBottom) {
        quad(vc, m, light, X0, X1, Y0, Y1, Z, vTop, vBottom);
    }

    /** Квад [x0..x1] x [y0..y1] в плоскости z с полной текстурой (v сверху/снизу — как у источника). */
    private static void quad(VertexConsumer vc, Matrix4f m, int light, float x0, float x1, float y0, float y1, float z, float vTop, float vBottom) {
        // лицевая сторона смотрит на север (-z); зритель видит x = X1 слева
        vc.addVertex(m, x1, y1, z).setColor(255, 255, 255, 255).setUv(0, vTop).setLight(light);
        vc.addVertex(m, x0, y1, z).setColor(255, 255, 255, 255).setUv(1, vTop).setLight(light);
        vc.addVertex(m, x0, y0, z).setColor(255, 255, 255, 255).setUv(1, vBottom).setLight(light);
        vc.addVertex(m, x1, y0, z).setColor(255, 255, 255, 255).setUv(0, vBottom).setLight(light);
        vc.addVertex(m, x1, y0, z).setColor(255, 255, 255, 255).setUv(0, vBottom).setLight(light);
        vc.addVertex(m, x0, y0, z).setColor(255, 255, 255, 255).setUv(1, vBottom).setLight(light);
        vc.addVertex(m, x0, y1, z).setColor(255, 255, 255, 255).setUv(1, vTop).setLight(light);
        vc.addVertex(m, x1, y1, z).setColor(255, 255, 255, 255).setUv(0, vTop).setLight(light);
    }

    /** Светящийся (аддитивный) прямоугольник — вспышка ЭЛТ при выключении. */
    private static void glow(VertexConsumer vc, Matrix4f m, float x0, float x1, float y0, float y1, float z, int r, int g, int b, int a) {
        vc.addVertex(m, x1, y1, z).setColor(r, g, b, a);
        vc.addVertex(m, x0, y1, z).setColor(r, g, b, a);
        vc.addVertex(m, x0, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x1, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x1, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x0, y0, z).setColor(r, g, b, a);
        vc.addVertex(m, x0, y1, z).setColor(r, g, b, a);
        vc.addVertex(m, x1, y1, z).setColor(r, g, b, a);
    }

    // ------------------------------------------------------------------ выключение: кадр схлопывается в линию и точку
    private static final float OFF_S = 0.62F;
    private static final java.util.Map<net.minecraft.core.BlockPos, Long> OFF_AT = new java.util.HashMap<>();
    private static final java.util.Map<net.minecraft.core.BlockPos, Boolean> WAS_ON = new java.util.HashMap<>();

    /** Компьютер выключили (у нас — сразу, не дожидаясь сервера): на стекле играет схлопывание кинескопа. */
    public static void powerOff(net.minecraft.core.BlockPos pos) {
        OFF_AT.put(pos.immutable(), System.nanoTime());
    }

    private static float offAge(net.minecraft.core.BlockPos pos) {
        Long at = OFF_AT.get(pos);
        if (at == null) return -1;
        float age = (System.nanoTime() - at) / 1e9F;
        if (age > OFF_S) {
            OFF_AT.remove(pos);
            return -1;
        }
        return age;
    }

    private void powerOffAnim(ComputerBlockEntity be, float age, Matrix4f m, MultiBufferSource buffers) {
        int full = LightTexture.FULL_BRIGHT;
        float cx = (X0 + X1) / 2, cy = (Y0 + Y1) / 2, fullW = X1 - X0, fullH = Y1 - Y0;
        boolean live = MonitorView.lastShown(be.getBlockPos());
        ResourceLocation img = live ? MonitorView.SCREEN.texture() : IDLE[Mth.clamp(be.wallpaper(), 0, IDLE.length - 1)];
        // Буфер берём прямо перед рисованием: если взять заранее, а потом запросить буфер другого рендер-типа,
        // первый будет уже отправлен на отрисовку — запись в него роняет игру («Not building»).
        float line = 0.6F / 16F / 9F;                                   // ~ один пиксель экрана по высоте
        if (age < 0.2F) {                                                // 1) кадр сплющивается к середине и светлеет
            float k = age / 0.2F;
            k = k * k;
            float hh = Math.max(line, fullH * (1 - k)) / 2;
            quad(buffers.getBuffer(RenderType.text(img)), m, full, X0, X1, cy - hh, cy + hh, Z, live ? 1 : 0, live ? 0 : 1);
            glow(buffers.getBuffer(RenderType.lightning()), m, X0, X1, cy - hh, cy + hh, Z - 0.001F, 255, 255, 255, (int) (200 * k));
        } else if (age < 0.42F) {                                        // 2) яркая линия стягивается в точку
            float k = (age - 0.2F) / 0.22F;
            float hw = Math.max(line, fullW * (1 - k * k)) / 2;
            VertexConsumer lightning = buffers.getBuffer(RenderType.lightning());
            glow(lightning, m, cx - hw, cx + hw, cy - line, cy + line, Z - 0.001F, 235, 248, 255, 255);
            glow(lightning, m, cx - hw * 0.8F, cx + hw * 0.8F, cy - line * 3, cy + line * 3, Z - 0.0012F, 120, 170, 255, 70);
        } else {                                                         // 3) точка гаснет
            float k = (age - 0.42F) / (OFF_S - 0.42F);
            float r = line * (2.2F - 1.4F * k);
            VertexConsumer lightning = buffers.getBuffer(RenderType.lightning());
            glow(lightning, m, cx - r, cx + r, cy - r, cy + r, Z - 0.001F, 235, 248, 255, (int) (255 * (1 - k)));
            glow(lightning, m, cx - r * 3, cx + r * 3, cy - r * 3, cy + r * 3, Z - 0.0012F, 120, 170, 255, (int) (60 * (1 - k)));
        }
    }

    private static final ResourceLocation[] IDLE = new ResourceLocation[OsAtlas.WALLPAPERS.length];
    static {
        for (int i = 0; i < IDLE.length; i++) IDLE[i] = OsDraw.tex("idle_" + OsAtlas.WALLPAPERS[i]);
    }
    // стекло монитора — в MonitorView: модель смотрит на север
    private static final float X0 = MonitorView.SX0, X1 = MonitorView.SX1, Y0 = MonitorView.SY0, Y1 = MonitorView.SY1, Z = MonitorView.Z - 0.0005F;
    private static final ResourceLocation BEZEL = OsDraw.tex("bezel");

    /** Чёрная рамка на всё стекло (экран рисуется поверх, чуть ближе). */
    private static void bezel(MultiBufferSource buffers, Matrix4f m, int light) {
        quad(buffers.getBuffer(RenderType.text(BEZEL)), m, light, MonitorView.X0, MonitorView.X1, MonitorView.Y0, MonitorView.Y1, MonitorView.Z, 0, 1);
    }

    private static final ResourceLocation DISC = ResourceLocation.fromNamespaceAndPath(com.retrotech.RetroTech.MODID, "textures/block/disc_edge.png");

    /** Край диска, торчащий из щели дисковода: вставили — заезжает внутрь; пока программа с него работает, мигает огонёк. */
    private static void disc(ComputerBlockEntity be, PoseStack.Pose p, MultiBufferSource buffers, int light, int overlay) {
        int c = be.disc().getItem() instanceof com.retrotech.api.GameDisc d ? d.shell(be.disc()) : 0xDDDDDD;
        float in = Mth.clamp((System.nanoTime() - be.discAt) / 1e9F / 0.45F, 0, 1);
        in = 1 - (1 - in) * (1 - in);
        float x0 = 5.15F / 16, x1 = 8.25F / 16, y0 = 1.97F / 16, y1 = 2.29F / 16, z1 = 4.16F / 16, z0 = (3.4F - 1.5F * (1 - in)) / 16;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(DISC));
        side(vc, p, c, light, overlay, x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0, 0, 0, 16, 2, 0, 0, -1);            // торец
        side(vc, p, c, light, overlay, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, 0, 2, 16, 8, 0, 1, 0);             // верх с наклейкой
        side(vc, p, c, light, overlay, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, 0, 2, 16, 8, 0, -1, 0);
        side(vc, p, c, light, overlay, x0, y1, z1, x0, y1, z0, x0, y0, z0, x0, y0, z1, 0, 0, 4, 2, -1, 0, 0);
        side(vc, p, c, light, overlay, x1, y1, z0, x1, y1, z1, x1, y0, z1, x1, y0, z0, 0, 0, 4, 2, 1, 0, 0);
        boolean busy = Minecraft.getInstance().screen instanceof com.retrotech.client.os.OsScreen s && s.pos.equals(be.getBlockPos()) && s.programRunning();
        if (busy && System.nanoTime() / 90_000_000L % 5 < 3) {
            lamp(vc, p, overlay, 7.65F, 8.36F, 1.2F, 1.44F, 4.13F);
        }
    }

    /** Зелёный огонёк на передней стенке; числа — в 1/16 блока. */
    private static void lamp(VertexConsumer vc, PoseStack.Pose p, int overlay, float x0, float x1, float y0, float y1, float z) {
        x0 /= 16;
        x1 /= 16;
        y0 /= 16;
        y1 /= 16;
        z /= 16;
        side(vc, p, 0x7CF0A0, LightTexture.FULL_BRIGHT, overlay, x1, y1, z, x0, y1, z, x0, y0, z, x1, y0, z, 4, 0, 1, 1, 0, 0, -1);
    }

    /** Грань по четырём углам; u, v, w, h — участок картинки 16x16. */
    private static void side(VertexConsumer vc, PoseStack.Pose p, int c, int light, int overlay, float ax, float ay, float az, float bx, float by, float bz,
                             float cx, float cy, float cz, float dx, float dy, float dz, int u, int v, int w, int h, float nx, float ny, float nz) {
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        float u0 = u / 16F, u1 = (u + w) / 16F, v0 = v / 16F, v1 = (v + h) / 16F;
        vc.addVertex(p, ax, ay, az).setColor(r, g, b, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, bx, by, bz).setColor(r, g, b, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, cx, cy, cz).setColor(r, g, b, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
        vc.addVertex(p, dx, dy, dz).setColor(r, g, b, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
    }

    private final Font font;
    private static long clockStamp = Long.MIN_VALUE;
    private static String clock;

    public ComputerRenderer(BlockEntityRendererProvider.Context ctx) {
        this.font = ctx.getFont();
    }

    @Override
    public void render(ComputerBlockEntity be, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        BlockState state = be.getBlockState();
        if (!(state.getBlock() instanceof ComputerBlock)) return;
        boolean on = state.getValue(ComputerBlock.ON);
        var bp = be.getBlockPos();
        Boolean was = WAS_ON.put(bp.immutable(), on);
        if (was != null && was && !on && !OFF_AT.containsKey(bp) && !MonitorView.showing(bp)) powerOff(bp);  // выключил кто-то другой
        float off = offAge(bp);
        boolean disc = !be.disc().isEmpty();
        if (!on && off < 0 && !disc) return;
        Direction facing = state.getValue(ComputerBlock.FACING);
        int times = Math.floorMod(facing.get2DDataValue() - Direction.NORTH.get2DDataValue(), 4);

        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-90F * times));
        pose.translate(-0.5F, 0, -0.5F);

        Matrix4f m = pose.last().pose();
        int full = LightTexture.FULL_BRIGHT;
        if (disc) disc(be, pose.last(), buffers, light, overlay);
        if (!on && off < 0) {
            pose.popPose();
            return;
        }
        if (on) lamp(buffers.getBuffer(RenderType.entityCutoutNoCull(DISC)), pose.last(), overlay, 2.875F, 3.375F, 5.625F, 6.125F, 4.88F);   // питание
        bezel(buffers, m, light);
        if (off >= 0 && !MonitorView.showing(bp)) {
            powerOffAnim(be, off, m, buffers);
            pose.popPose();
            return;
        }
        if (MonitorView.showing(be.getBlockPos())) {
            // ОС открыта на этом компьютере: на стекле — живой кадр ParanoidOS (буфер кадра, строки снизу вверх)
            quad(buffers.getBuffer(RenderType.text(MonitorView.SCREEN.texture())), m, full, 1, 0);
            pose.popPose();
            return;
        }
        int wall = Mth.clamp(be.wallpaper(), 0, IDLE.length - 1);
        quad(buffers.getBuffer(RenderType.text(IDLE[wall])), m, full, 0, 1);

        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        var p = be.getBlockPos();
        if (be.getLevel() != null && cam.distanceToSqr(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5) < 16 * 16) {
            // 1 пиксель экрана ОС = (9/16 блока) / 480; часы в плоскости стекла, чуть впереди
            float k = (X1 - X0) / OsDraw.W;
            pose.pushPose();
            pose.translate(X1, Y1, Z - 0.002F);
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(k, -k, k);
            Matrix4f tm = pose.last().pose();
            long[] t = WorldInfo.time(be.getLevel());
            long stamp = (t[2] * 24 + t[0]) * 60 + t[1];
            if (stamp != clockStamp || clock == null) {              // собираем раз в игровую минуту, а не каждый кадр на каждый монитор
                clockStamp = stamp;
                clock = OsDraw.tr("os.retrotech.shell.day", t[2]) + "  " + WorldInfo.clock(be.getLevel());
            }
            font.drawInBatch(clock, OsDraw.W - 8 - font.width(clock), 2, 0xFF1D1D1F, false, tm, buffers, Font.DisplayMode.POLYGON_OFFSET, 0, full);
            pose.popPose();
        }
        pose.popPose();
    }
}
