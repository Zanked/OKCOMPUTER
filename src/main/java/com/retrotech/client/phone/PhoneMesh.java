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
 * Геометрия телефона-раскладушки (tools/tech): корпус, верх клавиш (светится, когда открыт), крышка и дисплей. Граней
 * немного, а мелочи и тени нарисованы в атласе расцветки 256x128. Координаты — единицы модели; X вправо, Y к шарниру,
 * Z к лицу; телефон закрыт. Числа ниже — те же, что в генераторе: он печатает их при запуске.
 */
public final class PhoneMesh {
    private static final java.util.Map<String, ResourceLocation> TEX = new java.util.HashMap<>();

    /** Атлас расцветки: sakura, sky, honey, cream, mint. */
    public static ResourceLocation texture(String color) {
        return TEX.computeIfAbsent(color, c -> ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "textures/item/phone_" + c + ".png"));
    }
    private static final ResourceLocation MESH = ResourceLocation.fromNamespaceAndPath(RetroTech.MODID, "models/phone/phone.mesh");
    /** Ось шарнира крышки (параллельна X) и угол раскрытия. */
    public static final float HINGE_Y = 0.48F, HINGE_Z = 0, OPEN = 2.531F;
    /** Дисплей на крышке в покое (крышка закрыта): x ±SX, y от SY_TOP (верх экрана) до SY_BOTTOM, лицом к −Z. */
    public static final float SX = 0.22405F, SY_TOP = -0.2312F, SY_BOTTOM = 0.347F, SZ = 0.0099F;
    /** Кнопка «Домой» на стекле под дисплеем: x ±HOME_X, y от HOME_0 до HOME_1. */
    public static final float HOME_X = 0.075F, HOME_0 = 0.3575F, HOME_1 = 0.4175F;
    /** Точка рисунка на закрытой крышке (38x56 точек, верх у шарнира) в единицах модели и поверхность крышки. */
    private static final float U = 0.56F / 40, DOT_X = 37.4F / 38 * U, DOT_Y = 55.4F / 56 * U, OUT_X = -18.7F * U, OUT_Y = 0.48F - 2.3F * U, OUT_Z = 5.4F * U;
    private static final int FLOATS = 6, FULL = 0xF000F0;

    private static float[] base, keys, lid, screen;
    private static boolean failed;

    private static boolean load() {
        if (base != null) return true;
        if (failed) return false;
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(MESH)) {
            ByteBuffer b = ByteBuffer.wrap(in.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
            if (b.getInt() != 0x48505452 || b.getInt() != 3) throw new IOException("bad phone mesh");     // "RTPH"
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
     * glow 0..1 — яркость экрана и подсветки клавиш; gui — значок в инвентаре.
     */
    public static void render(PoseStack pose, MultiBufferSource buffers, int light, int overlay, String color, float lid, ResourceLocation screenTex, float glow, boolean gui) {
        if (!load()) return;
        up(pose.last(), gui);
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
    /** Значок под часами: солнце днём, месяц ночью, тучка в дождь. */
    private static int sky;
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
        if (level != null) sky = switch (com.retrotech.client.os.WorldInfo.weather(level, net.minecraft.core.BlockPos.ZERO).sky()) {
            case CLEAR -> 0;
            case NIGHT -> 1;
            default -> 2;
        };
        mail = com.retrotech.client.chat.ClientChat.unreadTotal() > 0;
        notes = com.retrotech.client.os.Notifs.unread() > 0;
    }

    private static void outside(VertexConsumer vc, PoseStack.Pose p, int light, int overlay) {
        look();
        int h = CLOCK[0];
        boolean two = h > 9 || CLOCK[3] == 1;
        float x = two ? 4 : 7.5F;
        if (two) x = digit(vc, p, h / 10, x, overlay);
        x = digit(vc, p, h % 10, x, overlay);
        if (System.nanoTime() / 500_000_000L % 2 == 0) digit(vc, p, 10, x, overlay);
        x = digit(vc, p, CLOCK[1], x + 3, overlay);
        digit(vc, p, CLOCK[2], x, overlay);
        lamp(vc, p, 0, mail, light, overlay);
        lamp(vc, p, 1, notes, light, overlay);
        lamp(vc, p, 2, true, light, overlay);
        flat(vc, p, 23, 19, 9, 9, sky * 10, 6, 9, 9, FULL, overlay, 1);
    }

    /** Цифра 3x5, вдвое крупнее (10 — двоеточие, 1x5), белым светом; возвращает, где начинается следующая. */
    private static float digit(VertexConsumer vc, PoseStack.Pose p, int d, float x, int overlay) {
        int w = d == 10 ? 1 : 3;
        flat(vc, p, x, 7, w * 2, 10, d * 4, 0, w, 5, FULL, overlay, 1);
        return x + w * 2 + 1;
    }

    /** Лампочки: сообщения, уведомления, сеть. Погашенная видна тёмным пятнышком. */
    private static void lamp(VertexConsumer vc, PoseStack.Pose p, int i, boolean on, int light, int overlay) {
        flat(vc, p, 5 + i * 5, 23, 3, 2, 49 + i * 5, 1, 2, 2, on ? FULL : light, overlay, on ? 1 : 0.3F);
    }

    /** Прямоугольник на окошке крышки: x, y, w, h — в точках её рисунка (y вниз от шарнира), остальное — место в атласе. */
    private static void flat(VertexConsumer vc, PoseStack.Pose p, float x, float y, float w, float h, float u, float v, float uw, float vh, int light, int overlay, float k) {
        float x0 = OUT_X + x * DOT_X, x1 = x0 + w * DOT_X, y1 = OUT_Y - y * DOT_Y, y0 = y1 - h * DOT_Y, z = OUT_Z + 0.12F * U;
        float u0 = u / 256, u1 = (u + uw) / 256, v0 = v / 128, v1 = (v + vh) / 128;
        int c = (int) (255 * k);
        vc.addVertex(p, x0, y0, z).setColor(c, c, c, 255).setUv(u0, v1).setOverlay(overlay).setLight(light).setNormal(NX, NY, NZ);
        vc.addVertex(p, x1, y0, z).setColor(c, c, c, 255).setUv(u1, v1).setOverlay(overlay).setLight(light).setNormal(NX, NY, NZ);
        vc.addVertex(p, x1, y1, z).setColor(c, c, c, 255).setUv(u1, v0).setOverlay(overlay).setLight(light).setNormal(NX, NY, NZ);
        vc.addVertex(p, x0, y1, z).setColor(c, c, c, 255).setUv(u0, v0).setOverlay(overlay).setLight(light).setNormal(NX, NY, NZ);
    }

    /** Тень уже нарисована, поэтому нормаль у всех граней одна — вверх: игра не затемняет их второй раз. */
    private static float NX, NY = 1, NZ;

    private static void up(PoseStack.Pose p, boolean gui) {
        org.joml.Vector3f n = new org.joml.Vector3f(0, 1, 0);
        if (gui) p.transformNormal(0, 1, 0, n);                                // в инвентаре у игры свой свет, перевёрнутый
        NX = n.x;
        NY = n.y;
        NZ = n.z;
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
                int o = i + Math.min(k, 2) * FLOATS, c = (int) (255 * f[o + 5] * bright);
                vc.addVertex(p, f[o], f[o + 1], f[o + 2]).setColor(c, c, c, 255).setUv(f[o + 3], f[o + 4])
                        .setOverlay(overlay).setLight(light).setNormal(NX, NY, NZ);
            }
        }
    }

    private PhoneMesh() {}
}
