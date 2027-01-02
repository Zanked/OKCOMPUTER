package com.soundgarden.client;

import com.soundgarden.block.GearBlock;
import com.soundgarden.block.GearBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Светодиодная стена. Картинка считается по месту панели в стене, поэтому любая стена — один большой экран. 16 огней на блок. */
final class LedWall {
    private static final int AUTO = 0, BARS = 1, WAVE = 2, TILES = 3, RAIN = 4, NOTES = 5, RAYS = 6, N = 4;
    private static final String[] NOTE = {"..##....", "..###...", "..#.##..", "..#..#..", "..#.....", "###.....", "###.....", ".#......"};

    /** Где панель в стене: сколько панелей ниже и какой высоты вся стена. */
    private static final class Place {
        int low, high = 1, scan;
        double x;
        float seen = 1;
    }

    static void draw(GearBlockEntity e, PoseStack pose, MultiBufferSource buf) {
        Place p = e.show instanceof Place q ? q : new Place();
        e.show = p;
        Direction f = e.getBlockState().getValue(GearBlock.FACING);
        BlockPos at = e.getBlockPos();
        if (p.scan-- <= 0) {
            p.scan = 200;
            p.low = p.high = 0;
            while (p.low < 16 && led(e, at.below(p.low + 1), f)) p.low++;
            while (p.high < 16 && led(e, at.above(p.high + 1), f)) p.high++;
            p.high += p.low + 1;
            p.x = (at.getX() * f.getStepZ() - at.getZ() * f.getStepX()) * N;       // столбцы слева направо, если смотреть на экран
        }
        long now = Util.getMillis();
        double[] b = Show.beat(at.getCenter());
        boolean powered = e.getBlockState().getValue(GearBlock.POWERED);
        if (b == null && !powered || Lights.show(at.getCenter()) == Lights.DARK) return;
        double x = b == null ? now / 600.0 : b[0], power = b == null ? 2 : b[1];
        int what = e.color() != AUTO ? e.color() : b != null && b[2] == 3 ? WAVE : power < 0.05 ? RAIN : power < 1.5 ? new int[]{WAVE, NOTES}[Math.floorMod((int) Math.floor(x / 32), 2)] : new int[]{BARS, TILES, BARS, RAYS, WAVE, NOTES}[Math.floorMod((int) Math.floor(x / 16), 6)];
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-f.toYRot()));
        pose.translate(-0.5, 0, -5.45F / 16);
        VertexConsumer v = buf.getBuffer(RenderType.textBackground());
        PoseStack.Pose m = pose.last();
        float[] c = new float[3];
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            float k = light(what, p.x + i, p.low * N + j, p.high * N, x, power, c);
            if (k < 0.06F) continue;
            int rgb = 0xFF000000 | (int) (255 * Math.min(1, c[0] * k)) << 16 | (int) (255 * Math.min(1, c[1] * k)) << 8 | (int) (255 * Math.min(1, c[2] * k));
            float a = (i + 0.10F) / N, d = (j + 0.10F) / N, s = 0.8F / N;
            v.addVertex(m, a, d + s, 0).setColor(rgb).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, a, d, 0).setColor(rgb).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, a + s, d, 0).setColor(rgb).setLight(LightTexture.FULL_BRIGHT);
            v.addVertex(m, a + s, d + s, 0).setColor(rgb).setLight(LightTexture.FULL_BRIGHT);
        }
        pose.popPose();
    }

    private static boolean led(GearBlockEntity e, BlockPos p, Direction f) {
        var s = Minecraft.getInstance().level.getBlockState(p);
        return s.getBlock() == e.getBlockState().getBlock() && s.getValue(GearBlock.FACING) == f;
    }

    private static void mix(float[] c, int a, int b, double t) {
        float k = (float) Math.max(0, Math.min(1, t));
        for (int i = 0; i < 3; i++) c[i] = Lights.COLORS[a][i] * (1 - k) + Lights.COLORS[b][i] * k;
    }

    private static double rnd(long n) {
        n = (n ^ n >>> 15) * 0x2C1B3C6DL;
        n = (n ^ n >>> 12) * 0x297A2D39L;
        return ((n ^ n >>> 15) & 0xFFFF) / 65536.0;
    }

    /** Яркость огня в столбце col, ряду row из rows; цвет — в c. */
    private static float light(int what, double col, int row, int rows, double beats, double power, float[] c) {
        long beat = (long) Math.floor(beats);
        double in = beats - beat, hit = Math.exp(-in * 3), loud = Math.min(1, power / 3), y = (row + 0.5) / rows;
        switch (what) {
            case BARS -> {                                                 // столбики прыгают на каждую долю
                long k = (long) Math.floor(col / 1);
                double h = (0.18 + 0.82 * rnd(k * 31 + beat * 7)) * (0.35 + 0.65 * hit) * (0.3 + 0.7 * loud) + 0.08 * rnd(k * 17 + (long) (beats * 4) * 3);
                mix(c, 3, y < 0.55 ? 2 : 1, y < 0.55 ? y * 1.8 : (y - 0.4) * 2);
                return y < h ? 1 : y < h + 1.0 / rows ? 0.25F : 0;
            }
            case WAVE -> {
                double a = 0.5 + 0.32 * Math.sin(col * 0.35 + beats * Math.PI / 4) * (0.5 + 0.5 * loud), b = 0.5 + 0.30 * Math.sin(col * 0.22 - beats * Math.PI / 6 + 2), w = 1.1 / rows + 0.05;
                double ka = Math.exp(-Math.pow((y - a) / w, 2)), kb = Math.exp(-Math.pow((y - b) / w, 2));
                mix(c, 4, 5, kb / (ka + kb + 1e-6));
                return (float) Math.min(1, ka + kb);
            }
            case TILES -> {                                                // шашки меняются местами
                long a = Math.floorDiv((long) Math.floor(col), 2), b = row / 2;
                double r = rnd(a * 73 + b * 19 + beat * 5);
                mix(c, (int) (r * 97) % 6 + 1, 0, hit * 0.25);
                return (a + b + beat) % 2 == 0 ? (float) (0.35 + 0.65 * hit) : r > 0.8 ? 0.25F : 0;
            }
            case RAIN -> {                                                 // медленный звездопад
                double r = rnd((long) Math.floor(col) * 131), at = (y + beats * (0.05 + 0.07 * r) + r * 9) % 1, k = Math.max(0, 1 - at * 3.2);
                mix(c, 4, 6, r);
                return (float) (k * k * (0.35 + 0.4 * r));
            }
            case NOTES -> {                                                // ноты плывут и подпрыгивают
                double u = col + beats * 1.0;
                long k = (long) Math.floor(u / 11);
                int px = (int) Math.floor(u - k * 11.0), lift = (int) Math.floor((rows - 8) * (0.15 + 0.7 * rnd(k * 7)) + hit * 1.4), py = 7 - (row - Math.max(0, lift));
                mix(c, (int) Math.floorMod(k, 6L) + 1, 0, 0);
                return rows < 8 ? light(WAVE, col, row, rows, beats, power, c) : px < 8 && py >= 0 && py < 8 && NOTE[py].charAt(px) == '#' ? 1 : 0;
            }
            default -> {                                                   // лучи от нижней середины стены
                double a = Math.atan2(y + 0.15, (Math.floorMod((long) Math.floor(col), 24L) - 11.5) / 14), s = Math.sin(a * 9 + beats * Math.PI / 4);
                mix(c, 1, 2, 0.5 + 0.5 * Math.sin(a * 3 + beats));
                return s > 0 ? (float) (s * (0.4 + 0.6 * hit)) : 0;
            }
        }
    }

    private LedWall() {}
}
