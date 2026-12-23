package com.retrotech.client.phone;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.retrotech.RetroTech;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/**
 * Геометрия телефона — тонкой раскладушки (tools/gen_phone_model.py): корпус, подсветка клавиш, крышка и дисплей,
 * треугольники с UV своего атласа 128x128, нормалями и запечённым затенением. Координаты — единицы модели; X вправо,
 * Y к шарниру, Z к лицу; телефон закрыт. Числа ниже — те же, что в генераторе: он печатает их при запуске.
 */
public final class PhoneMesh {
    private static final java.util.Map<String, ResourceLocation> TEX = new java.util.HashMap<>();

    /** Атлас расцветки: sakura, sky, honey, cream. */
    public static ResourceLocation texture(String color) {
        return TEX.computeIfAbsent(color, c -> ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/item/phone_" + c + ".png"));
    }
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "models/phone/phone.mesh");
    /** Ось шарнира крышки (параллельна X) и угол раскрытия. */
    public static final float HINGE_Y = 0.48F, HINGE_Z = 0, OPEN = 2.531F;
    /** Дисплей на крышке в покое (крышка закрыта): x ±SX, y от SY_TOP (верх экрана) до SY_BOTTOM, лицом к −Z. */
    public static final float SX = 0.224F, SY_TOP = -0.2343F, SY_BOTTOM = 0.3437F, SZ = 0.0024F;
    /** Кнопка «Домой» на стекле под дисплеем: x ±HOME_X, y от HOME_0 до HOME_1. */
    public static final float HOME_X = 0.06F, HOME_0 = 0.35F, HOME_1 = 0.415F;
    /** Единица генератора и точка окошка на закрытой крышке: x от середины, y — низ крышки, z — её поверхность. */
    private static final float U = 0.56F / 30, OUT_Y = 0.48F - 43.8F * U, OUT_Z = 3.6F * U;
    private static final int FLOATS = 9, FULL = 0xF000F0;

    private static float[] base, keys, lid, screen;
    private static boolean failed;

    private static boolean load() {
        if (base != null) return true;
        if (failed) return false;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt() != 0x48505452 || b.getInt() != 2) throw new IOException("bad phone mesh");     // "RTPH"
            float[] q = part(b);
            keys = part(b);
            lid = part(b);
            screen = part(b);
            base = q;
            return true;
        } catch (IOException | RuntimeException e) {
            failed = true;
            System.err.println("[RetroTech] phone mesh failed: " + e);
            return false;
        }
    }

    private static float[] part(ByteBuffer b) {
        float[] f = new float[b.getInt() * 3 * FLOATS];
        for (int i = 0; i < f.length; i++) f[i] = b.getFloat();
        return f;
    }

    /**
     * Нарисовать телефон в текущей позе. lid — угол раскрытия (рад), screenTex — живой кадр ОС (null — экран погашен),
     * glow 0..1 — яркость экрана и подсветки клавиш.
     */
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, String color, float lid, ResourceLocation screenTex, float glow) {
        if (!load()) return;
        VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(texture(color)));
        tris(vc, pose.last(), base, light, overlay, 1);
        // клавиши закрытого телефона не светят — их и не видно
        tris(vc, pose.last(), keys, glow > 0.01F ? brighter(light, glow) : light, overlay, 0.55F + 0.45F * glow);
        pose.pushPose();
        lidTransform(pose, lid);
        PoseStack.Pose p = pose.last();
        tris(vc, p, PhoneMesh.lid, light, overlay, 1);
        outside(vc, p, light, overlay);
        if (screenTex == null || glow <= 0.01F) {
            tris(vc, p, screen, light, overlay, 1);                            // погасший экран — тёмное стекло с бликом
        } else {
            int c = (int) (255 * Math.min(1, glow));
            VertexConsumer sv = buffers.getBuffer(RenderType.text(screenTex));
            // верх экрана (дальний от шарнира край) — верх кадра; у буфера кадра строки снизу вверх
            sv.addVertex(p, -SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(0, 1).setLight(FULL);
            sv.addVertex(p, -SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(0, 0).setLight(FULL);
            sv.addVertex(p, SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(1, 0).setLight(FULL);
            sv.addVertex(p, SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(1, 1).setLight(FULL);
            sv.addVertex(p, SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(1, 1).setLight(FULL);
            sv.addVertex(p, SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(1, 0).setLight(FULL);
            sv.addVertex(p, -SX, SY_BOTTOM, SZ).setColor(c, c, c, 255).setUv(0, 0).setLight(FULL);
            sv.addVertex(p, -SX, SY_TOP, SZ).setColor(c, c, c, 255).setUv(0, 1).setLight(FULL);
        }
        pose.popPose();
    }

    /** Свет блоков вокруг, но не темнее, чем светит сама подсветка. */
    private static int brighter(int light, float glow) {
        int b = Math.max(light & 0xFFFF, (int) (glow * 15) << 4);
        return light & 0xFFFF0000 | b;
    }

    // ------------------------------------------------------------------ окошко на крышке
    private static final int[] CLOCK = {12, 4, 7, 0};
    private static boolean mail, notes;
    private static long outsideAt;

    /** Время мира (раз в четверть секунды) и что пришло: сообщения и уведомления. */
    private static void look() {
        long now = System.nanoTime();
        if (outsideAt != 0 && now - outsideAt < 250_000_000L) return;
        outsideAt = now;
        var level = Minecraft.getInstance().level;
        if (level != null) {
            String t = com.retrotech.client.os.WorldInfo.clock(level);
            int c = t.indexOf(':');
            CLOCK[0] = Integer.parseInt(t.substring(0, c));
            CLOCK[1] = t.charAt(c + 1) - '0';
            CLOCK[2] = t.charAt(c + 2) - '0';
            CLOCK[3] = t.length() == 5 && t.charAt(0) == '0' ? 1 : 0;          // «07:00»: ноль впереди показываем
        }
        mail = com.retrotech.client.chat.ClientChat.unreadTotal() > 0;
        notes = com.retrotech.client.os.Notifs.unread() > 0;
    }

    private static void outside(VertexConsumer vc, PoseStack.Pose p, int light, int overlay) {
        look();
        int h = CLOCK[0];
        boolean two = h > 9 || CLOCK[3] == 1;
        float x = 15 - (two ? 17 : 13) / 2F;
        if (two) x = digit(vc, p, h / 10, x, overlay);
        x = digit(vc, p, h % 10, x, overlay);
        if (System.nanoTime() / 500_000_000L % 2 == 0) digit(vc, p, 10, x, overlay);
        x = digit(vc, p, CLOCK[1], x + 2, overlay);
        digit(vc, p, CLOCK[2], x, overlay);
        lamp(vc, p, 0, mail, light, overlay);
        lamp(vc, p, 1, notes, light, overlay);
        lamp(vc, p, 2, true, light, overlay);
    }

    /** Цифра 3x5 (10 — двоеточие, 1x5) белым светом; возвращает, где начинается следующая. */
    private static float digit(VertexConsumer vc, PoseStack.Pose p, int d, float x, int overlay) {
        int w = d == 10 ? 1 : 3;
        flat(vc, p, x, 29, w, 5, d * 4, 16, w, 5, FULL, overlay, 1);
        return x + w + 1;
    }

    /** Лампочки: сообщения, уведомления, сеть. Погашенная видна тёмным пятнышком. */
    private static void lamp(VertexConsumer vc, PoseStack.Pose p, int i, boolean on, int light, int overlay) {
        flat(vc, p, 5 + i * 3.1F, 21, 2.2F, 1.1F, LAMP_U + i * 4 + 1, LAMP_V + 1, 2, 2, on ? FULL : light, overlay, on ? 1 : 0.3F);
    }

    private static final int LAMP_U = 52, LAMP_V = 4;

    /** Прямоугольник на стекле окошка: x, y, w, h — в единицах генератора, остальное — место в атласе. */
    private static void flat(VertexConsumer vc, PoseStack.Pose p, float x, float y, float w, float h, float u, float v, float uw, float vh, int light, int overlay, float k) {
        float x0 = (x - 15) * U, x1 = x0 + w * U, y0 = OUT_Y + y * U, y1 = y0 + h * U, z = OUT_Z + 0.36F * U;
        float u0 = u / 128, u1 = (u + uw) / 128, v0 = v / 128, v1 = (v + vh) / 128;
        int c = (int) (255 * k);
        vc.addVertex(p, x0, y0, z).setColor(c, c, c, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y0, z).setColor(c, c, c, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x1, y1, z).setColor(c, c, c, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
        vc.addVertex(p, x0, y1, z).setColor(c, c, c, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(p, 0, 0, 1);
    }

    /** Поворот крышки вокруг шарнира (в анимации модели — минус угол вокруг X). */
    public static void lidTransform(PoseStack pose, float lid) {
        pose.translate(0, HINGE_Y, HINGE_Z);
        pose.mulPose(Axis.XP.rotation(-lid));
        pose.translate(0, -HINGE_Y, -HINGE_Z);
    }

    private static void tris(VertexConsumer vc, PoseStack.Pose p, float[] f, int light, int overlay, float bright) {
        for (int i = 0; i < f.length; i += 3 * FLOATS) {
            // режим QUADS: треугольник — четырёхугольник с повторённой последней вершиной
            for (int k = 0; k < 4; k++) {
                int o = i + Math.min(k, 2) * FLOATS, c = (int) (255 * f[o + 8] * bright);
                vc.addVertex(p, f[o], f[o + 1], f[o + 2]).setColor(c, c, c, 255).setUv(f[o + 3], f[o + 4])
                        .setOverlay(overlay).setLight(light).setNormal(p, f[o + 5], f[o + 6], f[o + 7]);
            }
        }
    }

    private PhoneMesh() {}
}
