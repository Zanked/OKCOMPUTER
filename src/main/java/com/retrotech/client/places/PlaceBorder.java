package com.retrotech.client.places;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.retrotech.RetroTech;
import com.retrotech.places.Place;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/** Граница места прямо в мире: видна, только пока его настраивают, потом тает. */
@EventBusSubscriber(modid = RetroTech.MODID, value = Dist.CLIENT)
public final class PlaceBorder extends RenderStateShard {
    private static final RenderType TYPE = RenderType.create("retrotech_place", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 14, false, true,
            RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
    /** Рёбра помещения спрятаны в стенах — их видно сквозь блоки. */
    private static final RenderType LINES = RenderType.create("retrotech_place_lines", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 12, false, true,
            RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    private static Place shown;
    private static long until;
    private static float on, radius;

    private PlaceBorder() { super("", () -> {}, () -> {}); }

    /** Показывать ещё чуть-чуть; зовут каждый кадр, пока открыта настройка места. */
    public static void show(Place p) {
        if (shown == null || shown.id != p.id) {
            on = 0;
            radius = p.r;
        }
        shown = p;
        until = Util.getMillis() + 900;
    }

    public static void clear() { shown = null; }

    @SubscribeEvent
    public static void draw(RenderLevelStageEvent e) {
        if (shown == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || !mc.level.dimension().location().equals(shown.dim)) return;
        float dt = Math.min(3, mc.getTimer().getRealtimeDeltaTicks());
        on += ((Util.getMillis() < until ? 1 : 0) - on) * Math.min(1, 0.25F * dt);
        if (on < 0.01F && Util.getMillis() > until) {
            shown = null;
            return;
        }
        Place p = shown;
        radius += (p.r - radius) * Math.min(1, 0.4F * dt);
        Vec3 c = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        Matrix4f m = pose.last().pose();
        var buf = mc.renderBuffers().bufferSource();
        int rgb = p.color & 0xFFFFFF;
        float t = Util.getMillis() % 100000 / 1000F;
        if (p.room) room(buf, m, (float) (p.x - c.x), (float) (p.y - c.y), (float) (p.z - c.z), (float) (p.x2 + 1 - c.x), (float) (p.y2 + 1 - c.y), (float) (p.z2 + 1 - c.z), rgb);
        else {
            double feet = mc.player.getY(), dy = feet + 0.9 - p.cy(), q = radius * radius - dy * dy;
            if (q > 1) ring(buf.getBuffer(TYPE), m, (float) (p.cx() - c.x), (float) (feet - c.y), (float) (p.cz() - c.z), (float) Math.sqrt(q), rgb, t);
        }
        buf.endBatch(TYPE);
        buf.endBatch(LINES);
    }

    private static int a(int rgb, float a) { return Mth.clamp((int) (a * on * 255), 0, 255) << 24 | rgb; }
    private static int light(int rgb, float k) { return Mth.lerpInt(k, rgb >> 16 & 255, 255) << 16 | Mth.lerpInt(k, rgb >> 8 & 255, 255) << 8 | Mth.lerpInt(k, rgb & 255, 255); }

    /** Светлая занавеска по кругу: внизу яркая линия, вверх тает; по ней бегут короткие волны. */
    private static void ring(VertexConsumer vc, Matrix4f m, float x, float y, float z, float r, int rgb, float t) {
        int n = Mth.clamp((int) (r * 5), 48, 220), bright = light(rgb, 0.55F);
        float c0 = 1, s0 = 0;
        for (int i = 1; i <= n; i++) {
            float an = i * Mth.TWO_PI / n, c1 = Mth.cos(an), s1 = Mth.sin(an), w = 0.75F + 0.25F * Mth.sin(i * Mth.TWO_PI / n * 6 - t * 1.6F);
            float x0 = x + c0 * r, z0 = z + s0 * r, x1 = x + c1 * r, z1 = z + s1 * r;
            quad(vc, m, x0, y - 1.2F, z0, x1, y - 1.2F, z1, 1.25F, a(rgb, 0.10F), a(rgb, 0.42F * w));
            quad(vc, m, x0, y + 0.05F, z0, x1, y + 0.05F, z1, 2.6F, a(rgb, 0.42F * w), a(rgb, 0));
            quad(vc, m, x0, y + 0.03F, z0, x1, y + 0.03F, z1, 0.06F, a(bright, 0.95F), a(bright, 0.95F));
            c0 = c1;
            s0 = s1;
        }
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, float h, int low, int high) {
        vc.addVertex(m, x0, y0, z0).setColor(low);
        vc.addVertex(m, x1, y1, z1).setColor(low);
        vc.addVertex(m, x1, y1 + h, z1).setColor(high);
        vc.addVertex(m, x0, y0 + h, z0).setColor(high);
    }

    private static void room(MultiBufferSource.BufferSource buf, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int rgb) {
        float e = 0.02F;
        x0 += e;
        y0 += e;
        z0 += e;
        x1 -= e;
        y1 -= e;
        z1 -= e;
        int low = a(rgb, 0.30F), high = a(rgb, 0.05F), line = a(light(rgb, 0.45F), 0.85F);
        float h = y1 - y0;
        VertexConsumer vc = buf.getBuffer(TYPE);
        quad(vc, m, x0, y0, z0, x1, y0, z0, h, low, high);
        quad(vc, m, x1, y0, z0, x1, y0, z1, h, low, high);
        quad(vc, m, x1, y0, z1, x0, y0, z1, h, low, high);
        quad(vc, m, x0, y0, z1, x0, y0, z0, h, low, high);
        VertexConsumer li = buf.getBuffer(LINES);                               // только теперь: у обоих видов общий буфер
        float w = 0.035F;
        for (float y : new float[] {y0, y1}) {
            box(li, m, x0, y - w, z0 - w, x1, y + w, z0 + w, line);
            box(li, m, x0, y - w, z1 - w, x1, y + w, z1 + w, line);
            box(li, m, x0 - w, y - w, z0, x0 + w, y + w, z1, line);
            box(li, m, x1 - w, y - w, z0, x1 + w, y + w, z1, line);
        }
        for (float x : new float[] {x0, x1}) for (float z : new float[] {z0, z1}) box(li, m, x - w, y0, z - w, x + w, y1, z + w, line);
    }

    /** Тонкий брусок двумя крест-накрест гранями: издалека читается как линия. */
    private static void box(VertexConsumer v, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c) {
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0, mx = (x0 + x1) / 2, my = (y0 + y1) / 2, mz = (z0 + z1) / 2;
        if (dx >= dy && dx >= dz) {
            four(v, m, x0, y0, mz, x1, y0, mz, x1, y1, mz, x0, y1, mz, c);
            four(v, m, x0, my, z0, x1, my, z0, x1, my, z1, x0, my, z1, c);
        } else if (dy >= dz) {
            four(v, m, x0, y0, mz, x1, y0, mz, x1, y1, mz, x0, y1, mz, c);
            four(v, m, mx, y0, z0, mx, y0, z1, mx, y1, z1, mx, y1, z0, c);
        } else {
            four(v, m, mx, y0, z0, mx, y0, z1, mx, y1, z1, mx, y1, z0, c);
            four(v, m, x0, my, z0, x1, my, z0, x1, my, z1, x0, my, z1, c);
        }
    }

    private static void four(VertexConsumer v, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int c) {
        v.addVertex(m, ax, ay, az).setColor(c);
        v.addVertex(m, bx, by, bz).setColor(c);
        v.addVertex(m, cx, cy, cz).setColor(c);
        v.addVertex(m, dx, dy, dz).setColor(c);
    }
}
