package com.cinematicspawn.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.cinematicspawn.CinematicSpawn;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Птицы в небе над местом, куда камера сейчас спустится. Это рисунок: мобов в мире не появляется.
 * Каждая летит своей дугой слева направо или обратно, за краем кадра начинает заново — поэтому ждать можно сколько нужно.
 */
final class Birds extends RenderStateShard {
    private static final RenderType TYPE = RenderType.create("cinematic_spawn_birds", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 1 << 15, false, false,
            RenderType.CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setCullState(NO_CULL).createCompositeState(false));
    /** Спина, грудка, горлышко, клюв: ласточка, белый голубь, воробей, синица. */
    private static final int[][] LOOK = {{0x2F3F63, 0xF3E8D6, 0xC9694A, 0x3A3030}, {0xF2EEE6, 0xFFFFFF, 0xE3DCD2, 0xE0A070}, {0x8A6548, 0xE2CFB4, 0x5A4030, 0x4A3A30}, {0x6F8FA6, 0xF2D36B, 0x2E3440, 0x2E2A2A}};
    /** Вид, задержка, сек; глубина; насколько выше середины кадра; сторона; скорость, блоков в секунду. */
    private static final float[][] FLOCK = {
        {0, 0.0F, 9.0F, 0.6F, 1, 7.6F}, {0, 0.25F, 10.5F, 1.8F, 1, 7.2F}, {0, 0.55F, 8.2F, -0.9F, 1, 7.9F},
        {1, 0.9F, 13.5F, 2.9F, -1, 6.4F}, {1, 1.15F, 15.0F, 1.7F, -1, 6.2F}, {1, 1.5F, 14.2F, 4.0F, -1, 6.5F},
        {3, 0.4F, 6.4F, 1.1F, -1, 5.6F}, {2, 1.9F, 7.0F, -0.4F, 1, 6.0F}, {2, 2.1F, 7.8F, 0.7F, 1, 5.8F},
        {0, 2.6F, 18.0F, 5.2F, 1, 8.4F}, {0, 2.8F, 19.5F, 4.2F, 1, 8.1F}};

    /** Насколько светло на небе, 0..1. */
    static float day(net.minecraft.client.multiplayer.ClientLevel lv) { return Mth.clamp((lv.getSkyDarken(1) - 0.2F) / 0.8F, 0, 1); }
    static boolean night(net.minecraft.client.multiplayer.ClientLevel lv) { return day(lv) < 0.35F; }

    private Birds() { super("", () -> {}, () -> {}); }

    /**
     * @param eye откуда смотрит камера, пока видно небо; yaw — куда
     * @param sec сколько секунд идёт сценка
     * @param day насколько светло, 0..1
     */
    static void draw(MultiBufferSource.BufferSource buf, Matrix4f base, Vec3 eye, Vec3 cam, float yaw, float sec, float day) {
        VertexConsumer vc = buf.getBuffer(TYPE);
        double a = Math.toRadians(yaw);
        float fx = (float) -Math.sin(a), fz = (float) Math.cos(a), rx = -fz, rz = fx;      // вперёд и вправо
        float ox = (float) (eye.x - cam.x), oy = (float) (eye.y - cam.y), oz = (float) (eye.z - cam.z);
        Matrix4f m = new Matrix4f();
        for (int i = 0; i < FLOCK.length; i++) {
            float[] b = FLOCK[i];
            float far = b[2], half = far * 1.35F + 2, t = sec - b[1];
            if (t < 0) continue;
            float x = t * b[5] - half * 0.9F, round = half * 2 + 3 + i % 3;
            int lap = (int) Math.floor((x + half) / round);
            x -= lap * round;
            float n = i * 1.7F + lap * 2.3F, s = b[4], wave = 0.55F, y = b[3] + far * 0.50F + Mth.sin(x * 0.32F + n) * wave + Mth.sin(lap * 1.9F + i) * 0.6F, z = far + Mth.sin(x * 0.17F + n) * 1.2F;
            float vy = Mth.cos(x * 0.32F + n) * 0.32F * wave, vz = Mth.cos(x * 0.17F + n) * 0.17F * 1.2F;    // куда летит — туда и смотрит
            // машет сериями, между ними планирует
            float ph = sec * (b[0] == 1 ? 15 : 21) + n * 3, beat = Mth.clamp(Mth.sin(sec * 1.9F + n) * 2.2F + 0.9F + vy * 2, 0, 1);
            float flap = Mth.lerp(beat, 0.16F + 0.05F * Mth.sin(sec * 5 + n), Mth.sin(ph) * 0.95F + 0.12F), tip = Mth.lerp(beat, 0.10F, Mth.sin(ph - 0.9F) * 0.55F);
            float dx = s * rx + vz * fx, dz = s * rz + vz * fz, len = Mth.sqrt(dx * dx + dz * dz);
            float px = ox + fx * z + rx * s * x, py = oy + y + Mth.lerp(beat, 0, -Mth.sin(ph) * 0.03F), pz = oz + fz * z + rz * s * x;
            m.set(base).translate(px, py, pz).rotateY((float) Math.atan2(dx / len, dz / len)).rotateX(-(float) Math.atan(vy) * 0.8F).rotateZ(-s * vz * 1.3F);
            float big = b[0] == 1 ? 1.25F : b[0] == 0 ? 1.0F : 0.85F;
            m.scale(big);
            bird(vc, m, LOOK[(int) b[0]], (int) b[0], flap, tip, day);
        }
    }

    /** Одна птичка носом к +z: тело, голова, клюв, хвост и по два звена в крыле. */
    private static void bird(VertexConsumer vc, Matrix4f m, int[] c, int kind, float flap, float tip, float day) {
        box(vc, m, -0.065F, 0.0F, -0.17F, 0.065F, 0.06F, 0.13F, c[0], day);
        box(vc, m, -0.058F, -0.055F, -0.14F, 0.058F, 0.0F, 0.12F, c[1], day);
        box(vc, m, -0.05F, 0.02F, 0.12F, 0.05F, 0.115F, 0.215F, c[0], day);
        box(vc, m, -0.045F, -0.01F, 0.11F, 0.045F, 0.03F, 0.205F, c[2], day);
        box(vc, m, -0.014F, 0.035F, 0.215F, 0.014F, 0.06F, 0.265F, c[3], day);
        for (int s = -1; s <= 1; s += 2) {
            box(vc, m, s > 0 ? 0.046F : -0.054F, 0.065F, 0.165F, s > 0 ? 0.054F : -0.046F, 0.088F, 0.188F, 0x1A1618, day);
            if (kind == 0) {                                                 // у ласточки хвост вилкой
                Matrix4f t = new Matrix4f(m).translate(s * 0.03F, 0.03F, -0.16F).rotateY(s * 0.28F);
                box(vc, t, -0.016F, -0.008F, -0.24F, 0.016F, 0.008F, 0, c[0], day);
            }
            Matrix4f w = new Matrix4f(m).translate(s * 0.055F, 0.045F, 0).rotateZ(s * flap);
            wing(vc, w, s, 0, 0.19F, 0.10F, -0.10F, 0.085F, -0.10F, c[0], c[1], day);
            w.translate(s * 0.19F, 0, 0).rotateZ(s * tip).rotateY(s * 0.22F);
            wing(vc, w, s, 0, 0.21F, 0.085F, -0.10F, -0.02F, -0.075F, kind == 1 ? 0xD8D2C8 : dark(c[0]), c[1], day);
        }
        if (kind != 0) box(vc, m, -0.045F, 0.022F, -0.30F, 0.045F, 0.04F, -0.16F, dark(c[0]), day);
    }

    private static int dark(int c) { return (c >> 16 & 255) * 3 / 4 << 16 | (c >> 8 & 255) * 3 / 4 << 8 | (c & 255) * 3 / 4; }

    /** Звено крыла: у корня шире, к концу уже; сверху и снизу свой цвет. */
    private static void wing(VertexConsumer vc, Matrix4f m, int s, float x0, float x1, float a0, float b0, float a1, float b1, int top, int low, float day) {
        float h = 0.011F;
        int up = shade(top, 1, day), down = shade(low, 0.72F, day), edge = shade(top, 0.8F, day);
        x0 *= s;
        x1 *= s;
        quad(vc, m, x0, h, a0, x1, h, a1, x1, h, b1, x0, h, b0, up);
        quad(vc, m, x0, -h, a0, x1, -h, a1, x1, -h, b1, x0, -h, b0, down);
        quad(vc, m, x0, -h, a0, x1, -h, a1, x1, h, a1, x0, h, a0, edge);
        quad(vc, m, x0, -h, b0, x1, -h, b1, x1, h, b1, x0, h, b0, edge);
        quad(vc, m, x1, -h, a1, x1, -h, b1, x1, h, b1, x1, h, a1, edge);
    }

    private static int shade(int c, float k, float day) {
        k *= 0.50F + 0.50F * day;
        float cold = 1 - day;                                                // ночью — в синеву
        return 0xFF000000 | (int) ((c >> 16 & 255) * k * (1 - 0.18F * cold)) << 16 | (int) ((c >> 8 & 255) * k * (1 - 0.08F * cold)) << 8 | (int) ((c & 255) * Math.min(1, k * (1 + 0.20F * cold)));
    }

    private static void box(VertexConsumer vc, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int c, float day) {
        int up = shade(c, 1, day), side = shade(c, 0.84F, day), end = shade(c, 0.92F, day), low = shade(c, 0.66F, day);
        quad(vc, m, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, up);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, low);
        quad(vc, m, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, side);
        quad(vc, m, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, side);
        quad(vc, m, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, end);
        quad(vc, m, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, end);
    }

    private static final Vector3f V = new Vector3f();
    private static void quad(VertexConsumer vc, Matrix4f m, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, int c) {
        put(vc, m, ax, ay, az, c);
        put(vc, m, bx, by, bz, c);
        put(vc, m, cx, cy, cz, c);
        put(vc, m, dx, dy, dz, c);
    }
    private static void put(VertexConsumer vc, Matrix4f m, float x, float y, float z, int c) {
        m.transformPosition(V.set(x, y, z));
        vc.addVertex(V.x, V.y, V.z).setColor(c);
    }

    /** Щебет: пока видно небо — громко, внизу стихает, а если сценку пропустили — сразу. */
    static final class Song extends AbstractTickableSoundInstance {
        private final Scene of;
        private final boolean night;

        Song(Scene of, boolean night) {
            super(CinematicSpawn.sound("birds"), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.of = of;
            this.night = night;
            relative = true;
            looping = true;
            attenuation = Attenuation.NONE;
            pitch = night ? 0.86F : 1;
            volume = 0.01F;
        }

        @Override public boolean canStartSilent() { return true; }

        @Override public void tick() {
            float want = Film.scene() == of ? Film.sky() * (night ? 0.45F : 0.8F) : 0;
            volume += Mth.clamp(want - volume, -0.045F, 0.10F);
            if (volume <= 0.01F && want <= 0) stop();
        }
    }
}
